package com.gatherpoint.mvp.core.widget

import android.content.Context
import com.gatherpoint.mvp.core.database.ConfirmedPlanSnapshotEntity
import com.gatherpoint.mvp.core.database.GatherPointDatabase
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.database.TravelBriefingCacheEntity
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.network.PublicMemberCommute
import com.gatherpoint.mvp.core.network.PublicPoiCard
import com.gatherpoint.mvp.core.network.TravelBriefingResponse
import com.gatherpoint.mvp.core.work.computeStaggeredDeparturePlan
import com.gatherpoint.mvp.core.work.formatClockLabel
import com.gatherpoint.mvp.core.work.formatSuggestedDepartClock
import com.gatherpoint.mvp.core.work.resolveActiveUpcomingParty
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Pure immutable snapshot rendered by the Glance 4x2 desktop widget.
 * Never holds expiring relative countdown text ("还有 X 分钟") to prevent stale frozen clocks.
 */
sealed interface GatherPointWidgetState {
    data class PartyEscort(
        val sessionId: String,
        val title: String,
        val diningName: String,
        val hubName: String,
        val targetClock: String,
        val suggestedDepartClock: String,
        val departHint: String,
        val weatherSummary: String?,
        val navUrl: String?,
        val diningLat: Double? = null,
        val diningLng: Double? = null,
    ) : GatherPointWidgetState

    data class DailyTravel(
        val city: String,
        val tempText: String,
        val headline: String,
        val holidayBadge: String?,
        val cachedAtLabel: String,
    ) : GatherPointWidgetState

    data object Empty : GatherPointWidgetState
}

/**
 * Pure JVM snapshot builder used by both Glance widget rendering and unit tests.
 */
fun buildWidgetSnapshotState(
    sessions: List<LocalSessionEntity>,
    snapshots: List<ConfirmedPlanSnapshotEntity>,
    latestBriefing: TravelBriefingCacheEntity?,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): GatherPointWidgetState {
    val activeParty = resolveActiveUpcomingParty(
        sessions = sessions,
        snapshots = snapshots,
        nowMillis = nowMillis,
    )
    if (activeParty != null) {
        val dining = runCatching {
            GatherPointJson.decodeFromString<PublicPoiCard>(activeParty.snapshot.diningPoiJson)
        }.getOrNull()
        val commutes = runCatching {
            GatherPointJson.decodeFromString<List<PublicMemberCommute>>(activeParty.snapshot.memberCommutesJson)
        }.getOrDefault(emptyList())

        val diningName = dining?.name?.takeIf { it.isNotBlank() } ?: activeParty.snapshot.hubName
        val plan = computeStaggeredDeparturePlan(
            targetTimeIso = activeParty.snapshot.targetTime,
            commutes = commutes,
            myNickname = activeParty.session.myNickname,
            title = activeParty.snapshot.title,
            diningName = diningName,
            zoneId = zoneId,
        )
        val targetClock = plan?.targetTimeLabel
            ?: formatClockLabel(activeParty.snapshot.targetTime, zoneId)
            ?: "待定"
        val departClock = plan?.myDeparture?.departAtLabel
            ?: formatSuggestedDepartClock(
                targetTimeIso = activeParty.snapshot.targetTime,
                leadMinutes = plan?.mySuggestedLeadMinutes ?: 35L,
                zoneId = zoneId,
            )
            ?: targetClock
        val departHint = if (plan?.myDeparture != null) {
            "${plan.myDeparture.nickname} · ${plan.myDeparture.travelModeLabel}约${plan.myDeparture.durationMinutes}分"
        } else {
            "约定 $targetClock · ${activeParty.snapshot.hubName}"
        }
        val diningLat = dining?.gcj02Lat ?: activeParty.snapshot.hubGcj02Lat
        val diningLng = dining?.gcj02Lng ?: activeParty.snapshot.hubGcj02Lng
        val navUrl = buildWidgetAmapNavUrl(
            rawNavUri = dining?.amapNavUri,
            lat = diningLat,
            lng = diningLng,
            name = diningName,
        )
        return GatherPointWidgetState.PartyEscort(
            sessionId = activeParty.session.sessionId,
            title = activeParty.snapshot.title,
            diningName = diningName,
            hubName = activeParty.snapshot.hubName,
            targetClock = targetClock,
            suggestedDepartClock = departClock,
            departHint = departHint,
            weatherSummary = activeParty.snapshot.weatherSummary?.takeIf { it.isNotBlank() },
            navUrl = navUrl,
            diningLat = diningLat,
            diningLng = diningLng,
        )
    }

    if (latestBriefing != null) {
        val parsed = runCatching {
            GatherPointJson.decodeFromString<TravelBriefingResponse>(latestBriefing.payloadJson)
        }.getOrNull()
        if (parsed != null) {
            val tempText = parsed.current?.let { "${it.tempC.roundToInt()}°" } ?: "--"
            val headline = parsed.actionHeadline?.takeIf { it.isNotBlank() }
                ?: parsed.minutelySummary?.takeIf { it.isNotBlank() }
                ?: parsed.current?.text
                ?: "点击查看今日出行简报"
            val clock = formatClockLabel(latestBriefing.cachedAt, zoneId)
            val cachedAtLabel = if (clock != null) "更新于 $clock" else "本地缓存"
            return GatherPointWidgetState.DailyTravel(
                city = parsed.city.ifBlank { "同城出行" },
                tempText = tempText,
                headline = headline,
                holidayBadge = parsed.holiday?.badgeText?.takeIf { it.isNotBlank() },
                cachedAtLabel = cachedAtLabel,
            )
        }
    }

    return GatherPointWidgetState.Empty
}

internal fun buildWidgetAmapNavUrl(
    rawNavUri: String?,
    lat: Double?,
    lng: Double?,
    name: String,
): String? {
    val cleanRaw = rawNavUri?.trim()?.takeIf { it.isNotEmpty() }
    val hasValidCoords = lat != null && lng != null &&
        lat.isFinite() && lng.isFinite() &&
        (lat != 0.0 || lng != 0.0)

    if (cleanRaw != null && (cleanRaw.startsWith("https://", ignoreCase = true) || cleanRaw.startsWith("http://", ignoreCase = true))) {
        return cleanRaw.replace(Regex("([?&])dev=1(&|$)"), "$1dev=0$2")
    }
    // Prefer universal HTTPS Amap web/app handoff when coordinates are available,
    // so tapping the widget works even if Amap native client is not installed.
    if (hasValidCoords) {
        val encoded = URLEncoder.encode(name.ifBlank { "目的地" }, StandardCharsets.UTF_8.name())
        return "https://uri.amap.com/marker?position=$lng,$lat&name=$encoded&coordinate=gaode&callnative=1"
    }
    if (cleanRaw != null) {
        val normalized = cleanRaw.replace(Regex("([?&])dev=1(&|$)"), "$1dev=0$2")
        return if (normalized.startsWith("androidamap://", ignoreCase = true) && !normalized.contains("dev=")) {
            val sep = if (normalized.contains("?")) "&" else "?"
            "$normalized${sep}dev=0"
        } else {
            normalized
        }
    }
    return null
}

/**
 * Loads the current widget snapshot purely from local Room storage (zero network calls).
 */
suspend fun loadWidgetSnapshotState(context: Context): GatherPointWidgetState {
    return runCatching {
        val dao = GatherPointDatabase.getInstance(context.applicationContext).gatherPointDao()
        val sessions = dao.getLocalSessions()
        val snapshots = dao.getAllConfirmedSnapshots()
        val latestBriefing = dao.getMostRecentTravelBriefing()
        buildWidgetSnapshotState(
            sessions = sessions,
            snapshots = snapshots,
            latestBriefing = latestBriefing,
        )
    }.getOrDefault(GatherPointWidgetState.Empty)
}
