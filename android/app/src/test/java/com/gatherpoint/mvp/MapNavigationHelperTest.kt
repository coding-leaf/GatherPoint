package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.ui.MapNavigationPlan
import com.gatherpoint.mvp.core.ui.SupportedMapApp
import com.gatherpoint.mvp.core.ui.buildFallbackWebNavUrl
import com.gatherpoint.mvp.core.ui.buildNativeMapNavTargets
import com.gatherpoint.mvp.core.ui.resolveMapNavigationPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

class MapNavigationHelperTest {

    @Test
    fun buildNativeMapNavTargetsProducesExactGcj02UrisWithEncodedChineseName() {
        val name = "潮汕牛肉锅（湖滨店）"
        val encoded = URLEncoder.encode(name, StandardCharsets.UTF_8.name())
        val lat = 30.2554
        val lng = 120.1628

        val targets = buildNativeMapNavTargets(name, lat, lng)
        assertEquals(3, targets.size)

        val amap = targets.first { it.app == SupportedMapApp.AMAP }
        assertEquals("com.autonavi.minimap", amap.packageName)
        assertEquals(
            "androidamap://route/plan/?sourceApplication=GatherPoint&dlat=$lat&dlon=$lng&dname=$encoded&dev=0&t=0",
            amap.uriString,
        )

        val baidu = targets.first { it.app == SupportedMapApp.BAIDU }
        assertEquals("com.baidu.BaiduMap", baidu.packageName)
        assertEquals(
            "baidumap://map/direction?destination=name:$encoded|latlng:$lat,$lng&coord_type=gcj02&mode=driving&src=andr.gatherpoint.mvp",
            baidu.uriString,
        )

        val tencent = targets.first { it.app == SupportedMapApp.TENCENT }
        assertEquals("com.tencent.map", tencent.packageName)
        assertEquals(
            "qqmap://map/routeplan?type=drive&to=$encoded&tocoord=$lat,$lng&referer=GatherPoint",
            tencent.uriString,
        )

        // Blank name falls back cleanly to "目的地"
        val defaultEncoded = URLEncoder.encode("目的地", StandardCharsets.UTF_8.name())
        val blankTargets = buildNativeMapNavTargets("   ", lat, lng)
        assertTrue(blankTargets[0].uriString.contains("dname=$defaultEncoded"))
    }

    @Test
    fun resolvePlanPrefersInstalledNativeMapsEvenWhenHttpsNavUriProvided() {
        val httpsNav = "https://uri.amap.com/navigation?to=120.1628,30.2554,%E6%B9%96%E6%BB%A8&dev=1"

        // All 3 installed
        val allThree = resolveMapNavigationPlan(
            installedPackages = setOf(
                SupportedMapApp.AMAP.packageName,
                SupportedMapApp.BAIDU.packageName,
                SupportedMapApp.TENCENT.packageName,
            ),
            navUri = httpsNav,
            name = "湖滨银泰",
            lat = 30.2554,
            lng = 120.1628,
        )
        assertTrue(allThree is MapNavigationPlan.NativeChooser)
        assertEquals(
            listOf(SupportedMapApp.AMAP, SupportedMapApp.BAIDU, SupportedMapApp.TENCENT),
            (allThree as MapNavigationPlan.NativeChooser).targets.map { it.app },
        )

        // 2 installed
        val twoMaps = resolveMapNavigationPlan(
            installedPackages = setOf(
                SupportedMapApp.BAIDU.packageName,
                SupportedMapApp.TENCENT.packageName,
                "com.unrelated.browser",
            ),
            navUri = httpsNav,
            name = "湖滨银泰",
            lat = 30.2554,
            lng = 120.1628,
        )
        assertTrue(twoMaps is MapNavigationPlan.NativeChooser)
        assertEquals(
            listOf(SupportedMapApp.BAIDU, SupportedMapApp.TENCENT),
            (twoMaps as MapNavigationPlan.NativeChooser).targets.map { it.app },
        )

        // 1 installed
        val singleMap = resolveMapNavigationPlan(
            installedPackages = setOf(SupportedMapApp.AMAP.packageName),
            navUri = httpsNav,
            name = "湖滨银泰",
            lat = 30.2554,
            lng = 120.1628,
        )
        assertTrue(singleMap is MapNavigationPlan.NativeChooser)
        assertEquals(
            listOf(SupportedMapApp.AMAP),
            (singleMap as MapNavigationPlan.NativeChooser).targets.map { it.app },
        )
    }

    @Test
    fun resolvePlanFallsBackToWebOnlyWhenNoNativeMapsInstalledAndNormalizesDevZero() {
        val httpsDevOne = "https://uri.amap.com/navigation?to=120.1628,30.2554,Test&dev=1&mode=car"
        val webPlan = resolveMapNavigationPlan(
            installedPackages = setOf("com.android.chrome"),
            navUri = httpsDevOne,
            name = "湖滨银泰",
            lat = 30.2554,
            lng = 120.1628,
        )
        assertTrue(webPlan is MapNavigationPlan.WebFallback)
        val url = (webPlan as MapNavigationPlan.WebFallback).url
        assertTrue(url.contains("dev=0"))
        assertFalse(url.contains("dev=1"))

        // Generated Amap web marker when no https navUri is supplied
        val generatedFallback = buildFallbackWebNavUrl(
            navUri = "androidamap://navi?lat=30.2554&lon=120.1628&dev=1",
            name = "西湖",
            lat = 30.2554,
            lng = 120.1628,
        )
        assertEquals(
            "https://uri.amap.com/marker?position=120.1628,30.2554&name=${URLEncoder.encode("西湖", "UTF-8")}&coordinate=gaode&callnative=1",
            generatedFallback,
        )

        // When coords are missing but androidamap:// navUri exists, normalizes dev=0
        assertEquals(
            "androidamap://navi?lat=30.2554&lon=120.1628&dev=0",
            buildFallbackWebNavUrl(
                navUri = "androidamap://navi?lat=30.2554&lon=120.1628&dev=1",
                name = "西湖",
                lat = null,
                lng = null,
            ),
        )
        assertEquals(
            "androidamap://navi?lat=30.2554&lon=120.1628&dev=0",
            buildFallbackWebNavUrl(
                navUri = "androidamap://navi?lat=30.2554&lon=120.1628",
                name = "西湖",
                lat = 0.0,
                lng = 0.0,
            ),
        )
    }

    @Test
    fun rejectsZeroNaNInfinityAndOutOfRangeCoordsCleanly() {
        assertTrue(buildNativeMapNavTargets("店", 0.0, 0.0).isEmpty())
        assertTrue(buildNativeMapNavTargets("店", Double.NaN, 120.1).isEmpty())
        assertTrue(buildNativeMapNavTargets("店", 30.2, Double.POSITIVE_INFINITY).isEmpty())
        assertTrue(buildNativeMapNavTargets("店", 91.0, 120.1).isEmpty())
        assertTrue(buildNativeMapNavTargets("店", 30.2, -181.0).isEmpty())

        assertNull(buildFallbackWebNavUrl(null, "店", 0.0, 0.0))
        assertNull(buildFallbackWebNavUrl("   ", "店", Double.NaN, Double.NEGATIVE_INFINITY))

        val unavailable = resolveMapNavigationPlan(
            installedPackages = setOf(SupportedMapApp.AMAP.packageName),
            navUri = null,
            name = "店",
            lat = 0.0,
            lng = 0.0,
        )
        assertEquals(MapNavigationPlan.Unavailable, unavailable)
    }
}
