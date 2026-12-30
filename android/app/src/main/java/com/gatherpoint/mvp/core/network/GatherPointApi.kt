package com.gatherpoint.mvp.core.network

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSource
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Retrofit contract covering all REST & multipart endpoints of GatherPoint OpenAPI 3.1.0 (v2.2.0).
 * Streaming `POST /api/v1/ai/chat/stream` is implemented by [SseChatClient].
 */
interface GatherPointApi {

    // -----------------------------------------------------------------
    // Health & Geo
    // -----------------------------------------------------------------

    @GET("health")
    suspend fun getHealth(): HealthResponse

    @POST("api/v1/geo/search")
    suspend fun searchGeoLandmarks(
        @Body request: GeoSearchRequest,
        @Header("X-Device-Id") deviceId: String? = null,
        @Header("X-Organizer-Token") organizerToken: String? = null,
        @Header("X-Share-Code") shareCode: String? = null,
    ): GeoSearchResponse

    // -----------------------------------------------------------------
    // Tab 1: Travel
    // -----------------------------------------------------------------

    @GET("api/v1/travel/briefing")
    suspend fun getTravelBriefing(
        @Header("X-Device-Id") deviceId: String,
        @Query("city") city: String,
        @Query("gcj02_lat") gcj02Lat: Double? = null,
        @Query("gcj02_lng") gcj02Lng: Double? = null,
    ): TravelBriefingResponse

    @POST("api/v1/travel/commute")
    suspend fun compareCommuteOptions(
        @Header("X-Device-Id") deviceId: String,
        @Body request: TravelCommuteRequest,
    ): TravelCommuteResponse

    @POST("api/v1/travel/nearby")
    suspend fun searchNearbyFacilities(
        @Body request: TravelNearbyRequest,
        @Header("X-Device-Id") deviceId: String? = null,
        @Header("X-Organizer-Token") organizerToken: String? = null,
    ): TravelNearbyResponse

    // -----------------------------------------------------------------
    // Tab 2: Sessions & Participants
    // -----------------------------------------------------------------

    @POST("api/v1/sessions")
    suspend fun createSession(
        @Body request: CreateSessionRequest,
    ): CreateSessionResponse

    @GET("api/v1/sessions/{sessionId}")
    suspend fun getSessionDetail(
        @Path("sessionId") sessionId: String,
        @Header("X-Organizer-Token") organizerToken: String,
    ): SessionDetailResponse

    @PATCH("api/v1/sessions/{sessionId}")
    suspend fun updateSession(
        @Path("sessionId") sessionId: String,
        @Header("X-Organizer-Token") organizerToken: String,
        @Body request: UpdateSessionRequest,
    ): SessionDetailResponse

    @POST("api/v1/sessions/{sessionId}/confirm")
    suspend fun confirmSessionPlan(
        @Path("sessionId") sessionId: String,
        @Header("X-Organizer-Token") organizerToken: String,
        @Body request: ConfirmPlanRequest,
    ): ConfirmPlanResponse

    @POST("api/v1/sessions/{sessionId}/participants")
    suspend fun addParticipant(
        @Path("sessionId") sessionId: String,
        @Header("X-Organizer-Token") organizerToken: String,
        @Body request: ParticipantUpsertRequest,
    ): ParticipantMutationResponse

    @POST("api/v1/sessions/{sessionId}/participants/batch")
    suspend fun batchAddParticipants(
        @Path("sessionId") sessionId: String,
        @Header("X-Organizer-Token") organizerToken: String,
        @Body request: BatchParticipantsRequest,
    ): BatchParticipantsResponse

    @PATCH("api/v1/sessions/{sessionId}/participants/{participantId}")
    suspend fun updateParticipant(
        @Path("sessionId") sessionId: String,
        @Path("participantId") participantId: String,
        @Header("X-Organizer-Token") organizerToken: String,
        @Body request: ParticipantPatchRequest,
    ): ParticipantMutationResponse

    @DELETE("api/v1/sessions/{sessionId}/participants/{participantId}")
    suspend fun deleteParticipant(
        @Path("sessionId") sessionId: String,
        @Path("participantId") participantId: String,
        @Header("X-Organizer-Token") organizerToken: String,
    ): ParticipantDeleteResponse

    @POST("api/v1/sessions/{sessionId}/parse-chat")
    suspend fun parseWeChatText(
        @Path("sessionId") sessionId: String,
        @Header("X-Organizer-Token") organizerToken: String,
        @Body request: ParseChatRequest,
    ): ParseChatResponse

    // -----------------------------------------------------------------
    // Tab 4 & H5 State 2: Session Shared Cloud Photo Album
    // -----------------------------------------------------------------

    @Multipart
    @POST("api/v1/sessions/{sessionId}/photos")
    suspend fun uploadSessionPhoto(
        @Path("sessionId") sessionId: String,
        @Header("X-Organizer-Token") organizerToken: String,
        @Part image: MultipartBody.Part,
        @Part("caption") caption: RequestBody? = null,
    ): SessionPhotoItem

    @DELETE("api/v1/sessions/{sessionId}/photos/{photoId}")
    suspend fun deleteSessionPhoto(
        @Path("sessionId") sessionId: String,
        @Path("photoId") photoId: String,
        @Header("X-Organizer-Token") organizerToken: String,
    ): SessionPhotoDeleteResponse

    // -----------------------------------------------------------------
    // Tab 2: Planning, Job Polling, Swap & After-Party
    // -----------------------------------------------------------------

    @POST("api/v1/sessions/{sessionId}/generate")
    suspend fun startPlanGeneration(
        @Path("sessionId") sessionId: String,
        @Header("X-Organizer-Token") organizerToken: String,
        @Body request: GeneratePlansRequest = GeneratePlansRequest(),
    ): GenerationJobResponse

    @GET("api/v1/sessions/{sessionId}/jobs/{jobId}")
    suspend fun getGenerationJob(
        @Path("sessionId") sessionId: String,
        @Path("jobId") jobId: String,
        @Header("X-Organizer-Token") organizerToken: String,
    ): GenerationJobResponse

    @GET("api/v1/sessions/{sessionId}/plans")
    suspend fun getSessionPlans(
        @Path("sessionId") sessionId: String,
        @Header("X-Organizer-Token") organizerToken: String,
    ): PlansResultBundle

    @POST("api/v1/sessions/{sessionId}/plans/{planId}/swap")
    suspend fun swapPlanPoi(
        @Path("sessionId") sessionId: String,
        @Path("planId") planId: String,
        @Header("X-Organizer-Token") organizerToken: String,
        @Body request: SwapPlanRequest,
    ): SwapPlanResponse

    @POST("api/v1/sessions/{sessionId}/after-party")
    suspend fun getAfterPartySuggestions(
        @Path("sessionId") sessionId: String,
        @Header("X-Organizer-Token") organizerToken: String,
        @Body request: AfterPartyRequest = AfterPartyRequest(),
    ): AfterPartyResponse

    // -----------------------------------------------------------------
    // Public Two-State H5 endpoints (also used by organizer check-in)
    // -----------------------------------------------------------------

    @GET("api/v1/public/sessions/{shareCode}")
    suspend fun getPublicSession(
        @Path("shareCode") shareCode: String,
    ): PublicSessionResponse

    @POST("api/v1/public/sessions/{shareCode}/participants")
    suspend fun submitPublicParticipant(
        @Path("shareCode") shareCode: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body request: PublicParticipantSubmitRequest,
    ): PublicParticipantSubmitResponse

    @PUT("api/v1/public/sessions/{shareCode}/checkin")
    suspend fun upsertSessionCheckin(
        @Path("shareCode") shareCode: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body request: CheckinUpsertRequest,
    ): CheckinBoardResponse

    // -----------------------------------------------------------------
    // Tab 3: Multimodal AI Assistant (non-streaming multipart & threads)
    // -----------------------------------------------------------------

    @Multipart
    @POST("api/v1/ai/parse-chat-image")
    suspend fun parseChatImage(
        @Part image: MultipartBody.Part,
        @Part("city") city: RequestBody? = null,
        @Part("session_id") sessionId: RequestBody? = null,
        @Header("X-Device-Id") deviceId: String? = null,
        @Header("X-Organizer-Token") organizerToken: String? = null,
    ): ParseChatImageResponse

    @GET("api/v1/ai/threads/{threadId}")
    suspend fun getAssistantThread(
        @Path("threadId") threadId: String,
        @Header("X-Device-Id") deviceId: String,
    ): AssistantThreadResponse

    @DELETE("api/v1/ai/threads/{threadId}")
    suspend fun deleteAssistantThread(
        @Path("threadId") threadId: String,
        @Header("X-Device-Id") deviceId: String,
    ): AssistantThreadDeleteResponse

    @Multipart
    @POST("api/v1/ai/menu/analyze")
    suspend fun analyzeMenuPhoto(
        @Header("X-Device-Id") deviceId: String,
        @Part image: MultipartBody.Part,
        @Part("mode") mode: RequestBody,
        @Part("session_id") sessionId: RequestBody? = null,
        @Part("hard_avoid_tags_json") hardAvoidTagsJson: RequestBody? = null,
        @Part("guest_count") guestCount: RequestBody? = null,
        @Header("X-Organizer-Token") organizerToken: String? = null,
    ): MenuAnalyzeResponse

    @POST("api/v1/ai/footprint/recap")
    suspend fun generateFootprintRecap(
        @Header("X-Device-Id") deviceId: String,
        @Body request: FootprintRecapRequest,
    ): FootprintRecapResponse
}

/** HTTP error thrown by [SseChatClient] when the SSE endpoint responds with non-2xx. */
class SseHttpException(
    val statusCode: Int,
    val errorBody: String,
) : IOException("SSE stream failed with HTTP $statusCode")

/**
 * Streaming multipart SSE client for `POST /api/v1/ai/chat/stream`.
 * Uses [OkHttpClient] directly to read `text/event-stream` lines on [Dispatchers.IO]
 * and cancels the underlying HTTP call cleanly when collection is cancelled.
 */
class SseChatClient(
    private val okHttpClient: OkHttpClient,
    private val baseUrlProvider: () -> String,
) {
    private val streamClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    fun streamChat(
        deviceId: String,
        message: String,
        organizerToken: String? = null,
        threadId: String? = null,
        city: String? = null,
        currentGcj02Lat: Double? = null,
        currentGcj02Lng: Double? = null,
        sessionId: String? = null,
        imageJpegBytes: ByteArray? = null,
    ): Flow<ParsedSseEvent> = callbackFlow {
        if (imageJpegBytes != null && imageJpegBytes.size > EphemeralImageEncoder.MAX_IMAGE_BYTES) {
            close(IllegalArgumentException("图片超过 4 MB 限制"))
            return@callbackFlow
        }

        val multipartBuilder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("message", message)

        threadId?.takeIf { it.isNotBlank() }?.let {
            multipartBuilder.addFormDataPart("thread_id", it)
        }
        city?.takeIf { it.isNotBlank() }?.let {
            multipartBuilder.addFormDataPart("city", it)
        }
        if (currentGcj02Lat != null && currentGcj02Lng != null) {
            multipartBuilder.addFormDataPart("current_gcj02_lat", currentGcj02Lat.toString())
            multipartBuilder.addFormDataPart("current_gcj02_lng", currentGcj02Lng.toString())
        }
        sessionId?.takeIf { it.isNotBlank() }?.let {
            multipartBuilder.addFormDataPart("session_id", it)
        }
        if (imageJpegBytes != null && imageJpegBytes.isNotEmpty()) {
            multipartBuilder.addFormDataPart(
                "image",
                "upload.jpg",
                imageJpegBytes.toRequestBody(JPEG_MEDIA_TYPE),
            )
        }

        val baseUrl = baseUrlProvider().trimEnd('/')
        val requestBuilder = Request.Builder()
            .url("$baseUrl/api/v1/ai/chat/stream")
            .header("Accept", "text/event-stream")
            .header("Cache-Control", "no-cache")
            .header("X-Device-Id", deviceId)
            .header("X-Request-Id", UUID.randomUUID().toString())
            .post(multipartBuilder.build())

        organizerToken?.takeIf { it.isNotBlank() }?.let {
            requestBuilder.header("X-Organizer-Token", it)
        }

        val call: Call = streamClient.newCall(requestBuilder.build())
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (call.isCanceled()) {
                    close()
                } else {
                    close(e)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    response.use { res ->
                        if (!res.isSuccessful) {
                            val bodyText = res.body?.string().orEmpty()
                            close(SseHttpException(res.code, bodyText))
                            return
                        }
                        val source: BufferedSource = res.body?.source()
                            ?: throw IOException("SSE response body is empty")

                        var currentEvent = "message"
                        val dataBuffer = StringBuilder()

                        fun flushEvent(): Boolean {
                            if (dataBuffer.isNotEmpty()) {
                                val event = ParsedSseEvent(
                                    event = currentEvent,
                                    data = dataBuffer.toString(),
                                )
                                dataBuffer.setLength(0)
                                currentEvent = "message"
                                if (call.isCanceled() || isClosedForSend) {
                                    return false
                                }
                                val sendResult = try {
                                    trySendBlocking(event)
                                } catch (_: InterruptedException) {
                                    Thread.currentThread().interrupt()
                                    return false
                                }
                                if (sendResult.isFailure) {
                                    return false
                                }
                            } else {
                                currentEvent = "message"
                            }
                            return true
                        }

                        var channelOpen = true
                        while (!call.isCanceled() && channelOpen && !source.exhausted()) {
                            val line = source.readUtf8Line() ?: break
                            when {
                                line.isEmpty() -> channelOpen = flushEvent()
                                line.startsWith(":") -> Unit // SSE keepalive comment
                                line.startsWith("event:") -> {
                                    currentEvent = line.removePrefix("event:").trim()
                                        .ifEmpty { "message" }
                                }
                                line.startsWith("data:") -> {
                                    val chunk = line.removePrefix("data:").let {
                                        if (it.startsWith(" ")) it.substring(1) else it
                                    }
                                    if (dataBuffer.isNotEmpty()) dataBuffer.append('\n')
                                    dataBuffer.append(chunk)
                                }
                            }
                        }
                        if (!call.isCanceled() && channelOpen) {
                            flushEvent()
                        }
                        close()
                    }
                } catch (t: Throwable) {
                    if (call.isCanceled()) {
                        close()
                    } else {
                        close(t)
                    }
                }
            }
        })

        awaitClose {
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)

    private companion object {
        val JPEG_MEDIA_TYPE = "image/jpeg".toMediaType()
    }
}

data class ExifTransform(
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
) {
    val isIdentity: Boolean
        get() = rotationDegrees == 0 && !flipHorizontal && !flipVertical
}

/**
 * Pure JVM helper mapping `ExifInterface.TAG_ORIENTATION` to clockwise rotation degrees.
 */
fun exifRotationDegrees(orientation: Int): Int = resolveExifTransform(orientation).rotationDegrees

/**
 * Pure JVM helper mapping `ExifInterface.TAG_ORIENTATION` to upright rotation/flip transform.
 */
fun resolveExifTransform(orientation: Int): ExifTransform = when (orientation) {
    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> ExifTransform(rotationDegrees = 0, flipHorizontal = true)
    ExifInterface.ORIENTATION_ROTATE_180 -> ExifTransform(rotationDegrees = 180)
    ExifInterface.ORIENTATION_FLIP_VERTICAL -> ExifTransform(rotationDegrees = 0, flipVertical = true)
    ExifInterface.ORIENTATION_TRANSPOSE -> ExifTransform(rotationDegrees = 90, flipHorizontal = true)
    ExifInterface.ORIENTATION_ROTATE_90 -> ExifTransform(rotationDegrees = 90)
    ExifInterface.ORIENTATION_TRANSVERSE -> ExifTransform(rotationDegrees = 270, flipHorizontal = true)
    ExifInterface.ORIENTATION_ROTATE_270 -> ExifTransform(rotationDegrees = 270)
    else -> ExifTransform()
}

/**
 * Purely in-memory image preprocessor obeying the zero-disk ephemeral privacy pipeline:
 * 1. Reads from [ContentResolver.openInputStream] (never creates temp/cache files).
 * 2. Reads EXIF orientation and transforms pixels upright before scaling.
 * 3. Downscales longest side to <= 1280px using [BitmapFactory].
 * 4. Re-encodes to JPEG quality 78% via [ByteArrayOutputStream], stripping all EXIF metadata
 *    (GPS coordinates, device model, timestamps).
 * 5. Validates output size <= 4 MB and recycles bitmaps in `finally`.
 */
object EphemeralImageEncoder {
    const val MAX_LONG_SIDE_PX: Int = 1280
    const val DEFAULT_JPEG_QUALITY: Int = 78
    const val MAX_IMAGE_BYTES: Int = 4 * 1024 * 1024

    private val JPEG_MEDIA_TYPE = "image/jpeg".toMediaType()
    private val TEXT_MEDIA_TYPE = "text/plain; charset=utf-8".toMediaType()

    fun encodeUriToJpegBytes(
        contentResolver: ContentResolver,
        uri: Uri,
        maxLongSidePx: Int = MAX_LONG_SIDE_PX,
        jpegQuality: Int = DEFAULT_JPEG_QUALITY,
    ): ByteArray {
        val exifTransform = runCatching {
            contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                resolveExifTransform(
                    exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    ),
                )
            } ?: ExifTransform()
        }.getOrDefault(ExifTransform())

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: throw IOException("无法读取所选图片")

        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) {
            throw IllegalArgumentException("无法解析图片尺寸")
        }

        val sampleSize = computeInSampleSize(srcW, srcH, maxLongSidePx)
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        var decoded: Bitmap? = null
        var oriented: Bitmap? = null
        var scaled: Bitmap? = null
        try {
            decoded = contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: throw IOException("无法解码所选图片")

            val uprightBitmap = if (!exifTransform.isIdentity) {
                val matrix = Matrix().apply {
                    if (exifTransform.rotationDegrees != 0) {
                        postRotate(exifTransform.rotationDegrees.toFloat())
                    }
                    if (exifTransform.flipHorizontal || exifTransform.flipVertical) {
                        postScale(
                            if (exifTransform.flipHorizontal) -1f else 1f,
                            if (exifTransform.flipVertical) -1f else 1f,
                        )
                    }
                }
                oriented = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                if (oriented !== decoded && !decoded.isRecycled) {
                    decoded.recycle()
                    decoded = null
                }
                oriented
            } else {
                decoded
            }

            val longest = max(uprightBitmap.width, uprightBitmap.height)
            val bitmapToEncode = if (longest > maxLongSidePx) {
                val ratio = maxLongSidePx.toFloat() / longest.toFloat()
                val targetW = max(1, (uprightBitmap.width * ratio).roundToInt())
                val targetH = max(1, (uprightBitmap.height * ratio).roundToInt())
                scaled = Bitmap.createScaledBitmap(uprightBitmap, targetW, targetH, true)
                scaled
            } else {
                uprightBitmap
            }

            val baos = ByteArrayOutputStream(256 * 1024)
            val ok = bitmapToEncode.compress(Bitmap.CompressFormat.JPEG, jpegQuality, baos)
            if (!ok) {
                throw IOException("图片压缩失败")
            }
            val bytes = baos.toByteArray()
            if (bytes.size > MAX_IMAGE_BYTES) {
                throw IllegalArgumentException("图片超过 4 MB 上限，请换用更小的图片")
            }
            return bytes
        } finally {
            if (scaled != null && scaled !== oriented && scaled !== decoded && !scaled.isRecycled) {
                scaled.recycle()
            }
            if (oriented != null && oriented !== decoded && !oriented.isRecycled) {
                oriented.recycle()
            }
            if (decoded != null && !decoded.isRecycled) {
                decoded.recycle()
            }
        }
    }

    /** Convenience helper to wrap in-memory JPEG bytes into a Retrofit [MultipartBody.Part]. */
    fun toImageMultipartPart(
        jpegBytes: ByteArray,
        partName: String = "image",
        fileName: String = "upload.jpg",
    ): MultipartBody.Part {
        require(jpegBytes.size <= MAX_IMAGE_BYTES) { "图片超过 4 MB 上限" }
        return MultipartBody.Part.createFormData(
            partName,
            fileName,
            jpegBytes.toRequestBody(JPEG_MEDIA_TYPE),
        )
    }

    /** Convenience helper to wrap plain text form fields for Retrofit `@Multipart`. */
    fun toTextRequestBody(value: String): RequestBody = value.toRequestBody(TEXT_MEDIA_TYPE)

    private fun computeInSampleSize(width: Int, height: Int, maxLongSidePx: Int): Int {
        var sample = 1
        var longest = max(width, height)
        while (longest / 2 >= maxLongSidePx) {
            longest /= 2
            sample *= 2
        }
        return sample
    }
}
