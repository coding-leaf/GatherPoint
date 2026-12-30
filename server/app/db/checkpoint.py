"""Isolated AI checkpoint SQLite store (`langgraph_checkpoints.db`, 7-day TTL, device-isolated)."""

from __future__ import annotations

import asyncio
import json
import logging
import sqlite3
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any
from uuid import uuid4

import aiosqlite

logger = logging.getLogger("gatherpoint.checkpoint")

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
CREATE INDEX IF NOT EXISTS idx_assistant_threads_expires_at
    ON assistant_threads(expires_at);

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


def _ensure_utc(now: datetime | None = None) -> datetime:
    """Normalize any datetime to timezone-aware UTC."""
    if now is None:
        return datetime.now(timezone.utc)
    if now.tzinfo is None:
        return now.replace(tzinfo=timezone.utc)
    return now.astimezone(timezone.utc)


def _parse_utc(raw: str) -> datetime:
    """Parse ISO timestamps (including legacy +08:00 or Z rows) into timezone-aware UTC."""
    dt = datetime.fromisoformat(str(raw).replace("Z", "+00:00"))
    if dt.tzinfo is None:
        return dt.replace(tzinfo=timezone.utc)
    return dt.astimezone(timezone.utc)


def _to_iso(dt: datetime) -> str:
    return _ensure_utc(dt).isoformat()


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

    def get_shared_connection_and_lock(self) -> tuple[aiosqlite.Connection, asyncio.Lock]:
        """Expose the single shared connection + lock for AsyncSqliteSaver binding."""
        return self._require_conn(), self._write_lock

    async def _safe_rollback(self, conn: aiosqlite.Connection) -> None:
        """Rollback an active transaction safely; ignore 'no transaction is active'."""
        try:
            await conn.execute("ROLLBACK;")
        except (sqlite3.OperationalError, aiosqlite.OperationalError) as exc:
            if "no transaction is active" not in str(exc).lower():
                raise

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
        await conn.execute("PRAGMA wal_autocheckpoint = 200;")
        await conn.execute("PRAGMA journal_size_limit = 2097152;")
        await conn.execute("PRAGMA cache_size = -4000;")
        await conn.execute("PRAGMA temp_store = MEMORY;")
        await conn.execute("PRAGMA foreign_keys = ON;")
        await conn.executescript(CHECKPOINT_SCHEMA_DDL)
        await conn.commit()
        self._conn = conn

    async def close(self) -> None:
        """Optimize/checkpoint and close the checkpoint SQLite connection."""
        conn = self._conn
        self._conn = None
        if conn is not None:
            try:
                await conn.execute("PRAGMA optimize;")
                await conn.execute("PRAGMA wal_checkpoint(TRUNCATE);")
            except Exception:
                logger.warning("Checkpoint SQLite optimize/checkpoint on close failed", exc_info=True)
            try:
                await conn.close()
            except Exception:
                logger.warning("Failed to close checkpoint SQLite connection", exc_info=True)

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

    async def verify_thread_owner(self, thread_id: str, device_id: str) -> bool:
        """Return True if thread does not exist or belongs to ``device_id``."""
        async with self._write_lock:
            conn = self._require_conn()
            async with conn.execute(
                "SELECT device_id FROM assistant_threads WHERE thread_id = ? LIMIT 1;",
                (thread_id,),
            ) as cursor:
                row = await cursor.fetchone()
        if row is None:
            return True
        return str(row["device_id"]) == device_id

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
        """Insert or update a thread owned by ``device_id`` using UTC ISO timestamps.

        Raises ``PermissionError`` if ``thread_id`` already exists under a different device.
        """
        ts = _ensure_utc(now)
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
                await asyncio.shield(self._safe_rollback(conn))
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
        """Return thread metadata only if owned by ``device_id`` and not expired (UTC compare)."""
        ts = _ensure_utc(now)
        expired = False
        row_dict: dict[str, Any] | None = None
        async with self._write_lock:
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
            if row is not None:
                expires_at = _parse_utc(str(row["expires_at"]))
                if expires_at <= ts:
                    expired = True
                else:
                    row_dict = dict(row)

        if expired:
            await self.delete_thread_for_device(thread_id, device_id)
            return None
        return row_dict

    async def append_turn_messages(
        self,
        *,
        thread_id: str,
        device_id: str,
        session_id: str | None,
        title: str,
        user_content: str,
        user_metadata: dict[str, Any],
        assistant_content: str,
        assistant_metadata: dict[str, Any],
        ttl_days: int = 7,
        now: datetime | None = None,
    ) -> None:
        """Atomically upsert thread metadata and append one (user, assistant) pair in UTC."""
        ts = _ensure_utc(now)
        now_iso = _to_iso(ts)
        expires_iso = _to_iso(ts + timedelta(days=ttl_days))
        user_msg_id = f"msg_{uuid4().hex[:16]}"
        asst_msg_id = f"msg_{uuid4().hex[:16]}"
        user_meta_json = json.dumps(user_metadata, ensure_ascii=False)
        asst_meta_json = json.dumps(assistant_metadata, ensure_ascii=False)
        fallback_title = (title.strip()[:30] or "新对话")

        async with self._write_lock:
            conn = self._require_conn()
            await conn.execute("BEGIN IMMEDIATE;")
            try:
                async with conn.execute(
                    "SELECT device_id, title, message_count FROM assistant_threads WHERE thread_id = ?;",
                    (thread_id,),
                ) as cursor:
                    existing = await cursor.fetchone()

                if existing is not None and str(existing["device_id"]) != device_id:
                    raise PermissionError("Thread belongs to another device.")

                if existing is None:
                    await conn.execute(
                        """
                        INSERT INTO assistant_threads (
                            thread_id, device_id, session_id, title,
                            message_count, created_at, updated_at, expires_at
                        ) VALUES (?, ?, ?, ?, 2, ?, ?, ?);
                        """,
                        (
                            thread_id,
                            device_id,
                            session_id,
                            fallback_title,
                            now_iso,
                            now_iso,
                            expires_iso,
                        ),
                    )
                else:
                    existing_title = str(existing["title"] or "").strip()
                    resolved_title = (
                        existing_title if existing_title not in ("", "新对话") else fallback_title
                    )
                    new_count = int(existing["message_count"]) + 2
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
                        (
                            session_id,
                            resolved_title,
                            new_count,
                            now_iso,
                            expires_iso,
                            thread_id,
                            device_id,
                        ),
                    )

                await conn.execute(
                    """
                    INSERT INTO assistant_messages (
                        message_id, thread_id, role, content, metadata_json, created_at
                    ) VALUES (?, ?, 'user', ?, ?, ?);
                    """,
                    (user_msg_id, thread_id, user_content, user_meta_json, now_iso),
                )
                await conn.execute(
                    """
                    INSERT INTO assistant_messages (
                        message_id, thread_id, role, content, metadata_json, created_at
                    ) VALUES (?, ?, 'assistant', ?, ?, ?);
                    """,
                    (asst_msg_id, thread_id, assistant_content, asst_meta_json, now_iso),
                )
                await conn.execute("COMMIT;")
            except BaseException:
                await asyncio.shield(self._safe_rollback(conn))
                raise

    async def load_thread_messages(self, thread_id: str) -> list[dict[str, Any]]:
        """Load persisted user/assistant rows for a thread under the shared connection lock."""
        async with self._write_lock:
            conn = self._require_conn()
            async with conn.execute(
                """
                SELECT message_id, role, content, metadata_json, created_at
                  FROM assistant_messages
                 WHERE thread_id = ?
                   AND role IN ('user', 'assistant')
                 ORDER BY created_at ASC, rowid ASC;
                """,
                (thread_id,),
            ) as cursor:
                rows = await cursor.fetchall()
        return [dict(row) for row in rows]

    async def load_clean_history_turns(self, thread_id: str) -> list[tuple[str, str]]:
        """Load byte-stable complete (user, assistant) history pairs for Layer 1 context.

        If an assistant message stores a compact ``verified_poi_anchor`` in ``metadata_json``,
        it is appended deterministically to the assistant turn text so follow-up references
        work without inflating UI bubbles or persisting dynamic Layer 2 prompts.
        """
        rows = await self.load_thread_messages(thread_id)
        turns: list[tuple[str, str]] = []
        pending_user: str | None = None
        for row in rows:
            role = str(row["role"])
            content = str(row["content"])
            if role == "user":
                pending_user = content
            elif role == "assistant" and pending_user is not None:
                assistant_text = content
                raw_meta = row.get("metadata_json")
                if raw_meta:
                    try:
                        meta = json.loads(str(raw_meta))
                        anchor = meta.get("verified_poi_anchor") if isinstance(meta, dict) else None
                        if isinstance(anchor, str) and anchor.strip():
                            assistant_text = f"{assistant_text}\n{anchor.strip()}" if assistant_text else anchor.strip()
                    except ValueError:
                        pass
                turns.append((pending_user, assistant_text))
                pending_user = None
        return turns

    async def delete_thread_for_device(self, thread_id: str, device_id: str) -> bool:
        """Delete a thread (and its messages/checkpoints) strictly scoped to ``device_id``."""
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
                await asyncio.shield(self._safe_rollback(conn))
                raise
        return deleted

    async def purge_expired_threads(
        self,
        ttl_days: int = 7,
        now: datetime | None = None,
    ) -> int:
        """Delete threads expired by UTC datetime comparison (safe with legacy +08:00 rows)."""
        ts = _ensure_utc(now)
        cutoff_dt = ts - timedelta(days=ttl_days)

        async with self._write_lock:
            conn = self._require_conn()
            await conn.execute("BEGIN IMMEDIATE;")
            try:
                async with conn.execute(
                    "SELECT thread_id, expires_at, updated_at FROM assistant_threads;"
                ) as cursor:
                    rows = await cursor.fetchall()
                expired_ids: list[str] = []
                for row in rows:
                    try:
                        exp_dt = _parse_utc(str(row["expires_at"]))
                        upd_dt = _parse_utc(str(row["updated_at"]))
                    except ValueError:
                        expired_ids.append(str(row["thread_id"]))
                        continue
                    if exp_dt <= ts or upd_dt <= cutoff_dt:
                        expired_ids.append(str(row["thread_id"]))
                if expired_ids:
                    placeholders = ",".join("?" for _ in expired_ids)
                    await conn.execute(
                        f"DELETE FROM assistant_threads WHERE thread_id IN ({placeholders});",
                        tuple(expired_ids),
                    )
                    await self._delete_langgraph_rows(conn, expired_ids)
                await conn.execute("COMMIT;")
            except BaseException:
                await asyncio.shield(self._safe_rollback(conn))
                raise

            if expired_ids:
                await conn.execute("PRAGMA incremental_vacuum;")
        return len(expired_ids)
