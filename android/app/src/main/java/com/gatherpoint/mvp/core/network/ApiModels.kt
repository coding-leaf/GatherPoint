package com.gatherpoint.mvp.core.network

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * Shared JSON codec aligned with the FastAPI OpenAPI 3.1.0 contract (v2.2.0).
 * - `ignoreUnknownKeys`: forward-compatible against additive server fields.
 * - `explicitNulls = false`: omits null fields in PATCH / optional requests.
 */
@OptIn(ExperimentalSerializationApi::class)
val GatherPointJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    isLenient = true
    coerceInputValues = true
}

// =========================================================================
// Foundation Enums & Models (server/app/schemas/foundation.py)
// =========================================================================

@Serializable
enum class DegradationCode {
    @SerialName("LLM_UNAVAILABLE_FALLBACK_RULES") LLM_UNAVAILABLE_FALLBACK_RULES,
    @SerialName("LLM_TIMEOUT_FALLBACK_RULES") LLM_TIMEOUT_FALLBACK_RULES,
    @SerialName("WEATHER_QUOTA_CIRCUIT_OPEN") WEATHER_QUOTA_CIRCUIT_OPEN,
    @SerialName("WEATHER_UNAVAILABLE_SKIPPED") WEATHER_UNAVAILABLE_SKIPPED,
    @SerialName("WEATHER_OUT_OF_7D_RANGE") WEATHER_OUT_OF_7D_RANGE,
    @SerialName("AMAP_TRANSIT_FALLBACK_DRIVE") AMAP_TRANSIT_FALLBACK_DRIVE,
    @SerialName("COST_UNKNOWN_INCLUDED") COST_UNKNOWN_INCLUDED,
    @SerialName("WEATHER_ALERT_UNAVAILABLE") WEATHER_ALERT_UNAVAILABLE,
    @SerialName("WEATHER_MINUTELY_UNAVAILABLE") WEATHER_MINUTELY_UNAVAILABLE,
    @SerialName("HOLIDAY_DATA_UNAVAILABLE") HOLIDAY_DATA_UNAVAILABLE,
    @SerialName("AMAP_NEARBY_UNAVAILABLE") AMAP_NEARBY_UNAVAILABLE,
    @SerialName("AMAP_TRANSIT_UNAVAILABLE") AMAP_TRANSIT_UNAVAILABLE,
    @SerialName("AMAP_BICYCLING_UNAVAILABLE") AMAP_BICYCLING_UNAVAILABLE,
    @SerialName("AMAP_QUOTA_CIRCUIT_OPEN") AMAP_QUOTA_CIRCUIT_OPEN,
    @SerialName("LLM_VISION_UNAVAILABLE") LLM_VISION_UNAVAILABLE,
    @SerialName("IMAGE_PARTIAL_READ") IMAGE_PARTIAL_READ,
    @SerialName("STREAM_INTERRUPTED") STREAM_INTERRUPTED,
    @SerialName("STALE_CACHE_FALLBACK") STALE_CACHE_FALLBACK,
}

@Serializable
enum class ErrorCode {
    @SerialName("VALIDATION_ERROR") VALIDATION_ERROR,
    @SerialName("UNAUTHORIZED_ORGANIZER") UNAUTHORIZED_ORGANIZER,
    @SerialName("DEVICE_ID_REQUIRED") DEVICE_ID_REQUIRED,
    @SerialName("SESSION_NOT_FOUND") SESSION_NOT_FOUND,
    @SerialName("SESSION_EXPIRED") SESSION_EXPIRED,
    @SerialName("SESSION_LOCKED") SESSION_LOCKED,
    @SerialName("PARTICIPANT_LIMIT_REACHED") PARTICIPANT_LIMIT_REACHED,
    @SerialName("PARTICIPANT_NOT_FOUND") PARTICIPANT_NOT_FOUND,
    @SerialName("INSUFFICIENT_PARTICIPANTS") INSUFFICIENT_PARTICIPANTS,
    @SerialName("JOB_NOT_FOUND") JOB_NOT_FOUND,
    @SerialName("PLAN_NOT_FOUND") PLAN_NOT_FOUND,
    @SerialName("NO_MORE_SWAP_CANDIDATES") NO_MORE_SWAP_CANDIDATES,
    @SerialName("CONSTRAINTS_UNSATISFIABLE") CONSTRAINTS_UNSATISFIABLE,
    @SerialName("AMAP_QUOTA_EXCEEDED") AMAP_QUOTA_EXCEEDED,
    @SerialName("AMAP_DIRECTION_FAILED") AMAP_DIRECTION_FAILED,
    @SerialName("IMAGE_TOO_LARGE") IMAGE_TOO_LARGE,
    @SerialName("UNSUPPORTED_MEDIA_TYPE") UNSUPPORTED_MEDIA_TYPE,
    @SerialName("IMAGE_UNREADABLE") IMAGE_UNREADABLE,
    @SerialName("THREAD_NOT_FOUND") THREAD_NOT_FOUND,
    @SerialName("AI_PROVIDER_UNAVAILABLE") AI_PROVIDER_UNAVAILABLE,
    @SerialName("EXTERNAL_UPSTREAM_ERROR") EXTERNAL_UPSTREAM_ERROR,
    @SerialName("RATE_LIMITED") RATE_LIMITED,
    @SerialName("STORAGE_QUOTA_EXCEEDED") STORAGE_QUOTA_EXCEEDED,
    @SerialName("INTERNAL_ERROR") INTERNAL_ERROR,
}

@Serializable
data class Gcj02Point(
    @SerialName("gcj02_lat") val gcj02Lat: Double,
    @SerialName("gcj02_lng") val gcj02Lng: Double,
    @SerialName("crs") val crs: String = "GCJ-02",
)

@Serializable
data class CacheMeta(
    @SerialName("cache_hit") val cacheHit: Boolean,
    @SerialName("cache_bucket") val cacheBucket: String,
    @SerialName("cached_at") val cachedAt: String,
    @SerialName("ttl_seconds_remaining") val ttlSecondsRemaining: Int,
    @SerialName("is_stale") val isStale: Boolean,
)

@Serializable
data class ErrorDetail(
    @SerialName("code") val code: ErrorCode,
    @SerialName("message") val message: String,
    @SerialName("retryable") val retryable: Boolean,
    @SerialName("details") val details: Map<String, JsonElement>? = null,
    @SerialName("request_id") val requestId: String,
)

@Serializable
data class ErrorResponse(
    @SerialName("error") val error: ErrorDetail,
)

@Serializable
data class QuotaStatusItem(
    @SerialName("provider") val provider: String,
    @SerialName("quota_bucket") val quotaBucket: String,
    @SerialName("year_month") val yearMonth: String,
    @SerialName("call_count") val callCount: Int,
    @SerialName("hard_limit") val hardLimit: Int,
    @SerialName("day_key") val dayKey: String? = null,
    @SerialName("day_call_count") val dayCallCount: Int? = null,
    @SerialName("day_hard_limit") val dayHardLimit: Int? = null,
    @SerialName("circuit_open") val circuitOpen: Boolean,
)

@Serializable
data class HealthResponse(
    @SerialName("status") val status: String,
    @SerialName("sqlite_wal") val sqliteWal: Boolean,
    @SerialName("llm_configured") val llmConfigured: Boolean,
    @SerialName("weather_configured") val weatherConfigured: Boolean,
    @SerialName("quotas") val quotas: List<QuotaStatusItem> = emptyList(),
    @SerialName("server_time") val serverTime: String,
)

@Serializable
data class GeoSearchRequest(
    @SerialName("city") val city: String,
    @SerialName("keyword") val keyword: String,
)

@Serializable
data class GeoCandidate(
    @SerialName("poi_id") val poiId: String? = null,
    @SerialName("name") val name: String,
    @SerialName("address") val address: String,
    @SerialName("district") val district: String,
    @SerialName("gcj02_lat") val gcj02Lat: Double,
    @SerialName("gcj02_lng") val gcj02Lng: Double,
)

@Serializable
data class GeoSearchResponse(
    @SerialName("city") val city: String,
    @SerialName("keyword") val keyword: String,
    @SerialName("cache_hit") val cacheHit: Boolean,
    @SerialName("cache") val cache: CacheMeta? = null,
    @SerialName("candidates") val candidates: List<GeoCandidate> = emptyList(),
)

// =========================================================================
// Party & Planning Enums (server/app/schemas/party.py)
// =========================================================================

@Serializable
enum class SessionMode {
    @SerialName("DINING_ONLY") DINING_ONLY,
    @SerialName("COMBO") COMBO,
}

@Serializable
enum class TimeSlot {
    @SerialName("LUNCH") LUNCH,
    @SerialName("AFTERNOON_TEA") AFTERNOON_TEA,
    @SerialName("DINNER") DINNER,
    @SerialName("LATE_NIGHT") LATE_NIGHT,
}

@Serializable
enum class SessionStatus {
    @SerialName("COLLECTING") COLLECTING,
    @SerialName("GENERATED") GENERATED,
    @SerialName("CONFIRMED") CONFIRMED,
    @SerialName("COMPLETED") COMPLETED,
}

@Serializable
enum class TravelMode {
    @SerialName("TRANSIT") TRANSIT,
    @SerialName("TAXI") TAXI,
    @SerialName("DRIVING") DRIVING,
    @SerialName("WALKING") WALKING,
}

@Serializable
enum class ParticipantSource {
    @SerialName("MANUAL") MANUAL,
    @SerialName("CHAT_AI") CHAT_AI,
    @SerialName("CHAT_IMAGE_AI") CHAT_IMAGE_AI,
    @SerialName("WEB_FORM") WEB_FORM,
}

@Serializable
enum class CategoryGroup {
    @SerialName("DINING") DINING,
    @SerialName("ENTERTAINMENT") ENTERTAINMENT,
    @SerialName("LIGHT_SOCIAL") LIGHT_SOCIAL,
}

@Serializable
enum class IndoorFlag {
    @SerialName("INDOOR") INDOOR,
    @SerialName("OUTDOOR") OUTDOOR,
    @SerialName("MALL_COMPLEX") MALL_COMPLEX,
    @SerialName("UNKNOWN") UNKNOWN,
}

@Serializable
enum class TagSource {
    @SerialName("LLM") LLM,
    @SerialName("RULE_FALLBACK") RULE_FALLBACK,
}

@Serializable
enum class JobStatus {
    @SerialName("QUEUED") QUEUED,
    @SerialName("RUNNING") RUNNING,
    @SerialName("SUCCEEDED") SUCCEEDED,
    @SerialName("CONFLICT") CONFLICT,
    @SerialName("FAILED") FAILED,
}

@Serializable
enum class JobStage {
    @SerialName("INIT") INIT,
    @SerialName("CALC_HUB") CALC_HUB,
    @SerialName("FETCH_WEATHER_AND_POI") FETCH_WEATHER_AND_POI,
    @SerialName("AI_TAGGING") AI_TAGGING,
    @SerialName("RANKING") RANKING,
    @SerialName("DONE") DONE,
}

@Serializable
enum class SwapTarget {
    @SerialName("DINING") DINING,
    @SerialName("AFTER") AFTER,
}

@Serializable
enum class CheckinStatus {
    @SerialName("NOT_STARTED") NOT_STARTED,
    @SerialName("ON_THE_WAY") ON_THE_WAY,
    @SerialName("ARRIVING_SOON") ARRIVING_SOON,
    @SerialName("ARRIVED") ARRIVED,
}

@Serializable
enum class CarpoolHintType {
    @SerialName("SAME_AREA_BUDDY") SAME_AREA_BUDDY,
    @SerialName("DRIVE_PICKUP_MATCH") DRIVE_PICKUP_MATCH,
}

@Serializable
enum class HardAvoidTag {
    @SerialName("NO_SPICY") NO_SPICY,
    @SerialName("NO_SEAFOOD") NO_SEAFOOD,
    @SerialName("HALAL") HALAL,
    @SerialName("NO_BEEF_LAMB") NO_BEEF_LAMB,
    @SerialName("VEGETARIAN") VEGETARIAN,
    @SerialName("NO_ALCOHOL") NO_ALCOHOL,
}

@Serializable
enum class DietaryCompatTag {
    @SerialName("COMPAT_NO_SPICY") COMPAT_NO_SPICY,
    @SerialName("COMPAT_NO_SEAFOOD") COMPAT_NO_SEAFOOD,
    @SerialName("COMPAT_HALAL") COMPAT_HALAL,
    @SerialName("COMPAT_NO_BEEF_LAMB") COMPAT_NO_BEEF_LAMB,
    @SerialName("COMPAT_VEGETARIAN") COMPAT_VEGETARIAN,
    @SerialName("COMPAT_NO_ALCOHOL") COMPAT_NO_ALCOHOL,
}

@Serializable
enum class PreferCategory {
    @SerialName("HOTPOT") HOTPOT,
    @SerialName("BBQ") BBQ,
    @SerialName("SICHUAN_HUNAN") SICHUAN_HUNAN,
    @SerialName("CANTON_ZHEJIANG") CANTON_ZHEJIANG,
    @SerialName("REGIONAL_CN") REGIONAL_CN,
    @SerialName("BUFFET") BUFFET,
    @SerialName("JAPANESE_KOREAN") JAPANESE_KOREAN,
    @SerialName("WESTERN") WESTERN,
    @SerialName("KTV") KTV,
    @SerialName("BOARD_GAME") BOARD_GAME,
    @SerialName("BILLIARDS") BILLIARDS,
    @SerialName("ARCADE_CAFE") ARCADE_CAFE,
    @SerialName("CINEMA") CINEMA,
    @SerialName("COFFEE_TEA_DESSERT") COFFEE_TEA_DESSERT,
    @SerialName("LOUNGE_BAR") LOUNGE_BAR,
    @SerialName("MUSEUM_PARK") MUSEUM_PARK,
}

@Serializable
enum class VibeTag {
    @SerialName("GOOD_FOR_CHAT") GOOD_FOR_CHAT,
    @SerialName("LIVELY") LIVELY,
    @SerialName("QUIET_COZY") QUIET_COZY,
    @SerialName("PRIVATE_BOOTH") PRIVATE_BOOTH,
    @SerialName("LATE_NIGHT_OK") LATE_NIGHT_OK,
    @SerialName("MALL_INDOOR") MALL_INDOOR,
    @SerialName("STUDENT_BUDGET") STUDENT_BUDGET,
    @SerialName("GROUP_FAVORITE") GROUP_FAVORITE,
}

@Serializable
enum class RelaxationActionType {
    @SerialName("SWITCH_TO_DINING_ONLY") SWITCH_TO_DINING_ONLY,
    @SerialName("RAISE_MIN_BUDGET") RAISE_MIN_BUDGET,
    @SerialName("RELAX_SOFT_PREFERENCES") RELAX_SOFT_PREFERENCES,
    @SerialName("INCLUDE_UNKNOWN_COST") INCLUDE_UNKNOWN_COST,
    @SerialName("ALLOW_LONGER_WALK") ALLOW_LONGER_WALK,
}

// =========================================================================
// Party & Planning Domain Models
// =========================================================================

@Serializable
data class WeatherSnapshot(
    @SerialName("city") val city: String,
    @SerialName("text") val text: String,
    @SerialName("icon_code") val iconCode: String? = null,
    @SerialName("temp_c") val tempC: Double,
    @SerialName("precip_mm") val precipMm: Double,
    @SerialName("wind_scale") val windScale: String? = null,
    @SerialName("is_rainy_or_extreme") val isRainyOrExtreme: Boolean,
    @SerialName("advice") val advice: String,
    @SerialName("fetched_at") val fetchedAt: String,
)

@Serializable
data class PoiDetail(
    @SerialName("poi_id") val poiId: String,
    @SerialName("name") val name: String,
    @SerialName("category_group") val categoryGroup: CategoryGroup,
    @SerialName("typecode") val typecode: String,
    @SerialName("gcj02_lat") val gcj02Lat: Double,
    @SerialName("gcj02_lng") val gcj02Lng: Double,
    @SerialName("business_area") val businessArea: String? = null,
    @SerialName("indoor_cpid") val indoorCpid: String? = null,
    @SerialName("floor_display") val floorDisplay: String? = null,
    @SerialName("address") val address: String,
    @SerialName("tel") val tel: String? = null,
    @SerialName("rating") val rating: Double? = null,
    @SerialName("avg_cost") val avgCost: Int? = null,
    @SerialName("cost_display") val costDisplay: String,
    @SerialName("photo_urls") val photoUrls: List<String> = emptyList(),
    @SerialName("opentime_raw") val opentimeRaw: String? = null,
    @SerialName("opentime_display") val opentimeDisplay: String,
    @SerialName("is_group_friendly") val isGroupFriendly: Boolean? = null,
    @SerialName("indoor_flag") val indoorFlag: IndoorFlag = IndoorFlag.UNKNOWN,
    @SerialName("dietary_tags") val dietaryTags: List<DietaryCompatTag> = emptyList(),
    @SerialName("vibe_tags") val vibeTags: List<VibeTag> = emptyList(),
    @SerialName("tag_source") val tagSource: TagSource? = null,
    @SerialName("is_whitelisted") val isWhitelisted: Boolean = false,
    @SerialName("amap_nav_uri") val amapNavUri: String,
)

@Serializable
data class PublicPoiCard(
    @SerialName("poi_id") val poiId: String,
    @SerialName("name") val name: String,
    @SerialName("category_group") val categoryGroup: CategoryGroup,
    @SerialName("gcj02_lat") val gcj02Lat: Double,
    @SerialName("gcj02_lng") val gcj02Lng: Double,
    @SerialName("business_area") val businessArea: String? = null,
    @SerialName("indoor_cpid") val indoorCpid: String? = null,
    @SerialName("floor_display") val floorDisplay: String? = null,
    @SerialName("address") val address: String,
    @SerialName("tel") val tel: String? = null,
    @SerialName("rating") val rating: Double? = null,
    @SerialName("avg_cost") val avgCost: Int? = null,
    @SerialName("cost_display") val costDisplay: String,
    @SerialName("photo_urls") val photoUrls: List<String> = emptyList(),
    @SerialName("opentime_display") val opentimeDisplay: String,
    @SerialName("indoor_flag") val indoorFlag: IndoorFlag = IndoorFlag.UNKNOWN,
    @SerialName("vibe_tags") val vibeTags: List<VibeTag> = emptyList(),
    @SerialName("amap_nav_uri") val amapNavUri: String,
)

@Serializable
data class MemberCommute(
    @SerialName("participant_id") val participantId: String,
    @SerialName("nickname") val nickname: String,
    @SerialName("origin_name") val originName: String,
    @SerialName("travel_mode") val travelMode: TravelMode,
    @SerialName("duration_minutes") val durationMinutes: Int,
    @SerialName("distance_meters") val distanceMeters: Int,
)

@Serializable
data class PublicMemberCommute(
    @SerialName("nickname") val nickname: String,
    @SerialName("travel_mode") val travelMode: TravelMode,
    @SerialName("duration_minutes") val durationMinutes: Int,
)

@Serializable
data class HubCandidateSummary(
    @SerialName("hub_id") val hubId: String,
    @SerialName("hub_name") val hubName: String,
    @SerialName("gcj02_lat") val gcj02Lat: Double,
    @SerialName("gcj02_lng") val gcj02Lng: Double,
    @SerialName("fairness_cost") val fairnessCost: Double,
    @SerialName("max_commute_minutes") val maxCommuteMinutes: Int,
    @SerialName("avg_commute_minutes") val avgCommuteMinutes: Double,
    @SerialName("commute_stddev_minutes") val commuteStddevMinutes: Double,
    @SerialName("member_commutes") val memberCommutes: List<MemberCommute> = emptyList(),
)

@Serializable
data class ScoreBreakdown(
    @SerialName("fairness_score") val fairnessScore: Int,
    @SerialName("budget_score") val budgetScore: Int,
    @SerialName("preference_score") val preferenceScore: Int,
    @SerialName("quality_score") val qualityScore: Int,
    @SerialName("bonus_score") val bonusScore: Int,
)

@Serializable
data class CarpoolHint(
    @SerialName("hint_type") val hintType: CarpoolHintType,
    @SerialName("member_nicknames") val memberNicknames: List<String> = emptyList(),
    @SerialName("message") val message: String,
)

@Serializable
data class CheckinItem(
    @SerialName("nickname") val nickname: String,
    @SerialName("status") val status: CheckinStatus,
    @SerialName("seat_note") val seatNote: String? = null,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class SessionPhotoItem(
    @SerialName("photo_id") val photoId: String,
    @SerialName("url") val url: String,
    @SerialName("mime_type") val mimeType: String,
    @SerialName("size_bytes") val sizeBytes: Int,
    @SerialName("caption") val caption: String? = null,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class SessionPhotoDeleteResponse(
    @SerialName("deleted_photo_id") val deletedPhotoId: String,
    @SerialName("remaining_count") val remainingCount: Int,
)

@Serializable
data class RecommendationPlan(
    @SerialName("plan_id") val planId: String,
    @SerialName("session_id") val sessionId: String,
    @SerialName("hub_id") val hubId: String,
    @SerialName("hub_name") val hubName: String,
    @SerialName("hub_gcj02_lat") val hubGcj02Lat: Double,
    @SerialName("hub_gcj02_lng") val hubGcj02Lng: Double,
    @SerialName("rank_order") val rankOrder: Int,
    @SerialName("dining_poi") val diningPoi: PoiDetail,
    @SerialName("after_poi") val afterPoi: PoiDetail? = null,
    @SerialName("same_mall_complex") val sameMallComplex: Boolean = false,
    @SerialName("walk_seconds_between") val walkSecondsBetween: Int? = null,
    @SerialName("member_commutes") val memberCommutes: List<MemberCommute> = emptyList(),
    @SerialName("total_cost_estimate") val totalCostEstimate: Int? = null,
    @SerialName("cost_complete_flag") val costCompleteFlag: Boolean,
    @SerialName("total_cost_display") val totalCostDisplay: String,
    @SerialName("match_score") val matchScore: Int,
    @SerialName("score_breakdown") val scoreBreakdown: ScoreBreakdown,
    @SerialName("explain_reasons") val explainReasons: List<String> = emptyList(),
    @SerialName("carpool_hints") val carpoolHints: List<CarpoolHint> = emptyList(),
    @SerialName("dining_swap_remaining") val diningSwapRemaining: Int,
    @SerialName("after_swap_remaining") val afterSwapRemaining: Int,
)

@Serializable
data class PublicConfirmedPlan(
    @SerialName("plan_id") val planId: String,
    @SerialName("hub_name") val hubName: String,
    @SerialName("hub_gcj02_lat") val hubGcj02Lat: Double,
    @SerialName("hub_gcj02_lng") val hubGcj02Lng: Double,
    @SerialName("weather_summary") val weatherSummary: String? = null,
    @SerialName("weather_is_rainy") val weatherIsRainy: Boolean = false,
    @SerialName("dining_poi") val diningPoi: PublicPoiCard,
    @SerialName("after_poi") val afterPoi: PublicPoiCard? = null,
    @SerialName("same_mall_complex") val sameMallComplex: Boolean = false,
    @SerialName("walk_seconds_between") val walkSecondsBetween: Int? = null,
    @SerialName("total_cost_estimate") val totalCostEstimate: Int? = null,
    @SerialName("cost_complete_flag") val costCompleteFlag: Boolean,
    @SerialName("total_cost_display") val totalCostDisplay: String,
    @SerialName("match_score") val matchScore: Int,
    @SerialName("explain_reasons") val explainReasons: List<String> = emptyList(),
    @SerialName("carpool_hints") val carpoolHints: List<CarpoolHint> = emptyList(),
    @SerialName("member_commutes") val memberCommutes: List<PublicMemberCommute> = emptyList(),
    @SerialName("confirmed_at") val confirmedAt: String,
)

// =========================================================================
// Sessions & Participants DTOs
// =========================================================================

@Serializable
data class CreateSessionRequest(
    @SerialName("title") val title: String = "周五小聚",
    @SerialName("city") val city: String,
    @SerialName("target_time") val targetTime: String,
    @SerialName("time_slot") val timeSlot: TimeSlot,
    @SerialName("mode") val mode: SessionMode,
    @SerialName("expected_participants") val expectedParticipants: Int? = null,
)

@Serializable
data class SessionSummary(
    @SerialName("session_id") val sessionId: String,
    @SerialName("share_code") val shareCode: String,
    @SerialName("join_url") val joinUrl: String,
    @SerialName("title") val title: String,
    @SerialName("city") val city: String,
    @SerialName("target_time") val targetTime: String,
    @SerialName("time_slot") val timeSlot: TimeSlot,
    @SerialName("mode") val mode: SessionMode,
    @SerialName("status") val status: SessionStatus,
    @SerialName("planning_version") val planningVersion: Int,
    @SerialName("expected_participants") val expectedParticipants: Int? = null,
    @SerialName("selected_plan_id") val selectedPlanId: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("expires_at") val expiresAt: String,
)

@Serializable
data class CreateSessionResponse(
    @SerialName("session") val session: SessionSummary,
    @SerialName("organizer_token") val organizerToken: String,
)

@Serializable
data class ParticipantItem(
    @SerialName("id") val id: String,
    @SerialName("session_id") val sessionId: String,
    @SerialName("nickname") val nickname: String,
    @SerialName("origin_name") val originName: String,
    @SerialName("origin_gcj02_lat") val originGcj02Lat: Double,
    @SerialName("origin_gcj02_lng") val originGcj02Lng: Double,
    @SerialName("travel_mode") val travelMode: TravelMode,
    @SerialName("budget_max") val budgetMax: Int,
    @SerialName("hard_avoid_tags") val hardAvoidTags: List<HardAvoidTag> = emptyList(),
    @SerialName("prefer_categories") val preferCategories: List<PreferCategory> = emptyList(),
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("source") val source: ParticipantSource,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class GenerationJobBrief(
    @SerialName("job_id") val jobId: String,
    @SerialName("status") val status: JobStatus,
    @SerialName("stage") val stage: JobStage,
    @SerialName("progress_percent") val progressPercent: Int,
    @SerialName("planning_version_snapshot") val planningVersionSnapshot: Int,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class SessionDetailResponse(
    @SerialName("session") val session: SessionSummary,
    @SerialName("participants") val participants: List<ParticipantItem> = emptyList(),
    @SerialName("weather_snapshot") val weatherSnapshot: WeatherSnapshot? = null,
    @SerialName("latest_job") val latestJob: GenerationJobBrief? = null,
    @SerialName("checkins") val checkins: List<CheckinItem> = emptyList(),
    @SerialName("shared_photos") val sharedPhotos: List<SessionPhotoItem> = emptyList(),
)

@Serializable
data class UpdateSessionRequest(
    @SerialName("title") val title: String? = null,
    @SerialName("city") val city: String? = null,
    @SerialName("target_time") val targetTime: String? = null,
    @SerialName("time_slot") val timeSlot: TimeSlot? = null,
    @SerialName("mode") val mode: SessionMode? = null,
    @SerialName("expected_participants") val expectedParticipants: Int? = null,
    @SerialName("clear_expected_participants") val clearExpectedParticipants: Boolean? = null,
    @SerialName("status") val status: String? = null, // Only "COMPLETED" is accepted by server
)

@Serializable
data class ParticipantUpsertRequest(
    @SerialName("nickname") val nickname: String,
    @SerialName("origin_name") val originName: String,
    @SerialName("origin_gcj02_lat") val originGcj02Lat: Double,
    @SerialName("origin_gcj02_lng") val originGcj02Lng: Double,
    @SerialName("travel_mode") val travelMode: TravelMode,
    @SerialName("budget_max") val budgetMax: Int,
    @SerialName("hard_avoid_tags") val hardAvoidTags: List<HardAvoidTag> = emptyList(),
    @SerialName("prefer_categories") val preferCategories: List<PreferCategory> = emptyList(),
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("source") val source: ParticipantSource = ParticipantSource.MANUAL,
)

@Serializable
data class ParticipantPatchRequest(
    @SerialName("nickname") val nickname: String? = null,
    @SerialName("origin_name") val originName: String? = null,
    @SerialName("origin_gcj02_lat") val originGcj02Lat: Double? = null,
    @SerialName("origin_gcj02_lng") val originGcj02Lng: Double? = null,
    @SerialName("travel_mode") val travelMode: TravelMode? = null,
    @SerialName("budget_max") val budgetMax: Int? = null,
    @SerialName("hard_avoid_tags") val hardAvoidTags: List<HardAvoidTag>? = null,
    @SerialName("prefer_categories") val preferCategories: List<PreferCategory>? = null,
    @SerialName("is_active") val isActive: Boolean? = null,
)

@Serializable
data class ParticipantMutationResponse(
    @SerialName("participant") val participant: ParticipantItem,
    @SerialName("planning_version") val planningVersion: Int,
    @SerialName("participant_count") val participantCount: Int,
)

@Serializable
data class BatchParticipantsRequest(
    @SerialName("replace_existing") val replaceExisting: Boolean = false,
    @SerialName("participants") val participants: List<ParticipantUpsertRequest>,
)

@Serializable
data class BatchParticipantsResponse(
    @SerialName("participants") val participants: List<ParticipantItem> = emptyList(),
    @SerialName("planning_version") val planningVersion: Int,
    @SerialName("participant_count") val participantCount: Int,
)

@Serializable
data class ParticipantDeleteResponse(
    @SerialName("deleted_id") val deletedId: String,
    @SerialName("planning_version") val planningVersion: Int,
    @SerialName("participant_count") val participantCount: Int,
)

@Serializable
data class ParseChatRequest(
    @SerialName("raw_text") val rawText: String,
)

@Serializable
data class ParticipantDraft(
    @SerialName("nickname") val nickname: String,
    @SerialName("origin_text") val originText: String? = null,
    @SerialName("origin_name") val originName: String? = null,
    @SerialName("origin_gcj02_lat") val originGcj02Lat: Double? = null,
    @SerialName("origin_gcj02_lng") val originGcj02Lng: Double? = null,
    @SerialName("travel_mode") val travelMode: TravelMode = TravelMode.TRANSIT,
    @SerialName("budget_max") val budgetMax: Int? = null,
    @SerialName("hard_avoid_tags") val hardAvoidTags: List<HardAvoidTag> = emptyList(),
    @SerialName("prefer_categories") val preferCategories: List<PreferCategory> = emptyList(),
    @SerialName("needs_origin_confirm") val needsOriginConfirm: Boolean = true,
)

@Serializable
data class ParseChatResponse(
    @SerialName("drafts") val drafts: List<ParticipantDraft> = emptyList(),
    @SerialName("degradations") val degradations: List<DegradationCode> = emptyList(),
)

// =========================================================================
// Public Two-State H5 DTOs
// =========================================================================

@Serializable
data class PublicSessionResponse(
    @SerialName("share_code") val shareCode: String,
    @SerialName("title") val title: String,
    @SerialName("city") val city: String,
    @SerialName("target_time") val targetTime: String,
    @SerialName("time_slot") val timeSlot: TimeSlot,
    @SerialName("mode") val mode: SessionMode,
    @SerialName("status") val status: SessionStatus,
    @SerialName("expires_at") val expiresAt: String,
    @SerialName("participant_count") val participantCount: Int,
    @SerialName("expected_participants") val expectedParticipants: Int? = null,
    @SerialName("max_participants") val maxParticipants: Int = 8,
    @SerialName("submitted_nicknames") val submittedNicknames: List<String> = emptyList(),
    @SerialName("quick_landmarks") val quickLandmarks: List<GeoCandidate> = emptyList(),
    @SerialName("has_draft_plans") val hasDraftPlans: Boolean = false,
    @SerialName("confirmed_plan") val confirmedPlan: PublicConfirmedPlan? = null,
    @SerialName("checkins") val checkins: List<CheckinItem> = emptyList(),
    @SerialName("shared_photos") val sharedPhotos: List<SessionPhotoItem> = emptyList(),
)

@Serializable
data class CheckinUpsertRequest(
    @SerialName("nickname") val nickname: String,
    @SerialName("status") val status: CheckinStatus,
    @SerialName("seat_note") val seatNote: String? = null,
)

@Serializable
data class CheckinBoardResponse(
    @SerialName("checkins") val checkins: List<CheckinItem> = emptyList(),
)

@Serializable
data class PublicParticipantSubmitRequest(
    @SerialName("nickname") val nickname: String,
    @SerialName("origin_name") val originName: String,
    @SerialName("origin_gcj02_lat") val originGcj02Lat: Double,
    @SerialName("origin_gcj02_lng") val originGcj02Lng: Double,
    @SerialName("travel_mode") val travelMode: TravelMode,
    @SerialName("budget_max") val budgetMax: Int,
    @SerialName("hard_avoid_tags") val hardAvoidTags: List<HardAvoidTag> = emptyList(),
    @SerialName("prefer_categories") val preferCategories: List<PreferCategory> = emptyList(),
)

@Serializable
data class PublicParticipantSubmitResponse(
    @SerialName("participant_id") val participantId: String,
    @SerialName("nickname") val nickname: String,
    @SerialName("updated") val updated: Boolean,
    @SerialName("participant_count") val participantCount: Int,
    @SerialName("expected_participants") val expectedParticipants: Int? = null,
    @SerialName("max_participants") val maxParticipants: Int = 8,
)

// =========================================================================
// Planning, Polling, Relaxation, Swap, After-Party, Confirm DTOs
// =========================================================================

@Serializable
data class AfterPartyRequest(
    @SerialName("whitelist_poi_ids") val whitelistPoiIds: List<String> = emptyList(),
    @SerialName("blacklist_poi_ids") val blacklistPoiIds: List<String> = emptyList(),
)

@Serializable
data class AfterPartyCandidate(
    @SerialName("poi") val poi: PoiDetail,
    @SerialName("same_mall_complex") val sameMallComplex: Boolean,
    @SerialName("walk_seconds") val walkSeconds: Int,
)

@Serializable
data class AfterPartyResponse(
    @SerialName("session_id") val sessionId: String,
    @SerialName("anchor_dining_name") val anchorDiningName: String,
    @SerialName("cache_only") val cacheOnly: Boolean = true,
    @SerialName("candidates") val candidates: List<AfterPartyCandidate> = emptyList(),
)

@Serializable
data class RelaxationPatch(
    @SerialName("override_mode") val overrideMode: SessionMode? = null,
    @SerialName("override_min_budget") val overrideMinBudget: Int? = null,
    @SerialName("allow_unknown_cost") val allowUnknownCost: Boolean? = null,
    @SerialName("max_walk_meters") val maxWalkMeters: Int? = null,
    @SerialName("ignore_soft_preferences") val ignoreSoftPreferences: Boolean? = null,
)

@Serializable
data class RelaxationOption(
    @SerialName("action_type") val actionType: RelaxationActionType,
    @SerialName("label") val label: String,
    @SerialName("description") val description: String,
    @SerialName("patch_payload") val patchPayload: RelaxationPatch,
)

@Serializable
data class ConflictPayload(
    @SerialName("reason") val reason: String,
    @SerialName("relaxation_options") val relaxationOptions: List<RelaxationOption> = emptyList(),
)

@Serializable
data class GeneratePlansRequest(
    @SerialName("whitelist_poi_ids") val whitelistPoiIds: List<String> = emptyList(),
    @SerialName("blacklist_poi_ids") val blacklistPoiIds: List<String> = emptyList(),
    @SerialName("force_recalculate") val forceRecalculate: Boolean = false,
    @SerialName("relaxation_patch") val relaxationPatch: RelaxationPatch? = null,
)

@Serializable
data class PlansResultBundle(
    @SerialName("session_id") val sessionId: String,
    @SerialName("job_id") val jobId: String,
    @SerialName("planning_version_snapshot") val planningVersionSnapshot: Int,
    @SerialName("current_planning_version") val currentPlanningVersion: Int,
    @SerialName("is_stale") val isStale: Boolean,
    @SerialName("weather_snapshot") val weatherSnapshot: WeatherSnapshot? = null,
    @SerialName("candidate_hubs") val candidateHubs: List<HubCandidateSummary> = emptyList(),
    @SerialName("plans") val plans: List<RecommendationPlan> = emptyList(),
    @SerialName("degradations") val degradations: List<DegradationCode> = emptyList(),
)

@Serializable
data class GenerationJobResponse(
    @SerialName("job_id") val jobId: String,
    @SerialName("session_id") val sessionId: String,
    @SerialName("status") val status: JobStatus,
    @SerialName("stage") val stage: JobStage,
    @SerialName("stage_message") val stageMessage: String? = null,
    @SerialName("progress_percent") val progressPercent: Int,
    @SerialName("planning_version_snapshot") val planningVersionSnapshot: Int,
    @SerialName("poll_after_ms") val pollAfterMs: Int = 1000,
    @SerialName("degradations") val degradations: List<DegradationCode> = emptyList(),
    @SerialName("result") val result: PlansResultBundle? = null,
    @SerialName("conflict") val conflict: ConflictPayload? = null,
    @SerialName("error") val error: ErrorDetail? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("finished_at") val finishedAt: String? = null,
)

@Serializable
data class SwapPlanRequest(
    @SerialName("target") val target: SwapTarget,
    @SerialName("exclude_poi_ids") val excludePoiIds: List<String> = emptyList(),
)

@Serializable
data class SwapPlanResponse(
    @SerialName("plan") val plan: RecommendationPlan,
    @SerialName("remaining_candidates_count") val remainingCandidatesCount: Int,
)

@Serializable
data class ConfirmPlanRequest(
    @SerialName("plan_id") val planId: String,
)

@Serializable
data class ConfirmPlanResponse(
    @SerialName("session") val session: SessionSummary,
    @SerialName("confirmed_plan") val confirmedPlan: RecommendationPlan,
    @SerialName("public_confirmed_plan") val publicConfirmedPlan: PublicConfirmedPlan,
)

// =========================================================================
// Tab 1 Travel Enums & DTOs (server/app/schemas/travel_ai.py)
// =========================================================================

@Serializable
enum class CommuteMode {
    @SerialName("TRANSIT") TRANSIT,
    @SerialName("TAXI") TAXI,
    @SerialName("DRIVING") DRIVING,
    @SerialName("BICYCLING") BICYCLING,
    @SerialName("EBIKE") EBIKE,
    @SerialName("WALKING") WALKING,
}

@Serializable
enum class MenuAnalyzeMode {
    @SerialName("SESSION") SESSION,
    @SerialName("SOLO") SOLO,
}

@Serializable
enum class MenuBucket {
    @SerialName("AVOID") AVOID,
    @SerialName("ADJUST") ADJUST,
    @SerialName("SAFE") SAFE,
}

@Serializable
enum class NearbyAnchorType {
    @SerialName("DESTINATION") DESTINATION,
    @SerialName("CURRENT_LOCATION") CURRENT_LOCATION,
}

@Serializable
enum class NearbyCategory {
    @SerialName("PARKING") PARKING,
    @SerialName("PHARMACY_24H") PHARMACY_24H,
    @SerialName("EV_CHARGER") EV_CHARGER,
    @SerialName("RESTROOM") RESTROOM,
}

@Serializable
enum class WeatherAlertSeverity {
    @SerialName("MINOR") MINOR,
    @SerialName("MODERATE") MODERATE,
    @SerialName("SEVERE") SEVERE,
    @SerialName("EXTREME") EXTREME,
    @SerialName("UNKNOWN") UNKNOWN,
}

@Serializable
enum class AiStreamEventType {
    @SerialName("meta") META,
    @SerialName("step_start") STEP_START,
    @SerialName("step_done") STEP_DONE,
    @SerialName("text_delta") TEXT_DELTA,
    @SerialName("poi_cards") POI_CARDS,
    @SerialName("session_draft") SESSION_DRAFT,
    @SerialName("degradation") DEGRADATION,
    @SerialName("done") DONE,
    @SerialName("error") ERROR,
    @SerialName("weather_card") WEATHER_CARD,
    @SerialName("commute_card") COMMUTE_CARD,
}

@Serializable
data class HolidayInfo(
    @SerialName("date") val date: String,
    @SerialName("weekday_label") val weekdayLabel: String,
    @SerialName("holiday_name") val holidayName: String? = null,
    @SerialName("badge_text") val badgeText: String,
    @SerialName("is_workday") val isWorkday: Boolean,
    @SerialName("is_holiday") val isHoliday: Boolean,
    @SerialName("is_in_lieu") val isInLieu: Boolean,
)

@Serializable
data class WeatherAlertItem(
    @SerialName("alert_id") val alertId: String,
    @SerialName("title") val title: String,
    @SerialName("severity") val severity: WeatherAlertSeverity = WeatherAlertSeverity.UNKNOWN,
    @SerialName("type_name") val typeName: String? = null,
    @SerialName("text") val text: String,
    @SerialName("issued_at") val issuedAt: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
)

@Serializable
data class TravelCurrentWeather(
    @SerialName("temp_c") val tempC: Double,
    @SerialName("feels_like_c") val feelsLikeC: Double? = null,
    @SerialName("text") val text: String,
    @SerialName("icon_code") val iconCode: String? = null,
    @SerialName("precip_mm") val precipMm: Double,
    @SerialName("humidity_percent") val humidityPercent: Int? = null,
    @SerialName("wind_dir") val windDir: String? = null,
    @SerialName("wind_scale") val windScale: String? = null,
)

@Serializable
data class MinutelyPrecipBar(
    @SerialName("fx_time") val fxTime: String,
    @SerialName("precip_mm") val precipMm: Double,
    @SerialName("level") val level: Int,
)

@Serializable
data class AirQualitySummary(
    @SerialName("aqi") val aqi: Int,
    @SerialName("category") val category: String,
    @SerialName("pm2p5") val pm2p5: Double? = null,
)

@Serializable
data class LifeIndexItem(
    @SerialName("type_code") val typeCode: String,
    @SerialName("name") val name: String,
    @SerialName("category") val category: String,
    @SerialName("text") val text: String? = null,
)

@Serializable
data class UpcomingWindowItem(
    @SerialName("date") val date: String,
    @SerialName("weekday_label") val weekdayLabel: String,
    @SerialName("label") val label: String,
    @SerialName("is_holiday") val isHoliday: Boolean,
    @SerialName("is_makeup_workday") val isMakeupWorkday: Boolean,
    @SerialName("days_from_today") val daysFromToday: Int,
)

@Serializable
data class HourlyWeatherSummary(
    @SerialName("min_temp_c") val minTempC: Double,
    @SerialName("max_temp_c") val maxTempC: Double,
    @SerialName("temp_swing_c") val tempSwingC: Double,
    @SerialName("rain_hours_count") val rainHoursCount: Int,
    @SerialName("first_rain_time") val firstRainTime: String? = null,
    @SerialName("summary_text") val summaryText: String,
)

@Serializable
data class TravelBriefingResponse(
    @SerialName("city") val city: String,
    @SerialName("query_date") val queryDate: String,
    @SerialName("holiday") val holiday: HolidayInfo? = null,
    @SerialName("upcoming_windows") val upcomingWindows: List<UpcomingWindowItem> = emptyList(),
    @SerialName("alerts") val alerts: List<WeatherAlertItem> = emptyList(),
    @SerialName("current") val current: TravelCurrentWeather? = null,
    @SerialName("action_headline") val actionHeadline: String? = null,
    @SerialName("minutely_summary") val minutelySummary: String? = null,
    @SerialName("minutely_bars") val minutelyBars: List<MinutelyPrecipBar> = emptyList(),
    @SerialName("hourly_summary") val hourlySummary: HourlyWeatherSummary? = null,
    @SerialName("aqi") val aqi: AirQualitySummary? = null,
    @SerialName("sunset_time") val sunsetTime: String? = null,
    @SerialName("indices") val indices: List<LifeIndexItem> = emptyList(),
    @SerialName("cache") val cache: CacheMeta,
    @SerialName("degradations") val degradations: List<DegradationCode> = emptyList(),
)

@Serializable
data class TravelCommuteRequest(
    @SerialName("city") val city: String,
    @SerialName("origin") val origin: Gcj02Point,
    @SerialName("origin_name") val originName: String? = null,
    @SerialName("destination") val destination: Gcj02Point,
    @SerialName("destination_name") val destinationName: String? = null,
    @SerialName("prefer_mode") val preferMode: TravelMode? = null,
)

@Serializable
data class TravelCommuteOption(
    @SerialName("mode") val mode: CommuteMode,
    @SerialName("label") val label: String,
    @SerialName("duration_minutes") val durationMinutes: Int,
    @SerialName("distance_meters") val distanceMeters: Int,
    @SerialName("cost_yuan") val costYuan: Int? = null,
    @SerialName("cost_display") val costDisplay: String,
    @SerialName("summary") val summary: String,
    @SerialName("line_names") val lineNames: List<String> = emptyList(),
    @SerialName("first_train") val firstTrain: String? = null,
    @SerialName("last_train") val lastTrain: String? = null,
    @SerialName("traffic_status") val trafficStatus: String? = null,
    @SerialName("transfer_count") val transferCount: Int? = null,
    @SerialName("walk_seconds") val walkSeconds: Int? = null,
    @SerialName("amap_nav_uri") val amapNavUri: String,
    @SerialName("recommended_reason") val recommendedReason: String? = null,
)

@Serializable
data class TravelCommuteResponse(
    @SerialName("city") val city: String,
    @SerialName("origin") val origin: Gcj02Point,
    @SerialName("destination") val destination: Gcj02Point,
    @SerialName("recommended") val recommended: TravelCommuteOption,
    @SerialName("alternatives") val alternatives: List<TravelCommuteOption> = emptyList(),
    @SerialName("cache") val cache: CacheMeta,
    @SerialName("degradations") val degradations: List<DegradationCode> = emptyList(),
)

@Serializable
data class TravelNearbyRequest(
    @SerialName("city") val city: String,
    @SerialName("anchor_type") val anchorType: NearbyAnchorType,
    @SerialName("anchor") val anchor: Gcj02Point,
    @SerialName("anchor_name") val anchorName: String? = null,
    @SerialName("category") val category: NearbyCategory,
    @SerialName("radius_meters") val radiusMeters: Int = 1500,
    @SerialName("limit") val limit: Int = 5,
)

@Serializable
data class NearbyFacilityItem(
    @SerialName("poi_id") val poiId: String,
    @SerialName("name") val name: String,
    @SerialName("address") val address: String,
    @SerialName("location") val location: Gcj02Point,
    @SerialName("distance_meters") val distanceMeters: Int,
    @SerialName("walk_seconds") val walkSeconds: Int,
    @SerialName("opentime_raw") val opentimeRaw: String? = null,
    @SerialName("opentime_display") val opentimeDisplay: String = "营业时间建议致电确认",
    @SerialName("tel") val tel: String? = null,
    @SerialName("parking_spaces_display") val parkingSpacesDisplay: String? = null,
    @SerialName("amap_nav_uri") val amapNavUri: String,
)

@Serializable
data class TravelNearbyResponse(
    @SerialName("anchor_type") val anchorType: NearbyAnchorType,
    @SerialName("anchor_name") val anchorName: String? = null,
    @SerialName("anchor") val anchor: Gcj02Point,
    @SerialName("category") val category: NearbyCategory,
    @SerialName("items") val items: List<NearbyFacilityItem> = emptyList(),
    @SerialName("cache") val cache: CacheMeta,
    @SerialName("degradations") val degradations: List<DegradationCode> = emptyList(),
)

// =========================================================================
// Tab 3 Multimodal AI Assistant DTOs & SSE Events
// =========================================================================

@Serializable
data class ParseChatImageResponse(
    @SerialName("drafts") val drafts: List<ParticipantDraft> = emptyList(),
    @SerialName("title_suggestion") val titleSuggestion: String? = null,
    @SerialName("mode_suggestion") val modeSuggestion: SessionMode? = null,
    @SerialName("target_time_hint") val targetTimeHint: String? = null,
    @SerialName("degradations") val degradations: List<DegradationCode> = emptyList(),
)

@Serializable
data class AiSessionDraftCard(
    @SerialName("draft_id") val draftId: String,
    @SerialName("action_type") val actionType: String, // "CREATE_SESSION" | "UPDATE_SESSION"
    @SerialName("target_session_id") val targetSessionId: String? = null,
    @SerialName("title") val title: String,
    @SerialName("city") val city: String,
    @SerialName("target_time") val targetTime: String? = null,
    @SerialName("time_slot") val timeSlot: TimeSlot? = null,
    @SerialName("mode") val mode: SessionMode? = null,
    @SerialName("participants") val participants: List<ParticipantDraft> = emptyList(),
    @SerialName("requires_user_confirmation") val requiresUserConfirmation: Boolean = true,
    @SerialName("summary") val summary: String,
)

@Serializable
data class AiMetaEventData(
    @SerialName("thread_id") val threadId: String,
    @SerialName("model") val model: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("has_image") val hasImage: Boolean,
)

@Serializable
data class AiStepStartEventData(
    @SerialName("step_id") val stepId: String,
    @SerialName("tool_name") val toolName: String,
    @SerialName("label") val label: String,
)

@Serializable
data class AiStepDoneEventData(
    @SerialName("step_id") val stepId: String,
    @SerialName("tool_name") val toolName: String,
    @SerialName("label") val label: String,
    @SerialName("status") val status: String, // "ok" | "degraded" | "error"
    @SerialName("duration_ms") val durationMs: Int,
    @SerialName("summary") val summary: String? = null,
)

@Serializable
data class AiTextDeltaEventData(
    @SerialName("delta") val delta: String,
)

@Serializable
data class AiPoiCardsEventData(
    @SerialName("items") val items: List<PoiDetail> = emptyList(),
)

@Serializable
data class AiDegradationEventData(
    @SerialName("code") val code: DegradationCode,
    @SerialName("message") val message: String,
)

@Serializable
data class AiDoneEventData(
    @SerialName("thread_id") val threadId: String,
    @SerialName("step_count") val stepCount: Int,
    @SerialName("finished_at") val finishedAt: String,
    @SerialName("degradations") val degradations: List<DegradationCode> = emptyList(),
)

@Serializable
data class AiWeatherForecastDay(
    @SerialName("date") val date: String,
    @SerialName("weekday_label") val weekdayLabel: String,
    @SerialName("day_tag") val dayTag: String? = null,
    @SerialName("text_day") val textDay: String,
    @SerialName("icon_day") val iconDay: String? = null,
    @SerialName("temp_min") val tempMin: Int,
    @SerialName("temp_max") val tempMax: Int,
    @SerialName("precip_mm") val precipMm: Double = 0.0,
    @SerialName("is_rainy") val isRainy: Boolean = false,
)

@Serializable
data class AiWeatherCardEventData(
    @SerialName("city") val city: String,
    @SerialName("temp_c") val tempC: Int,
    @SerialName("text") val text: String,
    @SerialName("icon_code") val iconCode: String? = null,
    @SerialName("wind_scale") val windScale: String? = null,
    @SerialName("precip_mm") val precipMm: Double = 0.0,
    @SerialName("is_rainy_or_extreme") val isRainyOrExtreme: Boolean = false,
    @SerialName("advice") val advice: String,
    @SerialName("alerts") val alerts: List<String> = emptyList(),
    @SerialName("is_stale") val isStale: Boolean = false,
    @SerialName("daily_forecast") val dailyForecast: List<AiWeatherForecastDay> = emptyList(),
)

@Serializable
data class AiCommuteOptionItem(
    @SerialName("mode") val mode: String,
    @SerialName("mode_label") val modeLabel: String,
    @SerialName("duration_minutes") val durationMinutes: Int,
    @SerialName("distance_meters") val distanceMeters: Int,
    @SerialName("summary") val summary: String? = null,
    @SerialName("cost_yuan") val costYuan: Double? = null,
)

@Serializable
data class AiCommuteCardEventData(
    @SerialName("city") val city: String,
    @SerialName("origin_name") val originName: String? = null,
    @SerialName("dest_name") val destName: String,
    @SerialName("origin_gcj02_lat") val originGcj02Lat: Double? = null,
    @SerialName("origin_gcj02_lng") val originGcj02Lng: Double? = null,
    @SerialName("dest_gcj02_lat") val destGcj02Lat: Double? = null,
    @SerialName("dest_gcj02_lng") val destGcj02Lng: Double? = null,
    @SerialName("navigation_only") val navigationOnly: Boolean = false,
    @SerialName("amap_nav_uri") val amapNavUri: String? = null,
    @SerialName("options") val options: List<AiCommuteOptionItem> = emptyList(),
)

@Serializable
data class AiStepItem(
    @SerialName("tool_name") val toolName: String,
    @SerialName("label") val label: String,
    @SerialName("status") val status: String,
    @SerialName("duration_ms") val durationMs: Int = 0,
    @SerialName("summary") val summary: String = "",
)

/** Raw SSE frame emitted by [SseChatClient]. */
data class ParsedSseEvent(
    val event: String,
    val data: String,
) {
    /** Decodes raw JSON payload into a typed [AiStreamEvent] without crashing on unknown events. */
    fun toTypedEventOrNull(json: Json = GatherPointJson): AiStreamEvent? = runCatching {
        when (event) {
            "meta" -> AiStreamEvent.Meta(json.decodeFromString(data))
            "step_start" -> AiStreamEvent.StepStart(json.decodeFromString(data))
            "step_done" -> AiStreamEvent.StepDone(json.decodeFromString(data))
            "text_delta" -> AiStreamEvent.TextDelta(json.decodeFromString(data))
            "poi_cards" -> AiStreamEvent.PoiCards(json.decodeFromString(data))
            "weather_card" -> AiStreamEvent.WeatherCard(json.decodeFromString(data))
            "commute_card" -> AiStreamEvent.CommuteCard(json.decodeFromString(data))
            "session_draft" -> AiStreamEvent.SessionDraft(json.decodeFromString(data))
            "degradation" -> AiStreamEvent.Degradation(json.decodeFromString(data))
            "done" -> AiStreamEvent.Done(json.decodeFromString(data))
            "error" -> AiStreamEvent.Error(json.decodeFromString(data))
            else -> AiStreamEvent.Unknown(event, data)
        }
    }.getOrNull()
}

sealed interface AiStreamEvent {
    data class Meta(val data: AiMetaEventData) : AiStreamEvent
    data class StepStart(val data: AiStepStartEventData) : AiStreamEvent
    data class StepDone(val data: AiStepDoneEventData) : AiStreamEvent
    data class TextDelta(val data: AiTextDeltaEventData) : AiStreamEvent
    data class PoiCards(val data: AiPoiCardsEventData) : AiStreamEvent
    data class WeatherCard(val data: AiWeatherCardEventData) : AiStreamEvent
    data class CommuteCard(val data: AiCommuteCardEventData) : AiStreamEvent
    data class SessionDraft(val data: AiSessionDraftCard) : AiStreamEvent
    data class Degradation(val data: AiDegradationEventData) : AiStreamEvent
    data class Done(val data: AiDoneEventData) : AiStreamEvent
    data class Error(val data: ErrorDetail) : AiStreamEvent
    data class Unknown(val event: String, val rawData: String) : AiStreamEvent
}

@Serializable
data class AssistantMessageItem(
    @SerialName("message_id") val messageId: String,
    @SerialName("role") val role: String, // "user" | "assistant"
    @SerialName("content") val content: String,
    @SerialName("has_image") val hasImage: Boolean,
    @SerialName("step_count") val stepCount: Int = 0,
    @SerialName("steps") val steps: List<AiStepItem> = emptyList(),
    @SerialName("poi_cards") val poiCards: List<PoiDetail> = emptyList(),
    @SerialName("weather_card") val weatherCard: AiWeatherCardEventData? = null,
    @SerialName("commute_card") val commuteCard: AiCommuteCardEventData? = null,
    @SerialName("session_draft") val sessionDraft: AiSessionDraftCard? = null,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class AssistantThreadResponse(
    @SerialName("thread_id") val threadId: String,
    @SerialName("device_scoped") val deviceScoped: Boolean = true,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("expires_at") val expiresAt: String,
    @SerialName("messages") val messages: List<AssistantMessageItem> = emptyList(),
)

@Serializable
data class AssistantThreadDeleteResponse(
    @SerialName("thread_id") val threadId: String,
    @SerialName("deleted") val deleted: Boolean,
    @SerialName("deleted_at") val deletedAt: String,
)

@Serializable
data class MenuDishItem(
    @SerialName("dish_name") val dishName: String,
    @SerialName("translated_name") val translatedName: String? = null,
    @SerialName("bucket") val bucket: MenuBucket,
    @SerialName("reason") val reason: String,
    @SerialName("price_yuan") val priceYuan: Double? = null,
    @SerialName("price_display") val priceDisplay: String = "待核实",
    @SerialName("waiter_instruction") val waiterInstruction: String? = null,
)

@Serializable
data class WaiterCardSummary(
    @SerialName("guest_count") val guestCount: Int,
    @SerialName("headline") val headline: String,
    @SerialName("hard_avoid_labels") val hardAvoidLabels: List<String> = emptyList(),
    @SerialName("adjust_notes") val adjustNotes: List<String> = emptyList(),
    @SerialName("avoid_dish_names") val avoidDishNames: List<String> = emptyList(),
)

@Serializable
data class MenuAnalyzeResponse(
    @SerialName("mode") val mode: MenuAnalyzeMode,
    @SerialName("session_id") val sessionId: String? = null,
    @SerialName("guest_count") val guestCount: Int,
    @SerialName("applied_hard_avoid_tags") val appliedHardAvoidTags: List<HardAvoidTag> = emptyList(),
    @SerialName("dishes") val dishes: List<MenuDishItem> = emptyList(),
    @SerialName("waiter_card") val waiterCard: WaiterCardSummary,
    @SerialName("degradations") val degradations: List<DegradationCode> = emptyList(),
)

@Serializable
enum class RecapStyle {
    @SerialName("GROUP_CHAT") GROUP_CHAT,
    @SerialName("MOMENTS") MOMENTS,
    @SerialName("REVIEW") REVIEW,
}

@Serializable
data class FootprintRecapRequest(
    @SerialName("title") val title: String,
    @SerialName("city") val city: String,
    @SerialName("hub_name") val hubName: String,
    @SerialName("dining_name") val diningName: String,
    @SerialName("after_name") val afterName: String? = null,
    @SerialName("participant_names") val participantNames: List<String> = emptyList(),
    @SerialName("actual_cost_per_person") val actualCostPerPerson: Double? = null,
    @SerialName("rating_level") val ratingLevel: String? = null,
    @SerialName("summary_note") val summaryNote: String? = null,
    @SerialName("style") val style: RecapStyle = RecapStyle.GROUP_CHAT,
)

@Serializable
data class FootprintRecapResponse(
    @SerialName("style") val style: RecapStyle,
    @SerialName("recap_text") val recapText: String,
    @SerialName("used_fallback") val usedFallback: Boolean,
    @SerialName("degradations") val degradations: List<DegradationCode> = emptyList(),
)
