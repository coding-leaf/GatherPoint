"""Isolated AI checkpoint SQLite store (`langgraph_checkpoints.db`, 7-day TTL, device-isolated)."""

from __future__ import annotations

import asyncio
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any

import aiosqlite

BEIJING_TZ = timezone(timedelta(hours=8))

CHECKPOINT_SCHEMA_DDL = """
CREATE TABLE IF NOT EXISTS assistant_threads (
    thread_id       TEXT PRIMARY KEY,
    device_id       TEXT NOT NULL,
    session_id      TEXT,
    title           TEXT NOT NULL DEFAULT '新对话',
    message_count   INTEGER NOT NULL DEFAULT 0,
    created_at      TEXT NOT NULL,
    updated_at      TEXT NOT NULL,
    expires_at      TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_threads_device_expires
    ON assistant_threads(device_id, expires_at DESC);

CREATE TABLE IF NOT EXISTS assistant_messages (
    message_id      TEXT PRIMARY KEY,
    thread_id       TEXT NOT NULL REFERENCES assistant_threads(thread_id) ON DELETE CASCADE,
    role            TEXT NOT NULL CHECK (role IN ('user','assistant','system','tool')),
    content         TEXT NOT NULL,
    metadata_json   TEXT,
    created_at      TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_messages_thread_created
    ON assistant_messages(thread_id, created_at ASC);
"""


def _ensure_utc8(now: datetime | None = None) -> datetime:
    if now is None:
        return datetime.now(BEIJING_TZ)
    if now.tzinfo is None:
        return now.replace(tzinfo=timezone.utc)
    return now


def _to_iso(dt: datetime) -> str:
    return dt.isoformat()


class CheckpointStore:
    """Device-isolated 7-day AI conversation memory store separate from the business DB."""

    def __init__(self, db_path: str | Path) -> None:
        self.db_path = Path(db_path)
        self._conn: aiosqlite.Connection | None = None
        self._write_lock = asyncio.Lock()

    def _require_conn(self) -> aiosqlite.Connection:
        if self._conn is None:
            raise RuntimeError("CheckpointStore is not initialized; call init_db() first.")
        return self._conn

    async def init_db(self) -> None:
        """Open checkpoint SQLite with WAL, 4MB cache cap, and incremental auto-vacuum."""
        if self._conn is not None:
            return
        self.db_path.parent.mkdir(parents=True, exist_ok=True)
        conn = await aiosqlite.connect(str(self.db_path), isolation_level=None)
        conn.row_factory = aiosqlite.Row
        await conn.execute("PRAGMA auto_vacuum = INCREMENTAL;")
        await conn.execute("PRAGMA journal_mode = WAL;")
        await conn.execute("PRAGMA synchronous = NORMAL;")
        await conn.execute("PRAGMA busy_timeout = 5000;")
        await conn.execute("PRAGMA cache_size = -4000;")
        await conn.execute("PRAGMA foreign_keys = ON;")
        await conn.executescript(CHECKPOINT_SCHEMA_DDL)
        await conn.commit()
        self._conn = conn

    async def close(self) -> None:
        """Close the checkpoint SQLite connection."""
        if self._conn is not None:
            await self._conn.close()
            self._conn = None

    async def _delete_langgraph_rows(self, conn: aiosqlite.Connection, thread_ids: list[str]) -> None:
        """Best-effort cleanup of LangGraph checkpoint tables if initialized in this DB."""
        if not thread_ids:
            return
        placeholders = ",".join("?" for _ in thread_ids)
        for table in ("checkpoints", "writes", "checkpoint_blobs", "checkpoint_writes"):
            async with conn.execute(
                "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?;",
                (table,),
            ) as cursor:
                exists = await cursor.fetchone()
            if exists is not None:
                await conn.execute(
                    f"DELETE FROM {table} WHERE thread_id IN ({placeholders});",
                    tuple(thread_ids),
                )

    async def upsert_thread(
        self,
        thread_id: str,
        device_id: str,
        *,
        session_id: str | None = None,
        title: str = "新对话",
        message_count: int | None = None,
        ttl_days: int = 7,
        now: datetime | None = None,
    ) -> dict[str, Any]:
        """Insert or update a thread owned by `device_id`.

        Raises `PermissionError` if `thread_id` already exists under a different device.
        """
        ts = _ensure_utc8(now)
        now_iso = _to_iso(ts)
        expires_iso = _to_iso(ts + timedelta(days=ttl_days))

        async with self._write_lock:
            conn = self._require_conn()
            await conn.execute("BEGIN IMMEDIATE;")
            try:
                async with conn.execute(
                    "SELECT device_id, message_count FROM assistant_threads WHERE thread_id = ?;",
                    (thread_id,),
                ) as cursor:
                    existing = await cursor.fetchone()

                if existing is not None and str(existing["device_id"]) != device_id:
                    raise PermissionError("Thread belongs to another device.")

                if existing is None:
                    count_val = int(message_count) if message_count is not None else 0
                    await conn.execute(
                        """
                        INSERT INTO assistant_threads (
                            thread_id, device_id, session_id, title,
                            message_count, created_at, updated_at, expires_at
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?);
                        """,
                        (thread_id, device_id, session_id, title, count_val, now_iso, now_iso, expires_iso),
                    )
                else:
                    count_val = (
                        int(message_count)
                        if message_count is not None
                        else int(existing["message_count"])
                    )
                    await conn.execute(
                        """
                        UPDATE assistant_threads
                           SET session_id = COALESCE(?, session_id),
                               title = ?,
                               message_count = ?,
                               updated_at = ?,
                               expires_at = ?
                         WHERE thread_id = ? AND device_id = ?;
                        """,
                        (session_id, title, count_val, now_iso, expires_iso, thread_id, device_id),
                    )
                await conn.execute("COMMIT;")
            except BaseException:
                await conn.execute("ROLLBACK;")
                raise

        result = await self.get_thread_for_device(thread_id, device_id, now=ts)
        assert result is not None
        return result

    async def get_thread_for_device(
        self,
        thread_id: str,
        device_id: str,
        *,
        now: datetime | None = None,
    ) -> dict[str, Any] | None:
        """Return thread metadata only if owned by `device_id` and not expired."""
        ts = _ensure_utc8(now)
        conn = self._require_conn()
        async with conn.execute(
            """
            SELECT thread_id, device_id, session_id, title, message_count,
                   created_at, updated_at, expires_at
              FROM assistant_threads
             WHERE thread_id = ? AND device_id = ?;
            """,
            (thread_id, device_id),
        ) as cursor:
            row = await cursor.fetchone()
        if row is None:
            return None
        expires_at = datetime.fromisoformat(str(row["expires_at"]).replace("Z", "+00:00"))
        if expires_at.tzinfo is None:
            expires_at = expires_at.replace(tzinfo=timezone.utc)
        if expires_at <= ts:
            await self.delete_thread_for_device(thread_id, device_id)
            return None
        return dict(row)

    async def delete_thread_for_device(self, thread_id: str, device_id: str) -> bool:
        """Delete a thread (and its messages/checkpoints) strictly scoped to `device_id`."""
        async with self._write_lock:
            conn = self._require_conn()
            await conn.execute("BEGIN IMMEDIATE;")
            try:
                cursor = await conn.execute(
                    "DELETE FROM assistant_threads WHERE thread_id = ? AND device_id = ?;",
                    (thread_id, device_id),
                )
                deleted = bool(cursor.rowcount and cursor.rowcount > 0)
                if deleted:
                    await self._delete_langgraph_rows(conn, [thread_id])
                await conn.execute("COMMIT;")
            except BaseException:
                await conn.execute("ROLLBACK;")
                raise
        return deleted

    async def purge_expired_threads(
        self,
        ttl_days: int = 7,
        now: datetime | None = None,
    ) -> int:
        """Delete threads whose `expires_at <= now` or `updated_at <= now - ttl_days`."""
        ts = _ensure_utc8(now)
        now_iso = _to_iso(ts)
        cutoff_iso = _to_iso(ts - timedelta(days=ttl_days))

        async with self._write_lock:
            conn = self._require_conn()
            await conn.execute("BEGIN IMMEDIATE;")
            try:
                async with conn.execute(
                    """
                    SELECT thread_id
                      FROM assistant_threads
                     WHERE expires_at <= ? OR updated_at <= ?;
                    """,
                    (now_iso, cutoff_iso),
                ) as cursor:
                    rows = await cursor.fetchall()
                expired_ids = [str(row["thread_id"]) for row in rows]
                if expired_ids:
                    placeholders = ",".join("?" for _ in expired_ids)
                    await conn.execute(
                        f"DELETE FROM assistant_threads WHERE thread_id IN ({placeholders});",
                        tuple(expired_ids),
                    )
                    await self._delete_langgraph_rows(conn, expired_ids)
                await conn.execute("COMMIT;")
            except BaseException:
                await conn.execute("ROLLBACK;")
                raise

            if expired_ids:
                await conn.execute("PRAGMA incremental_vacuum;")
        return len(expired_ids)
