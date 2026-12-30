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


def test_receipt_ticket_css_markers_and_print_support() -> None:
    css = (_WEB_DIR / "styles.css").read_text(encoding="utf-8")
    for marker in (
        ".receipt-paper",
        ".ticket-tear",
        ".receipt-stamp",
        ".receipt-barcode",
        "--font-mono",
        "@media print",
        "--border-subtle:",
    ):
        assert marker in css, f"Missing receipt/ticket CSS marker: {marker}"
    # Guard sticky WeChat banner: body must not set overflow-x: hidden
    body_block = re.search(r"body\.gp-body\s*\{([^}]*)\}", css, re.DOTALL)
    assert body_block is not None
    assert "overflow-x" not in body_block.group(1)


def test_expected_participants_dynamic_linkage_and_wechat_banner() -> None:
    form_js = (_WEB_DIR / "js" / "form.js").read_text(encoding="utf-8")
    api_js = (_WEB_DIR / "js" / "api.js").read_text(encoding="utf-8")
    index_html = (_WEB_DIR / "index.html").read_text(encoding="utf-8")

    # Dynamic expected_participants handling vs max_participants hard cap
    assert "session.expected_participants" in form_js
    assert "session.max_participants" in form_js
    assert "预计 " in form_js
    assert "已满 8 人" not in form_js
    assert "已满 8 人" not in api_js

    # Receipt ticket markup in form.js and result.js
    result_js = (_WEB_DIR / "js" / "result.js").read_text(encoding="utf-8")
    for src, label in ((form_js, "form.js"), (result_js, "result.js")):
        assert "receipt-paper" in src, f"Missing receipt-paper in {label}"
        assert "ticket-tear" in src, f"Missing ticket-tear in {label}"
        assert "receipt-stamp" in src, f"Missing receipt-stamp in {label}"
        assert "receipt-barcode" in src, f"Missing receipt-barcode in {label}"

    # WeChat bare-IP guidance copy
    assert "系统相机扫码" in index_html
    assert "系统浏览器打开" in index_html
    assert "btn-copy-link" in index_html


def test_quick_landmarks_include_fuzhou_and_major_cities() -> None:
    from app.services.lifecycle import get_quick_landmarks

    fz = get_quick_landmarks("福州市")
    assert len(fz) == 6
    fz_names = {item.name for item in fz}
    assert "东街口·三坊七巷(地铁站)" in fz_names
    assert "万象九宜城·宁化(地铁站)" in fz_names
    assert "东二环泰禾广场" in fz_names
    assert "师大仓山·上藤(地铁站)" in fz_names
    assert "大学城·上街(地铁站)" in fz_names
    assert "福州火车站(地铁站)" in fz_names
    for item in fz:
        assert 25.9 <= item.gcj02_lat <= 26.3
        assert 119.1 <= item.gcj02_lng <= 119.5

    for city in ("厦门", "南京", "武汉", "重庆", "西安", "苏州", "长沙"):
        presets = get_quick_landmarks(f"{city}市")
        assert len(presets) == 6, f"Expected 6 quick landmarks for {city}"


def test_h5_locate_button_is_user_triggered_and_uses_regeo() -> None:
    api_js = (_WEB_DIR / "js" / "api.js").read_text(encoding="utf-8")
    form_js = (_WEB_DIR / "js" / "form.js").read_text(encoding="utf-8")

    assert "/api/v1/geo/regeo" in api_js
    assert "reverseGeocode" in api_js
    assert "wgs84ToChinaCoords" in api_js
    assert "X-Share-Code" in api_js

    assert "定位当前位置" in form_js
    assert "reverseGeocode" in form_js
    assert "wgs84ToChinaCoords" in form_js
    assert "navigator.geolocation.getCurrentPosition" in form_js
    assert "locateBtn.addEventListener('click', runLocate)" in form_js
    assert re.search(r"(?<!function\s)\brunLocate\s*\(", form_js) is None
    assert "GCJ-02" not in form_js

