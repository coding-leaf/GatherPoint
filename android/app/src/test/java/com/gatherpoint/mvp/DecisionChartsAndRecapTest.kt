package com.gatherpoint.mvp

import androidx.exifinterface.media.ExifInterface
import com.gatherpoint.mvp.core.database.PartyFootprintEntity
import com.gatherpoint.mvp.core.network.CategoryGroup
import com.gatherpoint.mvp.core.network.FootprintRecapRequest
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.network.MemberCommute
import com.gatherpoint.mvp.core.network.PoiDetail
import com.gatherpoint.mvp.core.network.RecapStyle
import com.gatherpoint.mvp.core.network.RecommendationPlan
import com.gatherpoint.mvp.core.network.ScoreBreakdown
import com.gatherpoint.mvp.core.network.SessionPhotoItem
import com.gatherpoint.mvp.core.network.TravelMode
import com.gatherpoint.mvp.core.ui.buildCommuteFairnessStats
import com.gatherpoint.mvp.core.ui.buildScoreBreakdownSummary
import com.gatherpoint.mvp.core.ui.computeTargetPhotoScale
import com.gatherpoint.mvp.core.ui.exifOrientationToDegrees
import com.gatherpoint.mvp.feature.footprint.buildFootprintExplorationSummary
import com.gatherpoint.mvp.feature.footprint.buildLocalFootprintRecap
import com.gatherpoint.mvp.feature.footprint.isSharedCloudPhotoUri
import com.gatherpoint.mvp.feature.footprint.mergeSyncedPhotoUris
import com.gatherpoint.mvp.feature.footprint.resolveFootprintPhotoUrl
import com.gatherpoint.mvp.feature.footprint.selectLocalPhotosForSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DecisionChartsAndRecapTest {

    @Test
    fun scoreBreakdownReconcilesUnknownCostMinus15Penalty() {
        val incompleteCostPlan = samplePlan(
            matchScore = 67,
            costCompleteFlag = false,
            breakdown = ScoreBreakdown(
                fairnessScore = 30,
                budgetScore = 20,
                preferenceScore = 16,
                qualityScore = 12,
                bonusScore = 4,
            ),
        )
        val summary = buildScoreBreakdownSummary(incompleteCostPlan)
        assertEquals(82, summary.rawSum)
        assertEquals(15, summary.unknownCostPenalty)
        assertEquals(67, summary.finalScore)
        assertEquals(listOf(35, 25, 20, 15, 5), summary.segments.map { it.maxScore })

        val completeCostPlan = samplePlan(
            matchScore = 82,
            costCompleteFlag = true,
            breakdown = incompleteCostPlan.scoreBreakdown,
        )
        val completeSummary = buildScoreBreakdownSummary(completeCostPlan)
        assertEquals(0, completeSummary.unknownCostPenalty)
        assertEquals(82, completeSummary.finalScore)
    }

    @Test
    fun commuteFairnessStatsHandlesMultiSingleZeroAndEmptySafely() {
        val emptyStats = buildCommuteFairnessStats(emptyList())
        assertTrue(emptyStats.ordered.isEmpty())
        assertEquals(0, emptyStats.maxMinutes)
        assertEquals(0, emptyStats.spreadMinutes)

        val zeroStats = buildCommuteFairnessStats(
            listOf(
                MemberCommute("p1", "阿明", "原地", TravelMode.WALKING, 0, 50),
            ),
        )
        assertEquals(1, zeroStats.ordered.size)
        assertEquals(0, zeroStats.maxMinutes)
        assertEquals(0, zeroStats.spreadMinutes)

        val multiStats = buildCommuteFairnessStats(
            listOf(
                MemberCommute("p1", "小李", "武林广场", TravelMode.WALKING, 15, 1000),
                MemberCommute("p2", "小王", "滨江", TravelMode.TRANSIT, 45, 13000),
                MemberCommute("p3", "阿明", "城西", TravelMode.DRIVING, 30, 8200),
            ),
        )
        assertEquals(listOf("小王", "阿明", "小李"), multiStats.ordered.map { it.nickname })
        assertEquals(15, multiStats.minMinutes)
        assertEquals(45, multiStats.maxMinutes)
        assertEquals(30.0, multiStats.avgMinutes, 0.01)
        assertEquals(30, multiStats.spreadMinutes)
    }

    @Test
    fun explorationSummaryAggregatesIncrementalHubsCitiesAndAttendances() {
        val footprints = listOf(
            sampleFootprint("f1", "杭州市", "湖滨商圈", """["阿明","小王","小李"]"""),
            sampleFootprint("f2", "杭州市", "湖滨商圈", """["阿明","小王"]"""),
            sampleFootprint("f3", "杭州市", "滨江宝龙", """["阿明","小王","小李","小周"]"""),
            sampleFootprint("f4", "上海市", "静安寺", """[]""", """["阿明","老陈"]"""),
        )
        val summary = buildFootprintExplorationSummary(footprints)
        assertEquals(2, summary.cityCount)
        assertEquals(3, summary.hubCount)
        assertEquals(3 + 2 + 4 + 2, summary.totalAttendances)
        assertEquals("商圈熟客", summary.badgeTitle)
    }

    @Test
    fun localFootprintRecapCoversAllThreeStylesAndExifScaleHelpersWork() {
        val base = FootprintRecapRequest(
            title = "周五小聚",
            city = "杭州市",
            hubName = "湖滨商圈",
            diningName = "潮汕牛肉锅",
            afterName = "桌游社",
            participantNames = listOf("阿明", "小王", "小李"),
            actualCostPerPerson = 118.0,
            ratingLevel = "RECOMMEND",
            summaryNote = "吊龙很鲜",
        )
        val groupText = buildLocalFootprintRecap(base.copy(style = RecapStyle.GROUP_CHAT, ratingLevel = "RECOMMEND"))
        val momentsText = buildLocalFootprintRecap(base.copy(style = RecapStyle.MOMENTS, ratingLevel = "NORMAL"))
        val reviewText = buildLocalFootprintRecap(base.copy(style = RecapStyle.REVIEW, ratingLevel = "AVOID"))

        assertTrue(groupText.contains("潮汕牛肉锅") && groupText.contains("118") && groupText.contains("值得二刷"))
        assertTrue(momentsText.contains("杭州市") && momentsText.contains("桌游社") && momentsText.contains("中规中矩"))
        assertTrue(reviewText.contains("探店记录") && reviewText.contains("吊龙很鲜") && reviewText.contains("踩雷"))

        assertEquals(90f, exifOrientationToDegrees(ExifInterface.ORIENTATION_ROTATE_90))
        assertEquals(180f, exifOrientationToDegrees(ExifInterface.ORIENTATION_ROTATE_180))
        assertEquals(270f, exifOrientationToDegrees(ExifInterface.ORIENTATION_ROTATE_270))
        assertEquals(0f, exifOrientationToDegrees(ExifInterface.ORIENTATION_NORMAL))

        assertEquals(1440 to 1080, computeTargetPhotoScale(4000, 3000, 1440))
        assertEquals(800 to 600, computeTargetPhotoScale(800, 600, 1440))
        assertEquals(0 to 0, computeTargetPhotoScale(0, 100, 1440))
    }

    @Test
    fun sharedCloudPhotoUrlResolutionCapAndDtoDecodeWorkAcrossIpChanges() {
        val rawJson = """
            {
              "photo_id": "ph_1234567890abcdef1234",
              "url": "/api/v1/public/photos/AbCdEfGhIjKlMnOpQrStUvWxYz0123456789_-",
              "mime_type": "image/jpeg",
              "size_bytes": 182400,
              "caption": "天街火锅干杯",
              "created_at": "2026-12-26T12:00:00+08:00"
            }
        """.trimIndent()
        val decoded = GatherPointJson.decodeFromString<SessionPhotoItem>(rawJson)
        assertEquals("ph_1234567890abcdef1234", decoded.photoId)
        assertTrue(isSharedCloudPhotoUri(decoded.url))
        assertFalse(isSharedCloudPhotoUri("file:///data/user/0/app/files/footprint_photos/a.jpg"))

        // Switching server IP/domain dynamically resolves the same relative path without dead links
        assertEquals(
            "https://47.99.10.20/api/v1/public/photos/AbCdEfGhIjKlMnOpQrStUvWxYz0123456789_-",
            resolveFootprintPhotoUrl(decoded.url, "https://47.99.10.20/"),
        )
        assertEquals(
            "http://10.0.2.2:8000/api/v1/public/photos/AbCdEfGhIjKlMnOpQrStUvWxYz0123456789_-",
            resolveFootprintPhotoUrl(decoded.url, "http://10.0.2.2:8000"),
        )
        assertEquals(
            "file:///sandbox/a.jpg",
            resolveFootprintPhotoUrl("file:///sandbox/a.jpg", "https://47.99.10.20/"),
        )

        // Cap enforcement: already synced cloud URI excluded, max 6 total including remoteExistingCount=4 -> only 2 slots left
        val current = listOf(
            decoded.url,
            "file:///sandbox/1.jpg",
            "file:///sandbox/2.jpg",
            "file:///sandbox/3.jpg",
            "file:///sandbox/1.jpg", // duplicate local URI
        )
        val pending = selectLocalPhotosForSync(currentUris = current, remoteExistingCount = 4)
        assertEquals(listOf("file:///sandbox/1.jpg", "file:///sandbox/2.jpg"), pending)

        val merged = mergeSyncedPhotoUris(
            currentUris = current,
            uploadedMap = mapOf("file:///sandbox/1.jpg" to "/api/v1/public/photos/NewToken11111111111111111111111111111111"),
        )
        assertEquals(
            listOf(
                decoded.url,
                "/api/v1/public/photos/NewToken11111111111111111111111111111111",
                "file:///sandbox/2.jpg",
                "file:///sandbox/3.jpg",
            ),
            merged,
        )
    }

    private fun samplePlan(
        matchScore: Int,
        costCompleteFlag: Boolean,
        breakdown: ScoreBreakdown,
    ) = RecommendationPlan(
        planId = "plan_1",
        sessionId = "sess_1",
        rankOrder = 1,
        hubId = "hub_1",
        hubName = "湖滨商圈",
        hubGcj02Lat = 30.256,
        hubGcj02Lng = 120.163,
        diningPoi = PoiDetail(
            poiId = "poi_1",
            name = "潮汕牛肉锅",
            typecode = "050100",
            categoryGroup = CategoryGroup.DINING,
            gcj02Lat = 30.256,
            gcj02Lng = 120.163,
            address = "湖滨银泰",
            costDisplay = if (costCompleteFlag) "人均 ¥110" else "人均待定",
            opentimeDisplay = "11:00-22:00",
            amapNavUri = "https://uri.amap.com/marker?position=120.163,30.256",
        ),
        totalCostDisplay = if (costCompleteFlag) "约 ¥110/人" else "人均待定",
        costCompleteFlag = costCompleteFlag,
        matchScore = matchScore,
        scoreBreakdown = breakdown,
        diningSwapRemaining = 2,
        afterSwapRemaining = 0,
    )

    private fun sampleFootprint(
        id: String,
        city: String,
        hub: String,
        attendedJson: String,
        participantsJson: String = attendedJson,
    ) = PartyFootprintEntity(
        footprintId = id,
        sessionId = "s_$id",
        title = "聚会$id",
        city = city,
        visitedAt = "2026-12-26T18:30:00+08:00",
        hubName = hub,
        diningPoiId = "poi_$id",
        diningPoiName = "店$id",
        diningGcj02Lat = 30.25,
        diningGcj02Lng = 120.16,
        planSummaryJson = "{}",
        participantsJson = participantsJson,
        attendedMembersJson = attendedJson,
        photoUrisJson = "[]",
        createdAt = "2026-12-26T22:00:00+08:00",
    )
}
