"""Business SQLite database layer (13 tables, WAL, RW split, atomic quota fuse, caches, geohash, singleflight)."""

from __future__ import annotations

import asyncio
import json
import logging
import sqlite3
from collections.abc import AsyncIterator, Awaitable, Callable
from contextlib import asynccontextmanager
from dataclasses import dataclass
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any, TypeVar

import aiosqlite

logger = logging.getLogger("gatherpoint.db")

T = TypeVar("T")

BEIJING_TZ = timezone(timedelta(hours=8))

_GEOHASH_BASE32 = "0123456789bcdefghjkmnpqrstuvwxyz"

BUSINESS_SCHEMA_DDL = """
-- =====================================================================
-- 一、核心业务实体表（5 张：4 实体 + 1 异步 Job 支撑表）
-- =====================================================================

CREATE TABLE IF NOT EXISTS party_sessions (
    session_id              TEXT PRIMARY KEY,
    share_code              TEXT NOT NULL UNIQUE,
    organizer_token_hash    TEXT NOT NULL UNIQUE,
    title                   TEXT NOT NULL,
    city                    TEXT NOT NULL,
    target_time             TEXT NOT NULL,
    time_slot               TEXT NOT NULL CHECK (time_slot IN ('LUNCH','AFTERNOON_TEA','DINNER','LATE_NIGHT')),
    mode                    TEXT NOT NULL CHECK (mode IN ('DINING_ONLY','COMBO')),
    expected_participants   INTEGER CHECK (expected_participants IS NULL OR (expected_participants >= 2 AND expected_participants <= 8)),
    status                  TEXT NOT NULL DEFAULT 'COLLECTING'
                            CHECK (status IN ('COLLECTING','GENERATED','CONFIRMED','COMPLETED')),
    planning_version        INTEGER NOT NULL DEFAULT 0,
    weather_snapshot_json   TEXT,
    selected_plan_id        TEXT,
    confirmed_snapshot_json TEXT,
    completed_at            TEXT,
    created_at              TEXT NOT NULL,
    updated_at              TEXT NOT NULL,
    expires_at              TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_sessions_expires_at ON party_sessions(expires_at);

CREATE TABLE IF NOT EXISTS participant_expectations (
    id                      TEXT PRIMARY KEY,
    session_id              TEXT NOT NULL REFERENCES party_sessions(session_id) ON DELETE CASCADE,
    nickname                TEXT NOT NULL,
    origin_name             TEXT NOT NULL,
    origin_gcj02_lat        REAL NOT NULL,
    origin_gcj02_lng        REAL NOT NULL,
    travel_mode             TEXT NOT NULL CHECK (travel_mode IN ('TRANSIT','TAXI','DRIVING','WALKING')),
    budget_max              INTEGER NOT NULL CHECK (budget_max >= 10 AND budget_max <= 5000),
    hard_avoid_tags_json    TEXT NOT NULL DEFAULT '[]',
    prefer_categories_json  TEXT NOT NULL DEFAULT '[]',
    is_active               INTEGER NOT NULL DEFAULT 1,
    source                  TEXT NOT NULL CHECK (source IN ('MANUAL','CHAT_AI','CHAT_IMAGE_AI','WEB_FORM')),
    idempotency_key         TEXT,
    created_at              TEXT NOT NULL,
    updated_at              TEXT NOT NULL,
    UNIQUE (session_id, idempotency_key)
);
CREATE INDEX IF NOT EXISTS idx_participants_session ON participant_expectations(session_id);

CREATE TABLE IF NOT EXISTS cached_poi_profiles (
    poi_id                  TEXT PRIMARY KEY,
    name                    TEXT NOT NULL,
    city                    TEXT NOT NULL,
    typecode                TEXT NOT NULL,
    category_group          TEXT NOT NULL CHECK (category_group IN ('DINING','ENTERTAINMENT','LIGHT_SOCIAL')),
    gcj02_lat               REAL NOT NULL,
    gcj02_lng               REAL NOT NULL,
    business_area           TEXT,
    address                 TEXT NOT NULL,
    tel                     TEXT,
    rating                  REAL,
    avg_cost                INTEGER,
    photo_urls_json         TEXT NOT NULL DEFAULT '[]',
    opentime_raw            TEXT,
    keytag                  TEXT,
    indoor_cpid             TEXT,
    floor_display           TEXT,
    raw_updated_at          TEXT NOT NULL,
    raw_expires_at          TEXT NOT NULL,
    is_group_friendly       INTEGER,
    dietary_tags_json       TEXT NOT NULL DEFAULT '[]',
    vibe_tags_json          TEXT NOT NULL DEFAULT '[]',
    indoor_flag             TEXT NOT NULL DEFAULT 'UNKNOWN'
                            CHECK (indoor_flag IN ('INDOOR','OUTDOOR','MALL_COMPLEX','UNKNOWN')),
    tag_source              TEXT CHECK (tag_source IN ('LLM','RULE_FALLBACK')),
    ai_tagged_at            TEXT,
    ai_expires_at           TEXT
);
CREATE INDEX IF NOT EXISTS idx_poi_city_group ON cached_poi_profiles(city, category_group);
CREATE INDEX IF NOT EXISTS idx_poi_city_group_geo ON cached_poi_profiles(city, category_group, gcj02_lat, gcj02_lng);
CREATE INDEX IF NOT EXISTS idx_poi_raw_expires ON cached_poi_profiles(raw_expires_at);

CREATE TABLE IF NOT EXISTS generation_jobs (
    job_id                        TEXT PRIMARY KEY,
    session_id                    TEXT NOT NULL REFERENCES party_sessions(session_id) ON DELETE CASCADE,
    planning_version_snapshot     INTEGER NOT NULL,
    request_fingerprint           TEXT NOT NULL,
    effective_constraints_json    TEXT NOT NULL,
    candidate_hubs_json           TEXT,
    status                        TEXT NOT NULL CHECK (status IN ('QUEUED','RUNNING','SUCCEEDED','CONFLICT','FAILED')),
    stage                         TEXT NOT NULL CHECK (stage IN ('INIT','CALC_HUB','FETCH_WEATHER_AND_POI','AI_TAGGING','RANKING','DONE')),
    progress_percent              INTEGER NOT NULL DEFAULT 0 CHECK (progress_percent >= 0 AND progress_percent <= 100),
    degradations_json             TEXT NOT NULL DEFAULT '[]',
    conflict_payload_json         TEXT,
    error_payload_json            TEXT,
    created_at                    TEXT NOT NULL,
    updated_at                    TEXT NOT NULL,
    finished_at                   TEXT
);
CREATE INDEX IF NOT EXISTS idx_jobs_session_status ON generation_jobs(session_id, status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_jobs_status ON generation_jobs(status);

CREATE TABLE IF NOT EXISTS recommendation_plans (
    plan_id                 TEXT PRIMARY KEY,
    session_id              TEXT NOT NULL REFERENCES party_sessions(session_id) ON DELETE CASCADE,
    job_id                  TEXT NOT NULL REFERENCES generation_jobs(job_id) ON DELETE CASCADE,
    hub_id                  TEXT NOT NULL,
    hub_name                TEXT NOT NULL,
    hub_gcj02_lat           REAL NOT NULL,
    hub_gcj02_lng           REAL NOT NULL,
    rank_order              INTEGER NOT NULL,
    dining_poi_id           TEXT NOT NULL REFERENCES cached_poi_profiles(poi_id),
    after_poi_id            TEXT REFERENCES cached_poi_profiles(poi_id),
    same_mall_complex       INTEGER NOT NULL DEFAULT 0,
    walk_seconds_between    INTEGER,
    member_commutes_json    TEXT NOT NULL,
    total_cost_estimate     INTEGER,
    cost_complete_flag      INTEGER NOT NULL,
    match_score             INTEGER NOT NULL CHECK (match_score >= 0 AND match_score <= 100),
    score_breakdown_json    TEXT NOT NULL,
    explain_reasons_json    TEXT NOT NULL,
    candidate_pool_json     TEXT NOT NULL,
    created_at              TEXT NOT NULL,
    updated_at              TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_plans_session_job ON recommendation_plans(session_id, job_id, rank_order);
CREATE INDEX IF NOT EXISTS idx_plans_dining_poi ON recommendation_plans(dining_poi_id);
CREATE INDEX IF NOT EXISTS idx_plans_after_poi ON recommendation_plans(after_poi_id);

-- =====================================================================
-- 二、轻量协作表（1 张）
-- =====================================================================

CREATE TABLE IF NOT EXISTS session_checkins (
    session_id              TEXT NOT NULL REFERENCES party_sessions(session_id) ON DELETE CASCADE,
    client_key              TEXT NOT NULL,
    nickname                TEXT NOT NULL,
    status                  TEXT NOT NULL CHECK (status IN ('NOT_STARTED','ON_THE_WAY','ARRIVING_SOON','ARRIVED')),
    seat_note               TEXT,
    updated_at              TEXT NOT NULL,
    PRIMARY KEY (session_id, client_key)
);

-- =====================================================================
-- 三、分级缓存与日/月配额硬熔断支撑表（6 张）
-- =====================================================================

CREATE TABLE IF NOT EXISTS hub_grid_cache (
    cache_key               TEXT PRIMARY KEY,
    poi_ids_json            TEXT NOT NULL,
    updated_at              TEXT NOT NULL,
    expires_at              TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_hub_grid_expires ON hub_grid_cache(expires_at);

CREATE TABLE IF NOT EXISTS geo_search_cache (
    cache_key               TEXT PRIMARY KEY,
    results_json            TEXT NOT NULL,
    updated_at              TEXT NOT NULL,
    expires_at              TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_geo_search_expires ON geo_search_cache(expires_at);

CREATE TABLE IF NOT EXISTS commute_cache (
    cache_key               TEXT PRIMARY KEY,
    commute_mode            TEXT NOT NULL CHECK (commute_mode IN ('TRANSIT','TAXI','DRIVING','BICYCLING','EBIKE','WALKING')),
    duration_seconds        INTEGER NOT NULL,
    distance_meters         INTEGER NOT NULL,
    estimate_cost_yuan      REAL,
    summary_json            TEXT,
    updated_at              TEXT NOT NULL,
    expires_at              TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_commute_expires ON commute_cache(expires_at);

CREATE TABLE IF NOT EXISTS weather_cache (
    cache_key               TEXT PRIMARY KEY,
    endpoint_kind           TEXT NOT NULL CHECK (endpoint_kind IN ('NOW','MINUTELY_5M','ALERT','HOURLY_24H','HOURLY_72H','DAILY_7D','INDICES_1D')),
    snapshot_json           TEXT NOT NULL,
    updated_at              TEXT NOT NULL,
    expires_at              TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_weather_expires ON weather_cache(expires_at);

CREATE TABLE IF NOT EXISTS nearby_cache (
    cache_key               TEXT PRIMARY KEY,
    category                TEXT NOT NULL CHECK (category IN ('PARKING','PHARMACY_24H','EV_CHARGER','RESTROOM')),
    items_json              TEXT NOT NULL,
    updated_at              TEXT NOT NULL,
    expires_at              TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_nearby_expires ON nearby_cache(expires_at);

CREATE TABLE IF NOT EXISTS api_quota_usage (
    provider                TEXT NOT NULL,
    quota_bucket            TEXT NOT NULL,
    period_type             TEXT NOT NULL CHECK (period_type IN ('DAY','MONTH')),
    period_key              TEXT NOT NULL,
    call_count              INTEGER NOT NULL DEFAULT 0,
    hard_limit              INTEGER NOT NULL,
    updated_at              TEXT NOT NULL,
    PRIMARY KEY (provider, quota_bucket, period_type, period_key)
);

CREATE TABLE IF NOT EXISTS session_photos (
    photo_id                TEXT PRIMARY KEY,
    session_id              TEXT NOT NULL REFERENCES party_sessions(session_id) ON DELETE CASCADE,
    photo_token             TEXT NOT NULL UNIQUE,
    file_name               TEXT NOT NULL,
    mime_type               TEXT NOT NULL,
    size_bytes              INTEGER NOT NULL CHECK (size_bytes > 0),
    caption                 TEXT,
    created_at              TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_session_photos_session ON session_photos(session_id, created_at);
"""

EXPECTED_BUSINESS_TABLES = frozenset(
    {
        "party_sessions",
        "participant_expectations",
        "cached_poi_profiles",
        "generation_jobs",
        "recommendation_plans",
        "session_checkins",
        "session_photos",
        "hub_grid_cache",
        "geo_search_cache",
        "commute_cache",
        "weather_cache",
        "nearby_cache",
        "api_quota_usage",
    }
)


def _ensure_utc8(now: datetime | None = None) -> datetime:
    if now is None:
        return datetime.now(BEIJING_TZ)
    if now.tzinfo is None:
        return now.replace(tzinfo=timezone.utc).astimezone(BEIJING_TZ)
    return now.astimezone(BEIJING_TZ)


def _to_iso(dt: datetime) -> str:
    return dt.isoformat()


def _parse_iso(raw: str) -> datetime:
    dt = datetime.fromisoformat(raw.replace("Z", "+00:00"))
    if dt.tzinfo is None:
        return dt.replace(tzinfo=timezone.utc)
    return dt


def encode_geohash(lat: float, lng: float, precision: int = 6) -> str:
    """Pure-Python Geohash encoder (geohash5 ≈ 4.9km, geohash6 ≈ 1.2x0.6km)."""
    if precision <= 0:
        raise ValueError("precision must be positive")
    if not (-90.0 <= lat <= 90.0):
        raise ValueError(f"latitude out of range: {lat}")
    if not (-180.0 <= lng <= 180.0):
        raise ValueError(f"longitude out of range: {lng}")

    lat_lo, lat_hi = -90.0, 90.0
    lng_lo, lng_hi = -180.0, 180.0
    is_even = True
    bit = 0
    ch = 0
    chars: list[str] = []

    while len(chars) < precision:
        if is_even:
            mid = (lng_lo + lng_hi) / 2.0
            if lng >= mid:
                ch = (ch << 1) | 1
                lng_lo = mid
            else:
                ch <<= 1
                lng_hi = mid
        else:
            mid = (lat_lo + lat_hi) / 2.0
            if lat >= mid:
                ch = (ch << 1) | 1
                lat_lo = mid
            else:
                ch <<= 1
                lat_hi = mid
        is_even = not is_even
        bit += 1
        if bit == 5:
            chars.append(_GEOHASH_BASE32[ch])
            bit = 0
            ch = 0

    return "".join(chars)


@dataclass(frozen=True, slots=True)
class QuotaCheckResult:
    """Outcome of an atomic daily+monthly quota check-and-increment."""

    allowed: bool
    provider: str
    quota_bucket: str
    day_used: int
    day_limit: int
    month_used: int
    month_limit: int
    exceeded_period: str | None = None


@dataclass(frozen=True, slots=True)
class CacheLookupResult:
    """Outcome of a SQLite cache lookup with optional stale fallback."""

    hit: bool
    value: Any = None
    updated_at: str | None = None
    expires_at: str | None = None
    is_stale: bool = False
    ttl_seconds_remaining: int = 0


class SingleFlight:
    """Coalesce concurrent async calls sharing the same cache/request key.

    Runs the shared coroutine in a detached Task and shields every caller so
    cancelling one waiter never cancels other callers sharing the same key.
    """

    def __init__(self) -> None:
        self._inflight: dict[str, asyncio.Task[Any]] = {}
        self._guard = asyncio.Lock()

    @staticmethod
    def _consume_exception(task: asyncio.Task[Any]) -> None:
        if not task.cancelled():
            task.exception()

    async def do(self, key: str, coro_factory: Callable[[], Awaitable[T]]) -> T:
        async with self._guard:
            task = self._inflight.get(key)
            if task is None or task.done():
                async def _runner() -> T:
                    try:
                        return await coro_factory()
                    finally:
                        async with self._guard:
                            if self._inflight.get(key) is task:
                                self._inflight.pop(key, None)

                task = asyncio.create_task(_runner())
                self._inflight[key] = task
                task.add_done_callback(self._consume_exception)

        return await asyncio.shield(task)


class Database:
    """Async SQLite manager for the 13-table GatherPoint business database with RW connection split."""

    def __init__(self, db_path: str | Path) -> None:
        self.db_path = Path(db_path)
        self._conn: aiosqlite.Connection | None = None
        self._read_conn: aiosqlite.Connection | None = None
        self._write_lock = asyncio.Lock()

    def _require_conn(self) -> aiosqlite.Connection:
        if self._conn is None:
            raise RuntimeError("Database is not initialized; call init_db() first.")
        return self._conn

    def _require_read_conn(self) -> aiosqlite.Connection:
        if self._read_conn is None:
            raise RuntimeError("Database read connection is not initialized; call init_db() first.")
        return self._read_conn

    async def init_db(self) -> None:
        """Open writer + read-only SQLite connections with WAL caps and create all 13 tables."""
        if self._conn is not None:
            return
        is_memory = str(self.db_path) == ":memory:"
        if not is_memory:
            self.db_path.parent.mkdir(parents=True, exist_ok=True)
        conn = await aiosqlite.connect(str(self.db_path), isolation_level=None)
        conn.row_factory = aiosqlite.Row
        try:
            await conn.execute("PRAGMA auto_vacuum=INCREMENTAL;")
            await conn.execute("PRAGMA journal_mode=WAL;")
            await conn.execute("PRAGMA synchronous=NORMAL;")
            await conn.execute("PRAGMA busy_timeout=5000;")
            await conn.execute("PRAGMA foreign_keys=ON;")
            await conn.execute("PRAGMA wal_autocheckpoint=200;")
            await conn.execute("PRAGMA journal_size_limit=2097152;")
            await conn.execute("PRAGMA cache_size=-8000;")
            await conn.execute("PRAGMA temp_store=MEMORY;")
            await conn.executescript(BUSINESS_SCHEMA_DDL)
            await conn.execute("DROP INDEX IF EXISTS idx_sessions_share_code;")
            await conn.execute("DROP INDEX IF EXISTS idx_sessions_organizer_token_hash;")
            await self._ensure_one_active_job_index(conn)
            await self._ensure_expected_participants_column(conn)
            await conn.commit()

            if is_memory:
                read_conn = conn
            else:
                ro_uri = f"{self.db_path.resolve().as_uri()}?mode=ro"
                read_conn = await aiosqlite.connect(ro_uri, uri=True, isolation_level=None)
                read_conn.row_factory = aiosqlite.Row
                try:
                    await read_conn.execute("PRAGMA query_only=ON;")
                    await read_conn.execute("PRAGMA foreign_keys=ON;")
                    await read_conn.execute("PRAGMA busy_timeout=5000;")
                    await read_conn.execute("PRAGMA cache_size=-4000;")
                    await read_conn.execute("PRAGMA temp_store=MEMORY;")
                except BaseException:
                    await read_conn.close()
                    raise
        except BaseException:
            await conn.close()
            raise

        self._conn = conn
        self._read_conn = read_conn

    @staticmethod
    async def _ensure_expected_participants_column(conn: aiosqlite.Connection) -> None:
        """Idempotently add nullable expected_participants column to legacy party_sessions tables."""
        async with conn.execute("PRAGMA table_info(party_sessions);") as cursor:
            rows = await cursor.fetchall()
        existing_cols = {str(r[1]) for r in rows}
        if "expected_participants" not in existing_cols:
            await conn.execute(
                "ALTER TABLE party_sessions ADD COLUMN expected_participants INTEGER "
                "CHECK (expected_participants IS NULL OR (expected_participants >= 2 AND expected_participants <= 8));"
            )

    @staticmethod
    async def _ensure_one_active_job_index(conn: aiosqlite.Connection) -> None:
        """Deduplicate legacy active generation jobs per session before creating the unique partial index."""
        now_iso = _to_iso(_ensure_utc8())
        error_payload = json.dumps(
            {
                "code": "INTERNAL_ERROR",
                "message": "服务升级清理重复进行中任务，请重新发起。",
                "retryable": True,
            },
            ensure_ascii=False,
        )
        await conn.execute(
            """
            UPDATE generation_jobs
               SET status = 'FAILED',
                   stage = 'DONE',
                   error_payload_json = ?,
                   updated_at = ?,
                   finished_at = ?
             WHERE status IN ('QUEUED', 'RUNNING')
               AND EXISTS (
                   SELECT 1
                     FROM generation_jobs AS newer
                    WHERE newer.session_id = generation_jobs.session_id
                      AND newer.status IN ('QUEUED', 'RUNNING')
                      AND (
                          newer.created_at > generation_jobs.created_at
                          OR (
                              newer.created_at = generation_jobs.created_at
                              AND newer.rowid > generation_jobs.rowid
                          )
                      )
               );
            """,
            (error_payload, now_iso, now_iso),
        )
        await conn.execute(
            """
            CREATE UNIQUE INDEX IF NOT EXISTS idx_jobs_one_active_per_session
                ON generation_jobs(session_id)
                WHERE status IN ('QUEUED', 'RUNNING');
            """
        )

    async def close(self) -> None:
        """Optimize/checkpoint and close both read-only and writer SQLite connections."""
        read_conn = self._read_conn
        writer_conn = self._conn
        self._read_conn = None
        self._conn = None
        if read_conn is not None and read_conn is not writer_conn:
            try:
                await read_conn.close()
            except Exception:
                logger.warning("Failed to close read-only SQLite connection", exc_info=True)
        if writer_conn is not None:
            try:
                await writer_conn.execute("PRAGMA optimize;")
                await writer_conn.execute("PRAGMA wal_checkpoint(TRUNCATE);")
            except Exception:
                logger.warning("SQLite optimize/checkpoint on close failed", exc_info=True)
            try:
                await writer_conn.close()
            except Exception:
                logger.warning("Failed to close writer SQLite connection", exc_info=True)

    async def is_wal_enabled(self) -> bool:
        """Return True if the active database is in WAL journal mode."""
        conn = self._require_read_conn()
        async with conn.execute("PRAGMA journal_mode;") as cursor:
            row = await cursor.fetchone()
        return bool(row and str(row[0]).lower() == "wal")

    @asynccontextmanager
    async def connection(self) -> AsyncIterator[aiosqlite.Connection]:
        """Yield the dedicated read-only SQLite connection (never interleaves with writer tx)."""
        yield self._require_read_conn()

    @staticmethod
    async def _safe_rollback(conn: aiosqlite.Connection) -> None:
        """Rollback an active transaction safely; ignore 'no transaction is active'."""
        try:
            await conn.execute("ROLLBACK;")
        except (sqlite3.OperationalError, aiosqlite.OperationalError) as exc:
            if "no transaction is active" not in str(exc).lower():
                raise

    @asynccontextmanager
    async def immediate_transaction(self) -> AsyncIterator[aiosqlite.Connection]:
        """Serialize writers inside an explicit `BEGIN IMMEDIATE` transaction."""
        conn = self._require_conn()
        async with self._write_lock:
            await conn.execute("BEGIN IMMEDIATE;")
            try:
                yield conn
            except BaseException:
                await asyncio.shield(self._safe_rollback(conn))
                raise
            else:
                await conn.execute("COMMIT;")

    async def sweep_zombie_jobs(self, now: datetime | None = None) -> int:
        """Mark leftover QUEUED/RUNNING generation jobs as FAILED on server boot."""
        now_iso = _to_iso(_ensure_utc8(now))
        error_payload = json.dumps(
            {
                "code": "INTERNAL_ERROR",
                "message": "服务重启导致生成任务中断，请重新发起。",
                "retryable": True,
            },
            ensure_ascii=False,
        )
        async with self.immediate_transaction() as conn:
            cursor = await conn.execute(
                """
                UPDATE generation_jobs
                   SET status = 'FAILED',
                       stage = 'DONE',
                       error_payload_json = ?,
                       updated_at = ?,
                       finished_at = ?
                 WHERE status IN ('QUEUED', 'RUNNING');
                """,
                (error_payload, now_iso, now_iso),
            )
            return cursor.rowcount if cursor.rowcount and cursor.rowcount > 0 else 0

    async def purge_expired_data(
        self,
        now: datetime | None = None,
        *,
        cache_stale_grace_days: int = 7,
        session_grace_days: int = 30,
    ) -> dict[str, int]:
        """Delete long-expired cache/session rows, then run passive WAL checkpoint & incremental vacuum."""
        ts = _ensure_utc8(now)
        cache_cutoff_iso = _to_iso(ts - timedelta(days=cache_stale_grace_days))
        session_cutoff_iso = _to_iso(ts - timedelta(days=session_grace_days))
        cache_tables = (
            "geo_search_cache",
            "hub_grid_cache",
            "commute_cache",
            "weather_cache",
            "nearby_cache",
        )
        counts: dict[str, int] = {}

        conn = self._require_conn()
        async with self._write_lock:
            await conn.execute("BEGIN IMMEDIATE;")
            try:
                for table in cache_tables:
                    cursor = await conn.execute(
                        f"DELETE FROM {table} WHERE julianday(expires_at) <= julianday(?);",
                        (cache_cutoff_iso,),
                    )
                    counts[table] = cursor.rowcount if cursor.rowcount and cursor.rowcount > 0 else 0

                cursor = await conn.execute(
                    "DELETE FROM party_sessions WHERE julianday(expires_at) <= julianday(?);",
                    (session_cutoff_iso,),
                )
                counts["party_sessions"] = cursor.rowcount if cursor.rowcount and cursor.rowcount > 0 else 0
                await conn.execute("COMMIT;")
            except BaseException:
                await asyncio.shield(self._safe_rollback(conn))
                raise

            try:
                await conn.execute("PRAGMA wal_checkpoint(PASSIVE);")
                await conn.execute("PRAGMA incremental_vacuum(200);")
            except Exception:
                logger.warning("SQLite maintenance checkpoint/vacuum failed", exc_info=True)

        return counts

    # ------------------------------------------------------------------
    # Atomic daily + monthly API quota fuse
    # ------------------------------------------------------------------

    async def check_and_increment_quota(
        self,
        provider: str,
        quota_bucket: str,
        daily_limit: int,
        monthly_limit: int,
        now: datetime | None = None,
    ) -> QuotaCheckResult:
        """Atomically check BOTH daily and monthly caps; increment only if both allow."""
        ts = _ensure_utc8(now)
        day_key = ts.strftime("%Y-%m-%d")
        month_key = ts.strftime("%Y-%m")
        now_iso = _to_iso(ts)

        async with self.immediate_transaction() as conn:
            async with conn.execute(
                """
                SELECT period_type, call_count
                  FROM api_quota_usage
                 WHERE provider = ?
                   AND quota_bucket = ?
                   AND (
                        (period_type = 'DAY' AND period_key = ?)
                     OR (period_type = 'MONTH' AND period_key = ?)
                   );
                """,
                (provider, quota_bucket, day_key, month_key),
            ) as cursor:
                rows = await cursor.fetchall()

            day_used = 0
            month_used = 0
            for row in rows:
                if row["period_type"] == "DAY":
                    day_used = int(row["call_count"])
                elif row["period_type"] == "MONTH":
                    month_used = int(row["call_count"])

            if month_used >= monthly_limit:
                return QuotaCheckResult(
                    allowed=False,
                    provider=provider,
                    quota_bucket=quota_bucket,
                    day_used=day_used,
                    day_limit=daily_limit,
                    month_used=month_used,
                    month_limit=monthly_limit,
                    exceeded_period="MONTH",
                )

            if day_used >= daily_limit:
                return QuotaCheckResult(
                    allowed=False,
                    provider=provider,
                    quota_bucket=quota_bucket,
                    day_used=day_used,
                    day_limit=daily_limit,
                    month_used=month_used,
                    month_limit=monthly_limit,
                    exceeded_period="DAY",
                )

            await conn.execute(
                """
                INSERT INTO api_quota_usage (
                    provider, quota_bucket, period_type, period_key,
                    call_count, hard_limit, updated_at
                ) VALUES (?, ?, 'DAY', ?, 1, ?, ?)
                ON CONFLICT(provider, quota_bucket, period_type, period_key)
                DO UPDATE SET
                    call_count = call_count + 1,
                    hard_limit = excluded.hard_limit,
                    updated_at = excluded.updated_at;
                """,
                (provider, quota_bucket, day_key, daily_limit, now_iso),
            )
            await conn.execute(
                """
                INSERT INTO api_quota_usage (
                    provider, quota_bucket, period_type, period_key,
                    call_count, hard_limit, updated_at
                ) VALUES (?, ?, 'MONTH', ?, 1, ?, ?)
                ON CONFLICT(provider, quota_bucket, period_type, period_key)
                DO UPDATE SET
                    call_count = call_count + 1,
                    hard_limit = excluded.hard_limit,
                    updated_at = excluded.updated_at;
                """,
                (provider, quota_bucket, month_key, monthly_limit, now_iso),
            )

        return QuotaCheckResult(
            allowed=True,
            provider=provider,
            quota_bucket=quota_bucket,
            day_used=day_used + 1,
            day_limit=daily_limit,
            month_used=month_used + 1,
            month_limit=monthly_limit,
            exceeded_period=None,
        )

    async def get_quota_snapshot(
        self,
        limits: dict[tuple[str, str], tuple[int, int]] | list[dict[str, Any]] | None = None,
        now: datetime | None = None,
    ) -> list[dict[str, Any]]:
        """Return OpenAPI `QuotaStatusItem`-compatible dicts for all quota buckets."""
        ts = _ensure_utc8(now)
        day_key = ts.strftime("%Y-%m-%d")
        month_key = ts.strftime("%Y-%m")

        effective_limits: dict[tuple[str, str], tuple[int, int]] = {}
        if limits is None:
            effective_limits = {
                ("amap", "search"): (200, 4500),
                ("amap", "lbs"): (5000, 120000),
                ("qweather", "weather"): (1800, 45000),
                ("llm", "chat"): (500, 500 * 31),
                ("llm", "vision"): (100, 100 * 31),
            }
        elif isinstance(limits, list):
            for entry in limits:
                prov = str(entry["provider"])
                bkt_raw = str(entry["quota_bucket"])
                bkt = bkt_raw.split(":", 1)[1] if ":" in bkt_raw else bkt_raw
                day_lim = int(entry.get("day_hard_limit", entry.get("day_limit", 1)) or 1)
                mon_lim = int(entry.get("hard_limit", entry.get("month_limit", 1)) or 1)
                effective_limits[(prov, bkt)] = (day_lim, mon_lim)
        else:
            effective_limits = dict(limits)

        conn = self._require_read_conn()
        async with conn.execute(
            """
            SELECT provider, quota_bucket, period_type, call_count, hard_limit
              FROM api_quota_usage
             WHERE (period_type = 'DAY' AND period_key = ?)
                OR (period_type = 'MONTH' AND period_key = ?);
            """,
            (day_key, month_key),
        ) as cursor:
            rows = await cursor.fetchall()

        usage: dict[tuple[str, str], dict[str, int]] = {}
        for row in rows:
            key = (str(row["provider"]), str(row["quota_bucket"]))
            slot = usage.setdefault(key, {})
            if row["period_type"] == "DAY":
                slot["day_count"] = int(row["call_count"])
                slot["day_limit"] = int(row["hard_limit"])
            elif row["period_type"] == "MONTH":
                slot["month_count"] = int(row["call_count"])
                slot["month_limit"] = int(row["hard_limit"])
            if key not in effective_limits:
                effective_limits[key] = (
                    slot.get("day_limit", 1),
                    slot.get("month_limit", 1),
                )

        items: list[dict[str, Any]] = []
        for (provider, bucket), (cfg_day_limit, cfg_month_limit) in effective_limits.items():
            slot = usage.get((provider, bucket), {})
            day_count = slot.get("day_count", 0)
            month_count = slot.get("month_count", 0)
            day_limit = max(1, cfg_day_limit)
            month_limit = max(1, cfg_month_limit)
            items.append(
                {
                    "provider": provider,
                    "quota_bucket": f"{provider}:{bucket}",
                    "year_month": month_key,
                    "call_count": month_count,
                    "hard_limit": month_limit,
                    "day_key": day_key,
                    "day_call_count": day_count,
                    "day_hard_limit": day_limit,
                    "circuit_open": month_count >= month_limit or day_count >= day_limit,
                }
            )
        return items

    # ------------------------------------------------------------------
    # Typed cache helpers (with optional stale fallback replay)
    # ------------------------------------------------------------------

    @staticmethod
    def _build_cache_result(
        row: aiosqlite.Row | None,
        json_col: str,
        allow_stale: bool,
        now: datetime | None,
    ) -> CacheLookupResult:
        if row is None:
            return CacheLookupResult(hit=False)
        ts = _ensure_utc8(now)
        expires_at = str(row["expires_at"])
        updated_at = str(row["updated_at"])
        remaining_raw = (_parse_iso(expires_at) - ts).total_seconds()
        is_stale = remaining_raw <= 0
        if is_stale and not allow_stale:
            return CacheLookupResult(hit=False)
        value = json.loads(str(row[json_col]))
        return CacheLookupResult(
            hit=True,
            value=value,
            updated_at=updated_at,
            expires_at=expires_at,
            is_stale=is_stale,
            ttl_seconds_remaining=max(0, int(remaining_raw)),
        )

    async def get_geo_cache(
        self,
        cache_key: str,
        *,
        allow_stale: bool = False,
        now: datetime | None = None,
    ) -> CacheLookupResult:
        conn = self._require_read_conn()
        async with conn.execute(
            "SELECT results_json, updated_at, expires_at FROM geo_search_cache WHERE cache_key = ?;",
            (cache_key,),
        ) as cursor:
            row = await cursor.fetchone()
        return self._build_cache_result(row, "results_json", allow_stale, now)

    async def set_geo_cache(
        self,
        cache_key: str,
        results: list[dict[str, Any]],
        *,
        ttl_seconds: int = 30 * 86400,
        now: datetime | None = None,
    ) -> tuple[str, str]:
        ts = _ensure_utc8(now)
        updated_at = _to_iso(ts)
        expires_at = _to_iso(ts + timedelta(seconds=ttl_seconds))
        payload = json.dumps(results, ensure_ascii=False)
        async with self.immediate_transaction() as conn:
            await conn.execute(
                """
                INSERT INTO geo_search_cache (cache_key, results_json, updated_at, expires_at)
                VALUES (?, ?, ?, ?)
                ON CONFLICT(cache_key) DO UPDATE SET
                    results_json = excluded.results_json,
                    updated_at = excluded.updated_at,
                    expires_at = excluded.expires_at;
                """,
                (cache_key, payload, updated_at, expires_at),
            )
        return updated_at, expires_at

    async def get_weather_cache(
        self,
        cache_key: str,
        *,
        allow_stale: bool = False,
        now: datetime | None = None,
    ) -> CacheLookupResult:
        conn = self._require_read_conn()
        async with conn.execute(
            "SELECT snapshot_json, updated_at, expires_at FROM weather_cache WHERE cache_key = ?;",
            (cache_key,),
        ) as cursor:
            row = await cursor.fetchone()
        return self._build_cache_result(row, "snapshot_json", allow_stale, now)

    async def set_weather_cache(
        self,
        cache_key: str,
        endpoint_kind: str,
        snapshot: dict[str, Any] | list[Any],
        *,
        ttl_seconds: int,
        now: datetime | None = None,
    ) -> tuple[str, str]:
        ts = _ensure_utc8(now)
        updated_at = _to_iso(ts)
        expires_at = _to_iso(ts + timedelta(seconds=ttl_seconds))
        payload = json.dumps(snapshot, ensure_ascii=False)
        async with self.immediate_transaction() as conn:
            await conn.execute(
                """
                INSERT INTO weather_cache (cache_key, endpoint_kind, snapshot_json, updated_at, expires_at)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT(cache_key) DO UPDATE SET
                    endpoint_kind = excluded.endpoint_kind,
                    snapshot_json = excluded.snapshot_json,
                    updated_at = excluded.updated_at,
                    expires_at = excluded.expires_at;
                """,
                (cache_key, endpoint_kind, payload, updated_at, expires_at),
            )
        return updated_at, expires_at

    async def get_commute_cache(
        self,
        cache_key: str,
        *,
        allow_stale: bool = False,
        now: datetime | None = None,
    ) -> CacheLookupResult:
        conn = self._require_read_conn()
        async with conn.execute(
            """
            SELECT commute_mode, duration_seconds, distance_meters,
                   estimate_cost_yuan, summary_json, updated_at, expires_at
              FROM commute_cache
             WHERE cache_key = ?;
            """,
            (cache_key,),
        ) as cursor:
            row = await cursor.fetchone()
        if row is None:
            return CacheLookupResult(hit=False)
        ts = _ensure_utc8(now)
        expires_at = str(row["expires_at"])
        updated_at = str(row["updated_at"])
        remaining_raw = (_parse_iso(expires_at) - ts).total_seconds()
        is_stale = remaining_raw <= 0
        if is_stale and not allow_stale:
            return CacheLookupResult(hit=False)
        summary = json.loads(str(row["summary_json"])) if row["summary_json"] else None
        return CacheLookupResult(
            hit=True,
            value={
                "commute_mode": str(row["commute_mode"]),
                "duration_seconds": int(row["duration_seconds"]),
                "distance_meters": int(row["distance_meters"]),
                "estimate_cost_yuan": float(row["estimate_cost_yuan"])
                if row["estimate_cost_yuan"] is not None
                else None,
                "summary": summary,
            },
            updated_at=updated_at,
            expires_at=expires_at,
            is_stale=is_stale,
            ttl_seconds_remaining=max(0, int(remaining_raw)),
        )

    async def set_commute_cache(
        self,
        cache_key: str,
        commute_mode: str,
        duration_seconds: int,
        distance_meters: int,
        *,
        estimate_cost_yuan: float | None = None,
        summary: dict[str, Any] | list[Any] | None = None,
        ttl_seconds: int = 7 * 86400,
        now: datetime | None = None,
    ) -> tuple[str, str]:
        ts = _ensure_utc8(now)
        updated_at = _to_iso(ts)
        expires_at = _to_iso(ts + timedelta(seconds=ttl_seconds))
        summary_json = json.dumps(summary, ensure_ascii=False) if summary is not None else None
        async with self.immediate_transaction() as conn:
            await conn.execute(
                """
                INSERT INTO commute_cache (
                    cache_key, commute_mode, duration_seconds, distance_meters,
                    estimate_cost_yuan, summary_json, updated_at, expires_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(cache_key) DO UPDATE SET
                    commute_mode = excluded.commute_mode,
                    duration_seconds = excluded.duration_seconds,
                    distance_meters = excluded.distance_meters,
                    estimate_cost_yuan = excluded.estimate_cost_yuan,
                    summary_json = excluded.summary_json,
                    updated_at = excluded.updated_at,
                    expires_at = excluded.expires_at;
                """,
                (
                    cache_key,
                    commute_mode,
                    duration_seconds,
                    distance_meters,
                    estimate_cost_yuan,
                    summary_json,
                    updated_at,
                    expires_at,
                ),
            )
        return updated_at, expires_at

    async def set_commute_cache_batch(
        self,
        entries: list[dict[str, Any]],
        *,
        now: datetime | None = None,
    ) -> None:
        """Upsert multiple commute_cache entries inside a single immediate transaction."""
        if not entries:
            return
        ts = _ensure_utc8(now)
        updated_at = _to_iso(ts)
        rows = []
        for item in entries:
            ttl_seconds = int(item.get("ttl_seconds", 7 * 86400))
            expires_at = _to_iso(ts + timedelta(seconds=ttl_seconds))
            summary = item.get("summary")
            summary_json = json.dumps(summary, ensure_ascii=False) if summary is not None else None
            rows.append(
                (
                    str(item["cache_key"]),
                    str(item["commute_mode"]),
                    int(item["duration_seconds"]),
                    int(item["distance_meters"]),
                    item.get("estimate_cost_yuan"),
                    summary_json,
                    updated_at,
                    expires_at,
                )
            )
        async with self.immediate_transaction() as conn:
            await conn.executemany(
                """
                INSERT INTO commute_cache (
                    cache_key, commute_mode, duration_seconds, distance_meters,
                    estimate_cost_yuan, summary_json, updated_at, expires_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(cache_key) DO UPDATE SET
                    commute_mode = excluded.commute_mode,
                    duration_seconds = excluded.duration_seconds,
                    distance_meters = excluded.distance_meters,
                    estimate_cost_yuan = excluded.estimate_cost_yuan,
                    summary_json = excluded.summary_json,
                    updated_at = excluded.updated_at,
                    expires_at = excluded.expires_at;
                """,
                rows,
            )

    async def get_nearby_cache(
        self,
        cache_key: str,
        *,
        allow_stale: bool = False,
        now: datetime | None = None,
    ) -> CacheLookupResult:
        conn = self._require_read_conn()
        async with conn.execute(
            "SELECT items_json, updated_at, expires_at FROM nearby_cache WHERE cache_key = ?;",
            (cache_key,),
        ) as cursor:
            row = await cursor.fetchone()
        return self._build_cache_result(row, "items_json", allow_stale, now)

    async def set_nearby_cache(
        self,
        cache_key: str,
        category: str,
        items: list[dict[str, Any]],
        *,
        ttl_seconds: int = 7 * 86400,
        now: datetime | None = None,
    ) -> tuple[str, str]:
        ts = _ensure_utc8(now)
        updated_at = _to_iso(ts)
        expires_at = _to_iso(ts + timedelta(seconds=ttl_seconds))
        payload = json.dumps(items, ensure_ascii=False)
        async with self.immediate_transaction() as conn:
            await conn.execute(
                """
                INSERT INTO nearby_cache (cache_key, category, items_json, updated_at, expires_at)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT(cache_key) DO UPDATE SET
                    category = excluded.category,
                    items_json = excluded.items_json,
                    updated_at = excluded.updated_at,
                    expires_at = excluded.expires_at;
                """,
                (cache_key, category, payload, updated_at, expires_at),
            )
        return updated_at, expires_at

    async def get_hub_grid_cache(
        self,
        cache_key: str,
        *,
        allow_stale: bool = False,
        now: datetime | None = None,
    ) -> CacheLookupResult:
        conn = self._require_read_conn()
        async with conn.execute(
            "SELECT poi_ids_json, updated_at, expires_at FROM hub_grid_cache WHERE cache_key = ?;",
            (cache_key,),
        ) as cursor:
            row = await cursor.fetchone()
        return self._build_cache_result(row, "poi_ids_json", allow_stale, now)

    async def set_hub_grid_cache(
        self,
        cache_key: str,
        poi_ids: list[str],
        *,
        ttl_seconds: int = 7 * 86400,
        now: datetime | None = None,
    ) -> tuple[str, str]:
        ts = _ensure_utc8(now)
        updated_at = _to_iso(ts)
        expires_at = _to_iso(ts + timedelta(seconds=ttl_seconds))
        payload = json.dumps(poi_ids, ensure_ascii=False)
        async with self.immediate_transaction() as conn:
            await conn.execute(
                """
                INSERT INTO hub_grid_cache (cache_key, poi_ids_json, updated_at, expires_at)
                VALUES (?, ?, ?, ?)
                ON CONFLICT(cache_key) DO UPDATE SET
                    poi_ids_json = excluded.poi_ids_json,
                    updated_at = excluded.updated_at,
                    expires_at = excluded.expires_at;
                """,
                (cache_key, payload, updated_at, expires_at),
            )
        return updated_at, expires_at

    # ------------------------------------------------------------------
    # Session auth lookup helpers (O(1) indexed queries)
    # ------------------------------------------------------------------

    async def find_session_by_organizer_token_hash(self, token_hash: str) -> dict[str, Any] | None:
        conn = self._require_read_conn()
        async with conn.execute(
            "SELECT * FROM party_sessions WHERE organizer_token_hash = ? LIMIT 1;",
            (token_hash,),
        ) as cursor:
            row = await cursor.fetchone()
        return dict(row) if row is not None else None

    async def find_session_by_share_code(self, share_code: str) -> dict[str, Any] | None:
        conn = self._require_read_conn()
        async with conn.execute(
            "SELECT * FROM party_sessions WHERE share_code = ? LIMIT 1;",
            (share_code,),
        ) as cursor:
            row = await cursor.fetchone()
        return dict(row) if row is not None else None
