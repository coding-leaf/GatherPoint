package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.database.ConfirmedPlanSnapshotEntity
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.database.TravelBriefingCacheEntity
import com.gatherpoint.mvp.core.network.CacheMeta
import com.gatherpoint.mvp.core.network.CategoryGroup
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.network.HolidayInfo
import com.gatherpoint.mvp.core.network.PublicMemberCommute
import com.gatherpoint.mvp.core.network.PublicPoiCard
import com.gatherpoint.mvp.core.network.TravelBriefingResponse
import com.gatherpoint.mvp.core.network.TravelCurrentWeather
import com.gatherpoint.mvp.core.network.TravelMode
import com.gatherpoint.mvp.core.widget.GatherPointWidgetState
import com.gatherpoint.mvp.core.widget.buildWidgetAmapNavUrl
import com.gatherpoint.mvp.core.widget.buildWidgetSnapshotState
import com.gatherpoint.mvp.core.work.ShortcutRoute
import com.gatherpoint.mvp.core.work.ShortcutTargetTab
import com.gatherpoint.mvp.core.work.computeStaggeredDeparturePlan
import com.gatherpoint.mvp.core.work.formatClockLabel
import com.gatherpoint.mvp.core.work.formatSuggestedDepartClock
import com.gatherpoint.mvp.core.work.parseShortcutTarget
import com.gatherpoint.mvp.core.work.resolveActiveUpcomingParty
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime
import java.time.ZoneOffset

class StaggeredDepartureAndWidgetTest {

    private val shanghaiZone = ZoneOffset.ofHours(8)

    @Test
    fun staggeredDepartureSortsEarliestFirstAndComputesMyDynamicLead() {
        val commutes = listOf(
            PublicMemberCommute(
                nickname = "小李",
                travelMode = TravelMode.WALKING,
                durationMinutes = 12,
            ),
            PublicMemberCommute(
                nickname = "小王",
                travelMode = TravelMode.TRANSIT,
                durationMinutes = 45,
            ),
            PublicMemberCommute(
                nickname = "阿明",
                travelMode = TravelMode.DRIVING,
                durationMinutes = 25,
            ),
        )

        val plan = computeStaggeredDeparturePlan(
            targetTimeIso = "2026-12-26T18:30:00+08:00",
            commutes = commutes,
            myNickname = "阿明",
            title = "周五小聚",
            diningName = "潮汕牛肉锅",
            bufferMinutes = 10,
            zoneId = shanghaiZone,
        )

        assertNotNull(plan)
        plan!!
        assertEquals("18:30", plan.targetTimeLabel)
        assertEquals(listOf("小王", "阿明", "小李"), plan.items.map { it.nickname })
        assertEquals(listOf("17:35", "17:55", "18:08"), plan.items.map { it.departAtLabel })
        assertTrue(plan.items[0].isEarliest)
        assertFalse(plan.items[1].isEarliest)
        assertTrue(plan.items[1].isMe)
        assertEquals("阿明", plan.myDeparture?.nickname)
        assertEquals(35L, plan.mySuggestedLeadMinutes)
        assertTrue(plan.summaryCopyText.contains("17:35 前出发｜小王"))
        assertTrue(plan.summaryCopyText.contains("17:55 前出发｜阿明"))
    }

    @Test
    fun staggeredDepartureFallsBackToDefaultLeadWhenNicknameUnboundAndClampsLongCommute() {
        val commutes = listOf(
            PublicMemberCommute(
                nickname = "远途搭子",
                travelMode = TravelMode.TRANSIT,
                durationMinutes = 210,
            ),
        )
        val unbound = computeStaggeredDeparturePlan(
            targetTimeIso = "2026-12-26T19:00:00+08:00",
            commutes = commutes,
            myNickname = "团长",
            zoneId = shanghaiZone,
        )!!
        assertNull(unbound.myDeparture)
        assertEquals(35L, unbound.mySuggestedLeadMinutes)

        val clamped = computeStaggeredDeparturePlan(
            targetTimeIso = "2026-12-26T19:00:00+08:00",
            commutes = commutes,
            myNickname = "远途搭子",
            zoneId = shanghaiZone,
        )!!
        assertEquals(180L, clamped.mySuggestedLeadMinutes)
    }

    @Test
    fun resolveActiveUpcomingPartyExcludesCompletedAndExpiredSessions() {
        val now = OffsetDateTime.parse("2026-12-26T16:00:00+08:00").toInstant().toEpochMilli()
        val completed = sampleSession("s_done", "COMPLETED", "2026-12-26T18:30:00+08:00")
        val expired = sampleSession("s_old", "CONFIRMED", "2026-12-25T20:00:00+08:00")
        val soon = sampleSession("s_soon", "CONFIRMED", "2026-12-26T18:30:00+08:00", myNickname = "阿明")
        val later = sampleSession("s_later", "CONFIRMED", "2026-12-27T19:00:00+08:00")

        val snapshots = listOf(
            sampleSnapshot("s_done", "2026-12-26T18:30:00+08:00"),
            sampleSnapshot("s_old", "2026-12-25T20:00:00+08:00"),
            sampleSnapshot("s_soon", "2026-12-26T18:30:00+08:00"),
            sampleSnapshot("s_later", "2026-12-27T19:00:00+08:00"),
        )

        val active = resolveActiveUpcomingParty(
            sessions = listOf(completed, expired, later, soon),
            snapshots = snapshots,
            nowMillis = now,
        )
        assertNotNull(active)
        assertEquals("s_soon", active!!.session.sessionId)
    }

    @Test
    fun widgetSnapshotBuildsPartyEscortDailyTravelAndEmptyStatesWithAbsoluteTimesOnly() {
        val now = OffsetDateTime.parse("2026-12-26T16:00:00+08:00").toInstant().toEpochMilli()
        val session = sampleSession("s_live", "CONFIRMED", "2026-12-26T18:30:00+08:00", myNickname = "小王")
        val snapshot = sampleSnapshot("s_live", "2026-12-26T18:30:00+08:00")

        val partyState = buildWidgetSnapshotState(
            sessions = listOf(session),
            snapshots = listOf(snapshot),
            latestBriefing = null,
            nowMillis = now,
            zoneId = shanghaiZone,
        )
        assertTrue(partyState is GatherPointWidgetState.PartyEscort)
        val escort = partyState as GatherPointWidgetState.PartyEscort
        assertEquals("s_live", escort.sessionId)
        assertEquals("18:30", escort.targetClock)
        assertEquals("17:35", escort.suggestedDepartClock)
        assertTrue(escort.departHint.contains("小王"))
        assertFalse(escort.departHint.contains("还有"))
        assertNotNull(escort.navUrl)
        assertFalse("Widget nav URL must never leak dev=1", escort.navUrl!!.contains("dev=1"))
        assertTrue(escort.navUrl!!.startsWith("https://uri.amap.com/marker?"))

        // When no confirmed party exists, falls back to latest cached daily travel briefing
        val briefingPayload = TravelBriefingResponse(
            city = "杭州市",
            queryDate = "2026-12-26",
            holiday = HolidayInfo(
                date = "2026-12-26",
                weekdayLabel = "周六",
                badgeText = "周末正常休",
                isWorkday = false,
                isHoliday = true,
                isInLieu = false,
            ),
            current = TravelCurrentWeather(
                tempC = 14.6,
                text = "多云",
                precipMm = 0.0,
            ),
            actionHeadline = "20 分钟后转小雨 · 建议带伞",
            cache = CacheMeta(
                cacheHit = true,
                cacheBucket = "geohash5",
                cachedAt = "2026-12-26T15:20:00+08:00",
                ttlSecondsRemaining = 600,
                isStale = false,
            ),
        )
        val travelCache = TravelBriefingCacheEntity(
            cacheKey = "杭州市",
            payloadJson = GatherPointJson.encodeToString(briefingPayload),
            cachedAt = "2026-12-26T15:20:00+08:00",
            isStale = false,
        )
        val travelState = buildWidgetSnapshotState(
            sessions = emptyList(),
            snapshots = emptyList(),
            latestBriefing = travelCache,
            nowMillis = now,
            zoneId = shanghaiZone,
        )
        assertTrue(travelState is GatherPointWidgetState.DailyTravel)
        val daily = travelState as GatherPointWidgetState.DailyTravel
        assertEquals("杭州市", daily.city)
        assertEquals("15°", daily.tempText)
        assertEquals("20 分钟后转小雨 · 建议带伞", daily.headline)
        assertEquals("周末正常休", daily.holidayBadge)
        assertEquals("更新于 15:20", daily.cachedAtLabel)

        val emptyState = buildWidgetSnapshotState(
            sessions = emptyList(),
            snapshots = emptyList(),
            latestBriefing = null,
            nowMillis = now,
            zoneId = shanghaiZone,
        )
        assertEquals(GatherPointWidgetState.Empty, emptyState)
    }

    @Test
    fun parseShortcutTargetRoutesKnownTargetsAndIgnoresUnknown() {
        assertEquals(
            ShortcutRoute(ShortcutTargetTab.TRAVEL, null),
            parseShortcutTarget("travel", "ignored"),
        )
        assertEquals(
            ShortcutRoute(ShortcutTargetTab.PARTY, "sess_9"),
            parseShortcutTarget("PARTY", " sess_9 "),
        )
        assertEquals(
            ShortcutRoute(ShortcutTargetTab.MENU_SCANNER, null),
            parseShortcutTarget("menu_scanner", "   "),
        )
        assertNull(parseShortcutTarget("unknown", null))
        assertNull(parseShortcutTarget(null, null))
    }

    @Test
    fun staggeredDepartureHandlesInvalidTimestampsEmptyCommutesAndShortMinClamp() {
        assertNull(
            computeStaggeredDeparturePlan(
                targetTimeIso = "not-a-timestamp",
                commutes = emptyList(),
                myNickname = "阿明",
                zoneId = shanghaiZone,
            ),
        )
        assertNull(formatClockLabel("", shanghaiZone))
        assertNull(formatClockLabel("   ", shanghaiZone))
        assertNull(formatSuggestedDepartClock("invalid", 35L, shanghaiZone))

        // Empty or invalid commutes (duration <= 0 or blank nickname) fall back safely to 35m
        val fallback = computeStaggeredDeparturePlan(
            targetTimeIso = "2026-12-26T18:30:00+08:00",
            commutes = listOf(
                PublicMemberCommute(nickname = "   ", travelMode = TravelMode.WALKING, durationMinutes = 10),
                PublicMemberCommute(nickname = "零分", travelMode = TravelMode.WALKING, durationMinutes = 0),
                PublicMemberCommute(nickname = "负分", travelMode = TravelMode.TAXI, durationMinutes = -5),
            ),
            myNickname = "零分",
            title = "周五聚餐",
            diningName = "火锅",
            zoneId = shanghaiZone,
        )
        assertNotNull(fallback)
        fallback!!
        assertTrue(fallback.items.isEmpty())
        assertNull(fallback.myDeparture)
        assertEquals(35L, fallback.mySuggestedLeadMinutes)
        assertTrue(fallback.summaryCopyText.contains("17:55"))

        // Short commute + small buffer clamps to minimum 15 minutes
        val shortPlan = computeStaggeredDeparturePlan(
            targetTimeIso = "2026-12-26T18:30:00+08:00",
            commutes = listOf(
                PublicMemberCommute(nickname = "邻居", travelMode = TravelMode.WALKING, durationMinutes = 3),
            ),
            myNickname = "邻居",
            bufferMinutes = 5,
            zoneId = shanghaiZone,
        )!!
        assertEquals(15L, shortPlan.mySuggestedLeadMinutes)
    }

    @Test
    fun widgetNavUrlNormalizesDevZeroAndCorruptedCacheDegradesToEmpty() {
        // HTTPS URL with dev=1 is normalized strictly to dev=0
        val httpsUrl = buildWidgetAmapNavUrl(
            rawNavUri = "https://uri.amap.com/navigation?to=120.16,30.25&dev=1&mode=car",
            lat = 30.25,
            lng = 120.16,
            name = "牛肉锅",
        )
        assertNotNull(httpsUrl)
        assertFalse(httpsUrl!!.contains("dev=1"))
        assertTrue(httpsUrl.contains("dev=0"))

        // Null URI falls back to universal HTTPS marker URL using GCJ-02 coords
        val coordFallback = buildWidgetAmapNavUrl(
            rawNavUri = null,
            lat = 30.256,
            lng = 120.163,
            name = "潮汕牛肉锅",
        )
        assertNotNull(coordFallback)
        assertTrue(coordFallback!!.startsWith("https://uri.amap.com/marker?position=120.163,30.256"))

        // Non-http androidamap:// without coordinates appends dev=0 if missing
        val appFallback = buildWidgetAmapNavUrl(
            rawNavUri = "androidamap://viewMap?sourceApplication=gatherpoint&lat=30.25&lon=120.16",
            lat = null,
            lng = null,
            name = "潮汕牛肉锅",
        )
        assertEquals(
            "androidamap://viewMap?sourceApplication=gatherpoint&lat=30.25&lon=120.16&dev=0",
            appFallback,
        )

        // Recently started session (<12h ago) stays active; corrupted briefing JSON degrades cleanly to Empty
        val now = OffsetDateTime.parse("2026-12-26T20:00:00+08:00").toInstant().toEpochMilli()
        val recentSession = sampleSession("s_recent", "CONFIRMED", "2026-12-26T18:30:00+08:00")
        val recentSnapshot = sampleSnapshot("s_recent", "2026-12-26T18:30:00+08:00")
        val activeRecent = resolveActiveUpcomingParty(
            sessions = listOf(recentSession),
            snapshots = listOf(recentSnapshot),
            nowMillis = now,
        )
        assertNotNull(activeRecent)
        assertEquals("s_recent", activeRecent!!.session.sessionId)

        val corruptedCache = TravelBriefingCacheEntity(
            cacheKey = "杭州市",
            payloadJson = "{not-valid-json",
            cachedAt = "2026-12-26T15:20:00+08:00",
            isStale = false,
        )
        val degraded = buildWidgetSnapshotState(
            sessions = emptyList(),
            snapshots = emptyList(),
            latestBriefing = corruptedCache,
            nowMillis = now,
            zoneId = shanghaiZone,
        )
        assertEquals(GatherPointWidgetState.Empty, degraded)
    }

    private fun sampleSession(
        id: String,
        status: String,
        targetTime: String,
        myNickname: String? = null,
    ) = LocalSessionEntity(
        sessionId = id,
        shareCode = "CODE123456",
        joinUrl = "https://example.com/s/CODE123456",
        organizerToken = "tok_$id",
        title = "周末小聚",
        city = "杭州市",
        targetTime = targetTime,
        timeSlot = "DINNER",
        mode = "COMBO",
        status = status,
        lastOpenedAt = "2026-12-26T12:00:00+08:00",
        createdAt = "2026-12-26T11:00:00+08:00",
        updatedAt = "2026-12-26T12:00:00+08:00",
        myNickname = myNickname,
    )

    private fun sampleSnapshot(
        sessionId: String,
        targetTime: String,
    ): ConfirmedPlanSnapshotEntity {
        val dining = PublicPoiCard(
            poiId = "poi_1",
            name = "潮汕牛肉锅",
            categoryGroup = CategoryGroup.DINING,
            address = "湖滨银泰4楼",
            gcj02Lat = 30.256,
            gcj02Lng = 120.163,
            costDisplay = "人均 ¥110",
            opentimeDisplay = "11:00-22:00",
            amapNavUri = "androidamap://viewMap?sourceApplication=gatherpoint&lat=30.256&lon=120.163&dev=1",
        )
        val commutes = listOf(
            PublicMemberCommute(
                nickname = "小王",
                travelMode = TravelMode.TRANSIT,
                durationMinutes = 45,
            ),
        )
        return ConfirmedPlanSnapshotEntity(
            sessionId = sessionId,
            planId = "plan_1",
            title = "周末小聚",
            city = "杭州市",
            targetTime = targetTime,
            hubName = "湖滨商圈",
            hubGcj02Lat = 30.256,
            hubGcj02Lng = 120.163,
            weatherSummary = "多云 15°",
            weatherIsRainy = false,
            diningPoiJson = GatherPointJson.encodeToString(dining),
            afterPoiJson = null,
            sameMallComplex = false,
            walkSecondsBetween = null,
            totalCostEstimate = 110.0,
            costCompleteFlag = true,
            matchScore = 92.0,
            memberCommutesJson = GatherPointJson.encodeToString(commutes),
            explainReasonsJson = "[]",
            savedAt = "2026-12-26T12:30:00+08:00",
        )
    }
}
