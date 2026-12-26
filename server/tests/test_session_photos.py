"""Offline tests for Slice C2: session-scoped shared cloud photo album.

Verifies organizer token auth, magic-byte validation, 2 MB single-file limit,
6-photo per-session cap, 2C2G global disk quota fuse (503 QUOTA_EXCEEDED),
instant 404 revocation on delete, 410 on expired sessions, and shared_photos
exposure on both organizer detail and public H5 views.
"""

from __future__ import annotations

import asyncio
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any

from fastapi.testclient import TestClient

from app.config import Settings
from app.main import create_app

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
        assert "inline" in r_get.headers.get("content-disposition", "")
        assert "private" in r_get.headers.get("cache-control", "")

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
