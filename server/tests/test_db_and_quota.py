"""Unit tests for Settings, 12-table Database, atomic quota fuse, caches, geohash, SingleFlight, and CheckpointStore."""

from __future__ import annotations

import asyncio
from datetime import datetime, timedelta, timezone
from pathlib import Path

import pytest

from app.config import Settings
from app.db.checkpoint import CheckpointStore
from app.db.database import (
    EXPECTED_BUSINESS_TABLES,
    Database,
    SingleFlight,
    encode_geohash,
)

UTC8 = timezone(timedelta(hours=8))


def test_settings_resolves_relative_paths_under_server() -> None:
    cfg = Settings(
        _env_file=None,
        db_path="data/custom.db",
        checkpoint_db_path="server/data/custom_cp.db",
    )
    assert cfg.resolved_db_path.parts[-3:] == ("server", "data", "custom.db")
    assert cfg.resolved_checkpoint_db_path.parts[-3:] == ("server", "data", "custom_cp.db")
    assert cfg.llm_model == "deepseek-flash"
    assert cfg.amap_qps_limit == 2.0


@pytest.mark.asyncio
async def test_database_creates_all_12_tables_wal_and_fk(tmp_path: Path) -> None:
    db = Database(tmp_path / "gatherpoint.db")
    await db.init_db()
    try:
        assert await db.is_wal_enabled() is True
        async with db.connection() as conn:
            async with conn.execute("PRAGMA journal_mode;") as cur:
                jm_row = await cur.fetchone()
            assert jm_row is not None and str(jm_row[0]).lower() == "wal"
            async with conn.execute("PRAGMA foreign_keys;") as cur:
                fk_row = await cur.fetchone()
            assert fk_row is not None and int(fk_row[0]) == 1

            async with conn.execute(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%';"
            ) as cur:
                tables = {str(r[0]) for r in await cur.fetchall()}

        assert tables == EXPECTED_BUSINESS_TABLES
        assert len(tables) == 12
    finally:
        await db.close()


@pytest.mark.asyncio
async def test_quota_daily_and_monthly_hard_fuse_atomic(tmp_path: Path) -> None:
    db = Database(tmp_path / "quota.db")
    await db.init_db()
    try:
        t1 = datetime(2026, 12, 24, 10, 0, tzinfo=UTC8)

        # Daily cap = 2, monthly cap = 3
        r1 = await db.check_and_increment_quota("amap", "search", 2, 3, now=t1)
        assert r1.allowed is True and r1.day_used == 1 and r1.month_used == 1

        r2 = await db.check_and_increment_quota("amap", "search", 2, 3, now=t1)
        assert r2.allowed is True and r2.day_used == 2 and r2.month_used == 2

        # 3rd call same day hits DAY cap — neither DAY nor MONTH should increment!
        r3 = await db.check_and_increment_quota("amap", "search", 2, 3, now=t1)
        assert r3.allowed is False
        assert r3.exceeded_period == "DAY"
        assert r3.day_used == 2 and r3.month_used == 2

        # Next day: monthly is still 2 < 3, so 1 more call passes, then MONTH trips!
        t2 = datetime(2026, 12, 25, 10, 0, tzinfo=UTC8)
        r4 = await db.check_and_increment_quota("amap", "search", 2, 3, now=t2)
        assert r4.allowed is True and r4.day_used == 1 and r4.month_used == 3

        r5 = await db.check_and_increment_quota("amap", "search", 2, 3, now=t2)
        assert r5.allowed is False
        assert r5.exceeded_period == "MONTH"
        assert r5.day_used == 1 and r5.month_used == 3

        snapshot = await db.get_quota_snapshot(
            limits={("amap", "search"): (2, 3)},
            now=t2,
        )
        assert len(snapshot) == 1
        item = snapshot[0]
        assert item["quota_bucket"] == "amap:search"
        assert item["year_month"] == "2026-12"
        assert item["call_count"] == 3
        assert item["hard_limit"] == 3
        assert item["day_key"] == "2026-12-25"
        assert item["day_call_count"] == 1
        assert item["day_hard_limit"] == 2
        assert item["circuit_open"] is True

        snapshot_from_list = await db.get_quota_snapshot(
            limits=[
                {
                    "provider": "amap",
                    "quota_bucket": "search",
                    "day_hard_limit": 2,
                    "hard_limit": 3,
                }
            ],
            now=t2,
        )
        assert snapshot_from_list == snapshot
    finally:
        await db.close()


@pytest.mark.asyncio
async def test_quota_concurrent_requests_never_exceed_limit(tmp_path: Path) -> None:
    db = Database(tmp_path / "quota_concurrent.db")
    await db.init_db()
    try:
        t = datetime(2026, 12, 24, 12, 0, tzinfo=UTC8)
        results = await asyncio.gather(
            *[
                db.check_and_increment_quota("qweather", "weather", 5, 100, now=t)
                for _ in range(12)
            ]
        )
        allowed = [r for r in results if r.allowed]
        blocked = [r for r in results if not r.allowed]
        assert len(allowed) == 5
        assert len(blocked) == 7
        assert all(r.exceeded_period == "DAY" for r in blocked)
    finally:
        await db.close()


@pytest.mark.asyncio
async def test_stale_cache_fallback_across_cache_tables(tmp_path: Path) -> None:
    db = Database(tmp_path / "cache.db")
    await db.init_db()
    try:
        t0 = datetime(2026, 12, 24, 10, 0, tzinfo=UTC8)
        t_expired = t0 + timedelta(seconds=120)

        await db.set_geo_cache("杭州市:西湖", [{"poi_id": "B01", "name": "西湖"}], ttl_seconds=60, now=t0)
        assert (await db.get_geo_cache("杭州市:西湖", now=t0 + timedelta(seconds=10))).hit is True
        assert (await db.get_geo_cache("杭州市:西湖", now=t_expired)).hit is False
        stale_geo = await db.get_geo_cache("杭州市:西湖", allow_stale=True, now=t_expired)
        assert stale_geo.hit is True and stale_geo.is_stale is True
        assert stale_geo.ttl_seconds_remaining == 0
        assert stale_geo.value == [{"poi_id": "B01", "name": "西湖"}]

        await db.set_weather_cache("NOW:杭州市:wtmkn:now", "NOW", {"temp": 12}, ttl_seconds=60, now=t0)
        stale_wx = await db.get_weather_cache("NOW:杭州市:wtmkn:now", allow_stale=True, now=t_expired)
        assert stale_wx.hit is True and stale_wx.is_stale is True and stale_wx.value == {"temp": 12}

        await db.set_commute_cache("a:b:TRANSIT", "TRANSIT", 1200, 5000, estimate_cost_yuan=4.0, ttl_seconds=60, now=t0)
        fresh_commute = await db.get_commute_cache("a:b:TRANSIT", now=t0)
        assert fresh_commute.hit is True and fresh_commute.value["estimate_cost_yuan"] == 4.0

        await db.set_nearby_cache("杭州市:wtmkn1:PARKING", "PARKING", [{"name": "P1"}], ttl_seconds=60, now=t0)
        assert (await db.get_nearby_cache("杭州市:wtmkn1:PARKING", allow_stale=True, now=t_expired)).is_stale is True

        await db.set_hub_grid_cache("杭州市:wtmkn:DINING", ["B01", "B02"], ttl_seconds=60, now=t0)
        assert (await db.get_hub_grid_cache("杭州市:wtmkn:DINING", now=t0)).value == ["B01", "B02"]
    finally:
        await db.close()


def test_encode_geohash_precision_and_stability() -> None:
    # Hangzhou West Lake (approx GCJ-02 30.2489, 120.1494)
    gh5 = encode_geohash(30.2489, 120.1494, precision=5)
    gh6 = encode_geohash(30.2489, 120.1494, precision=6)
    assert len(gh5) == 5
    assert len(gh6) == 6
    assert gh6.startswith(gh5)
    assert gh5 == "wtmkn"
    assert encode_geohash(30.2490, 120.1495, precision=5) == gh5

    with pytest.raises(ValueError):
        encode_geohash(95.0, 120.0, precision=5)
    with pytest.raises(ValueError):
        encode_geohash(30.0, 120.0, precision=0)


@pytest.mark.asyncio
async def test_singleflight_deduplicates_concurrent_calls() -> None:
    sf = SingleFlight()
    calls = 0

    async def expensive() -> str:
        nonlocal calls
        calls += 1
        await asyncio.sleep(0.05)
        return "real-value"

    out = await asyncio.gather(*[sf.do("same-key", expensive) for _ in range(6)])
    assert calls == 1
    assert out == ["real-value"] * 6

    # Subsequent call after completion runs fresh
    assert await sf.do("same-key", expensive) == "real-value"
    assert calls == 2


@pytest.mark.asyncio
async def test_sweep_zombie_jobs_and_session_lookups(tmp_path: Path) -> None:
    db = Database(tmp_path / "jobs.db")
    await db.init_db()
    try:
        now_iso = datetime(2026, 12, 24, 12, 0, tzinfo=UTC8).isoformat()
        exp_iso = datetime(2026, 12, 31, 12, 0, tzinfo=UTC8).isoformat()
        async with db.immediate_transaction() as conn:
            await conn.execute(
                """
                INSERT INTO party_sessions (
                    session_id, share_code, organizer_token_hash, title, city,
                    target_time, time_slot, mode, status, created_at, updated_at, expires_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
                """,
                ("s1", "ABCDE23456", "hash_org_1", "周五小聚", "杭州市", now_iso, "DINNER", "COMBO", "COLLECTING", now_iso, now_iso, exp_iso),
            )
            for jid, status in (("j1", "QUEUED"), ("j2", "RUNNING"), ("j3", "SUCCEEDED")):
                await conn.execute(
                    """
                    INSERT INTO generation_jobs (
                        job_id, session_id, planning_version_snapshot, request_fingerprint,
                        effective_constraints_json, status, stage, progress_percent, created_at, updated_at
                    ) VALUES (?, 's1', 1, 'fp', '{}', ?, 'INIT', 0, ?, ?);
                    """,
                    (jid, status, now_iso, now_iso),
                )

        assert (await db.find_session_by_organizer_token_hash("hash_org_1"))["session_id"] == "s1"
        assert (await db.find_session_by_share_code("ABCDE23456"))["session_id"] == "s1"
        assert await db.find_session_by_share_code("NOPE") is None

        swept = await db.sweep_zombie_jobs()
        assert swept == 2

        async with db._require_conn().execute("SELECT job_id, status FROM generation_jobs ORDER BY job_id;") as cur:
            statuses = {str(r["job_id"]): str(r["status"]) for r in await cur.fetchall()}
        assert statuses == {"j1": "FAILED", "j2": "FAILED", "j3": "SUCCEEDED"}
    finally:
        await db.close()


@pytest.mark.asyncio
async def test_checkpoint_store_ttl_purge_and_device_isolation(tmp_path: Path) -> None:
    store = CheckpointStore(tmp_path / "langgraph_checkpoints.db")
    await store.init_db()
    try:
        async with store._require_conn().execute("PRAGMA journal_mode;") as cur:
            assert str((await cur.fetchone())[0]).lower() == "wal"

        t0 = datetime(2026, 12, 1, 12, 0, tzinfo=UTC8)
        t_recent = datetime(2026, 12, 22, 12, 0, tzinfo=UTC8)
        t_now = datetime(2026, 12, 24, 12, 0, tzinfo=UTC8)

        await store.upsert_thread("t-old", "dev-a", title="旧对话", ttl_days=7, now=t0)
        await store.upsert_thread("t-new", "dev-a", title="新对话", ttl_days=7, now=t_recent)

        # Cross-device isolation: dev-b cannot read, overwrite, or delete dev-a's thread
        assert await store.get_thread_for_device("t-new", "dev-b", now=t_now) is None
        with pytest.raises(PermissionError):
            await store.upsert_thread("t-new", "dev-b", title="劫持", now=t_now)
        assert await store.delete_thread_for_device("t-new", "dev-b") is False

        # Purge removes only expired threads
        purged = await store.purge_expired_threads(ttl_days=7, now=t_now)
        assert purged == 1
        assert await store.get_thread_for_device("t-old", "dev-a", now=t_now) is None
        kept = await store.get_thread_for_device("t-new", "dev-a", now=t_now)
        assert kept is not None and kept["title"] == "新对话"

        # Owner can delete cleanly
        assert await store.delete_thread_for_device("t-new", "dev-a") is True
        assert await store.get_thread_for_device("t-new", "dev-a", now=t_now) is None
    finally:
        await store.close()
