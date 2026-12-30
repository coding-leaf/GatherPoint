package com.gatherpoint.mvp

import androidx.exifinterface.media.ExifInterface
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.SseChatClient
import com.gatherpoint.mvp.core.network.exifRotationDegrees
import com.gatherpoint.mvp.core.network.resolveExifTransform
import com.gatherpoint.mvp.core.ui.purgeStaleCameraTempFiles
import com.gatherpoint.mvp.feature.assistant.AssistantThreadRecord
import com.gatherpoint.mvp.feature.assistant.MAX_THREAD_HISTORY_ENTRIES
import com.gatherpoint.mvp.feature.assistant.decodeThreadHistoryIndex
import com.gatherpoint.mvp.feature.assistant.encodeThreadHistoryIndex
import com.gatherpoint.mvp.feature.assistant.removeThreadFromIndex
import com.gatherpoint.mvp.feature.assistant.resolveChatGpsForCity
import com.gatherpoint.mvp.feature.assistant.upsertThreadHistoryIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedWriter
import java.io.File
import java.io.OutputStreamWriter
import java.net.ServerSocket
import java.nio.file.Files
import java.util.concurrent.Executors

class AssistantFlowAndImageTest {

    @Test
    fun threadHistoryIndexUpsertDedupOrderingCapRemoveAndRoundTrip() {
        var index = emptyList<AssistantThreadRecord>()

        // Insert 12 distinct records; cap must keep latest 10 in reverse insertion order
        for (i in 1..12) {
            index = upsertThreadHistoryIndex(
                existing = index,
                record = AssistantThreadRecord(
                    threadId = "t_$i",
                    title = "话题 $i",
                    city = "杭州市",
                    updatedAt = "2026-12-30T10:00:${i.toString().padStart(2, '0')}+08:00",
                ),
            )
        }
        assertEquals(MAX_THREAD_HISTORY_ENTRIES, index.size)
        assertEquals("t_12", index.first().threadId)
        assertEquals("t_3", index.last().threadId)

        // Updating an existing thread moves it to the front and preserves title if blank
        index = upsertThreadHistoryIndex(
            existing = index,
            record = AssistantThreadRecord(
                threadId = "t_5",
                title = "   ",
                city = "",
                updatedAt = "2026-12-30T11:00:00+08:00",
            ),
        )
        assertEquals(MAX_THREAD_HISTORY_ENTRIES, index.size)
        assertEquals("t_5", index.first().threadId)
        assertEquals("话题 5", index.first().title)
        assertEquals("杭州市", index.first().city)
        assertEquals(1, index.count { it.threadId == "t_5" })

        // JSON round-trip preserves exact order and fields
        val encoded = encodeThreadHistoryIndex(index)
        val decoded = decodeThreadHistoryIndex(encoded)
        assertEquals(index, decoded)

        // Remove drops target thread cleanly
        val afterRemove = removeThreadFromIndex(decoded, "t_5")
        assertEquals(MAX_THREAD_HISTORY_ENTRIES - 1, afterRemove.size)
        assertTrue(afterRemove.none { it.threadId == "t_5" })

        // Blank or corrupt JSON falls back cleanly
        assertTrue(decodeThreadHistoryIndex(null).isEmpty())
        assertTrue(decodeThreadHistoryIndex("   ").isEmpty())
        assertTrue(decodeThreadHistoryIndex("{not-json").isEmpty())
    }

    @Test
    fun resolveChatGpsForCityAcceptsSameCityAndRejectsCrossCityOrInvalidCoords() {
        val validHangzhou = GeoCandidate(
            poiId = null,
            name = "武林广场",
            address = "拱墅区",
            district = "杭州",
            gcj02Lat = 30.2715,
            gcj02Lng = 120.1635,
        )

        // Same city with and without "市" suffix
        val matched = resolveChatGpsForCity("杭州市", validHangzhou)
        assertNotNull(matched)
        assertEquals(30.2715, matched!!.first, 1e-6)
        assertEquals(120.1635, matched.second, 1e-6)

        // Cross-city must return null
        assertNull(resolveChatGpsForCity("上海市", validHangzhou))

        // Blank city or null location must return null
        assertNull(resolveChatGpsForCity("  ", validHangzhou))
        assertNull(resolveChatGpsForCity("杭州市", null))

        // Zero, NaN, Infinite, out-of-range coordinates must return null
        assertNull(resolveChatGpsForCity("杭州市", validHangzhou.copy(gcj02Lat = 0.0, gcj02Lng = 0.0)))
        assertNull(resolveChatGpsForCity("杭州市", validHangzhou.copy(gcj02Lat = Double.NaN)))
        assertNull(resolveChatGpsForCity("杭州市", validHangzhou.copy(gcj02Lng = Double.POSITIVE_INFINITY)))
        assertNull(resolveChatGpsForCity("杭州市", validHangzhou.copy(gcj02Lat = 91.0)))
        assertNull(resolveChatGpsForCity("杭州市", validHangzhou.copy(gcj02Lng = 181.0)))
    }

    @Test
    fun exifOrientationMapsExpectedRotationAndFlips() {
        assertEquals(0, exifRotationDegrees(ExifInterface.ORIENTATION_NORMAL))
        assertEquals(90, exifRotationDegrees(ExifInterface.ORIENTATION_ROTATE_90))
        assertEquals(180, exifRotationDegrees(ExifInterface.ORIENTATION_ROTATE_180))
        assertEquals(270, exifRotationDegrees(ExifInterface.ORIENTATION_ROTATE_270))
        assertEquals(0, exifRotationDegrees(ExifInterface.ORIENTATION_UNDEFINED))

        val flipH = resolveExifTransform(ExifInterface.ORIENTATION_FLIP_HORIZONTAL)
        assertEquals(0, flipH.rotationDegrees)
        assertTrue(flipH.flipHorizontal)
        assertFalse(flipH.flipVertical)

        val transpose = resolveExifTransform(ExifInterface.ORIENTATION_TRANSPOSE)
        assertEquals(90, transpose.rotationDegrees)
        assertTrue(transpose.flipHorizontal)
        assertFalse(transpose.flipVertical)

        val transverse = resolveExifTransform(ExifInterface.ORIENTATION_TRANSVERSE)
        assertEquals(270, transverse.rotationDegrees)
        assertTrue(transverse.flipHorizontal)
        assertFalse(transverse.flipVertical)
    }

    @Test
    fun purgeStaleCameraTempFilesDeletesOnlyGpCamJpgFiles() {
        val tempDir = Files.createTempDirectory("gp_cam_test").toFile()
        try {
            val stale1 = File(tempDir, "gp_cam_111.jpg").apply { writeText("a") }
            val stale2 = File(tempDir, "gp_cam_222.jpg").apply { writeText("b") }
            val keepPng = File(tempDir, "gp_cam_333.png").apply { writeText("c") }
            val keepOther = File(tempDir, "other_photo.jpg").apply { writeText("d") }

            val deletedCount = purgeStaleCameraTempFiles(tempDir)
            assertEquals(2, deletedCount)
            assertFalse(stale1.exists())
            assertFalse(stale2.exists())
            assertTrue(keepPng.exists())
            assertTrue(keepOther.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun sseChatClientNeverDropsRapidFramesUnderSlowCollector() = runBlocking {
        val totalFrames = 150
        val serverSocket = ServerSocket(0)
        val executor = Executors.newSingleThreadExecutor()
        try {
            executor.submit {
                serverSocket.accept().use { socket ->
                    // Drain HTTP request headers until blank line
                    val reader = socket.getInputStream().bufferedReader()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    // Consume small multipart body if Content-Length provided
                    val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                    writer.write("HTTP/1.1 200 OK\r\n")
                    writer.write("Content-Type: text/event-stream; charset=utf-8\r\n")
                    writer.write("Cache-Control: no-cache\r\n")
                    writer.write("Connection: close\r\n")
                    writer.write("\r\n")
                    for (i in 1..totalFrames) {
                        writer.write("event: text_delta\n")
                        writer.write("data: {\"delta\":\"chunk_$i\"}\n\n")
                    }
                    writer.flush()
                }
            }

            val baseUrl = "http://127.0.0.1:${serverSocket.localPort}"
            val client = SseChatClient(
                okHttpClient = OkHttpClient(),
                baseUrlProvider = { baseUrl },
            )

            val received = mutableListOf<String>()
            client.streamChat(
                deviceId = "test-device",
                message = "hi",
                city = "杭州市",
            ).collect { event ->
                assertEquals("text_delta", event.event)
                received.add(event.data)
                // Intentionally slow collector to force backpressure past default buffer (64)
                delay(5)
            }

            assertEquals(totalFrames, received.size)
            for (i in 1..totalFrames) {
                assertEquals("{\"delta\":\"chunk_$i\"}", received[i - 1])
            }
        } finally {
            serverSocket.close()
            executor.shutdownNow()
        }
    }
}
