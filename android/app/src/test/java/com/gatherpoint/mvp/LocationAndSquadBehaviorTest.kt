package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.location.CoordinateTransform
import com.gatherpoint.mvp.core.location.LocationHelper
import com.gatherpoint.mvp.core.network.HardAvoidTag
import com.gatherpoint.mvp.core.network.ParticipantSource
import com.gatherpoint.mvp.core.network.TravelMode
import com.gatherpoint.mvp.feature.footprint.SquadMemberProfile
import com.gatherpoint.mvp.feature.footprint.buildSquadBatchParticipants
import com.gatherpoint.mvp.feature.footprint.decodeSquadMembers
import com.gatherpoint.mvp.feature.footprint.encodeSquadMembers
import com.gatherpoint.mvp.feature.footprint.isValidCoordinatePair
import com.gatherpoint.mvp.feature.footprint.resolveSquadSessionCity
import com.gatherpoint.mvp.feature.footprint.validateSquadMemberDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt

class LocationAndSquadBehaviorTest {

    private companion object {
        const val HANGZHOU_LAT = 30.2741
        const val HANGZHOU_LNG = 120.1551
        const val EPS = 1e-6
    }

    @Test
    fun beijingSquadRoundTripPreservesRealCoordinatesAndCity() {
        val beijingMembers = listOf(
            SquadMemberProfile(
                nickname = "小北",
                originName = "天安门",
                originLat = 39.908722,
                originLng = 116.397499,
                originCity = "北京市",
                travelMode = "TRANSIT",
                budgetMax = 150,
                hardAvoids = listOf("NO_SPICY"),
                isActive = true,
            ),
            SquadMemberProfile(
                nickname = "阿望",
                originName = "望京SOHO",
                originLat = 39.996682,
                originLng = 116.480982,
                originCity = "北京市",
                travelMode = "TAXI",
                budgetMax = 200,
                hardAvoids = listOf("NO_SEAFOOD", "NO_ALCOHOL"),
                isActive = true,
            ),
        )

        val encoded = encodeSquadMembers(beijingMembers)
        val decoded = decodeSquadMembers(encoded)
        assertEquals(2, decoded.size)

        val resolvedCity = resolveSquadSessionCity(decoded, fallbackCity = "杭州市")
        assertEquals("北京市", resolvedCity)

        val result = buildSquadBatchParticipants(decoded)
        assertTrue("Expected success for valid Beijing squad: ${result.exceptionOrNull()}", result.isSuccess)
        val payload = result.getOrThrow()
        assertEquals(2, payload.size)

        assertEquals("小北", payload[0].nickname)
        assertEquals("天安门", payload[0].originName)
        assertEquals(39.908722, payload[0].originGcj02Lat, EPS)
        assertEquals(116.397499, payload[0].originGcj02Lng, EPS)
        assertNotEquals(HANGZHOU_LAT, payload[0].originGcj02Lat, 0.1)
        assertNotEquals(HANGZHOU_LNG, payload[0].originGcj02Lng, 0.1)
        assertEquals(TravelMode.TRANSIT, payload[0].travelMode)
        assertEquals(listOf(HardAvoidTag.NO_SPICY), payload[0].hardAvoidTags)
        assertEquals(ParticipantSource.MANUAL, payload[0].source)

        assertEquals("阿望", payload[1].nickname)
        assertEquals("望京SOHO", payload[1].originName)
        assertEquals(39.996682, payload[1].originGcj02Lat, EPS)
        assertEquals(116.480982, payload[1].originGcj02Lng, EPS)
        assertNotEquals(HANGZHOU_LAT, payload[1].originGcj02Lat, 0.1)
        assertNotEquals(HANGZHOU_LNG, payload[1].originGcj02Lng, 0.1)
        assertEquals(TravelMode.TAXI, payload[1].travelMode)
        assertEquals(listOf(HardAvoidTag.NO_SEAFOOD, HardAvoidTag.NO_ALCOHOL), payload[1].hardAvoidTags)
    }

    @Test
    fun shanghaiSquadRoundTripExcludesInactiveMembersAndResolvesCity() {
        val members = listOf(
            SquadMemberProfile(
                nickname = "陆陆",
                originName = "人民广场",
                originLat = 31.230416,
                originLng = 121.473701,
                originCity = "上海市",
                travelMode = "TRANSIT",
                budgetMax = 140,
                isActive = true,
            ),
            SquadMemberProfile(
                nickname = "浦东君",
                originName = "陆家嘴",
                originLat = 31.239703,
                originLng = 121.499763,
                originCity = "上海市",
                travelMode = "DRIVING",
                budgetMax = 180,
                isActive = true,
            ),
            SquadMemberProfile(
                nickname = "缺席同学",
                originName = "老数据缺坐标",
                originLat = null,
                originLng = null,
                originCity = "北京市",
                isActive = false,
            ),
        )

        val decoded = decodeSquadMembers(encodeSquadMembers(members))
        assertEquals("上海市", resolveSquadSessionCity(decoded, fallbackCity = "杭州市"))

        val result = buildSquadBatchParticipants(decoded)
        assertTrue(
            "Inactive member without coords should not block active valid members",
            result.isSuccess,
        )
        val payload = result.getOrThrow()
        assertEquals(2, payload.size)
        assertEquals(31.230416, payload[0].originGcj02Lat, EPS)
        assertEquals(121.473701, payload[0].originGcj02Lng, EPS)
        assertEquals(31.239703, payload[1].originGcj02Lat, EPS)
        assertEquals(121.499763, payload[1].originGcj02Lng, EPS)
        payload.forEach { p ->
            assertNotEquals(HANGZHOU_LAT, p.originGcj02Lat, 0.1)
            assertNotEquals(HANGZHOU_LNG, p.originGcj02Lng, 0.1)
        }
    }

    @Test
    fun resolveSquadSessionCityUsesMajorityActiveCityThenFallback() {
        val mixed = listOf(
            SquadMemberProfile(
                nickname = "A",
                originName = "静安寺",
                originLat = 31.2235,
                originLng = 121.4455,
                originCity = "上海市",
                isActive = true,
            ),
            SquadMemberProfile(
                nickname = "B",
                originName = "徐家汇",
                originLat = 31.1956,
                originLng = 121.4375,
                originCity = "上海市",
                isActive = true,
            ),
            SquadMemberProfile(
                nickname = "C",
                originName = "国贸",
                originLat = 39.9089,
                originLng = 116.4614,
                originCity = "北京市",
                isActive = true,
            ),
            SquadMemberProfile(
                nickname = "D",
                originName = "三里屯",
                originLat = 39.9369,
                originLng = 116.4544,
                originCity = "北京市",
                isActive = false,
            ),
            SquadMemberProfile(
                nickname = "E",
                originName = "五道口",
                originLat = 39.9927,
                originLng = 116.3382,
                originCity = "北京市",
                isActive = false,
            ),
        )
        assertEquals("上海市", resolveSquadSessionCity(mixed, fallbackCity = "杭州市"))

        val noCity = listOf(
            SquadMemberProfile(
                nickname = "无城市",
                originName = "春熙路",
                originLat = 30.6574,
                originLng = 104.0658,
                originCity = null,
                isActive = true,
            ),
        )
        assertEquals("成都市", resolveSquadSessionCity(noCity, fallbackCity = "成都市"))
    }

    @Test
    fun coordinateValidationAndDraftGuardRejectMissingOrFakeCoords() {
        assertFalse(isValidCoordinatePair(null, null))
        assertFalse(isValidCoordinatePair(39.9, null))
        assertFalse(isValidCoordinatePair(null, 116.4))
        assertFalse(isValidCoordinatePair(0.0, 0.0))
        assertFalse(isValidCoordinatePair(Double.NaN, 116.4))
        assertFalse(isValidCoordinatePair(39.9, Double.POSITIVE_INFINITY))
        assertFalse(isValidCoordinatePair(95.0, 116.4))
        assertFalse(isValidCoordinatePair(39.9, -181.0))
        assertTrue(isValidCoordinatePair(39.9087, 116.3975))

        assertNotNull(validateSquadMemberDraft("", "天安门", 39.9087, 116.3975))
        assertEquals(
            "请先通过搜索地标或地图选点确认出发地位置",
            validateSquadMemberDraft("小王", "", 39.9087, 116.3975),
        )
        assertEquals(
            "请先通过搜索地标或地图选点确认出发地位置",
            validateSquadMemberDraft("小王", "望京", null, null),
        )
        assertEquals(
            "请先通过搜索地标或地图选点确认出发地位置",
            validateSquadMemberDraft("小王", "望京", 0.0, 0.0),
        )
        assertNull(validateSquadMemberDraft("小王", "望京SOHO", 39.9967, 116.4810))
    }

    @Test
    fun legacyJsonWithoutCoordinatesFailsInsteadOfInjectingHangzhouCoords() {
        val legacyMemberJson = """
            [{"nickname":"老王","origin_name":"国贸","travel_mode":"TRANSIT","budget_max":120,"is_active":true}]
        """.trimIndent()
        val decoded = decodeSquadMembers(legacyMemberJson)
        assertEquals(1, decoded.size)
        assertNull(decoded[0].originLat)
        assertNull(decoded[0].originLng)

        val result = buildSquadBatchParticipants(decoded)
        assertTrue("Legacy member without coords must fail", result.isFailure)
        val errMsg = result.exceptionOrNull()?.message.orEmpty()
        assertTrue("Error message should mention offending member: $errMsg", errMsg.contains("老王"))
        assertTrue("Error message should explain missing coords: $errMsg", errMsg.contains("缺少真实坐标"))

        val legacyStringListJson = """["张三","李四"]"""
        val decodedNames = decodeSquadMembers(legacyStringListJson)
        assertEquals(2, decodedNames.size)
        decodedNames.forEach { member ->
            assertNull(member.originLat)
            assertNull(member.originLng)
        }
        assertTrue(buildSquadBatchParticipants(decodedNames).isFailure)
    }

    @Test
    fun permissionDeniedFallbackDoesNotFabricateCoordinates() {
        listOf("北京市", "上海市").forEach { city ->
            val fallback = LocationHelper.resolvePermissionDeniedFallback(city)
            assertFalse("Fallback must not claim real location for $city", fallback.isFromRealLocation)
            assertNull("Fallback lat must be null for $city", fallback.gcj02Lat)
            assertNull("Fallback lng must be null for $city", fallback.gcj02Lng)
            assertEquals(city, fallback.detectedCity)
            assertNotNull("Fallback reason must be present for $city", fallback.fallbackReason)
            assertTrue(
                "Fallback reason must not be blank for $city",
                fallback.fallbackReason.orEmpty().isNotBlank(),
            )
            assertTrue(
                "Fallback reason should guide manual selection: ${fallback.fallbackReason}",
                fallback.fallbackReason.orEmpty().let { msg ->
                    msg.contains("选") || msg.contains("搜") || msg.contains("手动")
                },
            )
        }
    }

    @Test
    fun wgs84ToGcj02AppliesOffsetInChinaAndLeavesOverseasUnchanged() {
        val chinaCities = listOf(
            Triple("北京市", 39.908722, 116.397499),
            Triple("上海市", 31.230416, 121.473701),
            Triple("杭州市", 30.274085, 120.155070),
        )
        chinaCities.forEach { (city, wgsLat, wgsLng) ->
            assertFalse("$city must be inside China", CoordinateTransform.isOutOfChina(wgsLat, wgsLng))
            val (gcjLat, gcjLng) = CoordinateTransform.wgs84ToGcj02(wgsLat, wgsLng)
            val dLat = gcjLat - wgsLat
            val dLng = gcjLng - wgsLng
            val approxMeters = approxDistanceMeters(wgsLat, wgsLng, gcjLat, gcjLng)

            assertTrue("$city GCJ-02 lat offset too small or absurd: $dLat", abs(dLat) in 0.0005..0.005)
            assertTrue("$city GCJ-02 lng offset too small or absurd: $dLng", abs(dLng) in 0.002..0.01)
            assertTrue("$city shift meters out of Mars offset band: $approxMeters", approxMeters in 100.0..1000.0)
        }

        val overseas = listOf(
            Triple("New York", 40.7128, -74.0060),
            Triple("Tokyo", 35.6762, 139.6503),
        )
        overseas.forEach { (label, lat, lng) ->
            assertTrue("$label must be outside China", CoordinateTransform.isOutOfChina(lat, lng))
            val (outLat, outLng) = CoordinateTransform.wgs84ToGcj02(lat, lng)
            assertEquals("$label lat must stay unchanged", lat, outLat, 0.0)
            assertEquals("$label lng must stay unchanged", lng, outLng, 0.0)
        }
    }

    @Test
    fun inferNearestSupportedCityMapsBeijingShanghaiHangzhouAndRejectsOverseas() {
        val (bjLat, bjLng) = CoordinateTransform.wgs84ToGcj02(39.908722, 116.397499)
        val (shLat, shLng) = CoordinateTransform.wgs84ToGcj02(31.230416, 121.473701)
        val (hzLat, hzLng) = CoordinateTransform.wgs84ToGcj02(30.274085, 120.155070)

        assertEquals("北京市", LocationHelper.inferNearestSupportedCity(bjLat, bjLng))
        assertEquals("上海市", LocationHelper.inferNearestSupportedCity(shLat, shLng))
        assertEquals("杭州市", LocationHelper.inferNearestSupportedCity(hzLat, hzLng))

        val (bjCenterLat, bjCenterLng) = LocationHelper.cityCenterGcj02("北京市")
        assertEquals("北京市", LocationHelper.inferNearestSupportedCity(bjCenterLat, bjCenterLng))
        assertNotEquals(HANGZHOU_LAT, bjCenterLat, 1.0)
        assertNotEquals(HANGZHOU_LNG, bjCenterLng, 1.0)

        assertNull(LocationHelper.inferNearestSupportedCity(40.7128, -74.0060))
    }

    private fun approxDistanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val meanLatRad = Math.toRadians((lat1 + lat2) / 2.0)
        val dy = (lat2 - lat1) * 111_320.0
        val dx = (lng2 - lng1) * 111_320.0 * cos(meanLatRad)
        return sqrt(dx * dx + dy * dy)
    }
}
