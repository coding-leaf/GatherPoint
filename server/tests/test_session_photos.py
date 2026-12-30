"""Offline tests for Slice C2: session-scoped shared cloud photo album.

Verifies organizer token auth, magic-byte validation, 2 MB single-file limit,
6-photo per-session cap, 2C2G global disk quota fuse (503 QUOTA_EXCEEDED),
instant 404 revocation on delete, 410 on expired sessions, and shared_photos
exposure on both organizer detail and public H5 views.
"""

from __future__ import annotations

import asyncio
import sqlite3
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any

import pytest
from fastapi.testclient import TestClient

from app.config import Settings
from app.main import create_app
from app.routers import photos as photos_router
from app.routers.photos import purge_expired_session_photos

# Minimal valid JPEG SOI + APP0 + EOI bytes recognized by detect_image_mime
_VALID_JPEG = b"\xff\xd8\xff\xe0\x00\x10JFIF\x00\x01\x01\x00\x00\x01\x00\x01\x00\x00\xff\xd9"
# Minimal valid PNG header recognized by detect_image_mime
_VALID_PNG = b"\x89PNG\r\n\x1a\n" + b"\x00" * 24


def _make_settings(tmp_path: Path, **overrides: Any) -> Settings:
    defaults: dict[str, Any] = dict(
        _env_file=None,
        amap_web_key="test-amap",
        qweather_api_host="test-qw.example.invalid",
        qweather_api_key="test-qw",
        llm_base_url="https://llm.example.invalid/v1",
        llm_api_key="",
        llm_model="deepseek-flash",
        public_base_url="https://127.0.0.1:8443",
        db_path=str(tmp_path / "gatherpoint.db"),
        checkpoint_db_path=str(tmp_path / "langgraph_checkpoints.db"),
        session_photo_dir=str(tmp_path / "session_photos"),
    )
    defaults.update(overrides)
    return Settings(**defaults)


def _create_session(client: TestClient) -> tuple[str, str, str]:
    target = (datetime.now(timezone.utc) + timedelta(hours=6)).isoformat()
    resp = client.post(
        "/api/v1/sessions",
        json={
            "title": "周末火锅局",
            "city": "杭州市",
            "target_time": target,
            "time_slot": "DINNER",
            "mode": "COMBO",
        },
    )
    assert resp.status_code == 201, resp.text
    body = resp.json()
    return (
        body["session"]["session_id"],
        body["session"]["share_code"],
        body["organizer_token"],
    )


def test_session_photo_upload_read_surface_and_revoke(tmp_path: Path) -> None:
    photo_dir = tmp_path / "session_photos"
    app = create_app(_make_settings(tmp_path, session_photo_dir=str(photo_dir)))
    with TestClient(app) as client:
        session_id, share_code, token = _create_session(client)

        # 1. Missing or wrong organizer token -> 401
        r_no_auth = client.post(
            f"/api/v1/sessions/{session_id}/photos",
            files={"image": ("group.jpg", _VALID_JPEG, "image/jpeg")},
        )
        assert r_no_auth.status_code == 401

        r_bad_auth = client.post(
            f"/api/v1/sessions/{session_id}/photos",
            headers={"X-Organizer-Token": "wrong-token"},
            files={"image": ("group.jpg", _VALID_JPEG, "image/jpeg")},
        )
        assert r_bad_auth.status_code == 401

        # 2. Fake image magic bytes -> 415
        r_fake = client.post(
            f"/api/v1/sessions/{session_id}/photos",
            headers={"X-Organizer-Token": token},
            files={"image": ("evil.jpg", b"<html>not an image</html>", "image/jpeg")},
        )
        assert r_fake.status_code == 415

        # 3. Valid JPEG upload -> 201 with relative token URL
        r_up = client.post(
            f"/api/v1/sessions/{session_id}/photos",
            headers={"X-Organizer-Token": token},
            files={"image": ("party.jpg", _VALID_JPEG, "image/jpeg")},
            data={"caption": "天街火锅干杯"},
        )
        assert r_up.status_code == 201, r_up.text
        item = r_up.json()
        assert item["photo_id"].startswith("ph_")
        assert item["url"].startswith("/api/v1/public/photos/")
        assert item["mime_type"] == "image/jpeg"
        assert item["size_bytes"] == len(_VALID_JPEG)
        assert item["caption"] == "天街火锅干杯"

        # Verify file actually persisted under photo_dir
        persisted_files = list(photo_dir.glob("*"))
        assert len(persisted_files) == 1

        # 4. Unauthenticated GET returns exact bytes + security headers
        r_get = client.get(item["url"])
        assert r_get.status_code == 200
        assert r_get.content == _VALID_JPEG
        assert r_get.headers["content-type"].startswith("image/jpeg")
        assert r_get.headers.get("x-content-type-options") == "nosniff"
        assert r_get.headers.get("content-disposition") == "inline"
        assert r_get.headers.get("cache-control") == "private, max-age=86400"

        # 5. Surfaced in both organizer session detail and public H5 view
        r_detail = client.get(
            f"/api/v1/sessions/{session_id}",
            headers={"X-Organizer-Token": token},
        )
        assert r_detail.status_code == 200
        detail_photos = r_detail.json()["shared_photos"]
        assert len(detail_photos) == 1
        assert detail_photos[0]["url"] == item["url"]

        r_public = client.get(f"/api/v1/public/sessions/{share_code}")
        assert r_public.status_code == 200
        public_photos = r_public.json()["shared_photos"]
        assert len(public_photos) == 1
        assert public_photos[0]["url"] == item["url"]
        assert public_photos[0]["caption"] == "天街火锅干杯"

        # 6. Delete guards & revocation: missing token -> 401, nonexistent photo_id -> 404, bad token -> 422
        assert client.delete(f"/api/v1/sessions/{session_id}/photos/{item['photo_id']}").status_code == 401
        assert (
            client.delete(
                f"/api/v1/sessions/{session_id}/photos/ph_nonexistent00000",
                headers={"X-Organizer-Token": token},
            ).status_code
            == 404
        )
        assert client.get("/api/v1/public/photos/short_bad_token").status_code == 422

        # Delete -> removes DB row + disk file -> instant 404 revocation
        r_del = client.delete(
            f"/api/v1/sessions/{session_id}/photos/{item['photo_id']}",
            headers={"X-Organizer-Token": token},
        )
        assert r_del.status_code == 200
        assert r_del.json() == {
            "deleted_photo_id": item["photo_id"],
            "remaining_count": 0,
        }
        assert list(photo_dir.glob("*")) == []
        assert client.get(item["url"]).status_code == 404


def test_session_photo_size_cap_per_session_cap_and_disk_quota_fuse(tmp_path: Path) -> None:
    # Configure tight caps to verify all three limits deterministically
    photo_dir = tmp_path / "session_photos"
    app = create_app(
        _make_settings(
            tmp_path,
            session_photo_dir=str(photo_dir),
            session_photo_max_bytes=1024,
            session_photo_max_per_session=6,
            session_photo_total_quota_bytes=500,
        )
    )
    with TestClient(app) as client:
        session_id, _, token = _create_session(client)

        # Oversize single file (> 1024 bytes) -> 413
        oversize = _VALID_JPEG + b"\x00" * 1200
        r_big = client.post(
            f"/api/v1/sessions/{session_id}/photos",
            headers={"X-Organizer-Token": token},
            files={"image": ("big.jpg", oversize, "image/jpeg")},
        )
        assert r_big.status_code == 413

        # Upload 6 small valid images (each 32 bytes -> 192 <= 500 total quota)
        for idx in range(6):
            r_ok = client.post(
                f"/api/v1/sessions/{session_id}/photos",
                headers={"X-Organizer-Token": token},
                files={"image": (f"p{idx}.png", _VALID_PNG, "image/png")},
            )
            assert r_ok.status_code == 201, r_ok.text

        # 7th photo in same session -> 422 per-session cap
        r_seventh = client.post(
            f"/api/v1/sessions/{session_id}/photos",
            headers={"X-Organizer-Token": token},
            files={"image": ("p7.png", _VALID_PNG, "image/png")},
        )
        assert r_seventh.status_code == 422

        # Second session tries to upload 400 bytes -> 192 + 400 > 500 -> 503 QUOTA_EXCEEDED
        session_id_2, _, token_2 = _create_session(client)
        payload_400 = _VALID_PNG + b"\x00" * (400 - len(_VALID_PNG))
        r_quota = client.post(
            f"/api/v1/sessions/{session_id_2}/photos",
            headers={"X-Organizer-Token": token_2},
            files={"image": ("q.png", payload_400, "image/png")},
        )
        assert r_quota.status_code == 503
        assert r_quota.json()["error"]["code"] == "STORAGE_QUOTA_EXCEEDED"
        # No orphan 7th file leaked to disk
        assert len(list(photo_dir.glob("*"))) == 6


def test_session_photo_returns_410_when_session_expired(tmp_path: Path) -> None:
    app = create_app(_make_settings(tmp_path))
    with TestClient(app) as client:
        session_id, _, token = _create_session(client)
        r_up = client.post(
            f"/api/v1/sessions/{session_id}/photos",
            headers={"X-Organizer-Token": token},
            files={"image": ("old.jpg", _VALID_JPEG, "image/jpeg")},
        )
        assert r_up.status_code == 201
        photo_url = r_up.json()["url"]

        # Expire the session in SQLite directly (> 7 days old)
        expired_iso = (datetime.now(timezone.utc) - timedelta(hours=1)).isoformat()

        async def _expire_session() -> None:
            async with app.state.db.immediate_transaction() as conn:
                await conn.execute(
                    "UPDATE party_sessions SET expires_at = ? WHERE session_id = ?;",
                    (expired_iso, session_id),
                )

        asyncio.run(_expire_session())

        r_expired = client.get(photo_url)
        assert r_expired.status_code == 410
        assert r_expired.json()["error"]["code"] == "SESSION_EXPIRED"


def test_upload_writes_disk_outside_write_lock_and_cleans_orphan_on_failure(
    tmp_path: Path,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    photo_dir = tmp_path / "session_photos"
    db_path = tmp_path / "gatherpoint.db"
    app = create_app(
        _make_settings(
            tmp_path,
            db_path=str(db_path),
            session_photo_dir=str(photo_dir),
            session_photo_max_bytes=1024,
            session_photo_max_per_session=2,
            session_photo_total_quota_bytes=500,
        )
    )
    real_write = photos_router._write_bytes_sync
    lock_states: list[bool] = []
    race_action: dict[str, str | None] = {"mode": None}

    def _spying_write(base_dir: Path, file_name: str, payload: bytes) -> None:
        # Must NOT hold SQLite Python write lock while performing disk I/O
        lock_states.append(app.state.db._write_lock.locked())
        real_write(base_dir, file_name, payload)

        mode = race_action["mode"]
        if mode in ("quota", "cap"):
            now_iso = datetime.now(timezone.utc).isoformat()
            con = sqlite3.connect(str(db_path), timeout=2.0)
            try:
                if mode == "quota":
                    # Concurrent upload consumes remaining global quota before Step 3 re-check
                    con.execute(
                        """
                        INSERT INTO session_photos (
                            photo_id, session_id, photo_token, file_name,
                            mime_type, size_bytes, caption, created_at
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?);
                        """,
                        ("ph_race_quota", race_action["session_id"], "tok_race_quota_" + "a" * 24, "ph_race_quota.png", "image/png", 490, None, now_iso),
                    )
                else:
                    # Concurrent uploads fill per-session cap (2) before Step 3 re-check
                    for i in range(2):
                        con.execute(
                            """
                            INSERT INTO session_photos (
                                photo_id, session_id, photo_token, file_name,
                                mime_type, size_bytes, caption, created_at
                            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?);
                            """,
                            (f"ph_race_cap_{i}", race_action["session_id"], f"tok_race_cap_{i}_" + "b" * 24, f"ph_race_cap_{i}.png", "image/png", 32, None, now_iso),
                        )
                con.commit()
            finally:
                con.close()

    monkeypatch.setattr(photos_router, "_write_bytes_sync", _spying_write)

    with TestClient(app) as client:
        session_id, _, token = _create_session(client)
        session_id_2, _, token_2 = _create_session(client)

        # 1. Happy path verifies disk write ran with _write_lock unlocked
        r_ok = client.post(
            f"/api/v1/sessions/{session_id}/photos",
            headers={"X-Organizer-Token": token},
            files={"image": ("ok.jpg", _VALID_JPEG, "image/jpeg")},
        )
        assert r_ok.status_code == 201, r_ok.text
        assert lock_states == [False]
        assert len(list(photo_dir.glob("*"))) == 1

        # 2. Race hits global quota (503) in Step 3 -> written file is unlinked, zero orphan
        race_action["mode"] = "quota"
        race_action["session_id"] = session_id_2
        r_quota = client.post(
            f"/api/v1/sessions/{session_id_2}/photos",
            headers={"X-Organizer-Token": token_2},
            files={"image": ("race_q.png", _VALID_PNG, "image/png")},
        )
        assert r_quota.status_code == 503
        assert r_quota.json()["error"]["code"] == "STORAGE_QUOTA_EXCEEDED"
        assert lock_states[-1] is False
        assert len(list(photo_dir.glob("*"))) == 1  # only the first committed photo

        # Remove synthetic row so next test starts clean
        async def _clear_race_rows() -> None:
            async with app.state.db.immediate_transaction() as conn:
                await conn.execute("DELETE FROM session_photos WHERE photo_id LIKE 'ph_race_%';")

        asyncio.run(_clear_race_rows())

        # 3. Race hits per-session cap (422) in Step 3 -> written file is unlinked, zero orphan
        race_action["mode"] = "cap"
        race_action["session_id"] = session_id_2
        r_cap = client.post(
            f"/api/v1/sessions/{session_id_2}/photos",
            headers={"X-Organizer-Token": token_2},
            files={"image": ("race_c.png", _VALID_PNG, "image/png")},
        )
        assert r_cap.status_code == 422
        assert len(list(photo_dir.glob("*"))) == 1

        asyncio.run(_clear_race_rows())

        # 4. DB INSERT failure inside Step 3 -> written file is unlinked, zero orphan
        race_action["mode"] = None

        async def _install_abort_trigger() -> None:
            async with app.state.db.immediate_transaction() as conn:
                await conn.execute(
                    """
                    CREATE TRIGGER trg_abort_photo_insert
                    BEFORE INSERT ON session_photos
                    BEGIN
                        SELECT RAISE(ABORT, 'simulated_db_insert_failure');
                    END;
                    """
                )

        asyncio.run(_install_abort_trigger())
        with pytest.raises(Exception, match="simulated_db_insert_failure"):
            client.post(
                f"/api/v1/sessions/{session_id_2}/photos",
                headers={"X-Organizer-Token": token_2},
                files={"image": ("boom.png", _VALID_PNG, "image/png")},
            )
        assert len(list(photo_dir.glob("*"))) == 1


def test_purge_expired_session_photos_frees_quota_and_sweeps_orphans(tmp_path: Path) -> None:
    photo_dir = tmp_path / "session_photos"
    app = create_app(
        _make_settings(
            tmp_path,
            session_photo_dir=str(photo_dir),
            session_photo_max_bytes=1024,
            session_photo_max_per_session=6,
            session_photo_total_quota_bytes=500,
        )
    )
    payload_200 = _VALID_PNG + b"\x00" * (200 - len(_VALID_PNG))
    payload_80 = _VALID_PNG + b"\x00" * (80 - len(_VALID_PNG))
    payload_400 = _VALID_PNG + b"\x00" * (400 - len(_VALID_PNG))

    with TestClient(app) as client:
        s_exp_utc, _, tok_exp_utc = _create_session(client)
        s_exp_bj, _, tok_exp_bj = _create_session(client)
        s_active, _, tok_active = _create_session(client)

        r1 = client.post(
            f"/api/v1/sessions/{s_exp_utc}/photos",
            headers={"X-Organizer-Token": tok_exp_utc},
            files={"image": ("e1.png", payload_200, "image/png")},
        )
        r2 = client.post(
            f"/api/v1/sessions/{s_exp_bj}/photos",
            headers={"X-Organizer-Token": tok_exp_bj},
            files={"image": ("e2.png", payload_200, "image/png")},
        )
        r3 = client.post(
            f"/api/v1/sessions/{s_active}/photos",
            headers={"X-Organizer-Token": tok_active},
            files={"image": ("a1.png", payload_80, "image/png")},
        )
        assert r1.status_code == 201 and r2.status_code == 201 and r3.status_code == 201

        # 480 + 50 > 500 -> blocked with 503 before GC
        r_blocked = client.post(
            f"/api/v1/sessions/{s_active}/photos",
            headers={"X-Organizer-Token": tok_active},
            files={"image": ("blocked.png", _VALID_PNG + b"\x00" * (50 - len(_VALID_PNG)), "image/png")},
        )
        assert r_blocked.status_code == 503
        assert r_blocked.json()["error"]["code"] == "STORAGE_QUOTA_EXCEEDED"

        # Place orphan file, dotfile, and subdirectory on disk
        orphan_file = photo_dir / "orphan_leftover.jpg"
        orphan_file.write_bytes(_VALID_JPEG)
        dot_file = photo_dir / ".keep"
        dot_file.write_bytes(b"keep")
        sub_dir = photo_dir / "subdir"
        sub_dir.mkdir()

        now_utc = datetime.now(timezone.utc)
        expired_utc_iso = (now_utc - timedelta(minutes=5)).isoformat()
        bj_tz = timezone(timedelta(hours=8))
        expired_bj_iso = (now_utc - timedelta(hours=2)).astimezone(bj_tz).isoformat()

        async def _expire_two_sessions() -> None:
            async with app.state.db.immediate_transaction() as conn:
                await conn.execute(
                    "UPDATE party_sessions SET expires_at = ? WHERE session_id = ?;",
                    (expired_utc_iso, s_exp_utc),
                )
                await conn.execute(
                    "UPDATE party_sessions SET expires_at = ? WHERE session_id = ?;",
                    (expired_bj_iso, s_exp_bj),
                )

        asyncio.run(_expire_two_sessions())

        purged = asyncio.run(purge_expired_session_photos(app.state.db, photo_dir, now=now_utc))
        assert purged == 3  # 2 expired DB rows + 1 orphan regular file

        # Expired files & orphan gone; dotfile, subdir, and active file preserved
        assert not orphan_file.exists()
        assert dot_file.exists()
        assert sub_dir.is_dir()
        remaining_regular = [
            p.name for p in photo_dir.iterdir() if p.is_file() and not p.name.startswith(".")
        ]
        assert len(remaining_regular) == 1

        # Expired URLs return 404 (row deleted), active photo still 200
        assert client.get(r1.json()["url"]).status_code == 404
        assert client.get(r2.json()["url"]).status_code == 404
        assert client.get(r3.json()["url"]).status_code == 200

        # Idempotent second run
        assert asyncio.run(purge_expired_session_photos(app.state.db, photo_dir, now=now_utc)) == 0

        # Quota freed: 80 + 400 = 480 <= 500 -> now succeeds!
        r_after = client.post(
            f"/api/v1/sessions/{s_active}/photos",
            headers={"X-Organizer-Token": tok_active},
            files={"image": ("after_gc.png", payload_400, "image/png")},
        )
        assert r_after.status_code == 201, r_after.text


def test_purge_does_not_delete_in_flight_upload_between_write_and_insert(
    tmp_path: Path,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    photo_dir = tmp_path / "session_photos"
    app = create_app(_make_settings(tmp_path, session_photo_dir=str(photo_dir)))
    real_check = photos_router._check_photo_quotas
    check_calls = 0
    gc_results: list[tuple[int, int]] = []

    with TestClient(app) as client:
        session_id, _, token = _create_session(client)
        photo_dir.mkdir(parents=True, exist_ok=True)
        orphan_file = photo_dir / "true_orphan.jpg"
        orphan_file.write_bytes(_VALID_JPEG)

        async def _spying_check(conn: Any, sid: str, size_bytes: int, settings: Settings) -> None:
            nonlocal check_calls
            check_calls += 1
            if check_calls == 2:
                # Runs AFTER Step 2 disk write and BEFORE Step 3 INSERT commits
                assert len(photos_router._IN_FLIGHT_PHOTO_FILES) == 1
                purged = await purge_expired_session_photos(app.state.db, photo_dir)
                gc_results.append((purged, len(photos_router._IN_FLIGHT_PHOTO_FILES)))
            await real_check(conn, sid, size_bytes, settings)

        monkeypatch.setattr(photos_router, "_check_photo_quotas", _spying_check)

        r_up = client.post(
            f"/api/v1/sessions/{session_id}/photos",
            headers={"X-Organizer-Token": token},
            files={"image": ("inflight.jpg", _VALID_JPEG, "image/jpeg")},
        )
        assert r_up.status_code == 201, r_up.text
        assert gc_results == [(1, 1)]  # only true_orphan.jpg removed; in-flight file protected
        assert not orphan_file.exists()
        assert photos_router._IN_FLIGHT_PHOTO_FILES == set()

        r_get = client.get(r_up.json()["url"])
        assert r_get.status_code == 200
        assert r_get.content == _VALID_JPEG


def test_get_photo_uses_file_response_and_returns_404_if_disk_file_missing(
    tmp_path: Path,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    photo_dir = tmp_path / "session_photos"
    app = create_app(_make_settings(tmp_path, session_photo_dir=str(photo_dir)))
    real_file_response = photos_router.FileResponse
    streamed_paths: list[Path] = []

    def _spying_file_response(*args: Any, **kwargs: Any) -> Any:
        p = kwargs.get("path") if "path" in kwargs else args[0]
        streamed_paths.append(Path(p))
        return real_file_response(*args, **kwargs)

    monkeypatch.setattr(photos_router, "FileResponse", _spying_file_response)

    with TestClient(app) as client:
        session_id, _, token = _create_session(client)
        r_up = client.post(
            f"/api/v1/sessions/{session_id}/photos",
            headers={"X-Organizer-Token": token},
            files={"image": ("stream.png", _VALID_PNG, "image/png")},
        )
        assert r_up.status_code == 201, r_up.text
        photo_url = r_up.json()["url"]

        r_ok = client.get(photo_url)
        assert r_ok.status_code == 200
        assert r_ok.content == _VALID_PNG
        assert r_ok.headers["content-type"] == "image/png"
        assert r_ok.headers["x-content-type-options"] == "nosniff"
        assert r_ok.headers["content-disposition"] == "inline"
        assert r_ok.headers["cache-control"] == "private, max-age=86400"
        assert len(streamed_paths) == 1
        assert streamed_paths[0].parent == photo_dir.resolve()

        # Simulate missing file on disk while DB row still exists -> 404
        streamed_paths[0].unlink()
        r_missing = client.get(photo_url)
        assert r_missing.status_code == 404
        assert r_missing.json()["error"]["code"] == "SESSION_NOT_FOUND"
