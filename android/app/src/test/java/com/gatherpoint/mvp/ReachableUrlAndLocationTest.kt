package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.location.CoordinateTransform
import com.gatherpoint.mvp.core.location.LocationHelper
import com.gatherpoint.mvp.core.ui.NativeHelpers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReachableUrlAndLocationTest {

    @Test
    fun resolveReachableUrlRewritesLoopbackAndRelativePaths() {
        assertEquals(
            "http://10.0.2.2:8000/join/ABC123",
            NativeHelpers.resolveReachableUrl(
                rawUrl = "http://127.0.0.1:8000/join/ABC123",
                serverBaseUrl = "http://10.0.2.2:8000",
            ),
        )
        assertEquals(
            "http://192.168.1.50:8000/s/XYZ?from=app",
            NativeHelpers.resolveReachableUrl(
                rawUrl = "http://localhost:8000/s/XYZ?from=app",
                serverBaseUrl = "http://192.168.1.50:8000/",
            ),
        )
        assertEquals(
            "http://10.0.2.2:8000/join/REL99",
            NativeHelpers.resolveReachableUrl(
                rawUrl = "/join/REL99",
                serverBaseUrl = "http://10.0.2.2:8000",
            ),
        )
    }

    @Test
    fun resolveReachableUrlPreservesPublicAndLoopbackToLoopbackUrls() {
        assertEquals(
            "https://gp.example.com/s/PUB01",
            NativeHelpers.resolveReachableUrl(
                rawUrl = "https://gp.example.com/s/PUB01",
                serverBaseUrl = "http://10.0.2.2:8000",
            ),
        )
        assertEquals(
            "http://127.0.0.1:8000/join/LOCAL1",
            NativeHelpers.resolveReachableUrl(
                rawUrl = "http://127.0.0.1:8000/join/LOCAL1",
                serverBaseUrl = "http://127.0.0.1:8000",
            ),
        )
    }

    @Test
    fun ensureCitySuffixNormalizesCommonAdministrativeNames() {
        assertEquals("杭州市", LocationHelper.ensureCitySuffix("杭州"))
        assertEquals("杭州市", LocationHelper.ensureCitySuffix("杭州市"))
        assertEquals("福州市", LocationHelper.ensureCitySuffix("福州"))
        assertEquals("泉州市", LocationHelper.ensureCitySuffix("泉州"))
        assertEquals("阿坝州", LocationHelper.ensureCitySuffix("阿坝州"))
        assertEquals("延边朝鲜族自治州", LocationHelper.ensureCitySuffix("延边朝鲜族自治州"))
    }

    @Test
    fun coordinateChecksInterceptOutOfChinaAndCoverFujianCities() {
        // Default emulator Mountain View coordinate must be flagged as outside China
        assertTrue(CoordinateTransform.isOutOfChina(37.421998, -122.084))
        assertNull(LocationHelper.inferNearestSupportedCity(37.421998, -122.084))

        // Fujian major cities must resolve cleanly without falling back to Shanghai
        assertFalse(CoordinateTransform.isOutOfChina(26.0745, 119.2965))
        assertEquals("福州市", LocationHelper.inferNearestSupportedCity(26.0745, 119.2965))
        assertEquals("厦门市", LocationHelper.inferNearestSupportedCity(24.4798, 118.0894))
        assertEquals("泉州市", LocationHelper.inferNearestSupportedCity(24.8741, 118.6757))
    }
}
