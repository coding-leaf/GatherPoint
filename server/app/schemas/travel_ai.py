"""Tab 1 Travel and Tab 3 Multimodal AI Assistant Pydantic v2 schemas.

Aligned verbatim with docs/api-contract.yaml (OpenAPI 3.1.0, v2.2.0).
Zero OpenAPI 3.0 `nullable:` usage.
"""

from __future__ import annotations

from datetime import date, datetime
from enum import Enum
from typing import Annotated, Literal, Union

from pydantic import BaseModel, ConfigDict, Field, StringConstraints

from app.schemas.foundation import (
    CacheMeta,
    DegradationCode,
    ErrorCode,
    ErrorDetail,
    ErrorResponse,
    Gcj02Point,
)
from app.schemas.party import (
    HardAvoidTag,
    ParticipantDraft,
    PoiDetail,
    SessionMode,
    TimeSlot,
    TravelMode,
)

__all__ = [
    # Re-exported shared types
    "CacheMeta",
    "DegradationCode",
    "ErrorCode",
    "ErrorDetail",
    "ErrorResponse",
    "Gcj02Point",
    "HardAvoidTag",
    "ParticipantDraft",
    "PoiDetail",
    "SessionMode",
    "TimeSlot",
    "TravelMode",
    # Enums
    "CommuteMode",
    "MenuAnalyzeMode",
    "MenuBucket",
    "NearbyAnchorType",
    "NearbyCategory",
    "WeatherAlertSeverity",
    "AiStreamEventType",
    "RecapStyle",
    # Tab 1 Travel models
    "HolidayInfo",
    "UpcomingWindowItem",
    "HourlyWeatherSummary",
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
    # Tab 3 Assistant models
    "ParseChatImageResponse",
    "AiSessionDraftCard",
    "AiWeatherForecastDay",
    "AiWeatherCardEventData",
    "AiCommuteOptionItem",
    "AiCommuteCardEventData",
    "AiStepItem",
    "AiMetaEventData",
    "AiStepStartEventData",
    "AiStepDoneEventData",
    "AiTextDeltaEventData",
    "AiPoiCardsEventData",
    "AiDegradationEventData",
    "AiDoneEventData",
    "AiMetaStreamEvent",
    "AiStepStartStreamEvent",
    "AiStepDoneStreamEvent",
    "AiTextDeltaStreamEvent",
    "AiPoiCardsStreamEvent",
    "AiSessionDraftStreamEvent",
    "AiDegradationStreamEvent",
    "AiDoneStreamEvent",
    "AiErrorStreamEvent",
    "AiWeatherCardStreamEvent",
    "AiCommuteCardStreamEvent",
    "AiStreamEvent",
    "AssistantMessageItem",
    "AssistantThreadResponse",
    "AssistantThreadDeleteResponse",
    "MenuDishItem",
    "WaiterCardSummary",
    "MenuAnalyzeResponse",
    "FootprintRecapRequest",
    "FootprintRecapResponse",
]


def _force_required(*field_names: str) -> ConfigDict:
    """Keep Python defaults convenient while marking fields required in OpenAPI 3.1.0."""

    def _mutate(schema: dict) -> None:
        req = list(schema.get("required", []))
        for name in field_names:
            if name not in req:
                req.append(name)
        schema["required"] = req

    return ConfigDict(json_schema_extra=_mutate)


# =========================================================================
# Closed Business Enums
# =========================================================================


class CommuteMode(str, Enum):
    TRANSIT = "TRANSIT"
    TAXI = "TAXI"
    DRIVING = "DRIVING"
    BICYCLING = "BICYCLING"
    EBIKE = "EBIKE"
    WALKING = "WALKING"


class MenuAnalyzeMode(str, Enum):
    SESSION = "SESSION"
    SOLO = "SOLO"


class MenuBucket(str, Enum):
    AVOID = "AVOID"
    ADJUST = "ADJUST"
    SAFE = "SAFE"


class NearbyAnchorType(str, Enum):
    DESTINATION = "DESTINATION"
    CURRENT_LOCATION = "CURRENT_LOCATION"


class NearbyCategory(str, Enum):
    PARKING = "PARKING"
    PHARMACY_24H = "PHARMACY_24H"
    EV_CHARGER = "EV_CHARGER"
    RESTROOM = "RESTROOM"


class WeatherAlertSeverity(str, Enum):
    MINOR = "MINOR"
    MODERATE = "MODERATE"
    SEVERE = "SEVERE"
    EXTREME = "EXTREME"
    UNKNOWN = "UNKNOWN"


class RecapStyle(str, Enum):
    GROUP_CHAT = "GROUP_CHAT"
    MOMENTS = "MOMENTS"
    REVIEW = "REVIEW"


class AiStreamEventType(str, Enum):
    meta = "meta"
    step_start = "step_start"
    step_done = "step_done"
    text_delta = "text_delta"
    poi_cards = "poi_cards"
    session_draft = "session_draft"
    degradation = "degradation"
    done = "done"
    error = "error"
    weather_card = "weather_card"
    commute_card = "commute_card"


# =========================================================================
# Tab 1: Travel Briefing, Commute Comparison & Nearby Facilities
# =========================================================================


class HolidayInfo(BaseModel):
    """Offline chinesecalendar holiday / makeup-workday capsule (0 API quota)."""

    date: date
    weekday_label: str
    holiday_name: str | None = None
    badge_text: str
    is_workday: bool
    is_holiday: bool
    is_in_lieu: bool


class WeatherAlertItem(BaseModel):
    alert_id: str
    title: str
    severity: WeatherAlertSeverity
    type_name: str | None = None
    text: str
    issued_at: datetime | None = None
    expires_at: datetime | None = None


class TravelCurrentWeather(BaseModel):
    temp_c: float
    feels_like_c: float | None = None
    text: str
    icon_code: str | None = None
    precip_mm: float = Field(..., ge=0.0)
    humidity_percent: int | None = Field(default=None, ge=0, le=100)
    wind_dir: str | None = None
    wind_scale: str | None = None


class MinutelyPrecipBar(BaseModel):
    fx_time: datetime
    precip_mm: float = Field(..., ge=0.0)
    level: int = Field(..., ge=0, le=3)


class AirQualitySummary(BaseModel):
    aqi: int = Field(..., ge=0)
    category: str
    pm2p5: float | None = None


class LifeIndexItem(BaseModel):
    type_code: str
    name: str
    category: str
    text: str | None = None


class UpcomingWindowItem(BaseModel):
    date: date
    weekday_label: str
    label: str
    is_holiday: bool
    is_makeup_workday: bool
    days_from_today: int = Field(..., ge=0, le=31)


class HourlyWeatherSummary(BaseModel):
    min_temp_c: float
    max_temp_c: float
    temp_swing_c: float = Field(..., ge=0.0)
    rain_hours_count: int = Field(..., ge=0)
    first_rain_time: str | None = None
    summary_text: str


class TravelBriefingResponse(BaseModel):
    city: str
    query_date: date
    holiday: HolidayInfo | None = None
    upcoming_windows: list[UpcomingWindowItem] = Field(default_factory=list)
    alerts: list[WeatherAlertItem]
    current: TravelCurrentWeather | None = None
    action_headline: str | None = None
    minutely_summary: str | None = None
    minutely_bars: list[MinutelyPrecipBar] = Field(..., max_length=24)
    hourly_summary: HourlyWeatherSummary | None = None
    aqi: AirQualitySummary | None = None
    sunset_time: str | None = None
    indices: list[LifeIndexItem]
    cache: CacheMeta
    degradations: list[DegradationCode]


class TravelCommuteRequest(BaseModel):
    city: Annotated[str, StringConstraints(strip_whitespace=True, min_length=2, max_length=32)]
    origin: Gcj02Point
    origin_name: str | None = Field(default=None, max_length=64)
    destination: Gcj02Point
    destination_name: str | None = Field(default=None, max_length=64)
    prefer_mode: TravelMode | None = None


class TravelCommuteOption(BaseModel):
    mode: CommuteMode
    label: str
    duration_minutes: int = Field(..., ge=1)
    distance_meters: int = Field(..., ge=0)
    cost_yuan: int | None = Field(default=None, ge=0)
    cost_display: str
    summary: str
    line_names: list[str]
    first_train: str | None = None
    last_train: str | None = None
    traffic_status: str | None = None
    transfer_count: int | None = Field(default=None, ge=0)
    walk_seconds: int | None = Field(default=None, ge=0)
    amap_nav_uri: str = Field(..., json_schema_extra={"format": "uri"})
    recommended_reason: str | None = None


class TravelCommuteResponse(BaseModel):
    city: str
    origin: Gcj02Point
    destination: Gcj02Point
    recommended: TravelCommuteOption
    alternatives: list[TravelCommuteOption] = Field(..., max_length=4)
    cache: CacheMeta
    degradations: list[DegradationCode]


class TravelNearbyRequest(BaseModel):
    city: Annotated[str, StringConstraints(strip_whitespace=True, min_length=2, max_length=32)]
    anchor_type: NearbyAnchorType
    anchor: Gcj02Point
    anchor_name: str | None = Field(default=None, max_length=64)
    category: NearbyCategory
    radius_meters: int = Field(default=1500, ge=200, le=5000)
    limit: int = Field(default=5, ge=1, le=10)


class NearbyFacilityItem(BaseModel):
    model_config = _force_required("opentime_display")

    poi_id: str
    name: str
    address: str
    location: Gcj02Point
    distance_meters: int = Field(..., ge=0)
    walk_seconds: int = Field(..., ge=0)
    opentime_raw: str | None = None
    opentime_display: str = "营业时间建议致电确认"
    tel: str | None = None
    parking_spaces_display: str | None = None
    amap_nav_uri: str = Field(..., json_schema_extra={"format": "uri"})


class TravelNearbyResponse(BaseModel):
    anchor_type: NearbyAnchorType
    anchor_name: str | None = None
    anchor: Gcj02Point
    category: NearbyCategory
    items: list[NearbyFacilityItem] = Field(..., max_length=10)
    cache: CacheMeta
    degradations: list[DegradationCode]


# =========================================================================
# Tab 3: Multimodal AI Assistant, Chat Image Draft & Menu Analyze
# =========================================================================


class ParseChatImageResponse(BaseModel):
    drafts: list[ParticipantDraft] = Field(..., max_length=8)
    title_suggestion: str | None = Field(default=None, max_length=40)
    mode_suggestion: SessionMode | None = None
    target_time_hint: str | None = None
    degradations: list[DegradationCode]


class AiSessionDraftCard(BaseModel):
    """Human-in-the-Loop structured draft card (never auto-persisted by AI)."""

    model_config = _force_required("requires_user_confirmation")

    draft_id: str
    action_type: Literal["CREATE_SESSION", "UPDATE_SESSION"]
    target_session_id: str | None = None
    title: str = Field(..., max_length=40)
    city: str
    target_time: datetime | None = None
    time_slot: TimeSlot | None = None
    mode: SessionMode | None = None
    participants: list[ParticipantDraft] = Field(..., max_length=8)
    requires_user_confirmation: Literal[True] = True
    summary: str


class AiMetaEventData(BaseModel):
    thread_id: str
    model: str
    created_at: datetime
    has_image: bool


class AiStepStartEventData(BaseModel):
    step_id: str
    tool_name: str
    label: str


class AiStepDoneEventData(BaseModel):
    step_id: str
    tool_name: str
    label: str
    status: Literal["ok", "degraded", "error"]
    duration_ms: int = Field(..., ge=0)
    summary: str | None = None


class AiTextDeltaEventData(BaseModel):
    delta: str


class AiPoiCardsEventData(BaseModel):
    items: list[PoiDetail] = Field(..., max_length=5)


class AiWeatherForecastDay(BaseModel):
    date: str
    weekday_label: str
    day_tag: str | None = None
    text_day: str
    icon_day: str | None = None
    temp_min: int
    temp_max: int
    precip_mm: float = 0.0
    is_rainy: bool = False


class AiWeatherCardEventData(BaseModel):
    city: str
    temp_c: int
    text: str
    icon_code: str | None = None
    wind_scale: str | None = None
    precip_mm: float = 0.0
    is_rainy_or_extreme: bool = False
    advice: str
    alerts: list[str] = Field(default_factory=list)
    is_stale: bool = False
    daily_forecast: list[AiWeatherForecastDay] = Field(default_factory=list)


class AiCommuteOptionItem(BaseModel):
    mode: str
    mode_label: str
    duration_minutes: int
    distance_meters: int
    summary: str | None = None
    cost_yuan: float | None = None


class AiCommuteCardEventData(BaseModel):
    city: str
    origin_name: str | None = None
    dest_name: str
    origin_gcj02_lat: float | None = None
    origin_gcj02_lng: float | None = None
    dest_gcj02_lat: float | None = None
    dest_gcj02_lng: float | None = None
    navigation_only: bool = False
    amap_nav_uri: str | None = None
    options: list[AiCommuteOptionItem] = Field(default_factory=list)


class AiStepItem(BaseModel):
    tool_name: str
    label: str
    status: str
    duration_ms: int = 0
    summary: str = ""


class AiDegradationEventData(BaseModel):
    code: DegradationCode
    message: str


class AiDoneEventData(BaseModel):
    thread_id: str
    step_count: int = Field(..., ge=0)
    finished_at: datetime
    degradations: list[DegradationCode]


class AiMetaStreamEvent(BaseModel):
    model_config = _force_required("event")

    event: Literal["meta"] = "meta"
    data: AiMetaEventData


class AiStepStartStreamEvent(BaseModel):
    model_config = _force_required("event")

    event: Literal["step_start"] = "step_start"
    data: AiStepStartEventData


class AiStepDoneStreamEvent(BaseModel):
    model_config = _force_required("event")

    event: Literal["step_done"] = "step_done"
    data: AiStepDoneEventData


class AiTextDeltaStreamEvent(BaseModel):
    model_config = _force_required("event")

    event: Literal["text_delta"] = "text_delta"
    data: AiTextDeltaEventData


class AiPoiCardsStreamEvent(BaseModel):
    model_config = _force_required("event")

    event: Literal["poi_cards"] = "poi_cards"
    data: AiPoiCardsEventData


class AiSessionDraftStreamEvent(BaseModel):
    model_config = _force_required("event")

    event: Literal["session_draft"] = "session_draft"
    data: AiSessionDraftCard


class AiDegradationStreamEvent(BaseModel):
    model_config = _force_required("event")

    event: Literal["degradation"] = "degradation"
    data: AiDegradationEventData


class AiDoneStreamEvent(BaseModel):
    model_config = _force_required("event")

    event: Literal["done"] = "done"
    data: AiDoneEventData


class AiErrorStreamEvent(BaseModel):
    model_config = _force_required("event")

    event: Literal["error"] = "error"
    data: ErrorDetail


class AiWeatherCardStreamEvent(BaseModel):
    model_config = _force_required("event")

    event: Literal["weather_card"] = "weather_card"
    data: AiWeatherCardEventData


class AiCommuteCardStreamEvent(BaseModel):
    model_config = _force_required("event")

    event: Literal["commute_card"] = "commute_card"
    data: AiCommuteCardEventData


AiStreamEvent = Annotated[
    Union[
        AiMetaStreamEvent,
        AiStepStartStreamEvent,
        AiStepDoneStreamEvent,
        AiTextDeltaStreamEvent,
        AiPoiCardsStreamEvent,
        AiSessionDraftStreamEvent,
        AiDegradationStreamEvent,
        AiDoneStreamEvent,
        AiErrorStreamEvent,
        AiWeatherCardStreamEvent,
        AiCommuteCardStreamEvent,
    ],
    Field(discriminator="event"),
]


class AssistantMessageItem(BaseModel):
    message_id: str
    role: Literal["user", "assistant"]
    content: str
    has_image: bool
    step_count: int = Field(default=0, ge=0)
    poi_cards: list[PoiDetail] = Field(default_factory=list)
    session_draft: AiSessionDraftCard | None = None
    weather_card: AiWeatherCardEventData | None = None
    commute_card: AiCommuteCardEventData | None = None
    steps: list[AiStepItem] = Field(default_factory=list)
    created_at: datetime


class AssistantThreadResponse(BaseModel):
    model_config = _force_required("device_scoped")

    thread_id: str
    device_scoped: Literal[True] = True
    updated_at: datetime
    expires_at: datetime
    messages: list[AssistantMessageItem]


class AssistantThreadDeleteResponse(BaseModel):
    thread_id: str
    deleted: bool
    deleted_at: datetime


class MenuDishItem(BaseModel):
    model_config = _force_required("price_display")

    dish_name: str
    translated_name: str | None = None
    bucket: MenuBucket
    reason: str
    price_yuan: float | None = Field(default=None, ge=0.0)
    price_display: str = "待核实"
    waiter_instruction: str | None = None


class WaiterCardSummary(BaseModel):
    """High-contrast full-screen black waiter dietary card payload."""

    guest_count: int = Field(..., ge=1, le=8)
    headline: str
    hard_avoid_labels: list[str]
    adjust_notes: list[str]
    avoid_dish_names: list[str]


class MenuAnalyzeResponse(BaseModel):
    mode: MenuAnalyzeMode
    session_id: str | None = None
    guest_count: int = Field(..., ge=1, le=8)
    applied_hard_avoid_tags: list[HardAvoidTag]
    dishes: list[MenuDishItem]
    waiter_card: WaiterCardSummary
    degradations: list[DegradationCode]


class FootprintRecapRequest(BaseModel):
    title: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=64)]
    city: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=32)]
    hub_name: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=64)]
    dining_name: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=80)]
    after_name: str | None = Field(default=None, max_length=80)
    participant_names: list[
        Annotated[str, StringConstraints(strip_whitespace=True, max_length=24)]
    ] = Field(default_factory=list, max_length=12)
    actual_cost_per_person: float | None = Field(default=None, ge=0.0, le=10000.0)
    rating_level: str | None = Field(default=None, max_length=24)
    summary_note: str | None = Field(default=None, max_length=300)
    style: RecapStyle = RecapStyle.GROUP_CHAT


class FootprintRecapResponse(BaseModel):
    style: RecapStyle
    recap_text: str
    used_fallback: bool
    degradations: list[DegradationCode]
