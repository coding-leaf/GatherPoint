package com.gatherpoint.mvp.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.util.Log
import androidx.core.content.ContextCompat
import com.gatherpoint.mvp.core.ui.isGooglePlusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LocationFetchResult(
    val gcj02Lat: Double?,
    val gcj02Lng: Double?,
    val displayName: String,
    val detectedCity: String?,
    val isFromRealLocation: Boolean,
    val fallbackReason: String? = null,
)

/**
 * Pure Kotlin/JVM WGS-84 to GCJ-02 (Krasovsky ellipsoid) transform.
 * Zero Android framework dependency so it can be unit tested directly on JVM.
 */
object CoordinateTransform {
    private const val SEMI_MAJOR_AXIS = 6378245.0
    private const val ECCENTRICITY_SQ = 0.00669342162296594323

    fun isOutOfChina(lat: Double, lng: Double): Boolean {
        return lng < 72.004 || lng > 137.8347 || lat < 0.8293 || lat > 55.8271
    }

    fun wgs84ToGcj02(wgsLat: Double, wgsLng: Double): Pair<Double, Double> {
        if (!wgsLat.isFinite() || !wgsLng.isFinite() || isOutOfChina(wgsLat, wgsLng)) {
            return wgsLat to wgsLng
        }
        val dLatRaw = transformLat(wgsLng - 105.0, wgsLat - 35.0)
        val dLngRaw = transformLng(wgsLng - 105.0, wgsLat - 35.0)
        val radLat = wgsLat / 180.0 * PI
        var magic = sin(radLat)
        magic = 1.0 - ECCENTRICITY_SQ * magic * magic
        val sqrtMagic = sqrt(magic)
        val dLat = (dLatRaw * 180.0) / ((SEMI_MAJOR_AXIS * (1.0 - ECCENTRICITY_SQ)) / (magic * sqrtMagic) * PI)
        val dLng = (dLngRaw * 180.0) / (SEMI_MAJOR_AXIS / sqrtMagic * cos(radLat) * PI)
        return (wgsLat + dLat) to (wgsLng + dLng)
    }

    private fun transformLat(x: Double, y: Double): Double {
        var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(y * PI) + 40.0 * sin(y / 3.0 * PI)) * 2.0 / 3.0
        ret += (160.0 * sin(y / 12.0 * PI) + 320.0 * sin(y * PI / 30.0)) * 2.0 / 3.0
        return ret
    }

    private fun transformLng(x: Double, y: Double): Double {
        var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(x * PI) + 40.0 * sin(x / 3.0 * PI)) * 2.0 / 3.0
        ret += (150.0 * sin(x / 12.0 * PI) + 300.0 * sin(x / 30.0 * PI)) * 2.0 / 3.0
        return ret
    }
}

object LocationHelper {
    private const val LOG_TAG = "GatherPointLocation"
    private const val LOCATION_TIMEOUT_MS = 3500L
    private const val CITY_MATCH_MAX_KM = 60.0
    private const val EARTH_RADIUS_KM = 6371.0

    private val SUPPORTED_CITY_CENTERS: List<Pair<String, Pair<Double, Double>>> = listOf(
        "杭州市" to (30.2741 to 120.1551),
        "北京市" to (39.9042 to 116.4074),
        "上海市" to (31.2304 to 121.4737),
        "广州市" to (23.1291 to 113.2644),
        "深圳市" to (22.5431 to 114.0579),
        "成都市" to (30.5728 to 104.0668),
        "南京市" to (32.0603 to 118.7969),
        "苏州市" to (31.2989 to 120.5853),
        "武汉市" to (30.5928 to 114.3055),
        "西安市" to (34.3416 to 108.9398),
        "重庆市" to (29.5630 to 106.5516),
        "天津市" to (39.3434 to 117.3616),
        "长沙市" to (28.2282 to 112.9388),
        "厦门市" to (24.4798 to 118.0894),
        "青岛市" to (36.0671 to 120.3826),
        "宁波市" to (29.8683 to 121.5440),
        "郑州市" to (34.7466 to 113.6254),
        "合肥市" to (31.8206 to 117.2272),
        "福州市" to (26.0745 to 119.2965),
        "昆明市" to (25.0389 to 102.7183),
    )

    private val DEFAULT_VIEWPORT_CENTER: Pair<Double, Double> = 30.2741 to 120.1551

    fun hasLocationPermission(context: Context): Boolean {
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fineGranted || coarseGranted
    }

    /**
     * Returns an initial map viewport center for the requested city.
     * Strictly for map camera framing — never impersonates a real GPS fix.
     */
    fun cityCenterGcj02(city: String): Pair<Double, Double> {
        val normalized = normalizeCityName(city)
        if (normalized.isEmpty()) return DEFAULT_VIEWPORT_CENTER
        return SUPPORTED_CITY_CENTERS.firstOrNull { (name, _) ->
            val key = normalizeCityName(name)
            key == normalized || name == city.trim()
        }?.second ?: DEFAULT_VIEWPORT_CENTER
    }

    /**
     * Infers the nearest supported city within 60km of the given GCJ-02 coordinate.
     * Useful when reverse geocoding is unavailable on devices/emulators without GMS.
     */
    fun inferNearestSupportedCity(gcj02Lat: Double, gcj02Lng: Double): String? {
        if (!gcj02Lat.isFinite() || !gcj02Lng.isFinite()) return null
        var bestCity: String? = null
        var bestDistanceKm = Double.MAX_VALUE
        for ((cityName, center) in SUPPORTED_CITY_CENTERS) {
            val distanceKm = haversineKm(gcj02Lat, gcj02Lng, center.first, center.second)
            if (distanceKm < bestDistanceKm) {
                bestDistanceKm = distanceKm
                bestCity = cityName
            }
        }
        return if (bestDistanceKm <= CITY_MATCH_MAX_KM) bestCity else null
    }

    /**
     * Pure Kotlin/JVM fallback when location permission is denied.
     * Never fabricates fake coordinates.
     */
    fun resolvePermissionDeniedFallback(fallbackCity: String): LocationFetchResult {
        return LocationFetchResult(
            gcj02Lat = null,
            gcj02Lng = null,
            displayName = "",
            detectedCity = fallbackCity,
            isFromRealLocation = false,
            fallbackReason = "未授予定位权限，请手动搜索或地图选点",
        )
    }

    /**
     * Attempts reverse geocoding into `(placeName, cityName)`.
     * Swallows all platform/network exceptions safely and returns `(null, null)` on failure.
     */
    suspend fun reverseGeocodeDisplayName(
        context: Context,
        gcj02Lat: Double,
        gcj02Lng: Double,
    ): Pair<String?, String?> {
        if (!gcj02Lat.isFinite() || !gcj02Lng.isFinite()) return null to null
        return try {
            if (!Geocoder.isPresent()) {
                return null to null
            }
            val geocoder = Geocoder(context, Locale.CHINA)
            val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                withTimeoutOrNull(2500L) {
                    suspendCancellableCoroutine<List<Address>?> { cont ->
                        runCatching {
                            geocoder.getFromLocation(
                                gcj02Lat,
                                gcj02Lng,
                                1,
                                object : Geocoder.GeocodeListener {
                                    override fun onGeocode(result: MutableList<Address>) {
                                        if (cont.isActive) cont.resume(result)
                                    }

                                    override fun onError(errorMessage: String?) {
                                        if (cont.isActive) cont.resume(null)
                                    }
                                },
                            )
                        }.onFailure {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
            } else {
                withTimeoutOrNull(2500L) {
                    withContext(Dispatchers.IO) {
                        @Suppress("DEPRECATION")
                        runCatching { geocoder.getFromLocation(gcj02Lat, gcj02Lng, 1) }.getOrNull()
                    }
                }
            }
            val first = addresses?.firstOrNull() ?: return null to null
            extractDisplayAndCity(first)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null to null
        }
    }

    suspend fun fetchCurrentLocation(
        context: Context,
        fallbackCity: String,
    ): LocationFetchResult {
        if (!hasLocationPermission(context)) {
            return resolvePermissionDeniedFallback(fallbackCity)
        }

        val locationManager = runCatching {
            context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        }.getOrNull() ?: return unavailableFallback(fallbackCity)

        val candidateProviders = buildList {
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
        }.filter { provider ->
            runCatching { locationManager.isProviderEnabled(provider) }.getOrDefault(false)
        }

        if (candidateProviders.isEmpty()) {
            val passiveFallback = readNewestLastKnown(
                locationManager = locationManager,
                providers = listOf(
                    LocationManager.GPS_PROVIDER,
                    LocationManager.NETWORK_PROVIDER,
                    LocationManager.PASSIVE_PROVIDER,
                ),
            )
            return if (passiveFallback != null) {
                finalizeRealLocation(context, passiveFallback, fallbackCity)
            } else {
                unavailableFallback(fallbackCity)
            }
        }

        val currentFix = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            requestFirstCurrentLocation(context, locationManager, candidateProviders)
        } else {
            null
        }

        val resolvedRaw = currentFix ?: readNewestLastKnown(
            locationManager = locationManager,
            providers = candidateProviders + LocationManager.PASSIVE_PROVIDER,
        )

        return if (resolvedRaw != null) {
            finalizeRealLocation(context, resolvedRaw, fallbackCity)
        } else {
            unavailableFallback(fallbackCity)
        }
    }

    private suspend fun finalizeRealLocation(
        context: Context,
        rawLocation: Location,
        fallbackCity: String,
    ): LocationFetchResult {
        val (gcjLat, gcjLng) = CoordinateTransform.wgs84ToGcj02(
            wgsLat = rawLocation.latitude,
            wgsLng = rawLocation.longitude,
        )
        val (geocodedName, geocodedCity) = reverseGeocodeDisplayName(context, gcjLat, gcjLng)
        val detectedCity = geocodedCity
            ?.takeIf { it.isNotBlank() }
            ?: inferNearestSupportedCity(gcjLat, gcjLng)
            ?: fallbackCity
        val displayName = geocodedName?.takeIf { it.isNotBlank() } ?: "当前位置"
        Log.i(
            LOG_TAG,
            "real_location lat=$gcjLat lng=$gcjLng city=$detectedCity name=$displayName",
        )
        return LocationFetchResult(
            gcj02Lat = gcjLat,
            gcj02Lng = gcjLng,
            displayName = displayName,
            detectedCity = detectedCity,
            isFromRealLocation = true,
            fallbackReason = null,
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFirstCurrentLocation(
        context: Context,
        locationManager: LocationManager,
        providers: List<String>,
    ): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val executor = ContextCompat.getMainExecutor(context)
        return withTimeoutOrNull(LOCATION_TIMEOUT_MS) {
            withContext(Dispatchers.Main.immediate) {
                val signals = mutableListOf<CancellationSignal>()
                val result = CompletableDeferred<Location?>()
                var remaining = providers.size
                if (remaining == 0) return@withContext null

                val jobs = providers.map { provider ->
                    launch {
                        val signal = CancellationSignal()
                        signals.add(signal)
                        try {
                            locationManager.getCurrentLocation(
                                provider,
                                signal,
                                executor,
                            ) { location ->
                                if (isValidLocation(location)) {
                                    result.complete(location)
                                } else {
                                    remaining -= 1
                                    if (remaining <= 0 && !result.isCompleted) {
                                        result.complete(null)
                                    }
                                }
                            }
                        } catch (_: SecurityException) {
                            remaining -= 1
                            if (remaining <= 0 && !result.isCompleted) {
                                result.complete(null)
                            }
                        } catch (_: Throwable) {
                            remaining -= 1
                            if (remaining <= 0 && !result.isCompleted) {
                                result.complete(null)
                            }
                        }
                    }
                }

                try {
                    result.await()
                } finally {
                    signals.forEach { runCatching { it.cancel() } }
                    jobs.forEach { it.cancel() }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun readNewestLastKnown(
        locationManager: LocationManager,
        providers: List<String>,
    ): Location? {
        var best: Location? = null
        for (provider in providers.distinct()) {
            val candidate = runCatching {
                locationManager.getLastKnownLocation(provider)
            }.getOrNull() ?: continue
            if (!isValidLocation(candidate)) continue
            if (best == null || candidate.time > best.time) {
                best = candidate
            }
        }
        return best
    }

    private fun isValidLocation(location: Location?): Boolean {
        if (location == null) return false
        val lat = location.latitude
        val lng = location.longitude
        if (!lat.isFinite() || !lng.isFinite()) return false
        if (lat < -90.0 || lat > 90.0 || lng < -180.0 || lng > 180.0) return false
        return lat != 0.0 || lng != 0.0
    }

    private fun unavailableFallback(fallbackCity: String): LocationFetchResult {
        return LocationFetchResult(
            gcj02Lat = null,
            gcj02Lng = null,
            displayName = "",
            detectedCity = fallbackCity,
            isFromRealLocation = false,
            fallbackReason = "暂时无法获取定位，请手动搜索或地图选点",
        )
    }

    private fun extractDisplayAndCity(address: Address): Pair<String?, String?> {
        val cityRaw = address.locality?.takeIf { it.isNotBlank() }
            ?: address.subAdminArea?.takeIf { it.isNotBlank() }
            ?: address.adminArea?.takeIf {
                it.endsWith("市") || it.contains("北京") || it.contains("上海") ||
                    it.contains("重庆") || it.contains("天津")
            }
        val city = cityRaw?.let(::ensureCitySuffix)

        val place = listOfNotNull(
            address.featureName?.takeIf { isValidPlaceLabel(it) },
            address.thoroughfare?.takeIf { isValidPlaceLabel(it) },
            address.subLocality?.takeIf { isValidPlaceLabel(it) },
        ).firstOrNull()
            ?: address.getAddressLine(0)
                ?.takeIf { it.isNotBlank() }
                ?.removePrefix("中国")
                ?.let { raw ->
                    val afterAdmin = address.adminArea?.takeIf { it.isNotBlank() }?.let { raw.removePrefix(it) } ?: raw
                    val afterCity = cityRaw?.let { afterAdmin.removePrefix(it) } ?: afterAdmin
                    val cleaned = afterCity.trim()
                        .split(Regex("[,，\\s]+"))
                        .dropWhile { it.isBlank() || isGooglePlusCode(it) || isPureNumericOrCoords(it) }
                        .joinToString(" ")
                        .trim()
                    cleaned.takeIf { isValidPlaceLabel(it) }
                }

        return place to city
    }

    internal fun isPureNumericOrCoords(text: String): Boolean {
        val trimmed = text.trim()
        return trimmed.isEmpty() || trimmed.all { it.isDigit() || it == '.' || it == '-' || it == ',' || it == ' ' }
    }

    private fun isValidPlaceLabel(text: String): Boolean {
        val trimmed = text.trim()
        return trimmed.isNotEmpty() && !isPureNumericOrCoords(trimmed) && !isGooglePlusCode(trimmed)
    }

    internal fun ensureCitySuffix(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return trimmed
        val containsChinese = trimmed.any { ch ->
            ch in '\u4e00'..'\u9fff' || ch in '\u3400'..'\u4dbf'
        }
        if (!containsChinese) return trimmed
        return if (
            trimmed.endsWith("市") ||
            trimmed.endsWith("州") ||
            trimmed.endsWith("盟") ||
            trimmed.endsWith("区") ||
            trimmed.endsWith("县") ||
            trimmed.endsWith("特别行政区") ||
            trimmed.endsWith("地区")
        ) {
            trimmed
        } else {
            "${trimmed}市"
        }
    }

    private fun normalizeCityName(raw: String): String {
        return raw.trim()
            .removeSuffix("特别行政区")
            .removeSuffix("市")
            .removeSuffix("省")
            .trim()
    }

    private fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2.0) * sin(dLng / 2.0)
        val c = 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
        return EARTH_RADIUS_KM * c
    }
}
