"""Offline tests for Slice 2A: Two-state companion H5 mount, tokens, and zero-jargon guards."""

from __future__ import annotations

import re
from pathlib import Path

from fastapi.testclient import TestClient

from app.config import Settings
from app.main import create_app

_REPO_ROOT = Path(__file__).resolve().parents[2]
_WEB_DIR = _REPO_ROOT / "web"
_HTTP_METHODS = frozenset({"get", "post", "put", "patch", "delete"})

_WARM_HEARTH_TOKENS = (
    "#F6F4EF",
    "#FFFFFF",
    "#C2410C",
    "#FEF3C7",
    "#92400E",
)

_FORBIDDEN_SUBSTRINGS = (
    "vote.js",
    "投票",
    "三态",
    "左滑",
    "GCJ-02",
    "Canvas",
    "Photo Picker",
    "ACTION_SEND",
    "LangGraph",
    "SQLite",
    "navigator.geolocation",
)


def _make_settings(tmp_path: Path) -> Settings:
    return Settings(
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
    )


def test_h5_entry_and_static_assets(tmp_path: Path) -> None:
    app = create_app(_make_settings(tmp_path))
    with TestClient(app) as client:
        for entry_path in ("/s/ABCDEF2345", "/join/ABCDEF2345"):
            resp = client.get(entry_path)
            assert resp.status_code == 200, f"Expected 200 for {entry_path}"
            assert resp.headers["content-type"].startswith("text/html")
            assert "no-cache" in resp.headers.get("cache-control", "").lower()

            html = resp.text
            assert "/static/styles.css" in html
            assert "/static/js/api.js" in html
            assert "/static/js/form.js" in html
            assert "/static/js/result.js" in html
            assert "vote.js" not in html

        for asset_path, expected_type_parts in (
            ("/static/styles.css", ("text/css",)),
            ("/static/js/api.js", ("javascript", "ecmascript")),
            ("/static/js/form.js", ("javascript", "ecmascript")),
            ("/static/js/result.js", ("javascript", "ecmascript")),
        ):
            asset_resp = client.get(asset_path)
            assert asset_resp.status_code == 200, f"Failed to fetch {asset_path}"
            assert asset_resp.text.strip(), f"Empty static asset: {asset_path}"
            content_type = asset_resp.headers.get("content-type", "").lower()
            assert any(part in content_type for part in expected_type_parts), (
                f"Unexpected Content-Type for {asset_path}: {content_type}"
            )

        vote_resp = client.get("/static/js/vote.js")
        assert vote_resp.status_code == 404


def test_h5_routes_excluded_from_openapi(tmp_path: Path) -> None:
    app = create_app(_make_settings(tmp_path))
    schema = app.openapi()
    paths = schema.get("paths", {})
    assert not any(
        p.startswith("/s/") or p.startswith("/join/") or p.startswith("/static")
        for p in paths
    )
    assert len(paths) == 28
    op_count = sum(
        1
        for path_item in paths.values()
        for method in path_item
        if method.lower() in _HTTP_METHODS
    )
    assert op_count == 31


def test_h5_api_js_parses_both_s_and_join_share_codes() -> None:
    api_js = (_WEB_DIR / "js" / "api.js").read_text(encoding="utf-8")
    match = re.search(r"path\.match\((/[^;]+/)\)", api_js)
    assert match is not None, "Missing share_code pathname regex in web/js/api.js"
    js_regex = match.group(1).strip("/")
    pattern = re.compile(js_regex)
    m_s = pattern.search("/s/ABCDEF2345")
    m_join = pattern.search("/join/WXYZ6789AB/")
    assert m_s is not None and m_s.group(1) == "ABCDEF2345"
    assert m_join is not None and m_join.group(1) == "WXYZ6789AB"


def test_styles_warm_hearth_tokens_and_accessibility() -> None:
    css = (_WEB_DIR / "styles.css").read_text(encoding="utf-8")
    css_upper = css.upper()
    for token in _WARM_HEARTH_TOKENS:
        assert token.upper() in css_upper, f"Missing Warm Hearth token: {token}"
    assert "tabular-nums" in css
    assert "prefers-reduced-motion" in css
    assert "48px" in css


def test_zero_jargon_and_no_typeahead_or_gps() -> None:
    input_typeahead_re = re.compile(
        r"addEventListener\s*\(\s*['\"]input['\"][^;{}]*\{[^{}]*searchLandmarks",
        re.DOTALL,
    )
    oninput_typeahead_re = re.compile(r"oninput\s*=[^\n]*searchLandmarks", re.IGNORECASE)

    for rel_path in ("index.html", "js/form.js", "js/result.js"):
        content = (_WEB_DIR / rel_path).read_text(encoding="utf-8")
        for forbidden in _FORBIDDEN_SUBSTRINGS:
            assert forbidden not in content, f"Forbidden token {forbidden!r} found in web/{rel_path}"
        assert not input_typeahead_re.search(content), (
            f"Typeahead input listener calling searchLandmarks found in web/{rel_path}"
        )
        assert not oninput_typeahead_re.search(content), (
            f"Inline oninput calling searchLandmarks found in web/{rel_path}"
        )


def test_two_state_contract_markers() -> None:
    form_js = (_WEB_DIR / "js" / "form.js").read_text(encoding="utf-8")
    result_js = (_WEB_DIR / "js" / "result.js").read_text(encoding="utf-8")

    # State 1: confirmation card after submit + edit re-entry
    assert "已提交给团长" in form_js
    assert "修改刚才的填写" in form_js

    # State 2: explicit COMPLETED read-only recap vs CONFIRMED check-in controls
    assert "CONFIRMED" in result_js
    assert "COMPLETED" in result_js
    assert "已结束" in result_js
    assert "upsertCheckin" in result_js
    assert "NOT_STARTED" in result_js
    assert "ON_THE_WAY" in result_js
    assert "ARRIVING_SOON" in result_js
    assert "ARRIVED" in result_js


def test_h5_result_js_renders_shared_photos_safely() -> None:
    result_js = (_WEB_DIR / "js" / "result.js").read_text(encoding="utf-8")
    assert "session.shared_photos" in result_js
    assert r"\/api\/v1\/public\/photos\/" in result_js
    assert "本场聚会合照" in result_js
    # Ensure shared album card appears before the COMPLETED early return so both states render it
    album_pos = result_js.index("buildSharedAlbumCard(session.shared_photos)")
    completed_pos = result_js.index("if (isCompleted)")
    assert album_pos < completed_pos, "Shared album must render in both CONFIRMED and COMPLETED states"
