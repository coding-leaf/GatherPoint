package com.gatherpoint.mvp.core.ui

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.gatherpoint.mvp.core.network.EphemeralImageEncoder
import com.gatherpoint.mvp.core.network.MenuAnalyzeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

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
