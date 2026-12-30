"""Unit tests for Settings, 13-table Database, atomic quota fuse, caches, geohash, SingleFlight, and CheckpointStore."""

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
    _ensure_utc8,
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
async def test_database_creates_all_13_tables_wal_and_fk(tmp_path: Path) -> None:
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
        assert len(tables) == 13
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
async def test_singleflight_cancelling_initiator_does_not_cancel_waiter() -> None:
    sf = SingleFlight()
    started = asyncio.Event()
    release = asyncio.Event()
    calls = 0

    async def slow_work() -> str:
        nonlocal calls
        calls += 1
        started.set()
        await release.wait()
        return "shared-result"

    caller1 = asyncio.create_task(sf.do("cancel-key", slow_work))
    await started.wait()
    caller2 = asyncio.create_task(sf.do("cancel-key", slow_work))
    await asyncio.sleep(0)

    caller1.cancel()
    with pytest.raises(asyncio.CancelledError):
        await caller1

    release.set()
    assert await caller2 == "shared-result"
    assert calls == 1
    assert sf._inflight == {}


@pytest.mark.asyncio
async def test_singleflight_unobserved_exception_cleans_up_inflight() -> None:
    sf = SingleFlight()
    started = asyncio.Event()
    release = asyncio.Event()

    async def failing_work() -> str:
        started.set()
        await release.wait()
        raise RuntimeError("boom")

    caller = asyncio.create_task(sf.do("err-key", failing_work))
    await started.wait()
    caller.cancel()
    with pytest.raises(asyncio.CancelledError):
        await caller

    release.set()
    await asyncio.sleep(0.02)
    assert "err-key" not in sf._inflight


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
            await conn.execute(
                """
                INSERT INTO party_sessions (
                    session_id, share_code, organizer_token_hash, title, city,
                    target_time, time_slot, mode, status, created_at, updated_at, expires_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
                """,
                ("s2", "FGHIJ23456", "hash_org_2", "周六小聚", "杭州市", now_iso, "DINNER", "COMBO", "COLLECTING", now_iso, now_iso, exp_iso),
            )
            for jid, sid, status in (
                ("j1", "s1", "QUEUED"),
                ("j2", "s2", "RUNNING"),
                ("j3", "s1", "SUCCEEDED"),
            ):
                await conn.execute(
                    """
                    INSERT INTO generation_jobs (
                        job_id, session_id, planning_version_snapshot, request_fingerprint,
                        effective_constraints_json, status, stage, progress_percent, created_at, updated_at
                    ) VALUES (?, ?, 1, 'fp', '{}', ?, 'INIT', 0, ?, ?);
                    """,
                    (jid, sid, status, now_iso, now_iso),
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
async def test_init_db_upgrades_legacy_duplicate_active_jobs(tmp_path: Path) -> None:
    import sqlite3
    from app.db.database import BUSINESS_SCHEMA_DDL

    db_path = tmp_path / "legacy_dupes.db"
    now_iso = datetime(2026, 12, 24, 12, 0, tzinfo=UTC8).isoformat()
    later_iso = datetime(2026, 12, 24, 12, 5, tzinfo=UTC8).isoformat()
    exp_iso = datetime(2026, 12, 31, 12, 0, tzinfo=UTC8).isoformat()

    # Create legacy schema (no idx_jobs_one_active_per_session) with 2 active jobs on 's1'
    raw = sqlite3.connect(str(db_path))
    raw.executescript(BUSINESS_SCHEMA_DDL)
    raw.execute(
        """
        INSERT INTO party_sessions (
            session_id, share_code, organizer_token_hash, title, city,
            target_time, time_slot, mode, status, created_at, updated_at, expires_at
        ) VALUES ('s1', 'LEGACY2345', 'hash_legacy', '老局', '杭州市', ?, 'DINNER', 'COMBO', 'COLLECTING', ?, ?, ?);
        """,
        (now_iso, now_iso, now_iso, exp_iso),
    )
    raw.execute(
        """
        INSERT INTO generation_jobs (
            job_id, session_id, planning_version_snapshot, request_fingerprint,
            effective_constraints_json, status, stage, progress_percent, created_at, updated_at
        ) VALUES ('j_old', 's1', 1, 'fp', '{}', 'QUEUED', 'INIT', 0, ?, ?);
        """,
        (now_iso, now_iso),
    )
    raw.execute(
        """
        INSERT INTO generation_jobs (
            job_id, session_id, planning_version_snapshot, request_fingerprint,
            effective_constraints_json, status, stage, progress_percent, created_at, updated_at
        ) VALUES ('j_new', 's1', 1, 'fp', '{}', 'RUNNING', 'CALC_HUB', 20, ?, ?);
        """,
        (later_iso, later_iso),
    )
    raw.commit()
    raw.close()

    # init_db must deduplicate older active row -> FAILED and create the partial unique index
    db = Database(db_path)
    await db.init_db()
    try:
        async with db.connection() as conn:
            async with conn.execute("SELECT job_id, status FROM generation_jobs ORDER BY job_id;") as cur:
                statuses = {str(r["job_id"]): str(r["status"]) for r in await cur.fetchall()}
        assert statuses == {"j_new": "RUNNING", "j_old": "FAILED"}

        with pytest.raises(sqlite3.IntegrityError):
            async with db.immediate_transaction() as conn:
                await conn.execute(
                    """
                    INSERT INTO generation_jobs (
                        job_id, session_id, planning_version_snapshot, request_fingerprint,
                        effective_constraints_json, status, stage, progress_percent, created_at, updated_at
                    ) VALUES ('j_third', 's1', 1, 'fp', '{}', 'QUEUED', 'INIT', 0, ?, ?);
                    """,
                    (later_iso, later_iso),
                )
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


@pytest.mark.asyncio
async def test_rw_connection_split_and_no_dirty_reads(tmp_path: Path) -> None:
    import sqlite3

    db = Database(tmp_path / "rw_split.db")
    await db.init_db()
    try:
        assert db._read_conn is not None
        assert db._read_conn is not db._conn

        now_iso = datetime(2026, 12, 30, 12, 0, tzinfo=UTC8).isoformat()
        exp_iso = datetime(2027, 1, 6, 12, 0, tzinfo=UTC8).isoformat()
        await db.set_geo_cache("杭州市:西湖", [{"name": "committed"}], ttl_seconds=3600)

        # Read-only connection must reject any write attempt
        with pytest.raises((sqlite3.OperationalError, sqlite3.DatabaseError)):
            async with db.connection() as ro_conn:
                await ro_conn.execute(
                    "INSERT INTO geo_search_cache (cache_key, results_json, updated_at, expires_at) "
                    "VALUES ('bad', '[]', ?, ?);",
                    (now_iso, exp_iso),
                )

        # While writer holds an uncommitted BEGIN IMMEDIATE transaction, reads still succeed without dirty reads
        async with db.immediate_transaction() as w_conn:
            assert db._write_lock.locked() is True
            await w_conn.execute(
                """
                INSERT INTO party_sessions (
                    session_id, share_code, organizer_token_hash, title, city,
                    target_time, time_slot, mode, status, created_at, updated_at, expires_at
                ) VALUES ('s_dirty', 'DIRTY12345', 'hash_dirty', '未提交局', '杭州市', ?, 'DINNER', 'COMBO', 'COLLECTING', ?, ?, ?);
                """,
                (now_iso, now_iso, now_iso, exp_iso),
            )
            await w_conn.execute(
                "UPDATE geo_search_cache SET results_json = ? WHERE cache_key = ?;",
                ('[{"name":"uncommitted"}]', "杭州市:西湖"),
            )

            # Read via dedicated RO connection must NOT block and must NOT see uncommitted writes
            assert await asyncio.wait_for(db.find_session_by_share_code("DIRTY12345"), timeout=2.0) is None
            geo = await asyncio.wait_for(db.get_geo_cache("杭州市:西湖"), timeout=2.0)
            assert geo.hit is True and geo.value == [{"name": "committed"}]

        # After commit, RO connection sees the committed row immediately
        committed = await db.find_session_by_share_code("DIRTY12345")
        assert committed is not None and committed["session_id"] == "s_dirty"
    finally:
        await db.close()


@pytest.mark.asyncio
async def test_memory_database_fallback_works(tmp_path: Path) -> None:
    del tmp_path
    db = Database(":memory:")
    await db.init_db()
    try:
        assert db._read_conn is db._conn
        await db.set_geo_cache("杭州市:灵隐", [{"name": "灵隐寺"}], ttl_seconds=3600)
        res = await db.get_geo_cache("杭州市:灵隐")
        assert res.hit is True and res.value == [{"name": "灵隐寺"}]
    finally:
        await db.close()


@pytest.mark.asyncio
async def test_wal_pragmas_and_indexes_on_both_databases(tmp_path: Path) -> None:
    import sqlite3

    db_path = tmp_path / "pragmas.db"
    # Simulate legacy DB containing redundant UNIQUE-column indexes
    raw = sqlite3.connect(str(db_path))
    raw.execute(
        """
        CREATE TABLE party_sessions (
            session_id TEXT PRIMARY KEY,
            share_code TEXT NOT NULL UNIQUE,
            organizer_token_hash TEXT NOT NULL UNIQUE,
            title TEXT NOT NULL, city TEXT NOT NULL, target_time TEXT NOT NULL,
            time_slot TEXT NOT NULL, mode TEXT NOT NULL, status TEXT NOT NULL DEFAULT 'COLLECTING',
            planning_version INTEGER NOT NULL DEFAULT 0, weather_snapshot_json TEXT,
            selected_plan_id TEXT, confirmed_snapshot_json TEXT, completed_at TEXT,
            created_at TEXT NOT NULL, updated_at TEXT NOT NULL, expires_at TEXT NOT NULL
        );
        """
    )
    raw.execute("CREATE INDEX idx_sessions_share_code ON party_sessions(share_code);")
    raw.execute("CREATE UNIQUE INDEX idx_sessions_organizer_token_hash ON party_sessions(organizer_token_hash);")
    raw.commit()
    raw.close()

    db = Database(db_path)
    await db.init_db()
    try:
        w = db._require_conn()
        async with w.execute("PRAGMA wal_autocheckpoint;") as cur:
            assert int((await cur.fetchone())[0]) == 200
        async with w.execute("PRAGMA journal_size_limit;") as cur:
            assert int((await cur.fetchone())[0]) == 2097152
        async with w.execute("PRAGMA temp_store;") as cur:
            assert int((await cur.fetchone())[0]) == 2
        async with w.execute("PRAGMA cache_size;") as cur:
            assert int((await cur.fetchone())[0]) == -8000

        async with db.connection() as r:
            async with r.execute("PRAGMA query_only;") as cur:
                assert int((await cur.fetchone())[0]) == 1
            async with r.execute("PRAGMA cache_size;") as cur:
                assert int((await cur.fetchone())[0]) == -4000
            async with r.execute(
                "SELECT name FROM sqlite_master WHERE type = 'index' AND name NOT LIKE 'sqlite_%';"
            ) as cur:
                indexes = {str(row[0]) for row in await cur.fetchall()}

        assert "idx_sessions_share_code" not in indexes
        assert "idx_sessions_organizer_token_hash" not in indexes
        for expected in (
            "idx_poi_city_group_geo",
            "idx_geo_search_expires",
            "idx_hub_grid_expires",
            "idx_commute_expires",
            "idx_nearby_expires",
            "idx_weather_expires",
            "idx_jobs_status",
            "idx_plans_dining_poi",
            "idx_plans_after_poi",
        ):
            assert expected in indexes, f"missing index {expected}"
    finally:
        await db.close()

    store = CheckpointStore(tmp_path / "cp_pragmas.db")
    await store.init_db()
    try:
        cp_conn = store._require_conn()
        async with cp_conn.execute("PRAGMA wal_autocheckpoint;") as cur:
            assert int((await cur.fetchone())[0]) == 200
        async with cp_conn.execute("PRAGMA journal_size_limit;") as cur:
            assert int((await cur.fetchone())[0]) == 2097152
        async with cp_conn.execute("PRAGMA temp_store;") as cur:
            assert int((await cur.fetchone())[0]) == 2
        async with cp_conn.execute("PRAGMA auto_vacuum;") as cur:
            assert int((await cur.fetchone())[0]) == 2
        async with cp_conn.execute(
            "SELECT name FROM sqlite_master WHERE type = 'index' AND name = 'idx_assistant_threads_expires_at';"
        ) as cur:
            assert await cur.fetchone() is not None
    finally:
        await store.close()


@pytest.mark.asyncio
async def test_ensure_utc8_aligns_quota_snapshot_across_midnight(tmp_path: Path) -> None:
    # 2026-12-30T16:30:00Z == 2026-12-31T00:30:00+08:00
    utc_instant = datetime(2026, 12, 30, 16, 30, tzinfo=timezone.utc)
    bjt_instant = datetime(2026, 12, 31, 0, 30, tzinfo=UTC8)
    assert _ensure_utc8(utc_instant).strftime("%Y-%m-%d") == "2026-12-31"
    assert _ensure_utc8(datetime(2026, 12, 30, 16, 30)).strftime("%Y-%m-%d") == "2026-12-31"

    db = Database(tmp_path / "tz_quota.db")
    await db.init_db()
    try:
        res = await db.check_and_increment_quota("amap", "search", 10, 100, now=bjt_instant)
        assert res.allowed is True and res.day_used == 1

        snapshot = await db.get_quota_snapshot(
            limits={("amap", "search"): (10, 100)},
            now=utc_instant,
        )
        assert len(snapshot) == 1
        assert snapshot[0]["day_key"] == "2026-12-31"
        assert snapshot[0]["day_call_count"] == 1
        assert snapshot[0]["call_count"] == 1
    finally:
        await db.close()


@pytest.mark.asyncio
async def test_purge_expired_data_respects_grace_windows_and_mixed_tz(tmp_path: Path) -> None:
    db = Database(tmp_path / "purge.db")
    await db.init_db()
    try:
        now = datetime(2026, 12, 30, 12, 0, tzinfo=UTC8)
        old_cache = now - timedelta(days=8)  # expired >7d ago
        grace_cache = now - timedelta(days=2)  # expired 2d ago (keep)
        fresh_cache = now + timedelta(days=2)  # not expired (keep)

        # Populate all 5 cache tables: 1 purgeable, 1 grace, 1 fresh each
        for label, exp in (("old", old_cache), ("grace", grace_cache), ("fresh", fresh_cache)):
            created = exp - timedelta(hours=1)
            await db.set_geo_cache(f"geo:{label}", [{"k": label}], ttl_seconds=3600, now=created)
            await db.set_hub_grid_cache(f"hub:{label}", [label], ttl_seconds=3600, now=created)
            await db.set_commute_cache(f"com:{label}", "TRANSIT", 600, 1000, ttl_seconds=3600, now=created)
            await db.set_weather_cache(f"wx:{label}", "NOW", {"t": 1}, ttl_seconds=3600, now=created)
            await db.set_nearby_cache(f"nb:{label}", "PARKING", [{"n": label}], ttl_seconds=3600, now=created)

        # Sessions: 1 expired 35d ago (UTC Z format -> purge), 1 expired 10d ago (keep for 410), 1 active (keep)
        now_iso = now.isoformat()
        exp_purge_utc = (now - timedelta(days=35)).astimezone(timezone.utc).isoformat().replace("+00:00", "Z")
        exp_grace = (now - timedelta(days=10)).isoformat()
        exp_active = (now + timedelta(days=5)).isoformat()
        async with db.immediate_transaction() as conn:
            for sid, sc, th, exp_s in (
                ("s_purge", "PURGE12345", "th_purge", exp_purge_utc),
                ("s_grace", "GRACE12345", "th_grace", exp_grace),
                ("s_active", "ACTIV12345", "th_active", exp_active),
            ):
                await conn.execute(
                    """
                    INSERT INTO party_sessions (
                        session_id, share_code, organizer_token_hash, title, city,
                        target_time, time_slot, mode, status, created_at, updated_at, expires_at
                    ) VALUES (?, ?, ?, '局', '杭州市', ?, 'DINNER', 'COMBO', 'COLLECTING', ?, ?, ?);
                    """,
                    (sid, sc, th, now_iso, now_iso, now_iso, exp_s),
                )

        counts = await db.purge_expired_data(now=now, cache_stale_grace_days=7, session_grace_days=30)
        assert counts == {
            "geo_search_cache": 1,
            "hub_grid_cache": 1,
            "commute_cache": 1,
            "weather_cache": 1,
            "nearby_cache": 1,
            "party_sessions": 1,
        }

        assert (await db.get_geo_cache("geo:old", allow_stale=True, now=now)).hit is False
        assert (await db.get_geo_cache("geo:grace", allow_stale=True, now=now)).hit is True
        assert (await db.get_geo_cache("geo:fresh", now=now)).hit is True
        assert await db.find_session_by_share_code("PURGE12345") is None
        assert await db.find_session_by_share_code("GRACE12345") is not None
        assert await db.find_session_by_share_code("ACTIV12345") is not None
    finally:
        await db.close()


@pytest.mark.asyncio
async def test_checkpoint_store_handles_missing_legacy_langgraph_tables(tmp_path: Path) -> None:
    store = CheckpointStore(tmp_path / "cp_no_legacy.db")
    await store.init_db()
    try:
        async with store._require_conn().execute(
            "SELECT name FROM sqlite_master WHERE type = 'table' AND name IN ('checkpoints', 'writes');"
        ) as cur:
            assert await cur.fetchall() == []

        t_old = datetime(2026, 12, 1, 0, 0, tzinfo=timezone.utc)
        t_now = datetime(2026, 12, 30, 0, 0, tzinfo=timezone.utc)
        await store.upsert_thread("t1", "dev-1", title="删我", ttl_days=7, now=t_now)
        await store.upsert_thread("t2", "dev-1", title="过期", ttl_days=7, now=t_old)

        assert await store.delete_thread_for_device("t1", "dev-1") is True
        assert await store.purge_expired_threads(ttl_days=7, now=t_now) == 1
    finally:
        await store.close()


@pytest.mark.asyncio
async def test_legacy_party_sessions_expected_participants_migration(tmp_path: Path) -> None:
    import sqlite3
    import aiosqlite

    legacy_db_path = tmp_path / "legacy_gatherpoint.db"
    async with aiosqlite.connect(str(legacy_db_path)) as raw:
        await raw.execute(
            """
            CREATE TABLE party_sessions (
                session_id              TEXT PRIMARY KEY,
                share_code              TEXT NOT NULL UNIQUE,
                organizer_token_hash    TEXT NOT NULL UNIQUE,
                title                   TEXT NOT NULL,
                city                    TEXT NOT NULL,
                target_time             TEXT NOT NULL,
                time_slot               TEXT NOT NULL,
                mode                    TEXT NOT NULL,
                status                  TEXT NOT NULL DEFAULT 'COLLECTING',
                planning_version        INTEGER NOT NULL DEFAULT 0,
                weather_snapshot_json   TEXT,
                selected_plan_id        TEXT,
                confirmed_snapshot_json TEXT,
                completed_at            TEXT,
                created_at              TEXT NOT NULL,
                updated_at              TEXT NOT NULL,
                expires_at              TEXT NOT NULL
            );
            """
        )
        await raw.execute(
            """
            INSERT INTO party_sessions (
                session_id, share_code, organizer_token_hash,
                title, city, target_time, time_slot, mode,
                status, planning_version, created_at, updated_at, expires_at
            ) VALUES (
                'sess_legacy_01', 'LEG2345678', 'hash_legacy_01',
                '老局', '杭州市', '2026-12-31T18:30:00+08:00', 'DINNER', 'COMBO',
                'COLLECTING', 0, '2026-12-30T10:00:00+08:00', '2026-12-30T10:00:00+08:00', '2027-01-06T10:00:00+08:00'
            );
            """
        )
        await raw.commit()

    # First init_db() adds expected_participants; second init_db() is idempotent.
    db1 = Database(legacy_db_path)
    await db1.init_db()
    try:
        async with db1.immediate_transaction() as conn:
            async with conn.execute("PRAGMA table_info(party_sessions);") as cur:
                cols = {str(r[1]) for r in await cur.fetchall()}
            assert "expected_participants" in cols
            async with conn.execute(
                "SELECT expected_participants FROM party_sessions WHERE session_id = 'sess_legacy_01';"
            ) as cur:
                assert (await cur.fetchone())[0] is None

            await conn.execute(
                "UPDATE party_sessions SET expected_participants = 4 WHERE session_id = 'sess_legacy_01';"
            )
            async with conn.execute(
                "SELECT expected_participants FROM party_sessions WHERE session_id = 'sess_legacy_01';"
            ) as cur:
                assert (await cur.fetchone())[0] == 4

            with pytest.raises(sqlite3.IntegrityError):
                await conn.execute(
                    "UPDATE party_sessions SET expected_participants = 1 WHERE session_id = 'sess_legacy_01';"
                )
            with pytest.raises(sqlite3.IntegrityError):
                await conn.execute(
                    "UPDATE party_sessions SET expected_participants = 9 WHERE session_id = 'sess_legacy_01';"
                )
            await conn.execute(
                "UPDATE party_sessions SET expected_participants = NULL WHERE session_id = 'sess_legacy_01';"
            )
    finally:
        await db1.close()

    # Re-open to verify migration idempotency on already-migrated DB.
    db2 = Database(legacy_db_path)
    await db2.init_db()
    await db2.close()
