package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.network.MenuAnalyzeMode
import com.gatherpoint.mvp.core.ui.createTempCameraFile
import com.gatherpoint.mvp.core.ui.purgeTempFile
import com.gatherpoint.mvp.core.ui.readAndPurgeTempFile
import com.gatherpoint.mvp.core.ui.resolveDefaultMenuMode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.nio.file.Files

class EphemeralCameraBehaviorTest {

    @Test
    fun readAndPurgeTempFileReturnsBytesAndDeletesFileOnSuccess() {
        val tempDir = Files.createTempDirectory("gp_cam_test_").toFile()
        try {
            val tempFile = createTempCameraFile(tempDir)
            val expectedBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 4, 0xFF.toByte(), 0xD9.toByte())
            tempFile.writeBytes(expectedBytes)
            assertTrue("Temp file should exist before reading", tempFile.exists())

            val actualBytes = readAndPurgeTempFile(tempFile) { it.readBytes() }

            assertArrayEquals(expectedBytes, actualBytes)
            assertFalse("Temp file must be deleted after successful read", tempFile.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun readAndPurgeTempFileDeletesFileWhenReaderThrowsIOException() {
        val tempDir = Files.createTempDirectory("gp_cam_test_err_").toFile()
        try {
            val tempFile = createTempCameraFile(tempDir)
            tempFile.writeBytes(byteArrayOf(10, 20, 30))
            assertTrue("Temp file should exist before failing read", tempFile.exists())

            var caught: IOException? = null
            try {
                readAndPurgeTempFile(tempFile) {
                    throw IOException("Simulated decode failure")
                }
            } catch (e: IOException) {
                caught = e
            }

            assertTrue("Expected IOException to propagate", caught != null)
            assertEquals("Simulated decode failure", caught?.message)
            assertFalse("Temp file must be deleted even when reader throws", tempFile.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun resolveDefaultMenuModeFollowsActiveSessionPresence() {
        assertEquals(MenuAnalyzeMode.SOLO, resolveDefaultMenuMode(hasActiveSession = false))
        assertEquals(MenuAnalyzeMode.SESSION, resolveDefaultMenuMode(hasActiveSession = true))
    }

    @Test
    fun createTempCameraFileProducesUniqueJpgPathsAndPurgeIsIdempotent() {
        val tempDir = Files.createTempDirectory("gp_cam_test_uniq_").toFile()
        val nestedDir = tempDir.resolve("nested_cache")
        try {
            val first = createTempCameraFile(nestedDir)
            val second = createTempCameraFile(nestedDir)

            assertTrue("Missing cache dir should be created", nestedDir.exists())
            assertTrue(first.name.startsWith("gp_cam_") && first.name.endsWith(".jpg"))
            assertTrue(second.name.startsWith("gp_cam_") && second.name.endsWith(".jpg"))
            assertNotEquals(first.name, second.name)

            // Safe on null and non-existent files
            purgeTempFile(null)
            purgeTempFile(first)
            assertFalse(first.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
