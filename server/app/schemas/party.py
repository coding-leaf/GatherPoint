"""Party, participant, public two-state H5, and planning Pydantic v2 schemas.

Aligned verbatim with docs/api-contract.yaml (OpenAPI 3.1.0, v2.2.0).
Zero OpenAPI 3.0 `nullable:` usage; zero voting fields (`plan_votes` / `voting_plans`).
"""

from __future__ import annotations

from datetime import datetime
from enum import Enum
from typing import Annotated, Literal

from pydantic import BaseModel, ConfigDict, Field, StringConstraints, model_validator

from app.schemas.foundation import (
    DegradationCode,
    ErrorCode,
    ErrorDetail,
    ErrorResponse,
    GeoCandidate,
)

__all__ = [
    # Re-exported foundation symbols
    "DegradationCode",
    "ErrorCode",
    "ErrorDetail",
    "ErrorResponse",
    "GeoCandidate",
    # Enums
    "SessionMode",
    "TimeSlot",
    "SessionStatus",
    "TravelMode",
    "ParticipantSource",
    "CategoryGroup",
    "IndoorFlag",
    "TagSource",
    "JobStatus",
    "JobStage",
    "SwapTarget",
    "CheckinStatus",
    "CarpoolHintType",
    "HardAvoidTag",
    "DietaryCompatTag",
    "PreferCategory",
    "VibeTag",
    "RelaxationActionType",
    # Domain models
    "WeatherSnapshot",
    "PoiDetail",
    "PublicPoiCard",
    "MemberCommute",
    "PublicMemberCommute",
    "HubCandidateSummary",
    "ScoreBreakdown",
    "CarpoolHint",
    "CheckinItem",
    "SessionPhotoItem",
    "SessionPhotoDeleteResponse",
    "RecommendationPlan",
    "PublicConfirmedPlan",
    # Sessions & participants
    "CreateSessionRequest",
    "SessionSummary",
    "CreateSessionResponse",
    "ParticipantItem",
    "SessionDetailResponse",
    "UpdateSessionRequest",
    "ParticipantUpsertRequest",
    "ParticipantPatchRequest",
    "ParticipantMutationResponse",
    "BatchParticipantsRequest",
    "BatchParticipantsResponse",
    "ParticipantDeleteResponse",
    "ParseChatRequest",
    "ParticipantDraft",
    "ParseChatResponse",
    # Public two-state H5
    "PublicSessionResponse",
    "CheckinUpsertRequest",
    "CheckinBoardResponse",
    "PublicParticipantSubmitRequest",
    "PublicParticipantSubmitResponse",
    # Planning, swap, after-party, confirm
    "AfterPartyRequest",
    "AfterPartyCandidate",
    "AfterPartyResponse",
    "RelaxationPatch",
    "RelaxationOption",
    "ConflictPayload",
    "GeneratePlansRequest",
    "GenerationJobBrief",
    "PlansResultBundle",
    "GenerationJobResponse",
    "SwapPlanRequest",
    "SwapPlanResponse",
    "ConfirmPlanRequest",
    "ConfirmPlanResponse",
]


# =========================================================================
# Closed Business Enums
# =========================================================================


class SessionMode(str, Enum):
    DINING_ONLY = "DINING_ONLY"
    COMBO = "COMBO"


class TimeSlot(str, Enum):
    LUNCH = "LUNCH"
    AFTERNOON_TEA = "AFTERNOON_TEA"
    DINNER = "DINNER"
    LATE_NIGHT = "LATE_NIGHT"


class SessionStatus(str, Enum):
    COLLECTING = "COLLECTING"
    GENERATED = "GENERATED"
    CONFIRMED = "CONFIRMED"
    COMPLETED = "COMPLETED"


class TravelMode(str, Enum):
    TRANSIT = "TRANSIT"
    TAXI = "TAXI"
    DRIVING = "DRIVING"
    WALKING = "WALKING"


class ParticipantSource(str, Enum):
    MANUAL = "MANUAL"
    CHAT_AI = "CHAT_AI"
    CHAT_IMAGE_AI = "CHAT_IMAGE_AI"
    WEB_FORM = "WEB_FORM"


class CategoryGroup(str, Enum):
    DINING = "DINING"
    ENTERTAINMENT = "ENTERTAINMENT"
    LIGHT_SOCIAL = "LIGHT_SOCIAL"


class IndoorFlag(str, Enum):
    INDOOR = "INDOOR"
    OUTDOOR = "OUTDOOR"
    MALL_COMPLEX = "MALL_COMPLEX"
    UNKNOWN = "UNKNOWN"


class TagSource(str, Enum):
    LLM = "LLM"
    RULE_FALLBACK = "RULE_FALLBACK"


class JobStatus(str, Enum):
    QUEUED = "QUEUED"
    RUNNING = "RUNNING"
    SUCCEEDED = "SUCCEEDED"
    CONFLICT = "CONFLICT"
    FAILED = "FAILED"


class JobStage(str, Enum):
    INIT = "INIT"
    CALC_HUB = "CALC_HUB"
    FETCH_WEATHER_AND_POI = "FETCH_WEATHER_AND_POI"
    AI_TAGGING = "AI_TAGGING"
    RANKING = "RANKING"
    DONE = "DONE"


class SwapTarget(str, Enum):
    DINING = "DINING"
    AFTER = "AFTER"


class CheckinStatus(str, Enum):
    NOT_STARTED = "NOT_STARTED"
    ON_THE_WAY = "ON_THE_WAY"
    ARRIVING_SOON = "ARRIVING_SOON"
    ARRIVED = "ARRIVED"


class CarpoolHintType(str, Enum):
    SAME_AREA_BUDDY = "SAME_AREA_BUDDY"
    DRIVE_PICKUP_MATCH = "DRIVE_PICKUP_MATCH"


class HardAvoidTag(str, Enum):
    NO_SPICY = "NO_SPICY"
    NO_SEAFOOD = "NO_SEAFOOD"
    HALAL = "HALAL"
    NO_BEEF_LAMB = "NO_BEEF_LAMB"
    VEGETARIAN = "VEGETARIAN"
    NO_ALCOHOL = "NO_ALCOHOL"


class DietaryCompatTag(str, Enum):
    COMPAT_NO_SPICY = "COMPAT_NO_SPICY"
    COMPAT_NO_SEAFOOD = "COMPAT_NO_SEAFOOD"
    COMPAT_HALAL = "COMPAT_HALAL"
    COMPAT_NO_BEEF_LAMB = "COMPAT_NO_BEEF_LAMB"
    COMPAT_VEGETARIAN = "COMPAT_VEGETARIAN"
    COMPAT_NO_ALCOHOL = "COMPAT_NO_ALCOHOL"


class PreferCategory(str, Enum):
    HOTPOT = "HOTPOT"
    BBQ = "BBQ"
    SICHUAN_HUNAN = "SICHUAN_HUNAN"
    CANTON_ZHEJIANG = "CANTON_ZHEJIANG"
    REGIONAL_CN = "REGIONAL_CN"
    BUFFET = "BUFFET"
    JAPANESE_KOREAN = "JAPANESE_KOREAN"
    WESTERN = "WESTERN"
    KTV = "KTV"
    BOARD_GAME = "BOARD_GAME"
    BILLIARDS = "BILLIARDS"
    ARCADE_CAFE = "ARCADE_CAFE"
    CINEMA = "CINEMA"
    COFFEE_TEA_DESSERT = "COFFEE_TEA_DESSERT"
    LOUNGE_BAR = "LOUNGE_BAR"
    MUSEUM_PARK = "MUSEUM_PARK"


class VibeTag(str, Enum):
    GOOD_FOR_CHAT = "GOOD_FOR_CHAT"
    LIVELY = "LIVELY"
    QUIET_COZY = "QUIET_COZY"
    PRIVATE_BOOTH = "PRIVATE_BOOTH"
    LATE_NIGHT_OK = "LATE_NIGHT_OK"
    MALL_INDOOR = "MALL_INDOOR"
    STUDENT_BUDGET = "STUDENT_BUDGET"
    GROUP_FAVORITE = "GROUP_FAVORITE"


class RelaxationActionType(str, Enum):
    SWITCH_TO_DINING_ONLY = "SWITCH_TO_DINING_ONLY"
    RAISE_MIN_BUDGET = "RAISE_MIN_BUDGET"
    RELAX_SOFT_PREFERENCES = "RELAX_SOFT_PREFERENCES"
    INCLUDE_UNKNOWN_COST = "INCLUDE_UNKNOWN_COST"
    ALLOW_LONGER_WALK = "ALLOW_LONGER_WALK"


# =========================================================================
# Weather, POI, Commute, Plan Domain Models
# =========================================================================


class WeatherSnapshot(BaseModel):
    city: str
    text: str
    icon_code: str | None = None
    temp_c: float
    precip_mm: float = Field(..., ge=0.0)
    wind_scale: str | None = None
    is_rainy_or_extreme: bool
    advice: str
    fetched_at: datetime


class PoiDetail(BaseModel):
    poi_id: str
    name: str
    category_group: CategoryGroup
    typecode: str
    gcj02_lat: float
    gcj02_lng: float
    business_area: str | None = None
    indoor_cpid: str | None = None
    floor_display: str | None = None
    address: str
    tel: str | None = None
    rating: float | None = None
    avg_cost: int | None = None
    cost_display: str
    photo_urls: list[str]
    opentime_raw: str | None = None
    opentime_display: str
    is_group_friendly: bool | None = None
    indoor_flag: IndoorFlag
    dietary_tags: list[DietaryCompatTag]
    vibe_tags: list[VibeTag]
    tag_source: TagSource | None = None
    is_whitelisted: bool = False
    amap_nav_uri: str


class PublicPoiCard(BaseModel):
    poi_id: str
    name: str
    category_group: CategoryGroup
    gcj02_lat: float
    gcj02_lng: float
    business_area: str | None = None
    indoor_cpid: str | None = None
    floor_display: str | None = None
    address: str
    tel: str | None = None
    rating: float | None = None
    avg_cost: int | None = None
    cost_display: str
    photo_urls: list[str]
    opentime_display: str
    indoor_flag: IndoorFlag
    vibe_tags: list[VibeTag] = Field(default_factory=list)
    amap_nav_uri: str


class MemberCommute(BaseModel):
    participant_id: str
    nickname: str
    origin_name: str
    travel_mode: TravelMode
    duration_minutes: int = Field(..., ge=1)
    distance_meters: int = Field(..., ge=0)


class PublicMemberCommute(BaseModel):
    nickname: str
    travel_mode: TravelMode
    duration_minutes: int = Field(..., ge=1)


class HubCandidateSummary(BaseModel):
    hub_id: str
    hub_name: str
    gcj02_lat: float
    gcj02_lng: float
    fairness_cost: float
    max_commute_minutes: int
    avg_commute_minutes: float
    commute_stddev_minutes: float
    member_commutes: list[MemberCommute]


class ScoreBreakdown(BaseModel):
    fairness_score: int = Field(..., ge=0, le=35)
    budget_score: int = Field(..., ge=0, le=25)
    preference_score: int = Field(..., ge=0, le=20)
    quality_score: int = Field(..., ge=0, le=15)
    bonus_score: int = Field(..., ge=0, le=5)


class CarpoolHint(BaseModel):
    hint_type: CarpoolHintType
    member_nicknames: list[str] = Field(..., min_length=2)
    message: str


class CheckinItem(BaseModel):
    nickname: str
    status: CheckinStatus
    seat_note: str | None = Field(default=None, max_length=40)
    updated_at: datetime


class SessionPhotoItem(BaseModel):
    photo_id: str
    url: str
    mime_type: str
    size_bytes: int = Field(..., ge=1)
    caption: str | None = Field(default=None, max_length=60)
    created_at: datetime


class SessionPhotoDeleteResponse(BaseModel):
    deleted_photo_id: str
    remaining_count: int = Field(..., ge=0, le=6)


def _force_required(*field_names: str) -> ConfigDict:
    """Keep Python defaults convenient while marking fields required in OpenAPI 3.1.0."""

    def _mutate(schema: dict) -> None:
        req = list(schema.get("required", []))
        for name in field_names:
            if name not in req:
                req.append(name)
        schema["required"] = req

    return ConfigDict(json_schema_extra=_mutate)


class RecommendationPlan(BaseModel):
    """Recommendation plan model (explicitly ZERO vote fields)."""

    model_config = _force_required("same_mall_complex")

    plan_id: str
    session_id: str
    hub_id: str
    hub_name: str
    hub_gcj02_lat: float
    hub_gcj02_lng: float
    rank_order: int = Field(..., ge=1)
    dining_poi: PoiDetail
    after_poi: PoiDetail | None = None
    same_mall_complex: bool = False
    walk_seconds_between: int | None = Field(default=None, ge=0)
    member_commutes: list[MemberCommute]
    total_cost_estimate: int | None = None
    cost_complete_flag: bool
    total_cost_display: str
    match_score: int = Field(..., ge=0, le=100)
    score_breakdown: ScoreBreakdown
    explain_reasons: list[str]
    carpool_hints: list[CarpoolHint]
    dining_swap_remaining: int = Field(..., ge=0)
    after_swap_remaining: int = Field(..., ge=0)


class PublicConfirmedPlan(BaseModel):
    """Privacy-sanitized confirmed/completed plan snapshot for H5 State 2."""

    model_config = _force_required("same_mall_complex")

    plan_id: str
    hub_name: str
    hub_gcj02_lat: float
    hub_gcj02_lng: float
    weather_summary: str | None = None
    weather_is_rainy: bool = False
    dining_poi: PublicPoiCard
    after_poi: PublicPoiCard | None = None
    same_mall_complex: bool = False
    walk_seconds_between: int | None = None
    total_cost_estimate: int | None = None
    cost_complete_flag: bool
    total_cost_display: str
    match_score: int = Field(..., ge=0, le=100)
    explain_reasons: list[str]
    carpool_hints: list[CarpoolHint]
    member_commutes: list[PublicMemberCommute]
    confirmed_at: datetime


# =========================================================================
# Sessions & Participants
# =========================================================================


class CreateSessionRequest(BaseModel):
    title: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=40)] = "周五小聚"
    city: Annotated[str, StringConstraints(strip_whitespace=True, min_length=2, max_length=32)]
    target_time: datetime
    time_slot: TimeSlot
    mode: SessionMode
    expected_participants: int | None = Field(default=None, ge=2, le=8)


class SessionSummary(BaseModel):
    session_id: str
    share_code: str = Field(..., pattern=r"^[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{10}$")
    join_url: str
    title: str
    city: str
    target_time: datetime
    time_slot: TimeSlot
    mode: SessionMode
    expected_participants: int | None = Field(default=None, ge=2, le=8)
    status: SessionStatus
    planning_version: int = Field(..., ge=0)
    selected_plan_id: str | None = None
    created_at: datetime
    updated_at: datetime
    expires_at: datetime


class CreateSessionResponse(BaseModel):
    session: SessionSummary
    organizer_token: str


class ParticipantItem(BaseModel):
    model_config = _force_required("is_active")

    id: str
    session_id: str
    nickname: str
    origin_name: str
    origin_gcj02_lat: float
    origin_gcj02_lng: float
    travel_mode: TravelMode
    budget_max: int = Field(..., ge=10, le=5000)
    hard_avoid_tags: list[HardAvoidTag]
    prefer_categories: list[PreferCategory]
    is_active: bool = True
    source: ParticipantSource
    created_at: datetime
    updated_at: datetime


class GenerationJobBrief(BaseModel):
    job_id: str
    status: JobStatus
    stage: JobStage
    progress_percent: int = Field(..., ge=0, le=100)
    planning_version_snapshot: int
    created_at: datetime


class SessionDetailResponse(BaseModel):
    session: SessionSummary
    participants: list[ParticipantItem] = Field(..., max_length=8)
    weather_snapshot: WeatherSnapshot | None = None
    latest_job: GenerationJobBrief | None = None
    checkins: list[CheckinItem] = Field(..., max_length=8)
    shared_photos: list[SessionPhotoItem] = Field(default_factory=list, max_length=6)


class UpdateSessionRequest(BaseModel):
    title: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=40)] | None = None
    city: Annotated[str, StringConstraints(strip_whitespace=True, min_length=2, max_length=32)] | None = None
    target_time: datetime | None = None
    time_slot: TimeSlot | None = None
    mode: SessionMode | None = None
    expected_participants: int | None = Field(default=None, ge=2, le=8)
    clear_expected_participants: bool = False
    status: Literal["COMPLETED"] | None = None


class ParticipantUpsertRequest(BaseModel):
    nickname: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=24)]
    origin_name: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=64)]
    origin_gcj02_lat: float = Field(..., ge=-90.0, le=90.0)
    origin_gcj02_lng: float = Field(..., ge=-180.0, le=180.0)
    travel_mode: TravelMode
    budget_max: int = Field(..., ge=10, le=5000)
    hard_avoid_tags: list[HardAvoidTag] = Field(default_factory=list)
    prefer_categories: list[PreferCategory] = Field(default_factory=list)
    is_active: bool = True
    source: ParticipantSource = ParticipantSource.MANUAL


class ParticipantPatchRequest(BaseModel):
    nickname: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=24)] | None = None
    origin_name: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=64)] | None = None
    origin_gcj02_lat: float | None = Field(default=None, ge=-90.0, le=90.0)
    origin_gcj02_lng: float | None = Field(default=None, ge=-180.0, le=180.0)
    travel_mode: TravelMode | None = None
    budget_max: int | None = Field(default=None, ge=10, le=5000)
    hard_avoid_tags: list[HardAvoidTag] | None = None
    prefer_categories: list[PreferCategory] | None = None
    is_active: bool | None = None

    @model_validator(mode="after")
    def validate_atomic_origin(self) -> ParticipantPatchRequest:
        origin_fields = (self.origin_name, self.origin_gcj02_lat, self.origin_gcj02_lng)
        if any(v is not None for v in origin_fields) and not all(
            v is not None for v in origin_fields
        ):
            raise ValueError(
                "origin_name, origin_gcj02_lat, and origin_gcj02_lng must be provided together."
            )
        return self


class ParticipantMutationResponse(BaseModel):
    participant: ParticipantItem
    planning_version: int
    participant_count: int = Field(..., ge=0, le=8)


class BatchParticipantsRequest(BaseModel):
    replace_existing: bool = False
    participants: list[ParticipantUpsertRequest] = Field(..., min_length=1, max_length=8)


class BatchParticipantsResponse(BaseModel):
    participants: list[ParticipantItem]
    planning_version: int
    participant_count: int = Field(..., ge=0, le=8)


class ParticipantDeleteResponse(BaseModel):
    deleted_id: str
    planning_version: int
    participant_count: int = Field(..., ge=0, le=8)


class ParseChatRequest(BaseModel):
    raw_text: Annotated[str, StringConstraints(strip_whitespace=True, min_length=4, max_length=4000)]


class ParticipantDraft(BaseModel):
    nickname: str
    origin_text: str | None = None
    origin_name: str | None = None
    origin_gcj02_lat: float | None = None
    origin_gcj02_lng: float | None = None
    travel_mode: TravelMode
    budget_max: int | None = None
    hard_avoid_tags: list[HardAvoidTag]
    prefer_categories: list[PreferCategory]
    needs_origin_confirm: bool


class ParseChatResponse(BaseModel):
    drafts: list[ParticipantDraft] = Field(..., max_length=8)
    degradations: list[DegradationCode]


# =========================================================================
# Public Two-State H5 (ZERO voting_plans)
# =========================================================================


class PublicSessionResponse(BaseModel):
    model_config = _force_required("max_participants")

    share_code: str
    title: str
    city: str
    target_time: datetime
    time_slot: TimeSlot
    mode: SessionMode
    status: SessionStatus
    expires_at: datetime
    participant_count: int = Field(..., ge=0, le=8)
    expected_participants: int | None = Field(default=None, ge=2, le=8)
    max_participants: Literal[8] = 8
    submitted_nicknames: list[str]
    quick_landmarks: list[GeoCandidate]
    has_draft_plans: bool = False
    confirmed_plan: PublicConfirmedPlan | None = None
    checkins: list[CheckinItem] = Field(..., max_length=8)
    shared_photos: list[SessionPhotoItem] = Field(default_factory=list, max_length=6)


class CheckinUpsertRequest(BaseModel):
    nickname: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=24)]
    status: CheckinStatus
    seat_note: str | None = Field(default=None, max_length=40)


class CheckinBoardResponse(BaseModel):
    checkins: list[CheckinItem] = Field(..., max_length=8)


class AfterPartyRequest(BaseModel):
    whitelist_poi_ids: list[str] = Field(default_factory=list, max_length=200)
    blacklist_poi_ids: list[str] = Field(default_factory=list, max_length=500)


class AfterPartyCandidate(BaseModel):
    poi: PoiDetail
    same_mall_complex: bool
    walk_seconds: int = Field(..., ge=0)


class AfterPartyResponse(BaseModel):
    model_config = _force_required("cache_only")

    session_id: str
    anchor_dining_name: str
    cache_only: Literal[True] = True
    candidates: list[AfterPartyCandidate] = Field(..., max_length=5)


class PublicParticipantSubmitRequest(BaseModel):
    nickname: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=24)]
    origin_name: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=64)]
    origin_gcj02_lat: float = Field(..., ge=-90.0, le=90.0)
    origin_gcj02_lng: float = Field(..., ge=-180.0, le=180.0)
    travel_mode: TravelMode
    budget_max: int = Field(..., ge=10, le=5000)
    hard_avoid_tags: list[HardAvoidTag] = Field(default_factory=list)
    prefer_categories: list[PreferCategory] = Field(default_factory=list)


class PublicParticipantSubmitResponse(BaseModel):
    model_config = _force_required("max_participants")

    participant_id: str
    nickname: str
    updated: bool
    participant_count: int = Field(..., ge=1, le=8)
    max_participants: Literal[8] = 8


# =========================================================================
# Planning, Polling, Relaxation, Swap, Confirm
# =========================================================================


class RelaxationPatch(BaseModel):
    override_mode: SessionMode | None = None
    override_min_budget: int | None = Field(default=None, ge=10, le=5000)
    allow_unknown_cost: bool | None = None
    max_walk_meters: int | None = Field(default=None, ge=300, le=2000)
    ignore_soft_preferences: bool | None = None


class RelaxationOption(BaseModel):
    action_type: RelaxationActionType
    label: str
    description: str
    patch_payload: RelaxationPatch


class ConflictPayload(BaseModel):
    reason: str
    relaxation_options: list[RelaxationOption] = Field(..., min_length=1, max_length=3)


class GeneratePlansRequest(BaseModel):
    whitelist_poi_ids: list[str] = Field(default_factory=list, max_length=200)
    blacklist_poi_ids: list[str] = Field(default_factory=list, max_length=500)
    force_recalculate: bool = False
    relaxation_patch: RelaxationPatch | None = None


class PlansResultBundle(BaseModel):
    session_id: str
    job_id: str
    planning_version_snapshot: int
    current_planning_version: int
    is_stale: bool
    weather_snapshot: WeatherSnapshot | None = None
    candidate_hubs: list[HubCandidateSummary] = Field(..., max_length=3)
    plans: list[RecommendationPlan]
    degradations: list[DegradationCode]


class GenerationJobResponse(BaseModel):
    model_config = _force_required("poll_after_ms")

    job_id: str
    session_id: str
    status: JobStatus
    stage: JobStage
    stage_message: str | None = None
    progress_percent: int = Field(..., ge=0, le=100)
    planning_version_snapshot: int
    poll_after_ms: int = Field(default=1000, ge=500, le=5000)
    degradations: list[DegradationCode]
    result: PlansResultBundle | None = None
    conflict: ConflictPayload | None = None
    error: ErrorDetail | None = None
    created_at: datetime
    updated_at: datetime
    finished_at: datetime | None = None


class SwapPlanRequest(BaseModel):
    target: SwapTarget
    exclude_poi_ids: list[
        Annotated[str, StringConstraints(strip_whitespace=True, max_length=64)]
    ] = Field(default_factory=list, max_length=100)


class SwapPlanResponse(BaseModel):
    plan: RecommendationPlan
    remaining_candidates_count: int = Field(..., ge=0)


class ConfirmPlanRequest(BaseModel):
    plan_id: str


class ConfirmPlanResponse(BaseModel):
    session: SessionSummary
    confirmed_plan: RecommendationPlan
    public_confirmed_plan: PublicConfirmedPlan
