package com.gatherpoint.mvp.core.ui

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.CalendarContract
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Shared native Android platform helpers for navigation, sharing, QR generation,
 * calendar handoff, escort notifications, and safe ISO time formatting.
 */
object NativeHelpers {

    private const val ESCORT_CHANNEL_ID = "gatherpoint_escort_reminder"
    private const val ESCORT_CHANNEL_NAME = "赴约出发提醒"
    private const val ESCORT_NOTIFICATION_ID = 2201
    private const val DEFAULT_CALENDAR_DURATION_MS = 2L * 60L * 60L * 1000L

    private val shortTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

    /**
     * Opens Amap navigation using the provided [navUri] (forcing `dev=0` for GCJ-02 coordinates
     * on `androidamap://` URIs) and falls back cleanly to the Amap web marker URL.
     */
    fun openAmapNavigation(
        context: Context,
        navUri: String?,
        name: String,
        lat: Double,
        lng: Double,
    ) {
        val safeName = name.ifBlank { "目的地" }
        val encodedName = URLEncoder.encode(safeName, StandardCharsets.UTF_8.name())
        val fallbackWebUrl = "https://uri.amap.com/marker?position=${lng},${lat}&name=${encodedName}&coordinate=gaode&callnative=1"

        val candidates = buildList {
            val trimmed = navUri?.trim().orEmpty()
            if (trimmed.isNotEmpty()) {
                add(normalizeAmapDevZero(trimmed))
            }
            if (lat != 0.0 || lng != 0.0) {
                add("androidamap://navi?sourceApplication=GatherPoint&poiname=${encodedName}&lat=${lat}&lon=${lng}&dev=0&style=2")
                add(fallbackWebUrl)
            }
        }.distinct()

        if (candidates.isEmpty()) {
            Toast.makeText(context, "暂无可用导航坐标", Toast.LENGTH_SHORT).show()
            return
        }

        for (candidate in candidates) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(candidate)).apply {
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            try {
                context.startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
                // Try next fallback candidate
            } catch (_: SecurityException) {
                // Try next fallback candidate
            }
        }

        Toast.makeText(context, "未找到可用的地图或浏览器应用", Toast.LENGTH_SHORT).show()
    }

    /**
     * Copies plain text to the system clipboard.
     */
    fun copyToClipboard(
        context: Context,
        label: String,
        text: String,
    ) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    /**
     * Opens the Android system share chooser with plain text.
     */
    fun sharePlainText(
        context: Context,
        text: String,
        chooserTitle: String = "分享到微信",
    ) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        try {
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "暂无可分享的应用", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Generates a crisp QR code bitmap via ZXing. Returns `null` for blank input or encode errors.
     */
    fun generateQrBitmap(
        content: String,
        sizePx: Int = 512,
    ): Bitmap? {
        if (content.isBlank() || sizePx <= 0) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.MARGIN to 1,
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            val fgColor = 0xFF1C1917.toInt()
            val bgColor = 0xFFFFFFFF.toInt()
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (matrix.get(x, y)) fgColor else bgColor
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        }.getOrNull()
    }

    /**
     * Launches the native Android calendar insert screen via `CalendarContract.Events` (no `.ics`).
     */
    fun openAddToCalendarIntent(
        context: Context,
        title: String,
        location: String,
        startEpochMillis: Long,
    ) {
        val safeStart = if (startEpochMillis > 0L) startEpochMillis else System.currentTimeMillis()
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title.ifBlank { "聚点聚会" })
            putExtra(CalendarContract.Events.EVENT_LOCATION, location)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, safeStart)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, safeStart + DEFAULT_CALENDAR_DURATION_MS)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "未找到可用的日历应用", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Posts an escort reminder notification with two native actions: `已在路上` and `一键导航`.
     * Returns `true` only when `notify(...)` actually succeeds; returns `false` when
     * `POST_NOTIFICATIONS` is denied on Android 13+, system notifications are disabled, or
     * posting throws an exception.
     */
    fun showEscortReminderNotification(
        context: Context,
        title: String,
        subtitle: String,
        navUri: String?,
        sessionId: String? = null,
    ): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                return false
            }
        }

        ensureEscortChannel(context)

        val launchIntent = context.packageManager
            .getLaunchIntentForPackage(context.packageName)
            ?.apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }

        val contentPendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                context,
                2200,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val onTheWayIntent = (launchIntent?.let { Intent(it) } ?: Intent()).apply {
            putExtra("escort_action", "ON_THE_WAY")
            putExtra("escort_session_id", sessionId)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val onTheWayPendingIntent = PendingIntent.getActivity(
            context,
            2202,
            onTheWayIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val targetNavUrl = navUri?.trim()?.takeIf { it.isNotEmpty() }
            ?.let(::normalizeAmapDevZero)
            ?: "https://uri.amap.com/marker?coordinate=gaode&callnative=1"
        val navIntent = Intent(Intent.ACTION_VIEW, Uri.parse(targetNavUrl)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val navPendingIntent = PendingIntent.getActivity(
            context,
            2203,
            navIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, ESCORT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setContentTitle(title.ifBlank { "聚点 · 赴约出发提醒" })
            .setContentText(subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(subtitle))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .apply {
                if (contentPendingIntent != null) {
                    setContentIntent(contentPendingIntent)
                }
            }
            .addAction(0, "已在路上", onTheWayPendingIntent)
            .addAction(0, "一键导航", navPendingIntent)
            .build()

        return runCatching {
            val manager = NotificationManagerCompat.from(context)
            if (!manager.areNotificationsEnabled()) {
                return@runCatching false
            }
            manager.notify(ESCORT_NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    /**
     * Safely formats an ISO-8601 timestamp into local `MM-dd HH:mm` display format.
     */
    fun formatIsoTimeShort(iso: String?): String {
        val raw = iso?.trim().orEmpty()
        if (raw.isEmpty()) return ""

        val zone = ZoneId.systemDefault()
        return runCatching {
            OffsetDateTime.parse(raw).atZoneSameInstant(zone).format(shortTimeFormatter)
        }.recoverCatching {
            Instant.parse(raw).atZone(zone).format(shortTimeFormatter)
        }.recoverCatching {
            LocalDateTime.parse(raw).format(shortTimeFormatter)
        }.getOrElse {
            raw.take(16).replace('T', ' ')
        }
    }

    private fun normalizeAmapDevZero(uriString: String): String {
        val parsed = Uri.parse(uriString)
        val scheme = parsed.scheme?.lowercase().orEmpty()
        if (scheme != "androidamap" && scheme != "iosamap") {
            return uriString
        }
        val queryNames = runCatching { parsed.queryParameterNames }.getOrNull().orEmpty()
        if ("dev" in queryNames) {
            val builder = parsed.buildUpon().clearQuery()
            for (key in queryNames) {
                if (key == "dev") {
                    builder.appendQueryParameter("dev", "0")
                } else {
                    parsed.getQueryParameters(key).forEach { value ->
                        builder.appendQueryParameter(key, value)
                    }
                }
            }
            return builder.build().toString()
        }
        return parsed.buildUpon().appendQueryParameter("dev", "0").build().toString()
    }

    private fun ensureEscortChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(ESCORT_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    ESCORT_CHANNEL_ID,
                    ESCORT_CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "聚会出发前的时间、天气与导航快捷提醒"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }
}
