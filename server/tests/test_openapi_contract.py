"""Gate 1: Total Zero-Drift OpenAPI 3.1.0 contract test vs docs/api-contract.yaml."""

from __future__ import annotations

from pathlib import Path
from typing import Any

import yaml

from app.config import Settings
from app.main import create_app

_REPO_ROOT = Path(__file__).resolve().parents[2]
_CONTRACT_PATH = _REPO_ROOT / "docs" / "api-contract.yaml"
_HTTP_METHODS = frozenset({"get", "post", "put", "patch", "delete"})
_LEGACY_VOTE_FIELDS = frozenset({"vote_count", "votes", "voting_plans", "my_vote", "plan_votes"})

_REQUIRED_ENUM_SCHEMAS = (
    "CommuteMode",
    "TravelMode",
    "ParticipantSource",
    "NearbyAnchorType",
    "NearbyCategory",
    "MenuAnalyzeMode",
    "MenuBucket",
    "AiStreamEventType",
    "RecapStyle",
    "ErrorCode",
    "DegradationCode",
)

_REQUIRED_OBJECT_SCHEMAS = (
    "Gcj02Point",
    "CacheMeta",
    "RecommendationPlan",
    "SessionDetailResponse",
    "PublicSessionResponse",
    "SessionPhotoItem",
    "SessionPhotoDeleteResponse",
    "HolidayInfo",
    "WeatherAlertItem",
    "TravelCurrentWeather",
    "MinutelyPrecipBar",
    "AirQualitySummary",
    "LifeIndexItem",
    "TravelBriefingResponse",
    "TravelCommuteRequest",
    "TravelCommuteOption",
    "TravelCommuteResponse",
    "TravelNearbyRequest",
    "NearbyFacilityItem",
    "TravelNearbyResponse",
    "ParseChatImageResponse",
    "AiSessionDraftCard",
    "AiMetaEventData",
    "AiStepStartEventData",
    "AiStepDoneEventData",
    "AiTextDeltaEventData",
    "AiPoiCardsEventData",
    "AiWeatherForecastDay",
    "AiWeatherCardEventData",
    "AiCommuteOptionItem",
    "AiCommuteCardEventData",
    "AiStepItem",
    "AiDegradationEventData",
    "AiDoneEventData",
    "AssistantMessageItem",
    "AssistantThreadResponse",
    "AssistantThreadDeleteResponse",
    "MenuDishItem",
    "WaiterCardSummary",
    "MenuAnalyzeResponse",
    "UpcomingWindowItem",
    "HourlyWeatherSummary",
    "FootprintRecapRequest",
    "FootprintRecapResponse",
)

_MULTIPART_PATHS = (
    "/api/v1/ai/parse-chat-image",
    "/api/v1/ai/chat/stream",
    "/api/v1/ai/menu/analyze",
    "/api/v1/sessions/{session_id}/photos",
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


def _load_yaml_contract() -> dict[str, Any]:
    with _CONTRACT_PATH.open("r", encoding="utf-8") as fh:
        return yaml.safe_load(fh)


def _assert_no_nullable_keys(obj: Any, loc: str = "$") -> None:
    if isinstance(obj, dict):
        assert "nullable" not in obj, f"Forbidden OpenAPI 3.0 'nullable' key at {loc}: {obj}"
        for key, value in obj.items():
            _assert_no_nullable_keys(value, f"{loc}.{key}")
    elif isinstance(obj, list):
        for idx, item in enumerate(obj):
            _assert_no_nullable_keys(item, f"{loc}[{idx}]")


def _resolve_ref(doc: dict[str, Any], schema: dict[str, Any]) -> dict[str, Any]:
    current = schema
    seen: set[str] = set()
    while isinstance(current, dict) and "$ref" in current:
        ref = current["$ref"]
        assert isinstance(ref, str) and ref.startswith("#/"), f"Unsupported $ref: {ref}"
        assert ref not in seen, f"Cyclic $ref detected: {ref}"
        seen.add(ref)
        target: Any = doc
        for part in ref[2:].split("/"):
            target = target[part]
        current = target
    return current


def _is_nullable(schema: dict[str, Any], doc: dict[str, Any]) -> bool:
    if not isinstance(schema, dict):
        return False
    raw_type = schema.get("type")
    if raw_type == "null":
        return True
    if isinstance(raw_type, list) and "null" in raw_type:
        return True
    for combiner in ("anyOf", "oneOf"):
        variants = schema.get(combiner)
        if isinstance(variants, list):
            for variant in variants:
                resolved = _resolve_ref(doc, variant) if "$ref" in variant else variant
                if isinstance(resolved, dict) and resolved.get("type") == "null":
                    return True
    return False


def _extract_operations(doc: dict[str, Any]) -> dict[tuple[str, str], dict[str, Any]]:
    ops: dict[tuple[str, str], dict[str, Any]] = {}
    for path, methods in doc["paths"].items():
        if not isinstance(methods, dict):
            continue
        for method, operation in methods.items():
            low = method.lower()
            if low in _HTTP_METHODS:
                ops[(path, low)] = operation
    return ops


def _collect_parameters(doc: dict[str, Any], path_item: dict[str, Any], operation: dict[str, Any]) -> list[dict[str, Any]]:
    combined: list[dict[str, Any]] = []
    for raw in list(path_item.get("parameters", [])) + list(operation.get("parameters", [])):
        combined.append(_resolve_ref(doc, raw))
    return combined


def test_openapi_total_zero_drift_gate_1(tmp_path: Path) -> None:
    yaml_doc = _load_yaml_contract()
    app = create_app(_make_settings(tmp_path))
    app_doc = app.openapi()

    # 1. OpenAPI version & API version
    assert app_doc["openapi"] == "3.1.0"
    assert app_doc["info"]["version"] == "2.3.0"

    # 2. Zero forbidden OpenAPI 3.0 `nullable` keys anywhere
    _assert_no_nullable_keys(app_doc)

    # 3. Exact 28 path templates & zero `/votes` paths
    yaml_paths = set(yaml_doc["paths"].keys())
    app_paths = set(app_doc["paths"].keys())
    assert len(yaml_paths) == 28, f"Expected 28 paths in YAML contract, got {len(yaml_paths)}"
    assert app_paths == yaml_paths, (
        f"Path mismatch! missing={sorted(yaml_paths - app_paths)} extra={sorted(app_paths - yaml_paths)}"
    )
    for path in app_paths:
        assert "/votes" not in path, f"Forbidden legacy /votes path exposed: {path}"

    # 4. Exact 31 operations & 31/31 operationId match
    yaml_ops = _extract_operations(yaml_doc)
    app_ops = _extract_operations(app_doc)
    assert len(yaml_ops) == 31, f"Expected 31 ops in YAML contract, got {len(yaml_ops)}"
    assert set(app_ops.keys()) == set(yaml_ops.keys()), (
        f"Operation mismatch! missing={sorted(set(yaml_ops) - set(app_ops))} extra={sorted(set(app_ops) - set(yaml_ops))}"
    )

    op_id_mismatches: list[str] = []
    status_mismatches: list[str] = []
    for key, y_op in sorted(yaml_ops.items()):
        a_op = app_ops[key]
        if a_op.get("operationId") != y_op.get("operationId"):
            op_id_mismatches.append(f"{key}: app={a_op.get('operationId')} yaml={y_op.get('operationId')}")
        y_2xx = sorted(code for code in y_op.get("responses", {}) if str(code).startswith("2"))
        a_2xx = sorted(code for code in a_op.get("responses", {}) if str(code).startswith("2"))
        if a_2xx != y_2xx:
            status_mismatches.append(f"{key}: app={a_2xx} yaml={y_2xx}")
    assert not op_id_mismatches, f"operationId mismatches: {op_id_mismatches}"
    assert not status_mismatches, f"2xx status mismatches: {status_mismatches}"

    # 5. securitySchemes match docs/api-contract.yaml
    y_schemes = yaml_doc["components"]["securitySchemes"]
    a_schemes = app_doc.get("components", {}).get("securitySchemes", {})
    assert set(y_schemes.keys()).issubset(set(a_schemes.keys())), (
        f"Missing securitySchemes: {set(y_schemes) - set(a_schemes)}"
    )
    for name, y_sec in y_schemes.items():
        a_sec = a_schemes[name]
        assert a_sec["type"] == y_sec["type"], f"securityScheme {name}.type mismatch"
        assert a_sec["in"] == y_sec["in"], f"securityScheme {name}.in mismatch"
        assert a_sec["name"] == y_sec["name"], f"securityScheme {name}.name mismatch"

    # 6. All 3 AI upload paths declare multipart/form-data with matching fields & required
    for path in _MULTIPART_PATHS:
        y_op = yaml_doc["paths"][path]["post"]
        a_op = app_doc["paths"][path]["post"]
        y_content = y_op.get("requestBody", {}).get("content", {})
        a_content = a_op.get("requestBody", {}).get("content", {})
        assert "multipart/form-data" in a_content, f"{path} missing multipart/form-data requestBody"
        y_form = _resolve_ref(yaml_doc, y_content["multipart/form-data"]["schema"])
        a_form = _resolve_ref(app_doc, a_content["multipart/form-data"]["schema"])
        assert set(a_form.get("properties", {}).keys()) == set(y_form.get("properties", {}).keys()), (
            f"{path} multipart properties mismatch: app={sorted(a_form.get('properties', {}))} "
            f"yaml={sorted(y_form.get('properties', {}))}"
        )
        assert set(a_form.get("required", [])) == set(y_form.get("required", [])), (
            f"{path} multipart required mismatch: app={sorted(a_form.get('required', []))} "
            f"yaml={sorted(y_form.get('required', []))}"
        )

    # 7. SSE chat stream declares text/event-stream 200 response
    stream_resp_200 = app_doc["paths"]["/api/v1/ai/chat/stream"]["post"]["responses"]["200"]
    assert "text/event-stream" in stream_resp_200.get("content", {}), (
        "POST /api/v1/ai/chat/stream must declare text/event-stream content on 200"
    )

    # 8. H5 participants & checkin require Idempotency-Key header
    for path, method in (
        ("/api/v1/public/sessions/{share_code}/participants", "post"),
        ("/api/v1/public/sessions/{share_code}/checkin", "put"),
    ):
        params = _collect_parameters(app_doc, app_doc["paths"][path], app_doc["paths"][path][method])
        idemp = [p for p in params if p.get("in") == "header" and p.get("name", "").lower() == "idempotency-key"]
        assert idemp and idemp[0].get("required") is True, (
            f"{method.upper()} {path} must require Idempotency-Key header"
        )

    # 9. Component schemas: enums, objects, required, and property nullability
    y_schemas = yaml_doc["components"]["schemas"]
    a_schemas = app_doc["components"]["schemas"]

    enum_errors: list[str] = []
    for name in _REQUIRED_ENUM_SCHEMAS:
        if name not in a_schemas:
            enum_errors.append(f"Missing enum schema: {name}")
            continue
        y_vals = y_schemas[name]["enum"]
        a_vals = a_schemas[name].get("enum")
        if a_vals != y_vals:
            enum_errors.append(f"Enum {name} mismatch: app={a_vals} yaml={y_vals}")
    assert not enum_errors, f"Enum contract errors:\n" + "\n".join(enum_errors)

    schema_errors: list[str] = []
    for name in _REQUIRED_OBJECT_SCHEMAS:
        if name not in a_schemas:
            schema_errors.append(f"Missing object schema: {name}")
            continue
        y_obj = y_schemas[name]
        a_obj = a_schemas[name]
        y_props = y_obj.get("properties", {})
        a_props = a_obj.get("properties", {})
        if set(a_props.keys()) != set(y_props.keys()):
            schema_errors.append(
                f"{name} properties mismatch: missing={sorted(set(y_props) - set(a_props))} "
                f"extra={sorted(set(a_props) - set(y_props))}"
            )
            continue
        y_req = set(y_obj.get("required", []))
        a_req = set(a_obj.get("required", []))
        if a_req != y_req:
            schema_errors.append(
                f"{name} required mismatch: missing={sorted(y_req - a_req)} extra={sorted(a_req - y_req)}"
            )
        for prop_name, y_prop_schema in y_props.items():
            a_prop_schema = a_props[prop_name]
            y_null = _is_nullable(y_prop_schema, yaml_doc)
            a_null = _is_nullable(a_prop_schema, app_doc)
            if y_null != a_null:
                schema_errors.append(
                    f"{name}.{prop_name} nullability mismatch: app_nullable={a_null} yaml_nullable={y_null}"
                )
    assert not schema_errors, "Object schema contract errors:\n" + "\n".join(schema_errors)

    # 10. Explicit no-vote guarantees on RecommendationPlan & PublicSessionResponse
    rec_props = set(a_schemas["RecommendationPlan"]["properties"].keys())
    pub_props = set(a_schemas["PublicSessionResponse"]["properties"].keys())
    assert rec_props.isdisjoint(_LEGACY_VOTE_FIELDS), f"Vote fields leaked into RecommendationPlan: {rec_props & _LEGACY_VOTE_FIELDS}"
    assert pub_props.isdisjoint(_LEGACY_VOTE_FIELDS), f"Vote fields leaked into PublicSessionResponse: {pub_props & _LEGACY_VOTE_FIELDS}"
