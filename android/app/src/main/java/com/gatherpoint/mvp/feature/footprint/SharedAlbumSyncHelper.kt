package com.gatherpoint.mvp.feature.footprint

import android.content.Context
import android.net.Uri
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.database.PartyFootprintEntity
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.ui.LocalFootprintPhotoStore
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.File

const val SHARED_PHOTO_PATH_PREFIX = "/api/v1/public/photos/"
const val MAX_SHARED_PHOTOS_PER_SESSION = 6
const val MAX_SHARED_PHOTO_UPLOAD_BYTES = 2 * 1024 * 1024

/**
 * Pure JVM helper identifying server-relative shared album photo paths.
 */
fun isSharedCloudPhotoUri(rawUri: String): Boolean {
    return rawUri.trim().startsWith(SHARED_PHOTO_PATH_PREFIX)
}

/**
 * Resolves relative `/api/v1/public/photos/{token}` paths against [serverBaseUrl]
 * so switching server IP/domain never breaks Coil image loading, while leaving
 * local `file://` and `content://` URIs untouched.
 */
fun resolveFootprintPhotoUrl(rawUri: String, serverBaseUrl: String): String {
    val trimmed = rawUri.trim()
    if (trimmed.isEmpty()) return trimmed
    return if (isSharedCloudPhotoUri(trimmed)) {
        NativeHelpers.resolveReachableUrl(trimmed, serverBaseUrl)
    } else {
        trimmed
    }
}

/**
 * Pure JVM helper selecting unsynced local photo URIs within the per-session 6-photo cap.
 */
fun selectLocalPhotosForSync(
    currentUris: List<String>,
    remoteExistingCount: Int = 0,
    maxPerSession: Int = MAX_SHARED_PHOTOS_PER_SESSION,
): List<String> {
    val remainingSlots = (maxPerSession - remoteExistingCount.coerceAtLeast(0)).coerceAtLeast(0)
    if (remainingSlots == 0) return emptyList()
    return currentUris
        .asSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !isSharedCloudPhotoUri(it) && !it.startsWith("http://", true) && !it.startsWith("https://", true) }
        .distinct()
        .take(remainingSlots)
        .toList()
}

/**
 * Pure JVM helper replacing uploaded local URIs with their server-returned relative paths,
 * preserving display order and deduplicating.
 */
fun mergeSyncedPhotoUris(
    currentUris: List<String>,
    uploadedMap: Map<String, String>,
): List<String> {
    if (uploadedMap.isEmpty()) return currentUris
    return currentUris
        .map { raw -> uploadedMap[raw.trim()] ?: raw }
        .distinct()
}

data class SharedAlbumSyncResult(
    val uploadedCount: Int,
    val message: String,
    val isError: Boolean = false,
)

/**
 * Uploads EXIF-cleaned local footprint photos to the session's shared cloud album
 * (`POST /api/v1/sessions/{session_id}/photos`), persisting returned relative paths
 * back to local Room so repeated taps never duplicate uploads.
 */
suspend fun syncFootprintPhotosToSharedAlbum(
    context: Context,
    container: AppContainer,
    footprint: PartyFootprintEntity,
    localSession: LocalSessionEntity,
): SharedAlbumSyncResult {
    val currentUris = runCatching {
        GatherPointJson.decodeFromString<List<String>>(footprint.photoUrisJson)
    }.getOrDefault(emptyList())

    if (currentUris.isEmpty()) {
        return SharedAlbumSyncResult(0, "请先在编辑手账中添加合照", isError = true)
    }

    val remoteExistingCount = try {
        container.api.getSessionDetail(
            sessionId = localSession.sessionId,
            organizerToken = localSession.organizerToken,
        ).sharedPhotos.size
    } catch (err: HttpException) {
        val msg = when (err.code()) {
            401 -> "团长凭证已失效，无法上传合照"
            404 -> "该聚会记录已不存在"
            410 -> "该聚会分享链接已过期"
            else -> "同步前检查相册失败，请稍后重试"
        }
        return SharedAlbumSyncResult(0, msg, isError = true)
    } catch (_: Throwable) {
        return SharedAlbumSyncResult(0, "网络不太稳定，请稍后再试", isError = true)
    }

    val pendingLocal = selectLocalPhotosForSync(
        currentUris = currentUris,
        remoteExistingCount = remoteExistingCount,
    )
    if (pendingLocal.isEmpty()) {
        return if (remoteExistingCount >= MAX_SHARED_PHOTOS_PER_SESSION) {
            SharedAlbumSyncResult(0, "本场共享相册已满 $MAX_SHARED_PHOTOS_PER_SESSION 张", isError = false)
        } else {
            SharedAlbumSyncResult(0, "合照已同步，同伴打开聚会链接即可查看", isError = false)
        }
    }

    val uploadedMap = linkedMapOf<String, String>()
    var lastErrorMsg: String? = null
    val captionBody = footprint.title
        .trim()
        .take(60)
        .takeIf { it.isNotEmpty() }
        ?.toRequestBody("text/plain".toMediaType())

    for (rawUri in pendingLocal) {
        // Normalize through LocalFootprintPhotoStore to guarantee EXIF rotation & GPS stripping
        val normalizedUri = LocalFootprintPhotoStore
            .persistPhotosToSandbox(context, listOf(rawUri))
            .firstOrNull()
            ?: rawUri

        val bytes = withContext(Dispatchers.IO) {
            readLocalPhotoBytes(context, normalizedUri)
        }
        if (bytes == null || bytes.isEmpty()) {
            lastErrorMsg = "部分本地合照暂不可读，已跳过"
            continue
        }
        if (bytes.size > MAX_SHARED_PHOTO_UPLOAD_BYTES) {
            lastErrorMsg = "单张合照超过 2 MB，已跳过"
            continue
        }

        try {
            val part = MultipartBody.Part.createFormData(
                name = "image",
                filename = "party_photo.jpg",
                body = bytes.toRequestBody("image/jpeg".toMediaType()),
            )
            val created = container.api.uploadSessionPhoto(
                sessionId = localSession.sessionId,
                organizerToken = localSession.organizerToken,
                image = part,
                caption = captionBody,
            )
            uploadedMap[rawUri.trim()] = created.url
        } catch (err: HttpException) {
            lastErrorMsg = when (err.code()) {
                401 -> "团长凭证已失效，无法上传合照"
                413 -> "单张合照超过 2 MB 限制"
                415 -> "图片格式不受支持"
                422 -> "本场共享相册已达 $MAX_SHARED_PHOTOS_PER_SESSION 张上限"
                503 -> "云相册空间已满，请先清理旧合照"
                else -> "上传合照失败，请稍后重试"
            }
            if (err.code() == 422 || err.code() == 503 || err.code() == 401) {
                break
            }
        } catch (_: Throwable) {
            lastErrorMsg = "网络中断，请稍后继续同步"
            break
        }
    }

    if (uploadedMap.isNotEmpty()) {
        val merged = mergeSyncedPhotoUris(currentUris, uploadedMap)
        container.dao.updateFootprintDetails(
            footprintId = footprint.footprintId,
            attendedMembersJson = footprint.attendedMembersJson,
            actualCostPerPerson = footprint.actualCostPerPerson,
            photoUrisJson = GatherPointJson.encodeToString(merged),
            ratingLevel = footprint.ratingLevel,
            summaryNote = footprint.summaryNote,
        )
    }

    return when {
        uploadedMap.isNotEmpty() && lastErrorMsg == null -> SharedAlbumSyncResult(
            uploadedCount = uploadedMap.size,
            message = "已同步 ${uploadedMap.size} 张合照，同伴打开聚会链接即可查看",
            isError = false,
        )
        uploadedMap.isNotEmpty() -> SharedAlbumSyncResult(
            uploadedCount = uploadedMap.size,
            message = "已同步 ${uploadedMap.size} 张（$lastErrorMsg）",
            isError = false,
        )
        else -> SharedAlbumSyncResult(
            uploadedCount = 0,
            message = lastErrorMsg ?: "暂未同步新合照",
            isError = true,
        )
    }
}

private fun readLocalPhotoBytes(context: Context, uriString: String): ByteArray? {
    return runCatching {
        val parsed = Uri.parse(uriString)
        if (parsed.scheme == "file" && !parsed.path.isNullOrBlank()) {
            val file = File(parsed.path!!)
            if (file.isFile) file.readBytes() else null
        } else {
            context.contentResolver.openInputStream(parsed)?.use { it.readBytes() }
        }
    }.getOrNull()
}
