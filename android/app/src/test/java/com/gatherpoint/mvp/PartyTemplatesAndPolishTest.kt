package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.network.CheckinItem
import com.gatherpoint.mvp.core.network.CheckinStatus
import com.gatherpoint.mvp.core.network.SessionMode
import com.gatherpoint.mvp.core.network.TimeSlot
import com.gatherpoint.mvp.feature.party.MIN_PARTICIPANTS_FOR_PLANNING
import com.gatherpoint.mvp.feature.party.PARTY_QUICK_TEMPLATES
import com.gatherpoint.mvp.feature.party.buildWeChatInviteCopy
import com.gatherpoint.mvp.feature.party.canStartPlanGeneration
import com.gatherpoint.mvp.feature.party.resolveSyncedCheckinStatus
import com.gatherpoint.mvp.feature.party.startPlanButtonLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PartyTemplatesAndPolishTest {

    @Test
    fun partyQuickTemplatesAreCompleteAndValid() {
        assertEquals(4, PARTY_QUICK_TEMPLATES.size)
        val ids = PARTY_QUICK_TEMPLATES.map { it.id }.toSet()
        assertEquals("Template ids must be unique", 4, ids.size)

        PARTY_QUICK_TEMPLATES.forEach { tpl ->
            assertTrue(tpl.id.isNotBlank())
            assertTrue(tpl.badge.isNotBlank())
            assertTrue(tpl.title.isNotBlank())
            assertTrue(tpl.subtitle.isNotBlank())
            assertTrue(tpl.presetTimeIndex in 0..2)
        }

        val byTitle = PARTY_QUICK_TEMPLATES.associateBy { it.title }
        assertEquals(TimeSlot.DINNER, byTitle["周五下班小聚"]?.timeSlot)
        assertEquals(SessionMode.COMBO, byTitle["周五下班小聚"]?.mode)

        assertEquals(TimeSlot.AFTERNOON_TEA, byTitle["周末室内桌游局"]?.timeSlot)
        assertEquals(SessionMode.COMBO, byTitle["周末室内桌游局"]?.mode)

        assertEquals(TimeSlot.DINNER, byTitle["老友平价聚餐"]?.timeSlot)
        assertEquals(SessionMode.DINING_ONLY, byTitle["老友平价聚餐"]?.mode)

        assertEquals(TimeSlot.LATE_NIGHT, byTitle["深夜宵夜小酌"]?.timeSlot)
        assertEquals(SessionMode.DINING_ONLY, byTitle["深夜宵夜小酌"]?.mode)
    }

    @Test
    fun buildWeChatInviteCopyIncludesKeyFieldsWithoutJargon() {
        val url = "https://example.com/j/abc123"
        val copy = buildWeChatInviteCopy(
            title = "周五下班小聚",
            city = "杭州市",
            formattedTime = "12月25日 周五 18:30",
            joinedCount = 2,
            joinUrl = url,
        )

        assertTrue(copy.contains("周五下班小聚"))
        assertTrue(copy.contains("杭州市"))
        assertTrue(copy.contains("12月25日 周五 18:30"))
        assertTrue(copy.contains("2 人"))
        assertTrue(copy.contains("10 秒填好就行"))
        assertTrue(copy.contains(url))

        val lower = copy.lowercase()
        listOf("api", "http://", "h5", "session", "token", "uuid", "json", "webhook", "免装填表", "室内续摊").forEach { jargon ->
            assertFalse("Copy must not contain engineering or PRD jargon '$jargon'", lower.contains(jargon))
        }

        val emptyCopy = buildWeChatInviteCopy(
            title = " ",
            city = "",
            formattedTime = "",
            joinedCount = 0,
            joinUrl = url,
        )
        assertTrue(emptyCopy.contains("朋友小聚"))
        assertTrue(emptyCopy.contains("0 人"))
        assertTrue(emptyCopy.contains(url))
    }

    @Test
    fun canStartPlanGenerationAndButtonLabelRespectMinimumThree() {
        assertEquals(3, MIN_PARTICIPANTS_FOR_PLANNING)
        assertFalse(canStartPlanGeneration(0))
        assertFalse(canStartPlanGeneration(1))
        assertFalse(canStartPlanGeneration(2))
        assertTrue(canStartPlanGeneration(3))
        assertTrue(canStartPlanGeneration(5))
        assertTrue(canStartPlanGeneration(8))

        assertEquals(
            "还差 3 位同伴才能算公平方案（当前 0/3）",
            startPlanButtonLabel(activeCount = 0, isGenerating = false),
        )
        assertEquals(
            "还差 2 位同伴才能算公平方案（当前 1/3）",
            startPlanButtonLabel(activeCount = 1, isGenerating = false),
        )
        assertEquals(
            "还差 1 位同伴才能算公平方案（当前 2/3）",
            startPlanButtonLabel(activeCount = 2, isGenerating = false),
        )
        assertEquals(
            "开始算公平方案（3人）",
            startPlanButtonLabel(activeCount = 3, isGenerating = false),
        )
        assertEquals(
            "开始算公平方案（5人）",
            startPlanButtonLabel(activeCount = 5, isGenerating = false),
        )
        assertEquals(
            "正在计算公平方案…",
            startPlanButtonLabel(activeCount = 3, isGenerating = true),
        )
    }

    @Test
    fun resolveSyncedCheckinStatusSyncsMatchingNicknameAndPreservesFallback() {
        val checkins = listOf(
            CheckinItem(
                nickname = "小明",
                status = CheckinStatus.ARRIVED,
                updatedAt = "2026-12-25T18:10:00+08:00",
            ),
            CheckinItem(
                nickname = "团长",
                status = CheckinStatus.NOT_STARTED,
                updatedAt = "2026-12-25T17:50:00+08:00",
            ),
            CheckinItem(
                nickname = " 团长 ",
                status = CheckinStatus.ON_THE_WAY,
                updatedAt = "2026-12-25T18:05:00+08:00",
            ),
        )

        assertEquals(
            CheckinStatus.ON_THE_WAY,
            resolveSyncedCheckinStatus(
                checkins = checkins,
                preferredNickname = "团长",
                fallback = CheckinStatus.NOT_STARTED,
            ),
        )

        // Older entry placed after newer entry still loses by timestamp
        val outOfOrder = listOf(
            CheckinItem(
                nickname = "团长",
                status = CheckinStatus.ARRIVING_SOON,
                updatedAt = "2026-12-25T18:20:00+08:00",
            ),
            CheckinItem(
                nickname = "团长",
                status = CheckinStatus.ON_THE_WAY,
                updatedAt = "2026-12-25T18:05:00+08:00",
            ),
        )
        assertEquals(
            CheckinStatus.ARRIVING_SOON,
            resolveSyncedCheckinStatus(
                checkins = outOfOrder,
                preferredNickname = "团长",
                fallback = CheckinStatus.NOT_STARTED,
            ),
        )

        // Unmatched nickname or blank nickname keeps fallback
        assertEquals(
            CheckinStatus.NOT_STARTED,
            resolveSyncedCheckinStatus(
                checkins = checkins,
                preferredNickname = "小红",
                fallback = CheckinStatus.NOT_STARTED,
            ),
        )
        assertEquals(
            CheckinStatus.ARRIVING_SOON,
            resolveSyncedCheckinStatus(
                checkins = checkins,
                preferredNickname = "  ",
                fallback = CheckinStatus.ARRIVING_SOON,
            ),
        )
    }
}
