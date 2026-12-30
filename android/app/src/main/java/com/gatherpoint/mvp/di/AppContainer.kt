package com.gatherpoint.mvp.di

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gatherpoint.mvp.BuildConfig
import com.gatherpoint.mvp.core.database.ConfirmedPlanSnapshotEntity
import com.gatherpoint.mvp.core.database.GatherPointDao
import com.gatherpoint.mvp.core.database.GatherPointDatabase
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.database.PartyFootprintEntity
import com.gatherpoint.mvp.core.network.GatherPointApi
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.HealthResponse
import com.gatherpoint.mvp.core.network.PublicMemberCommute
import com.gatherpoint.mvp.core.network.PublicPoiCard
import com.gatherpoint.mvp.core.network.SseChatClient
import com.gatherpoint.mvp.core.ui.NativeHelpers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.TimeUnit

private val Context.gatherPointDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "gatherpoint_prefs",
)

/**
 * Manual DI container holding database, network/SSE clients, DataStore-backed preferences,
 * explicit multi-session active state, and offline 12h footprint auto-archiving.
 */
class AppContainer(private val appContext: Context) {

    private val dataStore: DataStore<Preferences> = appContext.gatherPointDataStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val deviceIdMutex = Mutex()

    private val _deviceId = MutableStateFlow("")
    val deviceId: StateFlow<String> = _deviceId.asStateFlow()

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    private val _serverBaseUrl = MutableStateFlow(normalizeBaseUrl(BuildConfig.DEFAULT_SERVER_BASE_URL))
    val serverBaseUrl: StateFlow<String> = _serverBaseUrl.asStateFlow()

    private val _lastCity = MutableStateFlow(DEFAULT_CITY)
    val lastCity: StateFlow<String> = _lastCity.asStateFlow()

    private val _lastKnownLocation = MutableStateFlow<GeoCandidate?>(null)
    val lastKnownLocation: StateFlow<GeoCandidate?> = _lastKnownLocation.asStateFlow()

    private val _prefsLoaded = MutableStateFlow(false)
    val prefsLoaded: StateFlow<Boolean> = _prefsLoaded.asStateFlow()

    private val _connectionRecoveryEpoch = MutableStateFlow(0)
    val connectionRecoveryEpoch: StateFlow<Int> = _connectionRecoveryEpoch.asStateFlow()

    private val _isBackendReachable = MutableStateFlow<Boolean?>(null)
    val isBackendReachable: StateFlow<Boolean?> = _isBackendReachable.asStateFlow()

    private val _lastHealth = MutableStateFlow<HealthResponse?>(null)
    val lastHealth: StateFlow<HealthResponse?> = _lastHealth.asStateFlow()

    private val _isCheckingHealth = MutableStateFlow(false)
    val isCheckingHealth: StateFlow<Boolean> = _isCheckingHealth.asStateFlow()

    private val _lastHealthError = MutableStateFlow<String?>(null)
    val lastHealthError: StateFlow<String?> = _lastHealthError.asStateFlow()

    private val healthCheckMutex = Mutex()

    val db: GatherPointDatabase = GatherPointDatabase.getInstance(appContext)
    val dao: GatherPointDao = db.gatherPointDao()

    private val dynamicBaseUrlAndRequestIdInterceptor = Interceptor { chain ->
        val original = chain.request()
        val requestBuilder = original.newBuilder()
        if (original.header("X-Request-Id") == null) {
            requestBuilder.header("X-Request-Id", UUID.randomUUID().toString())
        }

        val targetBaseUrl = _serverBaseUrl.value.toHttpUrlOrNull()
        if (targetBaseUrl != null && original.url.host == PLACEHOLDER_HOST) {
            val rewrittenUrl = rewriteWithBaseUrl(original.url, targetBaseUrl)
            requestBuilder.url(rewrittenUrl)
        }
        chain.proceed(requestBuilder.build())
    }

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(dynamicBaseUrlAndRequestIdInterceptor)
        .build()

    val api: GatherPointApi = Retrofit.Builder()
        .baseUrl("http://$PLACEHOLDER_HOST/")
        .client(okHttpClient)
        .addConverterFactory(GatherPointJson.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(GatherPointApi::class.java)

    val sseClient: SseChatClient = SseChatClient(
        okHttpClient = okHttpClient,
        baseUrlProvider = { _serverBaseUrl.value },
    )

    init {
        scope.launch {
            dataStore.data
                .catch {
                    _prefsLoaded.value = true
                }
                .collect { prefs ->
                    prefs[KEY_DEVICE_ID]?.takeIf { it.isNotBlank() }?.let { _deviceId.value = it }
                    _activeSessionId.value = prefs[KEY_ACTIVE_SESSION_ID]?.takeIf { it.isNotBlank() }
                    prefs[KEY_SERVER_BASE_URL]?.takeIf { it.isNotBlank() }?.let {
                        _serverBaseUrl.value = normalizeBaseUrl(it)
                    }
                    prefs[KEY_LAST_CITY]?.takeIf { it.isNotBlank() }?.let { _lastCity.value = it }
                    _prefsLoaded.value = true
                }
        }
        scope.launch {
            getOrEnsureDeviceId()
        }
    }

    /**
     * Silently checks backend reachability after DataStore preferences finish loading.
     * If a persisted loopback address (e.g. `127.0.0.1:8000`) is unreachable inside an emulator
     * without `adb reverse`, probes `10.0.2.2` (or default local URL) and self-heals automatically.
     * Bumps [connectionRecoveryEpoch] when connectivity recovers or when [force] succeeds.
     */
    suspend fun checkBackendHealth(force: Boolean = false): Boolean {
        if (!_prefsLoaded.value) {
            withTimeoutOrNull(3000L) {
                _prefsLoaded.first { it }
            }
        }
        return healthCheckMutex.withLock {
            val wasReachable = _isBackendReachable.value
            val currentUrl = _serverBaseUrl.value
            _isCheckingHealth.value = true
            try {
                val health = api.getHealth()
                _lastHealth.value = health
                _lastHealthError.value = null
                _isBackendReachable.value = true
                if (wasReachable == false || force) {
                    _connectionRecoveryEpoch.value += 1
                }
                true
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Exception) {
                val healed = tryLoopbackFallback(currentUrl)
                if (healed != null) {
                    val (healedUrl, healedHealth) = healed
                    Log.i("GatherPointNet", "auto_fallback_server from=$currentUrl to=$healedUrl")
                    dataStore.edit { it[KEY_SERVER_BASE_URL] = healedUrl }
                    _serverBaseUrl.value = healedUrl
                    _lastHealth.value = healedHealth
                    _lastHealthError.value = null
                    _isBackendReachable.value = true
                    _connectionRecoveryEpoch.value += 1
                    true
                } else {
                    _isBackendReachable.value = false
                    _lastHealthError.value = err.localizedMessage?.take(60)?.ifBlank { null }
                        ?: "连接超时，请检查网络或地址"
                    false
                }
            } finally {
                _isCheckingHealth.value = false
            }
        }
    }

    private suspend fun tryLoopbackFallback(currentUrl: String): Pair<String, HealthResponse>? {
        val candidates = buildLoopbackFallbackUrls(currentUrl)
        if (candidates.isEmpty()) return null
        return withContext(Dispatchers.IO) {
            val probeClient = okHttpClient.newBuilder()
                .connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(4, TimeUnit.SECONDS)
                .build()
            for (candidate in candidates) {
                val request = Request.Builder()
                    .url("$candidate/health")
                    .get()
                    .build()
                val health = runCatching {
                    probeClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) return@use null
                        val body = response.body?.string()?.takeIf { it.isNotBlank() } ?: return@use null
                        GatherPointJson.decodeFromString<HealthResponse>(body)
                    }
                }.getOrNull()
                if (health != null) {
                    return@withContext candidate to health
                }
            }
            null
        }
    }

    private fun buildLoopbackFallbackUrls(currentUrl: String): List<String> {
        val parsed = currentUrl.toHttpUrlOrNull() ?: return emptyList()
        val host = parsed.host.lowercase()
        val isLoopbackOrEmulator = host == "127.0.0.1" || host == "localhost" || host == "10.0.2.2"
        if (!isLoopbackOrEmulator) return emptyList()

        val defaultUrl = normalizeBaseUrl(BuildConfig.DEFAULT_SERVER_BASE_URL)
        return buildList {
            if (host == "127.0.0.1" || host == "localhost") {
                add(parsed.newBuilder().host("10.0.2.2").build().toString().trimEnd('/'))
            } else if (host == "10.0.2.2") {
                add(parsed.newBuilder().host("127.0.0.1").build().toString().trimEnd('/'))
            }
            if (defaultUrl != currentUrl) {
                add(defaultUrl)
            }
        }.distinct().filter { it != currentUrl }
    }

    /** Returns persisted UUIDv4 `device_id`, generating and persisting one on first launch. */
    suspend fun getOrEnsureDeviceId(): String = deviceIdMutex.withLock {
        val cached = _deviceId.value
        if (cached.isNotBlank()) return cached

        val prefs = dataStore.data.first()
        val stored = prefs[KEY_DEVICE_ID]?.takeIf { it.isNotBlank() }
        if (stored != null) {
            _deviceId.value = stored
            return stored
        }

        val generated = UUID.randomUUID().toString().lowercase()
        dataStore.edit { it[KEY_DEVICE_ID] = generated }
        _deviceId.value = generated
        return generated
    }

    suspend fun setActiveSession(sessionId: String?) {
        val normalized = sessionId?.trim()?.takeIf { it.isNotEmpty() }
        dataStore.edit { prefs ->
            if (normalized == null) {
                prefs.remove(KEY_ACTIVE_SESSION_ID)
            } else {
                prefs[KEY_ACTIVE_SESSION_ID] = normalized
            }
        }
        _activeSessionId.value = normalized
        if (normalized != null) {
            val nowIso = OffsetDateTime.now().toString()
            withContext(Dispatchers.IO) {
                dao.touchLocalSession(normalized, lastOpenedAt = nowIso, updatedAt = nowIso)
            }
        }
    }

    suspend fun setServerBaseUrl(url: String) {
        val normalized = normalizeBaseUrl(url)
        val changed = _serverBaseUrl.value != normalized
        dataStore.edit { it[KEY_SERVER_BASE_URL] = normalized }
        _serverBaseUrl.value = normalized
        _lastHealthError.value = null
        if (changed) {
            _isBackendReachable.value = null
            _connectionRecoveryEpoch.value += 1
        }
    }

    /**
     * Rewrites backend-returned loopback (`127.0.0.1` / `localhost`) or relative URLs
     * to the currently reachable [serverBaseUrl] so browsers/QR codes/shared links work.
     */
    fun resolveReachableUrl(rawUrl: String): String {
        return NativeHelpers.resolveReachableUrl(rawUrl, _serverBaseUrl.value)
    }

    suspend fun setLastCity(city: String) {
        val normalized = city.trim().ifBlank { DEFAULT_CITY }
        dataStore.edit { it[KEY_LAST_CITY] = normalized }
        _lastCity.value = normalized
    }

    fun updateLastKnownLocation(location: GeoCandidate?) {
        _lastKnownLocation.value = location
    }

    /**
     * Scans local Room sessions and confirmed snapshots; for any session that is already
     * `COMPLETED` or is `CONFIRMED` with `targetTime + 12h < now`, idempotently inserts a
     * default [PartyFootprintEntity] and marks `local_sessions.status = "COMPLETED"`.
     * Works completely offline.
     */
    suspend fun autoArchiveCompletedSessions(now: Instant = Instant.now()): Int =
        withContext(Dispatchers.IO) {
            val sessionsById = dao.getLocalSessions().associateBy { it.sessionId }
            val snapshotsById = dao.getAllConfirmedSnapshots().associateBy { it.sessionId }
            val allIds = (sessionsById.keys + snapshotsById.keys).toSet()
            val nowIso = now.atOffset(ZoneOffset.UTC).toString()
            var archivedCount = 0

            for (sessionId in allIds) {
                val session = sessionsById[sessionId]
                val snapshot = snapshotsById[sessionId]
                val status = session?.status
                val targetTimeRaw = snapshot?.targetTime ?: session?.targetTime
                val isPastArchiveWindow = targetTimeRaw
                    ?.let(::parseInstantOrNull)
                    ?.let { it.plus(AUTO_ARCHIVE_DELAY).isBefore(now) }
                    ?: false

                val shouldArchive = status == STATUS_COMPLETED ||
                    ((status == STATUS_CONFIRMED || (status == null && snapshot != null)) && isPastArchiveWindow)

                if (!shouldArchive) continue

                if (dao.getFootprintBySessionId(sessionId) == null) {
                    val entity = buildDefaultFootprint(
                        sessionId = sessionId,
                        session = session,
                        snapshot = snapshot,
                        createdAtIso = nowIso,
                    )
                    if (dao.upsertFootprintIfAbsent(entity)) {
                        archivedCount += 1
                    }
                }

                if (session != null && session.status != STATUS_COMPLETED) {
                    dao.updateLocalSessionStatus(sessionId, STATUS_COMPLETED, nowIso)
                }
            }

            archivedCount
        }

    private fun buildDefaultFootprint(
        sessionId: String,
        session: LocalSessionEntity?,
        snapshot: ConfirmedPlanSnapshotEntity?,
        createdAtIso: String,
    ): PartyFootprintEntity {
        val diningPoi = snapshot?.diningPoiJson?.let { raw ->
            runCatching { GatherPointJson.decodeFromString<PublicPoiCard>(raw) }.getOrNull()
        }
        val afterPoi = snapshot?.afterPoiJson?.let { raw ->
            runCatching { GatherPointJson.decodeFromString<PublicPoiCard>(raw) }.getOrNull()
        }
        val memberCommutes = snapshot?.memberCommutesJson?.let { raw ->
            runCatching { GatherPointJson.decodeFromString<List<PublicMemberCommute>>(raw) }
                .getOrNull()
        }.orEmpty()
        val explainReasons = snapshot?.explainReasonsJson?.let { raw ->
            runCatching { GatherPointJson.decodeFromString<List<String>>(raw) }.getOrNull()
        }.orEmpty()

        val nicknames = memberCommutes.map { it.nickname }.distinct()
        val budgetPerPerson = snapshot?.totalCostEstimate?.let { total ->
            if (nicknames.isNotEmpty()) total / nicknames.size else total
        }
        val planSummaryJson = runCatching {
            val summaryMap = buildMap<String, String> {
                snapshot?.hubName?.let { put("hub_name", it) }
                diningPoi?.name?.let { put("dining_name", it) }
                afterPoi?.name?.let { put("after_name", it) }
                if (explainReasons.isNotEmpty()) {
                    put("highlight", explainReasons.first())
                }
            }
            GatherPointJson.encodeToString(summaryMap)
        }.getOrDefault("{}")

        val participantsJson = runCatching {
            GatherPointJson.encodeToString(nicknames)
        }.getOrDefault("[]")

        return PartyFootprintEntity(
            footprintId = "fp_$sessionId",
            sessionId = sessionId,
            title = snapshot?.title ?: session?.title ?: "聚会回顾",
            city = snapshot?.city ?: session?.city ?: _lastCity.value,
            visitedAt = snapshot?.targetTime ?: session?.targetTime ?: createdAtIso,
            hubName = snapshot?.hubName ?: "",
            diningPoiId = diningPoi?.poiId ?: "",
            diningPoiName = diningPoi?.name ?: snapshot?.hubName ?: "已归档聚会",
            diningGcj02Lat = diningPoi?.gcj02Lat ?: snapshot?.hubGcj02Lat ?: 0.0,
            diningGcj02Lng = diningPoi?.gcj02Lng ?: snapshot?.hubGcj02Lng ?: 0.0,
            afterPoiId = afterPoi?.poiId,
            afterPoiName = afterPoi?.name,
            planSummaryJson = planSummaryJson,
            participantsJson = participantsJson,
            attendedMembersJson = "[]",
            budgetPerPerson = budgetPerPerson,
            actualCostPerPerson = null,
            photoUrisJson = "[]",
            ratingLevel = null,
            summaryNote = null,
            createdAt = createdAtIso,
        )
    }

    private fun rewriteWithBaseUrl(original: HttpUrl, base: HttpUrl): HttpUrl {
        val builder = original.newBuilder()
            .scheme(base.scheme)
            .host(base.host)
            .port(base.port)

        val baseSegments = base.pathSegments.filter { it.isNotEmpty() }
        if (baseSegments.isNotEmpty()) {
            val combined = buildString {
                baseSegments.forEach { append('/').append(it) }
                append(original.encodedPath)
            }
            builder.encodedPath(combined)
        }
        return builder.build()
    }

    private fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        val fallback = BuildConfig.DEFAULT_SERVER_BASE_URL.trim().trimEnd('/')
            .ifBlank { "http://10.0.2.2:8000" }
        val candidate = trimmed.ifBlank { fallback }
        val parsed = candidate.toHttpUrlOrNull()
        return if (parsed != null && (parsed.scheme == "http" || parsed.scheme == "https")) {
            candidate
        } else {
            fallback
        }
    }

    private fun parseInstantOrNull(raw: String): Instant? = runCatching {
        OffsetDateTime.parse(raw).toInstant()
    }.getOrElse {
        runCatching { Instant.parse(raw) }.getOrNull()
    }

    companion object {
        private const val PLACEHOLDER_HOST = "gatherpoint.local"
        private const val DEFAULT_CITY = "杭州市"
        private const val STATUS_CONFIRMED = "CONFIRMED"
        private const val STATUS_COMPLETED = "COMPLETED"
        private val AUTO_ARCHIVE_DELAY: Duration = Duration.ofHours(12)

        private val KEY_DEVICE_ID = stringPreferencesKey("device_id")
        private val KEY_ACTIVE_SESSION_ID = stringPreferencesKey("active_session_id")
        private val KEY_SERVER_BASE_URL = stringPreferencesKey("server_base_url")
        private val KEY_LAST_CITY = stringPreferencesKey("last_city")
    }
}
