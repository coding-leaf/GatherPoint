"""Standalone real-API connectivity & field-coverage probe for GatherPoint (Slice 1A).

Run from workspace root:
    server\\.venv\\Scripts\\python.exe server\\scripts\\probe_apis.py

Never prints any API key, token, or secret value.
"""

from __future__ import annotations

import asyncio
import base64
import json
import os
import struct
import sys
import time
import zlib
from datetime import date
from pathlib import Path
from typing import Any

import httpx

SERVER_DIR = Path(__file__).resolve().parents[1]
if str(SERVER_DIR) not in sys.path:
    sys.path.insert(0, str(SERVER_DIR))

from app.gateways.holiday import get_holiday_status  # noqa: E402

# Hangzhou West Lake & Wulin Square (GCJ-02)
WEST_LAKE_LAT, WEST_LAKE_LNG = 30.259244, 120.155070
WULIN_LAT, WULIN_LNG = 30.271250, 120.163580
AMAP_MIN_INTERVAL = 0.55  # Strictly <= 2.0 QPS


def _load_env_file(path: Path) -> dict[str, str]:
    values: dict[str, str] = {}
    if not path.is_file():
        return values
    for raw_line in path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        k, v = line.split("=", 1)
        k = k.strip()
        v = v.strip().strip('"').strip("'")
        values[k] = v
    return values


def _cfg(env_file: dict[str, str], name: str, default: str = "") -> str:
    return (os.environ.get(name) or env_file.get(name) or default).strip()


def _clean_host(host: str) -> str:
    h = host.strip()
    if h.startswith("https://"):
        h = h[len("https://") :]
    elif h.startswith("http://"):
        h = h[len("http://") :]
    return h.rstrip("/")


def _pct(count: int, total: int) -> str:
    if total <= 0:
        return "0/0"
    return f"{count}/{total} ({round(count * 100 / total)}%)"


def _print_result(status: str, label: str, http_status: Any = "-", latency_ms: int | None = None, detail: str = "") -> None:
    lat_str = f"{latency_ms}ms" if latency_ms is not None else "-"
    suffix = f" | {detail}" if detail else ""
    print(f"[{status:<4}] {label:<38} http={str(http_status):<4} lat={lat_str:<7}{suffix}")


def _build_in_memory_png(width: int = 128, height: int = 64) -> bytes:
    """Create a valid minimal RGB PNG purely in memory (zero external deps, zero disk IO)."""
    rows: list[bytes] = []
    for y in range(height):
        row = bytearray([0])  # Filter type 0 (None)
        for x in range(width):
            # Simple warm background with crisp dark horizontal bars mimicking a menu card.
            if (10 <= y <= 14 and 12 <= x <= 96) or (26 <= y <= 30 and 12 <= x <= 84) or (42 <= y <= 46 and 12 <= x <= 110):
                row.extend((40, 32, 28))
            elif 10 <= y <= 14 and 104 <= x <= 118:
                row.extend((194, 65, 12))
            else:
                row.extend((246, 244, 239))
        rows.append(bytes(row))
    raw_data = b"".join(rows)

    def _chunk(tag: bytes, data: bytes) -> bytes:
        crc = zlib.crc32(tag + data) & 0xFFFFFFFF
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", crc)

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)
    return b"\x89PNG\r\n\x1a\n" + _chunk(b"IHDR", ihdr) + _chunk(b"IDAT", zlib.compress(raw_data)) + _chunk(b"IEND", b"")


def _coverage_v5(pois: list[dict[str, Any]]) -> str:
    n = len(pois)
    rating = cost = photos = opentime = cpid = 0
    for poi in pois:
        biz = poi.get("business") if isinstance(poi.get("business"), dict) else {}
        ind = poi.get("indoor") if isinstance(poi.get("indoor"), dict) else {}
        if biz.get("rating"):
            rating += 1
        if biz.get("cost"):
            cost += 1
        if poi.get("photos"):
            photos += 1
        if biz.get("opentime_today") or biz.get("opentime_week"):
            opentime += 1
        if ind.get("cpid"):
            cpid += 1
    return (
        f"n={n} rating={_pct(rating, n)} cost={_pct(cost, n)} "
        f"photos={_pct(photos, n)} opentime={_pct(opentime, n)} cpid={_pct(cpid, n)}"
    )


def _coverage_v3(pois: list[dict[str, Any]]) -> str:
    n = len(pois)
    rating = cost = photos = cpid = 0
    for poi in pois:
        biz = poi.get("biz_ext") if isinstance(poi.get("biz_ext"), dict) else {}
        ind = poi.get("indoor_data") if isinstance(poi.get("indoor_data"), dict) else {}
        if biz.get("rating") not in (None, "", []):
            rating += 1
        if biz.get("cost") not in (None, "", []):
            cost += 1
        if poi.get("photos"):
            photos += 1
        if ind.get("cpid") not in (None, "", []):
            cpid += 1
    return f"n={n} rating={_pct(rating, n)} cost={_pct(cost, n)} photos={_pct(photos, n)} cpid={_pct(cpid, n)}"


async def _amap_get(client: httpx.AsyncClient, last_call: list[float], path: str, params: dict[str, str]) -> tuple[int, int, httpx.Response | None]:
    elapsed = time.monotonic() - last_call[0]
    if last_call[0] > 0 and elapsed < AMAP_MIN_INTERVAL:
        await asyncio.sleep(AMAP_MIN_INTERVAL - elapsed)
    t0 = time.monotonic()
    try:
        resp = await client.get(f"https://restapi.amap.com{path}", params=params)
        lat_ms = int((time.monotonic() - t0) * 1000)
        last_call[0] = time.monotonic()
        return resp.status_code, lat_ms, resp
    except httpx.HTTPError as exc:
        lat_ms = int((time.monotonic() - t0) * 1000)
        last_call[0] = time.monotonic()
        print(f"       error={type(exc).__name__}")
        return 0, lat_ms, None


async def probe_amap(client: httpx.AsyncClient, amap_key: str) -> None:
    print("\n=== 1. Amap Web Service (<= 2.0 QPS paced) ===")
    if not amap_key:
        _print_result("SKIP", "Amap all endpoints", detail="AMAP_WEB_KEY not set")
        return

    last_call = [0.0]

    # /v5/place/text
    st, lat, resp = await _amap_get(
        client, last_call, "/v5/place/text",
        {"key": amap_key, "keywords": "西湖 餐厅", "region": "杭州市", "city_limit": "true", "page_size": "10", "show_fields": "business,indoor,photos"},
    )
    if resp and st == 200 and str(resp.json().get("status")) == "1":
        _print_result("PASS", "amap /v5/place/text", st, lat, _coverage_v5(resp.json().get("pois") or []))
    else:
        info = resp.json().get("infocode") if resp and st == 200 else "http_err"
        _print_result("FAIL", "amap /v5/place/text", st, lat, f"infocode={info}")

    # /v3/place/text (comparison baseline)
    st, lat, resp = await _amap_get(
        client, last_call, "/v3/place/text",
        {"key": amap_key, "keywords": "西湖 餐厅", "city": "杭州市", "citylimit": "true", "offset": "10", "extensions": "all"},
    )
    if resp and st == 200 and str(resp.json().get("status")) == "1":
        _print_result("PASS", "amap /v3/place/text", st, lat, _coverage_v3(resp.json().get("pois") or []))
    else:
        info = resp.json().get("infocode") if resp and st == 200 else "http_err"
        _print_result("FAIL", "amap /v3/place/text", st, lat, f"infocode={info}")

    # /v5/place/around
    st, lat, resp = await _amap_get(
        client, last_call, "/v5/place/around",
        {"key": amap_key, "location": f"{WEST_LAKE_LNG:.6f},{WEST_LAKE_LAT:.6f}", "region": "杭州市", "types": "050100|050200", "radius": "1500", "page_size": "10", "show_fields": "business,indoor,photos"},
    )
    if resp and st == 200 and str(resp.json().get("status")) == "1":
        _print_result("PASS", "amap /v5/place/around", st, lat, _coverage_v5(resp.json().get("pois") or []))
    else:
        info = resp.json().get("infocode") if resp and st == 200 else "http_err"
        _print_result("FAIL", "amap /v5/place/around", st, lat, f"infocode={info}")

    # /v3/distance type=1 (driving) & type=3 (walking)
    for dtype, label in (("1", "drive"), ("3", "walk")):
        st, lat, resp = await _amap_get(
            client, last_call, "/v3/distance",
            {"key": amap_key, "origins": f"{WULIN_LNG:.6f},{WULIN_LAT:.6f}", "destination": f"{WEST_LAKE_LNG:.6f},{WEST_LAKE_LAT:.6f}", "type": dtype},
        )
        if resp and st == 200 and str(resp.json().get("status")) == "1":
            results = resp.json().get("results") or []
            detail = f"dist={results[0].get('distance')}m dur={results[0].get('duration')}s" if results else "empty"
            _print_result("PASS", f"amap /v3/distance type={dtype} ({label})", st, lat, detail)
        else:
            info = resp.json().get("infocode") if resp and st == 200 else "http_err"
            _print_result("FAIL", f"amap /v3/distance type={dtype} ({label})", st, lat, f"infocode={info}")

    # /v3/direction/transit/integrated
    st, lat, resp = await _amap_get(
        client, last_call, "/v3/direction/transit/integrated",
        {"key": amap_key, "origin": f"{WULIN_LNG:.6f},{WULIN_LAT:.6f}", "destination": f"{WEST_LAKE_LNG:.6f},{WEST_LAKE_LAT:.6f}", "city": "杭州市", "cityd": "杭州市"},
    )
    if resp and st == 200 and str(resp.json().get("status")) == "1":
        transits = (resp.json().get("route") or {}).get("transits") or []
        detail = f"routes={len(transits)} dur={transits[0].get('duration')}s" if transits else "routes=0"
        _print_result("PASS", "amap /v3/direction/transit", st, lat, detail)
    else:
        info = resp.json().get("infocode") if resp and st == 200 else "http_err"
        _print_result("FAIL", "amap /v3/direction/transit", st, lat, f"infocode={info}")

    # /v4/direction/bicycling
    st, lat, resp = await _amap_get(
        client, last_call, "/v4/direction/bicycling",
        {"key": amap_key, "origin": f"{WULIN_LNG:.6f},{WULIN_LAT:.6f}", "destination": f"{WEST_LAKE_LNG:.6f},{WEST_LAKE_LAT:.6f}"},
    )
    if resp and st == 200 and int(resp.json().get("errcode", -1)) == 0:
        paths = (resp.json().get("data") or {}).get("paths") or []
        detail = f"paths={len(paths)} dur={paths[0].get('duration')}s" if paths else "paths=0"
        _print_result("PASS", "amap /v4/direction/bicycling", st, lat, detail)
    else:
        err = resp.json().get("errcode") if resp and st == 200 else "http_err"
        _print_result("FAIL", "amap /v4/direction/bicycling", st, lat, f"errcode={err}")

    # /v3/staticmap (status + content-type + bytes only; never print URL with key)
    st, lat, resp = await _amap_get(
        client, last_call, "/v3/staticmap",
        {"key": amap_key, "location": f"{WEST_LAKE_LNG:.6f},{WEST_LAKE_LAT:.6f}", "zoom": "14", "size": "400*240"},
    )
    ctype = (resp.headers.get("content-type") or "") if resp else ""
    if resp and st == 200 and "image" in ctype.lower():
        _print_result("PASS", "amap /v3/staticmap", st, lat, f"ctype={ctype} bytes={len(resp.content)}")
    else:
        _print_result("FAIL", "amap /v3/staticmap", st, lat, f"ctype={ctype}")


async def probe_qweather(client: httpx.AsyncClient, qw_host: str, qw_key: str) -> None:
    print("\n=== 2. QWeather (dedicated host + shared bucket) ===")
    host = _clean_host(qw_host)
    if not host or not qw_key:
        _print_result("SKIP", "QWeather all endpoints", detail="QWEATHER_API_HOST or QWEATHER_API_KEY not set")
        return

    headers = {"X-QW-Api-Key": qw_key, "Accept-Encoding": "gzip"}
    loc = f"{WEST_LAKE_LNG:.2f},{WEST_LAKE_LAT:.2f}"
    checks: list[tuple[str, str, dict[str, str] | None]] = [
        ("qweather /v7/weather/now", "/v7/weather/now", {"location": loc}),
        ("qweather /v7/weather/24h", "/v7/weather/24h", {"location": loc}),
        ("qweather /v7/weather/72h", "/v7/weather/72h", {"location": loc}),
        ("qweather /v7/weather/7d", "/v7/weather/7d", {"location": loc}),
        ("qweather /v7/minutely/5m", "/v7/minutely/5m", {"location": loc}),
        ("qweather /v7/indices/1d", "/v7/indices/1d", {"location": loc, "type": "1,3,7,9"}),
        ("qweather /weatheralert/v1/current", f"/weatheralert/v1/current/{WEST_LAKE_LAT:.2f}/{WEST_LAKE_LNG:.2f}", None),
        ("qweather /v7/warning/now", "/v7/warning/now", {"location": loc}),
    ]
    for label, path, params in checks:
        t0 = time.monotonic()
        try:
            resp = await client.get(f"https://{host}{path}", params=params, headers=headers)
            lat_ms = int((time.monotonic() - t0) * 1000)
            body: dict[str, Any] = {}
            try:
                raw = resp.json()
                body = raw if isinstance(raw, dict) else {}
            except ValueError:
                pass
            if resp.status_code == 200 and ("code" not in body or str(body.get("code")) == "200"):
                keys = ",".join(sorted(body.keys())[:6])
                extra = f"keys=[{keys}]"
                if "now" in body and isinstance(body["now"], dict):
                    extra = f"temp={body['now'].get('temp')}C text={body['now'].get('text')}"
                elif "hourly" in body and isinstance(body["hourly"], list):
                    extra = f"hours={len(body['hourly'])}"
                elif "daily" in body and isinstance(body["daily"], list):
                    extra = f"daily={len(body['daily'])}"
                elif "minutely" in body and isinstance(body["minutely"], list):
                    extra = f"bars={len(body['minutely'])}"
                elif "alerts" in body and isinstance(body["alerts"], list):
                    extra = f"alerts={len(body['alerts'])}"
                elif "warning" in body and isinstance(body["warning"], list):
                    extra = f"warnings={len(body['warning'])}"
                _print_result("PASS", label, resp.status_code, lat_ms, extra)
            else:
                code = body.get("code") or (body.get("error") or {}).get("title") or "err"
                _print_result("FAIL", label, resp.status_code, lat_ms, f"code={code}")
        except httpx.HTTPError as exc:
            lat_ms = int((time.monotonic() - t0) * 1000)
            _print_result("FAIL", label, 0, lat_ms, f"error={type(exc).__name__}")


async def probe_deepseek(client: httpx.AsyncClient, base_url: str, api_key: str, model: str) -> None:
    print(f"\n=== 3. DeepSeek (model={model}) ===")
    if not api_key or not base_url:
        _print_result("SKIP", "DeepSeek text & vision", detail="LLM_API_KEY or LLM_BASE_URL not set")
        return

    endpoint = f"{base_url.rstrip('/')}/chat/completions"
    headers = {"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"}

    # Text JSON probe
    t0 = time.monotonic()
    try:
        resp = await client.post(
            endpoint,
            headers=headers,
            json={
                "model": model,
                "messages": [
                    {"role": "system", "content": "Return strict JSON only."},
                    {"role": "user", "content": 'Return {"ok": true, "city": "杭州"}.'},
                ],
                "temperature": 0.0,
                "response_format": {"type": "json_object"},
            },
            timeout=20.0,
        )
        lat_ms = int((time.monotonic() - t0) * 1000)
        if resp.status_code == 200:
            content = ((resp.json().get("choices") or [{}])[0].get("message") or {}).get("content") or ""
            stripped = content.strip()
            try:
                parsed = json.loads(stripped)
                _print_result("PASS", "deepseek text JSON", resp.status_code, lat_ms, f"parsed_keys={list(parsed.keys())}")
            except ValueError:
                _print_result("FAIL", "deepseek text JSON", resp.status_code, lat_ms, f"non_json_len={len(stripped)}")
        else:
            _print_result("FAIL", "deepseek text JSON", resp.status_code, lat_ms, "http_err")
    except httpx.HTTPError as exc:
        lat_ms = int((time.monotonic() - t0) * 1000)
        _print_result("FAIL", "deepseek text JSON", 0, lat_ms, f"error={type(exc).__name__}")

    # Native vision image probe (pure in-memory PNG, zero disk writes)
    b64: str | None = None
    data_url: str | None = None
    try:
        png_bytes = _build_in_memory_png()
        b64 = base64.b64encode(png_bytes).decode("ascii")
        data_url = f"data:image/png;base64,{b64}"
        t0 = time.monotonic()
        resp = await client.post(
            endpoint,
            headers=headers,
            json={
                "model": model,
                "messages": [
                    {"role": "system", "content": "Return strict JSON only."},
                    {
                        "role": "user",
                        "content": [
                            {"type": "text", "text": 'Describe the image briefly in JSON {"accepted": true, "bars": <int>, "summary": "<short>"}.'},
                            {"type": "image_url", "image_url": {"url": data_url}},
                        ],
                    },
                ],
                "temperature": 0.0,
                "response_format": {"type": "json_object"},
            },
            timeout=25.0,
        )
        lat_ms = int((time.monotonic() - t0) * 1000)
        if resp.status_code == 200:
            content = ((resp.json().get("choices") or [{}])[0].get("message") or {}).get("content") or ""
            stripped = content.strip()
            try:
                parsed = json.loads(stripped)
                _print_result("PASS", "deepseek native vision JSON", resp.status_code, lat_ms, f"parsed_keys={list(parsed.keys())}")
            except ValueError:
                _print_result("PASS" if stripped else "FAIL", "deepseek native vision", resp.status_code, lat_ms, f"text_len={len(stripped)}")
        else:
            err_msg = ""
            try:
                err_obj = resp.json().get("error") or {}
                err_msg = str(err_obj.get("type") or err_obj.get("code") or "")
            except ValueError:
                pass
            _print_result("FAIL", "deepseek native vision", resp.status_code, lat_ms, f"err={err_msg or 'http_err'}")
    except httpx.HTTPError as exc:
        _print_result("FAIL", "deepseek native vision", 0, None, f"error={type(exc).__name__}")
    finally:
        b64 = None
        data_url = None


def probe_holiday() -> None:
    print("\n=== 4. Local chinesecalendar (0 external quota) ===")
    for target in (date.today(), date(2026, 1, 1), date(2026, 2, 17), date(2026, 10, 1)):
        info, deg = get_holiday_status(target)
        if info and not deg:
            _print_result(
                "PASS",
                f"holiday {target.isoformat()}",
                "LOC",
                0,
                f"{info['weekday_label']} workday={info['is_workday']} holiday={info['is_holiday']} badge={info['badge_text']}",
            )
        else:
            _print_result("FAIL", f"holiday {target.isoformat()}", "LOC", 0, f"degradations={deg}")


async def main() -> None:
    env_file = _load_env_file(SERVER_DIR / ".env")
    amap_key = _cfg(env_file, "AMAP_WEB_KEY")
    qw_host = _cfg(env_file, "QWEATHER_API_HOST")
    qw_key = _cfg(env_file, "QWEATHER_API_KEY")
    llm_base = _cfg(env_file, "LLM_BASE_URL", "https://api.deepseek.com/v1")
    llm_key = _cfg(env_file, "LLM_API_KEY")
    llm_model = _cfg(env_file, "LLM_MODEL", "deepseek-flash")

    print("GatherPoint Slice 1A Real-API Probe (keys masked)")
    print(f"env_loaded={(SERVER_DIR / '.env').is_file()} amap={'YES' if amap_key else 'NO'} qweather={'YES' if (qw_host and qw_key) else 'NO'} llm={'YES' if llm_key else 'NO'} model={llm_model}")

    async with httpx.AsyncClient(timeout=httpx.Timeout(15.0, connect=6.0)) as client:
        await probe_amap(client, amap_key)
        await probe_qweather(client, qw_host, qw_key)
        await probe_deepseek(client, llm_base, llm_key, llm_model)
    probe_holiday()


if __name__ == "__main__":
    asyncio.run(main())
