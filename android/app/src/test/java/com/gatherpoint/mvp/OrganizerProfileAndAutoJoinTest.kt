package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.HardAvoidTag
import com.gatherpoint.mvp.core.network.ParticipantItem
import com.gatherpoint.mvp.core.network.ParticipantSource
import com.gatherpoint.mvp.core.network.PreferCategory
import com.gatherpoint.mvp.core.network.TravelMode
import com.gatherpoint.mvp.core.ui.DEFAULT_ORGANIZER_NICKNAME
import com.gatherpoint.mvp.core.ui.OrganizerProfile
import com.gatherpoint.mvp.core.ui.SavedQuickPlace
import com.gatherpoint.mvp.core.ui.buildOrganizerUpsertRequest
import com.gatherpoint.mvp.core.ui.decodeOrganizerProfile
import com.gatherpoint.mvp.core.ui.encodeOrganizerProfile
import com.gatherpoint.mvp.core.ui.isOrganizerInParticipants
import com.gatherpoint.mvp.core.ui.resolveOrganizerOriginForCity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrganizerProfileAndAutoJoinTest {

    @Test
    fun profileDefaultsAndJsonRoundTrip() {
        val defaultProfile = OrganizerProfile()
        assertEquals("团长", DEFAULT_ORGANIZER_NICKNAME)
        assertEquals("团长", defaultProfile.nickname)
        assertEquals(TravelMode.TRANSIT, defaultProfile.travelMode)
        assertEquals(150, defaultProfile.budgetMax)
        assertTrue(defaultProfile.hardAvoidTags.isEmpty())
        assertTrue(defaultProfile.preferCategories.isEmpty())

        assertEquals(defaultProfile, decodeOrganizerProfile(null))
        assertEquals(defaultProfile, decodeOrganizerProfile("   "))
        assertEquals(defaultProfile, decodeOrganizerProfile("{broken-json"))

        val custom = OrganizerProfile(
            nickname = "  阿林  ",
            originName = "凤起路地铁站",
            originAddress = "拱墅区凤起路",
            originCity = "杭州市",
            originGcj02Lat = 30.2591,
            originGcj02Lng = 120.1636,
            travelMode = TravelMode.TAXI,
            budgetMax = 9999,
            hardAvoidTags = listOf(HardAvoidTag.NO_SPICY, HardAvoidTag.NO_SPICY),
            preferCategories = listOf(PreferCategory.HOTPOT, PreferCategory.BOARD_GAME, PreferCategory.HOTPOT),
        )
        val decoded = decodeOrganizerProfile(encodeOrganizerProfile(custom))
        assertEquals("阿林", decoded.nickname)
        assertEquals("凤起路地铁站", decoded.originName)
        assertEquals("杭州市", decoded.originCity)
        assertEquals(TravelMode.TAXI, decoded.travelMode)
        assertEquals(5000, decoded.budgetMax)
        assertEquals(listOf(HardAvoidTag.NO_SPICY), decoded.hardAvoidTags)
        assertEquals(listOf(PreferCategory.HOTPOT, PreferCategory.BOARD_GAME), decoded.preferCategories)

        val blankNickname = decodeOrganizerProfile("""{"nickname":"   ","budgetMax":2}""")
        assertEquals("团长", blankNickname.nickname)
        assertEquals(10, blankNickname.budgetMax)
    }

    @Test
    fun resolveOriginPriorityGpsOverProfileOverPinnedQuickPlaces() {
        val gps = GeoCandidate(
            poiId = null,
            name = "西湖文化广场",
            address = "拱墅区",
            district = "杭州",
            gcj02Lat = 30.2785,
            gcj02Lng = 120.1632,
        )
        val profile = OrganizerProfile(
            nickname = "阿林",
            originName = "凤起路",
            originAddress = "凤起路站",
            originCity = "杭州市",
            originGcj02Lat = 30.2591,
            originGcj02Lng = 120.1636,
        )
        val pinned = listOf(
            SavedQuickPlace(
                slotId = "home",
                label = "家",
                name = "城西银泰",
                address = "丰潭路",
                city = "杭州",
                gcj02Lat = 30.2990,
                gcj02Lng = 120.1095,
            ),
        )

        // Priority 1: GPS matching targetCity (even without 市 suffix)
        val fromGps = resolveOrganizerOriginForCity("杭州市", gps, profile, pinned)
        assertNotNull(fromGps)
        assertEquals("西湖文化广场", fromGps!!.name)
        assertEquals("杭州市", fromGps.district)

        // Priority 2: Profile when GPS is null
        val fromProfile = resolveOrganizerOriginForCity("杭州", null, profile, pinned)
        assertNotNull(fromProfile)
        assertEquals("凤起路", fromProfile!!.name)
        assertEquals("杭州市", fromProfile.district)

        // Priority 3: Pinned quick place when GPS & profile don't match city
        val shanghaiProfile = profile.copy(originCity = "上海市")
        val fromPinned = resolveOrganizerOriginForCity("杭州市", null, shanghaiProfile, pinned)
        assertNotNull(fromPinned)
        assertEquals("城西银泰", fromPinned!!.name)
        assertEquals("杭州市", fromPinned.district)
    }

    @Test
    fun resolveOriginStrictlyIsolatesCrossCityAndRejectsInvalidCoords() {
        val hangzhouGps = GeoCandidate(
            poiId = null,
            name = "武林广场",
            address = "杭州市",
            district = "杭州市",
            gcj02Lat = 30.2715,
            gcj02Lng = 120.1635,
        )
        val hangzhouProfile = OrganizerProfile(
            nickname = "阿林",
            originName = "凤起路",
            originCity = "杭州市",
            originGcj02Lat = 30.2591,
            originGcj02Lng = 120.1636,
        )
        val hangzhouPinned = listOf(
            SavedQuickPlace(
                slotId = "home",
                label = "家",
                name = "城西银泰",
                address = "杭州",
                city = "杭州市",
                gcj02Lat = 30.2990,
                gcj02Lng = 120.1095,
            ),
        )

        // Cross-city request must return null — never fall back to another city or city center
        assertNull(resolveOrganizerOriginForCity("上海市", hangzhouGps, hangzhouProfile, hangzhouPinned))

        // Blank target city must return null
        assertNull(resolveOrganizerOriginForCity("  ", hangzhouGps, hangzhouProfile, hangzhouPinned))

        // Zero / NaN / Infinite coords must be rejected and fall through to next valid source
        val zeroGps = hangzhouGps.copy(gcj02Lat = 0.0, gcj02Lng = 0.0)
        val nanProfile = hangzhouProfile.copy(originGcj02Lat = Double.NaN)
        val infPinned = listOf(hangzhouPinned.first().copy(gcj02Lng = Double.POSITIVE_INFINITY))
        assertNull(resolveOrganizerOriginForCity("杭州市", zeroGps, nanProfile, infPinned))

        // Valid pinned fallback survives invalid GPS & profile
        val partialZeroGps = hangzhouGps.copy(gcj02Lat = 0.0)
        val resolved = resolveOrganizerOriginForCity("杭州市", partialZeroGps, nanProfile, hangzhouPinned)
        assertNotNull(resolved)
        assertEquals("城西银泰", resolved!!.name)
    }

    @Test
    fun buildOrganizerUpsertRequestClampsBudgetAndFallsBackBlankNickname() {
        val origin = GeoCandidate(
            poiId = null,
            name = "  湖滨银泰  ",
            address = "上城区",
            district = "杭州市",
            gcj02Lat = 30.2554,
            gcj02Lng = 120.1628,
        )

        val lowReq = buildOrganizerUpsertRequest(
            profile = OrganizerProfile(
                nickname = "   ",
                travelMode = TravelMode.WALKING,
                budgetMax = 0,
                hardAvoidTags = listOf(HardAvoidTag.NO_ALCOHOL, HardAvoidTag.NO_ALCOHOL),
                preferCategories = listOf(PreferCategory.BBQ, PreferCategory.BBQ),
            ),
            origin = origin,
        )
        assertEquals("团长", lowReq.nickname)
        assertEquals("湖滨银泰", lowReq.originName)
        assertEquals(30.2554, lowReq.originGcj02Lat, 1e-6)
        assertEquals(120.1628, lowReq.originGcj02Lng, 1e-6)
        assertEquals(TravelMode.WALKING, lowReq.travelMode)
        assertEquals(10, lowReq.budgetMax)
        assertEquals(listOf(HardAvoidTag.NO_ALCOHOL), lowReq.hardAvoidTags)
        assertEquals(listOf(PreferCategory.BBQ), lowReq.preferCategories)
        assertTrue(lowReq.isActive)
        assertEquals(ParticipantSource.MANUAL, lowReq.source)

        val highReq = buildOrganizerUpsertRequest(
            profile = OrganizerProfile(nickname = " 小陈 ", budgetMax = 8888),
            origin = origin,
        )
        assertEquals("小陈", highReq.nickname)
        assertEquals(5000, highReq.budgetMax)
    }

    @Test
    fun isOrganizerInParticipantsMatchesTrimmedCaseInsensitively() {
        val participants = listOf(
            sampleParticipant(id = "p1", nickname = "  Alice  "),
            sampleParticipant(id = "p2", nickname = "团长"),
        )

        assertTrue(isOrganizerInParticipants(participants, "alice"))
        assertTrue(isOrganizerInParticipants(participants, " 团长 "))
        assertFalse(isOrganizerInParticipants(participants, "Bob"))
        assertFalse(isOrganizerInParticipants(participants, "  "))
        assertFalse(isOrganizerInParticipants(participants, null))
        assertFalse(isOrganizerInParticipants(emptyList(), "团长"))
    }

    private fun sampleParticipant(id: String, nickname: String) = ParticipantItem(
        id = id,
        sessionId = "s1",
        nickname = nickname,
        originName = "武林广场",
        originGcj02Lat = 30.2715,
        originGcj02Lng = 120.1635,
        travelMode = TravelMode.TRANSIT,
        budgetMax = 150,
        source = ParticipantSource.MANUAL,
        createdAt = "2026-12-30T10:00:00+08:00",
        updatedAt = "2026-12-30T10:00:00+08:00",
    )
}
