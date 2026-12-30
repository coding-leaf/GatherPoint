# Research: Aliyun Timeout Forensics & Full Backend Audit

Date: 2026-12-30

## 1. Production Incident Forensics (`aliyun` `120.76.59.102`)
- Service: `gatherpoint.service` active (112MB / 450MB limit, 2C 1.7GiB RAM + 2GiB Swap with 936MiB used, co-hosted with `pulsehub`).
- Failed job: `job_3e35cbb0037049aa9c04` (`sess_9489e6152d42416e81e3314471882f1f`, `福州市`, `COMBO`, 3 participants).
  - `created_at`: `2026-12-30T12:42:26.361024Z` (20:42:26.361 CST)
  - `finished_at`: `2026-12-30T12:43:11.364704Z` (20:43:11.365 CST, **45.004s exact `_JOB_TIMEOUT_SECONDS`**)
  - `status`: `FAILED`, `progress_percent`: `75` (`AI_TAGGING`), error: `方案生成超时，请稍后重试`.
- Stage timings:
  - Stage 1 `CALC_HUB` + Stage 2 `FETCH_WEATHER_AND_POI`: `20:42:26.36` → `20:42:33.49` (7.1s). Fetched **112 unique POIs** (40 `DINING`, 39 `ENTERTAINMENT`, 33 `LIGHT_SOCIAL`).
  - Stage 3 `AI_TAGGING`: 112 POIs / 20 batch = **6 serial batches**. `20:42:45` and `20:42:58` logged `DeepSeek request failed error=ReadTimeout` (12s each); 1 batch succeeded (20 POIs `tag_source='LLM'`); batch 4 interrupted at 45s; 92 POIs left `tag_source=NULL`.

## 2. Multi-Slice Audit Summary (from 3 Read-Only Subagents)

### Slice 1 Scope (`plan-timeout-and-progress-ux`)
- `deepseek.py:101-116`: `_post_completion` missing `"thinking": {"type": "disabled"}` and `max_tokens`; `chat_json` whitespace retry doubles timeout (`2 × 12s`).
- `planner.py:86-91, 1558-1662`: 6–9 serial 20-POI batches, zero pre-filtering, 67% wasted on `ENTERTAINMENT`/`LIGHT_SOCIAL`, deferred `RULE_FALLBACK` never reached on 45s cancel.
- `planner.py:1458-1535`: `TRANSIT` calls both driving `measure_distance(type=1)` and serial `plan_transit`; no `(orig_gh6, mode)` dedupe; per-participant `set_commute_cache` txns.
- `planner.py:1032-1044`: `LIGHT_SOCIAL` rainy/clear cache key collision; weather blocks DINING/ENTERTAINMENT fetches.
- `planner.py:276-345, 409`: `start_generation_job` TOCTOU race; `load_plan_by_id` omits `constraints` causing `confirm` to freeze `¥120`.
- `database.py:425-438`: unshielded `ROLLBACK;` on cancel.
- `amap.py` / `qweather.py` / `main.py:240`: shared `httpx.AsyncClient(timeout=15.0)` overrides gateway connect/read timeouts.
- Android `PartyScreen.kt:2451-2481`: discrete jump `20→50→75` stalls visually; needs slow-then-fast fake progress bar in new `PartyGenerationProgress.kt`.

### Slice 2 Backlog (`server-sqlite-streaming-and-timeouts`)
- `database.py:380-438`: single shared `aiosqlite.Connection` with unlocked readers interleaving inside `BEGIN IMMEDIATE` transactions → split writer + RO pool.
- `graph.py:417-470`, `checkpoint.py:86-97`: dead `AsyncSqliteSaver` writes + autocommit amplification + missing `wal_autocheckpoint`/`journal_size_limit` caused 4.1MB WAL in 15m.
- `photos.py:180-231`: disk write inside SQLite `BEGIN IMMEDIATE` + zero expired-photo GC causing permanent 200MB quota lock.
- `travel.py:259, 268-401`, `holiday.py:64`, `database.py:255`: sequential 5–6 QWeather calls (75s+ vs Nginx 30s) + UTC/UTC+8 mismatch in `/health` and holiday date.
- `graph.py:636-672, 699-805, 1278-1300`, `assistant.py:555-583`: buffered fake streaming (TTFT), wasted 4th LLM call, missing SSE keepalive, early disconnect `image_semaphore` leak risk, vision 50s retry vs Nginx 45s.

### Slice 3 Backlog (`prod-2c2g-ops-and-polling-polish`)
- Live `gatherpoint.service` missing `--timeout-graceful-shutdown 12`, `--proxy-headers`, `--limit-concurrency 64`, `--no-access-log`; `AssistantService.close()` doesn't cancel live SSE tasks.
- Live `nginx/conf.d/gatherpoint.conf`: missing upstream `keepalive`, `/static/` proxied through Python, 4×10m `limit_req_zone` (40MB RAM).
- `amap.py` quota charged before validation/pacing; `SingleFlight` cancellation propagation; `qweather.py` cache key includes `city`; `travel.py` `/commute` cache key includes `prefer_mode`.
- `planner.py:652-662, 1733-1752`: unbounded city-wide `get_after_party_suggestions` + missing `NO_ALCOHOL`; `swap` remaining counter mismatch.
- Optional `Pillow` vision downscaling + EXIF stripping + `FileResponse` for photos + `ETag/304` polling + Pydantic `strip_whitespace` & IP-based rate limiting.
