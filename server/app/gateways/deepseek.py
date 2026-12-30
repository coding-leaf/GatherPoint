"""OpenAI-compatible DeepSeek gateway (deepseek-flash text + transient in-memory vision)."""

from __future__ import annotations

import base64
import json
import logging
import re
import time
from collections.abc import AsyncIterator
from dataclasses import dataclass, field
from typing import Any, Literal

import httpx

from app.config import Settings
from app.db.database import Database

logger = logging.getLogger(__name__)

_ALLOWED_IMAGE_MIMES = frozenset({"image/jpeg", "image/png", "image/webp"})
_CODE_FENCE_RE = re.compile(r"```(?:json)?\s*([\s\S]*?)\s*```", re.IGNORECASE)
_DEFAULT_MAX_TOKENS = 8192
_MIN_REMAINING_BUDGET_SECONDS = 0.2


def _build_remaining_timeout(remaining: float, max_read: float) -> httpx.Timeout:
    """Build an explicit httpx.Timeout capped by remaining end-to-end budget."""
    safe_rem = max(0.05, remaining)
    return httpx.Timeout(
        read=min(safe_rem, max(0.05, max_read)),
        connect=min(5.0, safe_rem),
        write=min(10.0, safe_rem),
        pool=min(5.0, safe_rem),
    )


def _extract_usage_counts(usage: Any) -> tuple[Any, Any, Any]:
    if not isinstance(usage, dict):
        return None, None, None
    return (
        usage.get("prompt_tokens"),
        usage.get("completion_tokens"),
        usage.get("total_tokens"),
    )


@dataclass(frozen=True, slots=True)
class DeepSeekStreamEvent:
    """Typed streaming event yielded by ``DeepSeekGateway.stream_chat_with_tools``."""

    type: Literal["text_delta", "tool_calls_complete", "done", "error"]
    text: str = ""
    tool_calls: list[dict[str, Any]] = field(default_factory=list)
    finish_reason: str | None = None
    usage: dict[str, Any] | None = None
    error: str | None = None


def extract_json_object(raw_text: str) -> dict[str, Any] | None:
    """Parse a JSON object from LLM text, handling markdown fences cleanly."""
    if not isinstance(raw_text, str):
        return None
    stripped = raw_text.strip()
    if not stripped:
        return None

    candidates = [stripped]
    fence_match = _CODE_FENCE_RE.search(stripped)
    if fence_match:
        candidates.insert(0, fence_match.group(1).strip())

    start = stripped.find("{")
    end = stripped.rfind("}")
    if start != -1 and end > start:
        candidates.append(stripped[start : end + 1].strip())

    for candidate in candidates:
        if not candidate:
            continue
        try:
            parsed = json.loads(candidate)
            if isinstance(parsed, dict):
                return parsed
        except ValueError:
            continue
    return None


class DeepSeekGateway:
    """Async DeepSeek client with whitespace-only defense, daily soft caps, and zero disk IO."""

    def __init__(
        self,
        settings: Settings,
        db: Database,
        client: httpx.AsyncClient | None = None,
    ) -> None:
        self.settings = settings
        self.db = db
        self._owns_client = client is None
        self._client: httpx.AsyncClient | None = client

    def _get_client(self) -> httpx.AsyncClient:
        if self._client is None:
            self._client = httpx.AsyncClient(timeout=httpx.Timeout(30.0, connect=5.0))
        return self._client

    async def close(self) -> None:
        if self._owns_client and self._client is not None:
            await self._client.aclose()
            self._client = None

    @property
    def is_configured(self) -> bool:
        return bool(self.settings.llm_api_key.strip() and self.settings.llm_base_url.strip())

    def _endpoint_url(self) -> str:
        return f"{self.settings.llm_base_url.rstrip('/')}/chat/completions"

    def _headers(self) -> dict[str, str]:
        return {
            "Authorization": f"Bearer {self.settings.llm_api_key}",
            "Content-Type": "application/json",
        }

    async def _post_completion(
        self,
        messages: list[dict[str, Any]],
        timeout: float | httpx.Timeout,
        temperature: float = 0.1,
        max_tokens: int = _DEFAULT_MAX_TOKENS,
    ) -> str | None:
        payload = {
            "model": self.settings.llm_model,
            "messages": messages,
            "temperature": temperature,
            "max_tokens": max_tokens,
            "thinking": {"type": "disabled"},
            "response_format": {"type": "json_object"},
        }
        req_timeout = (
            timeout
            if isinstance(timeout, httpx.Timeout)
            else _build_remaining_timeout(float(timeout), float(timeout))
        )
        t0 = time.monotonic()
        try:
            resp = await self._get_client().post(
                self._endpoint_url(),
                json=payload,
                headers=self._headers(),
                timeout=req_timeout,
            )
        except httpx.ReadTimeout as exc:
            elapsed_ms = max(0, int(round((time.monotonic() - t0) * 1000)))
            logger.warning(
                "DeepSeek request read_timeout elapsed_ms=%d max_tokens=%d reason=read_timeout error=%s",
                elapsed_ms,
                max_tokens,
                type(exc).__name__,
            )
            return None
        except httpx.HTTPError as exc:
            elapsed_ms = max(0, int(round((time.monotonic() - t0) * 1000)))
            logger.warning(
                "DeepSeek request failed elapsed_ms=%d max_tokens=%d reason=http_error error=%s",
                elapsed_ms,
                max_tokens,
                type(exc).__name__,
            )
            return None

        elapsed_ms = max(0, int(round((time.monotonic() - t0) * 1000)))
        if resp.status_code != 200:
            logger.warning(
                "DeepSeek HTTP error status=%d elapsed_ms=%d max_tokens=%d reason=http_status",
                resp.status_code,
                elapsed_ms,
                max_tokens,
            )
            return None

        try:
            data = resp.json()
        except ValueError:
            logger.warning(
                "DeepSeek returned invalid JSON envelope elapsed_ms=%d max_tokens=%d reason=invalid_envelope",
                elapsed_ms,
                max_tokens,
            )
            return None

        if not isinstance(data, dict):
            return None
        prompt_tokens, completion_tokens, total_tokens = _extract_usage_counts(data.get("usage"))
        choices = data.get("choices")
        if not isinstance(choices, list) or not choices:
            logger.warning(
                "DeepSeek returned empty choices elapsed_ms=%d max_tokens=%d prompt_tokens=%s completion_tokens=%s total_tokens=%s reason=empty_choices",
                elapsed_ms,
                max_tokens,
                prompt_tokens,
                completion_tokens,
                total_tokens,
            )
            return None
        first = choices[0]
        if not isinstance(first, dict):
            return None
        raw_fr = first.get("finish_reason")
        finish_reason = str(raw_fr) if isinstance(raw_fr, str) and raw_fr else None
        if finish_reason == "length":
            logger.warning(
                "DeepSeek output truncated finish_reason=length elapsed_ms=%d max_tokens=%d prompt_tokens=%s completion_tokens=%s total_tokens=%s reason=truncated",
                elapsed_ms,
                max_tokens,
                prompt_tokens,
                completion_tokens,
                total_tokens,
            )
            return None
        message = first.get("message")
        if not isinstance(message, dict):
            return None
        content = message.get("content")
        if not isinstance(content, str):
            return None
        # DeepSeek whitespace-only (e.g., U+0020) defense.
        if not content.strip():
            logger.warning(
                "DeepSeek returned empty/whitespace-only content elapsed_ms=%d finish_reason=%s max_tokens=%d prompt_tokens=%s completion_tokens=%s total_tokens=%s reason=empty_whitespace",
                elapsed_ms,
                finish_reason,
                max_tokens,
                prompt_tokens,
                completion_tokens,
                total_tokens,
            )
            return ""
        logger.info(
            "DeepSeek completion ok elapsed_ms=%d finish_reason=%s max_tokens=%d prompt_tokens=%s completion_tokens=%s total_tokens=%s",
            elapsed_ms,
            finish_reason,
            max_tokens,
            prompt_tokens,
            completion_tokens,
            total_tokens,
        )
        return content

    async def chat_json(
        self,
        system_prompt: str,
        user_prompt: str,
        timeout: float = 12.0,
        temperature: float = 0.1,
        max_tokens: int = _DEFAULT_MAX_TOKENS,
    ) -> dict[str, Any] | None:
        """Send a JSON-mode chat prompt and return parsed dict or None on any failure."""
        if not self.is_configured:
            return None

        daily_limit = max(1, int(self.settings.llm_chat_daily_limit))
        quota = await self.db.check_and_increment_quota(
            provider="llm",
            quota_bucket="chat",
            daily_limit=daily_limit,
            monthly_limit=daily_limit * 31,
        )
        if not quota.allowed:
            logger.info("DeepSeek chat daily soft limit reached")
            return None

        messages: list[dict[str, Any]] = [
            {"role": "system", "content": system_prompt},
            {"role": "user", "content": user_prompt},
        ]

        deadline = time.monotonic() + max(0.0, float(timeout))
        # Retry at most once specifically when DeepSeek outputs empty/whitespace-only content,
        # sharing a single end-to-end deadline across attempts.
        for attempt in range(2):
            remaining = deadline - time.monotonic()
            if remaining <= _MIN_REMAINING_BUDGET_SECONDS:
                logger.warning(
                    "DeepSeek chat_json budget exhausted before attempt=%d remaining=%.2fs total_timeout=%.2fs reason=budget_exhausted",
                    attempt + 1,
                    remaining,
                    timeout,
                )
                return None
            req_timeout = _build_remaining_timeout(remaining, float(timeout))
            raw = await self._post_completion(
                messages,
                timeout=req_timeout,
                temperature=temperature,
                max_tokens=max_tokens,
            )
            if raw is None:
                return None
            if raw == "":
                if attempt == 0:
                    continue
                return None
            parsed = extract_json_object(raw)
            if parsed is not None:
                return parsed
            logger.warning(
                "DeepSeek chat_json returned unparseable JSON max_tokens=%d reason=json_parse_failed",
                max_tokens,
            )
            return None
        return None

    async def chat_vision_json(
        self,
        system_prompt: str,
        user_prompt: str,
        image_bytes: bytes | bytearray,
        mime_type: str,
        timeout: float = 25.0,
        temperature: float = 0.1,
        max_tokens: int = _DEFAULT_MAX_TOKENS,
    ) -> dict[str, Any] | None:
        """Send a transient in-memory image + prompt to native-vision deepseek-flash.

        Image bytes and base64 strings stay strictly in memory and are cleared in finally.
        """
        if not self.is_configured:
            return None
        clean_mime = mime_type.strip().lower()
        if clean_mime not in _ALLOWED_IMAGE_MIMES or not image_bytes:
            return None

        daily_limit = max(1, int(self.settings.llm_vision_daily_limit))
        quota = await self.db.check_and_increment_quota(
            provider="llm",
            quota_bucket="vision",
            daily_limit=daily_limit,
            monthly_limit=daily_limit * 31,
        )
        if not quota.allowed:
            logger.info("DeepSeek vision daily soft limit reached")
            return None

        b64: str | None = None
        data_url: str | None = None
        messages: list[dict[str, Any]] | None = None
        try:
            b64 = base64.b64encode(bytes(image_bytes)).decode("ascii")
            data_url = f"data:{clean_mime};base64,{b64}"
            messages = [
                {"role": "system", "content": system_prompt},
                {
                    "role": "user",
                    "content": [
                        {"type": "text", "text": user_prompt},
                        {"type": "image_url", "image_url": {"url": data_url}},
                    ],
                },
            ]
            deadline = time.monotonic() + max(0.0, float(timeout))
            for attempt in range(2):
                remaining = deadline - time.monotonic()
                if remaining <= _MIN_REMAINING_BUDGET_SECONDS:
                    logger.warning(
                        "DeepSeek chat_vision_json budget exhausted before attempt=%d remaining=%.2fs total_timeout=%.2fs reason=budget_exhausted",
                        attempt + 1,
                        remaining,
                        timeout,
                    )
                    return None
                req_timeout = _build_remaining_timeout(remaining, float(timeout))
                raw = await self._post_completion(
                    messages,
                    timeout=req_timeout,
                    temperature=temperature,
                    max_tokens=max_tokens,
                )
                if raw is None:
                    return None
                if raw == "":
                    if attempt == 0:
                        continue
                    return None
                parsed = extract_json_object(raw)
                if parsed is None:
                    logger.warning(
                        "DeepSeek chat_vision_json returned unparseable JSON max_tokens=%d reason=json_parse_failed",
                        max_tokens,
                    )
                return parsed
            return None
        finally:
            b64 = None
            data_url = None
            messages = None

    async def stream_chat_with_tools(
        self,
        messages: list[dict[str, Any]],
        tools: list[dict[str, Any]],
        *,
        has_image: bool = False,
        timeout: float = 25.0,
        temperature: float = 0.2,
        max_tokens: int = _DEFAULT_MAX_TOKENS,
        tool_choice: str | dict[str, Any] | None = None,
    ) -> AsyncIterator[DeepSeekStreamEvent]:
        """True SSE streaming chat with OpenAI-compatible parallel tool calling.

        - Uses ``llm:vision`` quota bucket when ``has_image=True``, else ``llm:chat``.
        - Sends ``stream=True``, ``thinking={"type": "disabled"}``,
          ``stream_options={"include_usage": True}``, and ``max_tokens``.
        - Assembles ``delta.tool_calls`` chunks by ``index``.
        - Defends against DeepSeek empty/whitespace-only (``U+0020``) completions
          by holding leading whitespace and retrying at most once if no content or
          tool call was emitted.
        """
        if not self.is_configured:
            yield DeepSeekStreamEvent(type="error", error="not_configured")
            return

        bucket = "vision" if has_image else "chat"
        daily_limit = max(
            1,
            int(self.settings.llm_vision_daily_limit if has_image else self.settings.llm_chat_daily_limit),
        )
        quota = await self.db.check_and_increment_quota(
            provider="llm",
            quota_bucket=bucket,
            daily_limit=daily_limit,
            monthly_limit=daily_limit * 31,
        )
        if not quota.allowed:
            logger.info("DeepSeek %s daily soft limit reached", bucket)
            yield DeepSeekStreamEvent(type="error", error="quota_exceeded")
            return

        payload: dict[str, Any] = {
            "model": self.settings.llm_model,
            "messages": messages,
            "temperature": temperature,
            "max_tokens": max_tokens,
            "stream": True,
            "stream_options": {"include_usage": True},
            "thinking": {"type": "disabled"},
        }
        if tools:
            payload["tools"] = tools
        if tool_choice is not None:
            payload["tool_choice"] = tool_choice

        deadline = time.monotonic() + max(0.0, float(timeout))
        for attempt in range(2):
            remaining = deadline - time.monotonic()
            if remaining <= _MIN_REMAINING_BUDGET_SECONDS:
                logger.warning(
                    "DeepSeek stream budget exhausted before attempt=%d remaining=%.2fs total_timeout=%.2fs reason=budget_exhausted",
                    attempt + 1,
                    remaining,
                    timeout,
                )
                yield DeepSeekStreamEvent(type="error", error="timeout_budget_exhausted")
                return
            req_timeout = _build_remaining_timeout(remaining, float(timeout))
            tool_calls_by_index: dict[int, dict[str, Any]] = {}
            pending_ws: list[str] = []
            non_ws_seen = False
            saw_done_sentinel = False
            finish_reason: str | None = None
            usage: dict[str, Any] | None = None
            t0 = time.monotonic()

            try:
                async with self._get_client().stream(
                    "POST",
                    self._endpoint_url(),
                    json=payload,
                    headers=self._headers(),
                    timeout=req_timeout,
                ) as resp:
                    if resp.status_code != 200:
                        elapsed_ms = max(0, int(round((time.monotonic() - t0) * 1000)))
                        logger.warning(
                            "DeepSeek stream HTTP error status=%d elapsed_ms=%d max_tokens=%d reason=http_status",
                            resp.status_code,
                            elapsed_ms,
                            max_tokens,
                        )
                        yield DeepSeekStreamEvent(type="error", error=f"http_{resp.status_code}")
                        return

                    async for raw_line in resp.aiter_lines():
                        line = raw_line.strip()
                        if not line or not line.startswith("data:"):
                            continue
                        data_str = line[5:].strip()
                        if data_str == "[DONE]":
                            saw_done_sentinel = True
                            break
                        try:
                            chunk = json.loads(data_str)
                        except ValueError:
                            continue
                        if not isinstance(chunk, dict):
                            continue

                        chunk_usage = chunk.get("usage")
                        if isinstance(chunk_usage, dict):
                            usage = chunk_usage

                        choices = chunk.get("choices")
                        if not isinstance(choices, list) or not choices:
                            continue
                        first = choices[0]
                        if not isinstance(first, dict):
                            continue

                        fr = first.get("finish_reason")
                        if isinstance(fr, str) and fr:
                            finish_reason = fr

                        delta = first.get("delta")
                        if not isinstance(delta, dict):
                            continue

                        content = delta.get("content")
                        if isinstance(content, str) and content:
                            if non_ws_seen:
                                yield DeepSeekStreamEvent(type="text_delta", text=content)
                            elif content.strip():
                                non_ws_seen = True
                                if pending_ws:
                                    merged = "".join(pending_ws) + content
                                    pending_ws.clear()
                                    yield DeepSeekStreamEvent(type="text_delta", text=merged)
                                else:
                                    yield DeepSeekStreamEvent(type="text_delta", text=content)
                            else:
                                pending_ws.append(content)

                        tc_deltas = delta.get("tool_calls")
                        if isinstance(tc_deltas, list):
                            for tc in tc_deltas:
                                if not isinstance(tc, dict):
                                    continue
                                raw_idx = tc.get("index", 0)
                                try:
                                    idx = int(raw_idx)
                                except (TypeError, ValueError):
                                    idx = 0
                                entry = tool_calls_by_index.get(idx)
                                if entry is None:
                                    entry = {
                                        "id": "",
                                        "type": "function",
                                        "function": {"name": "", "arguments": ""},
                                    }
                                    tool_calls_by_index[idx] = entry
                                tc_id = tc.get("id")
                                if isinstance(tc_id, str) and tc_id:
                                    entry["id"] = tc_id
                                tc_type = tc.get("type")
                                if isinstance(tc_type, str) and tc_type:
                                    entry["type"] = tc_type
                                fn = tc.get("function")
                                if isinstance(fn, dict):
                                    fn_name = fn.get("name")
                                    if isinstance(fn_name, str) and fn_name:
                                        entry["function"]["name"] += fn_name
                                    fn_args = fn.get("arguments")
                                    if isinstance(fn_args, str) and fn_args:
                                        entry["function"]["arguments"] += fn_args
            except httpx.ReadTimeout as exc:
                elapsed_ms = max(0, int(round((time.monotonic() - t0) * 1000)))
                prompt_tokens, completion_tokens, total_tokens = _extract_usage_counts(usage)
                logger.warning(
                    "DeepSeek stream read_timeout elapsed_ms=%d finish_reason=%s max_tokens=%d prompt_tokens=%s completion_tokens=%s total_tokens=%s reason=read_timeout error=%s",
                    elapsed_ms,
                    finish_reason,
                    max_tokens,
                    prompt_tokens,
                    completion_tokens,
                    total_tokens,
                    type(exc).__name__,
                )
                yield DeepSeekStreamEvent(type="error", error=type(exc).__name__)
                return
            except httpx.HTTPError as exc:
                elapsed_ms = max(0, int(round((time.monotonic() - t0) * 1000)))
                prompt_tokens, completion_tokens, total_tokens = _extract_usage_counts(usage)
                logger.warning(
                    "DeepSeek stream failed elapsed_ms=%d finish_reason=%s max_tokens=%d prompt_tokens=%s completion_tokens=%s total_tokens=%s reason=http_error error=%s",
                    elapsed_ms,
                    finish_reason,
                    max_tokens,
                    prompt_tokens,
                    completion_tokens,
                    total_tokens,
                    type(exc).__name__,
                )
                yield DeepSeekStreamEvent(type="error", error=type(exc).__name__)
                return

            elapsed_ms = max(0, int(round((time.monotonic() - t0) * 1000)))
            prompt_tokens, completion_tokens, total_tokens = _extract_usage_counts(usage)

            if tool_calls_by_index:
                if not saw_done_sentinel and finish_reason is None:
                    logger.warning(
                        "DeepSeek stream ended mid-tool-call without completion elapsed_ms=%d max_tokens=%d prompt_tokens=%s completion_tokens=%s total_tokens=%s tool_calls=%d reason=incomplete_stream",
                        elapsed_ms,
                        max_tokens,
                        prompt_tokens,
                        completion_tokens,
                        total_tokens,
                        len(tool_calls_by_index),
                    )
                    yield DeepSeekStreamEvent(
                        type="error",
                        error="incomplete_stream",
                        finish_reason=None,
                        usage=usage,
                    )
                    return
                ordered_calls = [tool_calls_by_index[idx] for idx in sorted(tool_calls_by_index)]
                if finish_reason == "length":
                    logger.warning(
                        "DeepSeek stream truncated tool_calls elapsed_ms=%d finish_reason=length max_tokens=%d prompt_tokens=%s completion_tokens=%s total_tokens=%s tool_calls=%d reason=truncated",
                        elapsed_ms,
                        max_tokens,
                        prompt_tokens,
                        completion_tokens,
                        total_tokens,
                        len(ordered_calls),
                    )
                else:
                    logger.info(
                        "DeepSeek stream tool_calls complete elapsed_ms=%d finish_reason=%s max_tokens=%d prompt_tokens=%s completion_tokens=%s total_tokens=%s tool_calls=%d",
                        elapsed_ms,
                        finish_reason,
                        max_tokens,
                        prompt_tokens,
                        completion_tokens,
                        total_tokens,
                        len(ordered_calls),
                    )
                yield DeepSeekStreamEvent(
                    type="tool_calls_complete",
                    tool_calls=ordered_calls,
                    finish_reason=finish_reason,
                    usage=usage,
                )
                yield DeepSeekStreamEvent(
                    type="done",
                    finish_reason=finish_reason or "tool_calls",
                    usage=usage,
                )
                return

            if not non_ws_seen:
                if finish_reason == "length":
                    logger.warning(
                        "DeepSeek stream truncated with empty content elapsed_ms=%d finish_reason=length max_tokens=%d prompt_tokens=%s completion_tokens=%s total_tokens=%s reason=truncated",
                        elapsed_ms,
                        max_tokens,
                        prompt_tokens,
                        completion_tokens,
                        total_tokens,
                    )
                    yield DeepSeekStreamEvent(
                        type="error",
                        error="truncated_empty_response",
                        finish_reason=finish_reason,
                        usage=usage,
                    )
                    return
                logger.warning(
                    "DeepSeek stream returned empty/whitespace-only content (attempt=%d) elapsed_ms=%d finish_reason=%s max_tokens=%d prompt_tokens=%s completion_tokens=%s total_tokens=%s reason=empty_whitespace",
                    attempt + 1,
                    elapsed_ms,
                    finish_reason,
                    max_tokens,
                    prompt_tokens,
                    completion_tokens,
                    total_tokens,
                )
                if attempt == 0:
                    continue
                yield DeepSeekStreamEvent(
                    type="error",
                    error="empty_response",
                    finish_reason=finish_reason,
                    usage=usage,
                )
                return

            if finish_reason == "length":
                logger.warning(
                    "DeepSeek stream text truncated elapsed_ms=%d finish_reason=length max_tokens=%d prompt_tokens=%s completion_tokens=%s total_tokens=%s reason=truncated",
                    elapsed_ms,
                    max_tokens,
                    prompt_tokens,
                    completion_tokens,
                    total_tokens,
                )
            else:
                logger.info(
                    "DeepSeek stream complete elapsed_ms=%d finish_reason=%s max_tokens=%d prompt_tokens=%s completion_tokens=%s total_tokens=%s",
                    elapsed_ms,
                    finish_reason,
                    max_tokens,
                    prompt_tokens,
                    completion_tokens,
                    total_tokens,
                )
            yield DeepSeekStreamEvent(
                type="done",
                finish_reason=finish_reason or "stop",
                usage=usage,
            )
            return
