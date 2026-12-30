package com.gatherpoint.mvp.core.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import com.gatherpoint.mvp.core.network.EphemeralImageEncoder
import com.gatherpoint.mvp.core.network.MenuAnalyzeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.max

/**
 * Generates a unique temporary JPEG path inside [cacheDir] for system camera capture.
 * Callers must delete the file on cancel, launch error, and immediately after in-memory encoding.
 */
fun createTempCameraFile(cacheDir: File): File {
    if (!cacheDir.exists()) {
        cacheDir.mkdirs()
    }
    return File(cacheDir, "gp_cam_${UUID.randomUUID()}.jpg")
}

/**
 * Creates a temp capture file in `context.cacheDir` paired with its FileProvider URI.
 */
fun createCameraCaptureTarget(context: Context): Pair<File, Uri> {
    val tempFile = createTempCameraFile(context.cacheDir)
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        tempFile,
    )
    return tempFile to uri
}

/**
 * Best-effort immediate deletion of a temporary camera capture file.
 */
fun purgeTempFile(file: File?) {
    if (file == null) return
    runCatching {
        if (file.exists()) {
            file.delete()
        }
    }
}

/**
 * Deletes any orphaned `gp_cam_*.jpg` files left inside [cacheDir] (e.g. after a process kill
 * during camera capture). Returns the number of deleted files.
 */
fun purgeStaleCameraTempFiles(cacheDir: File): Int = runCatching {
    val entries = cacheDir.listFiles() ?: return@runCatching 0
    var deleted = 0
    for (entry in entries) {
        if (entry.isFile && entry.name.startsWith("gp_cam_") && entry.name.endsWith(".jpg")) {
            if (runCatching { entry.delete() }.getOrDefault(false)) {
                deleted++
            }
        }
    }
    deleted
}.getOrDefault(0)

/**
 * Deletes any orphaned `gp_cam_*.jpg` files left in `context.cacheDir`.
 */
fun purgeStaleCameraTempFiles(context: Context): Int = runCatching {
    purgeStaleCameraTempFiles(context.cacheDir)
}.getOrDefault(0)

/**
 * Decodes an in-memory image preview downsampled to at most [maxSizePx] on the longest edge
 * so small chat/menu thumbnails never allocate full-resolution bitmaps on the heap.
 */
fun decodeDownsampledPreviewBitmap(bytes: ByteArray, maxSizePx: Int = 256): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    var longest = max(bounds.outWidth, bounds.outHeight)
    while (longest / 2 >= maxSizePx) {
        longest /= 2
        sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
}.getOrNull()

/**
 * Pure JVM helper ensuring [file] is deleted whether [reader] succeeds or throws.
 */
fun readAndPurgeTempFile(
    file: File,
    reader: (File) -> ByteArray,
): ByteArray {
    try {
        return reader(file)
    } finally {
        purgeTempFile(file)
    }
}

/**
 * Compresses a camera-captured photo into in-memory JPEG bytes on [Dispatchers.IO]
 * and guarantees [tempFile] is deleted afterward.
 */
suspend fun encodeCapturedPhotoAndPurge(
    context: Context,
    tempFile: File,
    uri: Uri,
): ByteArray = withContext(Dispatchers.IO) {
    readAndPurgeTempFile(tempFile) {
        EphemeralImageEncoder.encodeUriToJpegBytes(context.contentResolver, uri)
    }
}

/**
 * Chooses the default menu scan mode: active session when available, solo otherwise.
 */
fun resolveDefaultMenuMode(hasActiveSession: Boolean): MenuAnalyzeMode =
    if (hasActiveSession) MenuAnalyzeMode.SESSION else MenuAnalyzeMode.SOLO
