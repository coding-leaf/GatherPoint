package com.gatherpoint.mvp.core.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class SupportedMapApp(
    val packageName: String,
    val displayName: String,
) {
    AMAP("com.autonavi.minimap", "高德地图"),
    BAIDU("com.baidu.BaiduMap", "百度地图"),
    TENCENT("com.tencent.map", "腾讯地图"),
}

data class MapNavTarget(
    val app: SupportedMapApp,
    val packageName: String,
    val uriString: String,
)

sealed interface MapNavigationPlan {
    data class NativeChooser(val targets: List<MapNavTarget>) : MapNavigationPlan
    data class WebFallback(val url: String) : MapNavigationPlan
    data object Unavailable : MapNavigationPlan
}

private val DEV_ONE_REGEX = Regex("([?&])dev=1(&|#|$)", RegexOption.IGNORE_CASE)
private val ANY_DEV_REGEX = Regex("([?&])dev=[^&#]*", RegexOption.IGNORE_CASE)

private fun isValidNavCoord(lat: Double?, lng: Double?): Boolean {
    if (lat == null || lng == null) return false
    if (!lat.isFinite() || !lng.isFinite()) return false
    if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return false
    return lat != 0.0 || lng != 0.0
}

private fun normalizeDevOneToZero(url: String): String {
    return DEV_ONE_REGEX.replace(url) { match ->
        "${match.groupValues[1]}dev=0${match.groupValues[2]}"
    }
}

internal fun normalizeAmapDevZeroPure(uriString: String): String {
    val trimmed = uriString.trim()
    if (trimmed.isEmpty()) return trimmed
    val lower = trimmed.lowercase()
    return if (lower.startsWith("androidamap://") || lower.startsWith("iosamap://")) {
        if (ANY_DEV_REGEX.containsMatchIn(trimmed)) {
            ANY_DEV_REGEX.replace(trimmed) { match ->
                "${match.groupValues[1]}dev=0"
            }
        } else {
            val sep = if (trimmed.contains('?')) "&" else "?"
            "${trimmed}${sep}dev=0"
        }
    } else {
        normalizeDevOneToZero(trimmed)
    }
}

/**
 * Pure JVM builder for GCJ-02 native map deep links (Amap / Baidu / Tencent).
 * Returns an empty list for invalid or `(0.0, 0.0)` coordinates.
 */
fun buildNativeMapNavTargets(
    name: String,
    lat: Double,
    lng: Double,
): List<MapNavTarget> {
    if (!isValidNavCoord(lat, lng)) return emptyList()
    val encodedName = URLEncoder.encode(name.trim().ifBlank { "目的地" }, StandardCharsets.UTF_8.name())
    return listOf(
        MapNavTarget(
            app = SupportedMapApp.AMAP,
            packageName = SupportedMapApp.AMAP.packageName,
            uriString = "androidamap://route/plan/?sourceApplication=GatherPoint&dlat=$lat&dlon=$lng&dname=$encodedName&dev=0&t=0",
        ),
        MapNavTarget(
            app = SupportedMapApp.BAIDU,
            packageName = SupportedMapApp.BAIDU.packageName,
            uriString = "baidumap://map/direction?destination=name:$encodedName|latlng:$lat,$lng&coord_type=gcj02&mode=driving&src=andr.gatherpoint.mvp",
        ),
        MapNavTarget(
            app = SupportedMapApp.TENCENT,
            packageName = SupportedMapApp.TENCENT.packageName,
            uriString = "qqmap://map/routeplan?type=drive&to=$encodedName&tocoord=$lat,$lng&referer=GatherPoint",
        ),
    )
}

/**
 * Pure JVM fallback URL builder used strictly when no supported native map app is installed.
 */
fun buildFallbackWebNavUrl(
    navUri: String?,
    name: String,
    lat: Double?,
    lng: Double?,
): String? {
    val cleanRaw = navUri?.trim()?.takeIf { it.isNotEmpty() }
    if (
        cleanRaw != null &&
        (cleanRaw.startsWith("http://", ignoreCase = true) || cleanRaw.startsWith("https://", ignoreCase = true))
    ) {
        return normalizeDevOneToZero(cleanRaw)
    }
    if (isValidNavCoord(lat, lng)) {
        val encodedName = URLEncoder.encode(name.trim().ifBlank { "目的地" }, StandardCharsets.UTF_8.name())
        return "https://uri.amap.com/marker?position=$lng,$lat&name=$encodedName&coordinate=gaode&callnative=1"
    }
    if (cleanRaw != null) {
        return normalizeAmapDevZeroPure(cleanRaw)
    }
    return null
}

/**
 * Pure JVM navigation routing decision:
 * - Installed native maps always take priority over web URLs (even when `navUri` is `https://...`).
 * - Falls back to `WebFallback` strictly when none of the 3 supported native maps are installed.
 */
fun resolveMapNavigationPlan(
    installedPackages: Set<String>,
    navUri: String?,
    name: String,
    lat: Double?,
    lng: Double?,
): MapNavigationPlan {
    if (isValidNavCoord(lat, lng)) {
        val targets = buildNativeMapNavTargets(name, lat!!, lng!!)
            .filter { it.packageName in installedPackages }
        if (targets.isNotEmpty()) {
            return MapNavigationPlan.NativeChooser(targets)
        }
    }
    val fallbackUrl = buildFallbackWebNavUrl(navUri, name, lat, lng)
    return if (fallbackUrl != null) {
        MapNavigationPlan.WebFallback(fallbackUrl)
    } else {
        MapNavigationPlan.Unavailable
    }
}

object MapNavigationHelper {
    private const val CHOOSER_TITLE = "选择地图导航"

    private fun resolveNativeMapIntents(
        context: Context,
        name: String,
        lat: Double?,
        lng: Double?,
        addNewTaskFlag: Boolean,
    ): List<Intent> {
        if (!isValidNavCoord(lat, lng)) return emptyList()
        val pm = context.packageManager
        return buildNativeMapNavTargets(name, lat!!, lng!!).mapNotNull { target ->
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target.uriString)).apply {
                setPackage(target.packageName)
                if (addNewTaskFlag) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            if (pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null) {
                intent
            } else {
                null
            }
        }
    }

    private fun buildWebFallbackIntent(
        navUri: String?,
        name: String,
        lat: Double?,
        lng: Double?,
        addNewTaskFlag: Boolean,
    ): Intent? {
        val webUrl = buildFallbackWebNavUrl(navUri, name, lat, lng) ?: return null
        return Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)).apply {
            if (addNewTaskFlag) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    private fun buildChooserIntent(
        intents: List<Intent>,
        addNewTaskFlag: Boolean,
    ): Intent {
        val chooser = Intent.createChooser(intents.first(), CHOOSER_TITLE)
        if (intents.size > 1) {
            chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, intents.drop(1).toTypedArray())
        }
        if (addNewTaskFlag) {
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return chooser
    }

    fun buildMapNavigationLaunchIntent(
        context: Context,
        navUri: String?,
        name: String,
        lat: Double?,
        lng: Double?,
        forNewTask: Boolean = false,
    ): Intent? {
        val addNewTaskFlag = forNewTask || context !is Activity
        val resolvableIntents = resolveNativeMapIntents(
            context = context,
            name = name,
            lat = lat,
            lng = lng,
            addNewTaskFlag = addNewTaskFlag,
        )
        if (resolvableIntents.isNotEmpty()) {
            return buildChooserIntent(resolvableIntents, addNewTaskFlag)
        }
        return buildWebFallbackIntent(navUri, name, lat, lng, addNewTaskFlag)
    }

    fun openMapNavigation(
        context: Context,
        navUri: String?,
        name: String,
        lat: Double,
        lng: Double,
    ) {
        val validCoords = isValidNavCoord(lat, lng)
        val safeLat = lat.takeIf { validCoords }
        val safeLng = lng.takeIf { validCoords }
        val addNewTaskFlag = context !is Activity

        val resolvableIntents = resolveNativeMapIntents(
            context = context,
            name = name,
            lat = safeLat,
            lng = safeLng,
            addNewTaskFlag = addNewTaskFlag,
        )
        val webFallbackIntent = buildWebFallbackIntent(
            navUri = navUri,
            name = name,
            lat = safeLat,
            lng = safeLng,
            addNewTaskFlag = addNewTaskFlag,
        )

        if (resolvableIntents.isEmpty() && webFallbackIntent == null) {
            val message = if (!validCoords) "暂无可用导航坐标" else "未找到可用的地图或浏览器应用"
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            return
        }

        val launchCandidates = buildList {
            if (resolvableIntents.isNotEmpty()) {
                add(buildChooserIntent(resolvableIntents, addNewTaskFlag))
                addAll(resolvableIntents)
            }
            if (webFallbackIntent != null) {
                add(webFallbackIntent)
            }
        }

        for (candidate in launchCandidates) {
            try {
                context.startActivity(candidate)
                return
            } catch (_: ActivityNotFoundException) {
                // Try next fallback candidate
            } catch (_: SecurityException) {
                // Try next fallback candidate
            }
        }

        Toast.makeText(context, "未找到可用的地图或浏览器应用", Toast.LENGTH_SHORT).show()
    }
}
