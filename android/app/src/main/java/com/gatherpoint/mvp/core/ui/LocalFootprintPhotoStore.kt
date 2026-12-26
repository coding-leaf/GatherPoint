package com.gatherpoint.mvp.core.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

private const val SANDBOX_PHOTO_DIR = "footprint_photos"
private const val MAX_PHOTO_LONG_EDGE = 1440
private const val SANDBOX_JPEG_QUALITY = 82

/**
 * Pure JVM helper mapping Android `ExifInterface.TAG_ORIENTATION` values to clockwise degrees.
 */
fun exifOrientationToDegrees(orientation: Int): Float = when (orientation) {
    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
    else -> 0f
}

/**
 * Pure JVM helper computing proportional target dimensions capped at [maxLongEdge].
 */
fun computeTargetPhotoScale(
    width: Int,
    height: Int,
    maxLongEdge: Int = MAX_PHOTO_LONG_EDGE,
): Pair<Int, Int> {
    if (width <= 0 || height <= 0) return 0 to 0
    val longest = max(width, height)
    if (longest <= maxLongEdge) return width to height
    val ratio = maxLongEdge.toFloat() / longest.toFloat()
    val targetW = (width * ratio).roundToInt().coerceAtLeast(1)
    val targetH = (height * ratio).roundToInt().coerceAtLeast(1)
    return targetW to targetH
}

/**
 * Copies and normalizes user-picked album photos into app-private storage
 * (`filesDir/footprint_photos/{uuid}.jpg`) with EXIF rotation correction and GPS EXIF stripping.
 *
 * - Eliminates fragile `content://` gallery URI permission loss when original gallery photos move.
 * - Preserves already-sandboxed `file://` URIs idempotently and falls back safely on errors.
 */
object LocalFootprintPhotoStore {

    suspend fun persistPhotosToSandbox(
        context: Context,
        sourceUris: List<String>,
    ): List<String> = withContext(Dispatchers.IO) {
        sourceUris.map { raw ->
            persistSinglePhoto(context, raw)
        }.distinct()
    }

    private fun persistSinglePhoto(context: Context, rawUri: String): String {
        val trimmed = rawUri.trim()
        if (trimmed.isEmpty()) return trimmed

        val sandboxDir = File(context.filesDir, SANDBOX_PHOTO_DIR)
        // Skip re-encoding if already persisted in app sandbox, relative cloud album path, or remote HTTPS URL
        if (
            trimmed.startsWith("/api/v1/public/photos/") ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
        ) {
            return trimmed
        }
        val parsed = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return trimmed
        if (parsed.scheme == "file") {
            val existingPath = parsed.path
            if (existingPath != null && existingPath.startsWith(sandboxDir.absolutePath) && File(existingPath).exists()) {
                return trimmed
            }
        }

        return runCatching {
            val resolver = context.contentResolver

            // 1. Read EXIF orientation before decoding pixels
            val rotationDegrees = resolver.openInputStream(parsed)?.use { exifStream ->
                val exif = ExifInterface(exifStream)
                exifOrientationToDegrees(
                    exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    ),
                )
            } ?: 0f

            // 2. Inspect bounds for memory-safe subsampling
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(parsed)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val origW = boundsOpts.outWidth
            val origH = boundsOpts.outHeight
            if (origW <= 0 || origH <= 0) return@runCatching trimmed

            var sampleSize = 1
            while (max(origW / sampleSize, origH / sampleSize) > MAX_PHOTO_LONG_EDGE * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = resolver.openInputStream(parsed)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@runCatching trimmed

            // 3. Apply EXIF orientation rotation if needed
            val oriented = if (rotationDegrees != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDegrees) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            // 4. Final proportional scale to <= 1440px long edge
            val (targetW, targetH) = computeTargetPhotoScale(oriented.width, oriented.height)
            val finalBitmap = if (targetW > 0 && targetH > 0 && (targetW != oriented.width || targetH != oriented.height)) {
                Bitmap.createScaledBitmap(oriented, targetW, targetH, true).also {
                    if (it !== oriented) oriented.recycle()
                }
            } else {
                oriented
            }

            if (!sandboxDir.exists()) {
                sandboxDir.mkdirs()
            }
            val outFile = File(sandboxDir, "${UUID.randomUUID()}.jpg")
            try {
                FileOutputStream(outFile).use { fos ->
                    // Re-encoding bitmap as fresh JPEG strips all original EXIF GPS/device tags.
                    val ok = finalBitmap.compress(Bitmap.CompressFormat.JPEG, SANDBOX_JPEG_QUALITY, fos)
                    if (!ok) {
                        error("JPEG compress returned false")
                    }
                }
            } catch (err: Throwable) {
                runCatching { outFile.delete() }
                throw err
            } finally {
                if (!finalBitmap.isRecycled) {
                    finalBitmap.recycle()
                }
            }
            Uri.fromFile(outFile).toString()
        }.getOrDefault(trimmed)
    }
}
