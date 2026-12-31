package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.network.HardAvoidTag
import com.gatherpoint.mvp.core.network.TimeSlot
import com.gatherpoint.mvp.core.network.TravelMode
import com.gatherpoint.mvp.feature.party.LobbyCtaVisualState
import com.gatherpoint.mvp.feature.party.computePartyProgress
import com.gatherpoint.mvp.feature.party.formatFriendlyPartyTime
import com.gatherpoint.mvp.feature.party.hardAvoidLabel
import com.gatherpoint.mvp.feature.party.resolveLobbyCtaVisualState
import com.gatherpoint.mvp.feature.party.statusLabel
import com.gatherpoint.mvp.feature.party.timeSlotLabel
import com.gatherpoint.mvp.feature.party.travelModeLabel
import org.junit.Assert.assertEquals
import org.junit.Test

class PartyLobbyUiStateTest {

    @Test
    fun resolveLobbyCtaVisualStateCoversIdleCountsAndGenerating() {
        assertEquals(
            LobbyCtaVisualState.GUIDE_WAIT,
            resolveLobbyCtaVisualState(activeCount = 0, isGenerating = false),
        )
        assertEquals(
            LobbyCtaVisualState.GUIDE_WAIT,
            resolveLobbyCtaVisualState(activeCount = 1, isGenerating = false),
        )
        assertEquals(
            LobbyCtaVisualState.GUIDE_WAIT,
            resolveLobbyCtaVisualState(activeCount = 2, isGenerating = false),
        )
        assertEquals(
            LobbyCtaVisualState.READY_HERO,
            resolveLobbyCtaVisualState(activeCount = 3, isGenerating = false),
        )
        assertEquals(
            LobbyCtaVisualState.READY_HERO,
            resolveLobbyCtaVisualState(activeCount = 5, isGenerating = false),
        )

        listOf(0, 1, 2, 3, 5).forEach { count ->
            assertEquals(
                "Generating must take precedence for activeCount=$count",
                LobbyCtaVisualState.GENERATING,
                resolveLobbyCtaVisualState(activeCount = count, isGenerating = true),
            )
        }
    }

    @Test
    fun migratedPartyHelperLabelsRemainConsistent() {
        assertEquals("征集中", statusLabel("COLLECTING"))
        assertEquals("待确定", statusLabel("GENERATED"))
        assertEquals("已确定", statusLabel("CONFIRMED"))
        assertEquals("已结束", statusLabel("COMPLETED"))
        assertEquals("进行中", statusLabel("UNKNOWN_STATUS"))

        assertEquals("午餐", timeSlotLabel(TimeSlot.LUNCH))
        assertEquals("下午茶", timeSlotLabel(TimeSlot.AFTERNOON_TEA))
        assertEquals("晚餐", timeSlotLabel(TimeSlot.DINNER))
        assertEquals("夜宵", timeSlotLabel(TimeSlot.LATE_NIGHT))

        assertEquals("地铁公交", travelModeLabel(TravelMode.TRANSIT))
        assertEquals("打车", travelModeLabel(TravelMode.TAXI))
        assertEquals("自驾", travelModeLabel(TravelMode.DRIVING))
        assertEquals("步行", travelModeLabel(TravelMode.WALKING))

        assertEquals("不吃辣", hardAvoidLabel(HardAvoidTag.NO_SPICY))
        assertEquals("不吃海鲜", hardAvoidLabel(HardAvoidTag.NO_SEAFOOD))
        assertEquals("清真", hardAvoidLabel(HardAvoidTag.HALAL))
        assertEquals("不吃牛羊", hardAvoidLabel(HardAvoidTag.NO_BEEF_LAMB))
        assertEquals("素食", hardAvoidLabel(HardAvoidTag.VEGETARIAN))
        assertEquals("不喝酒", hardAvoidLabel(HardAvoidTag.NO_ALCOHOL))
    }

    @Test
    fun computePartyProgressAndFormatFriendlyPartyTimeRegression() {
        val withExpected = computePartyProgress(
            activeCount = 2,
            totalCount = 2,
            expectedParticipants = 5,
        )
        assertEquals("参与名单（已入列 2 / 预计 5人）", withExpected.label)
        assertEquals(0.4f, withExpected.progress, 0.0001f)

        val clampedExpected = computePartyProgress(
            activeCount = 6,
            totalCount = 6,
            expectedParticipants = 4,
        )
        assertEquals("参与名单（已入列 6 / 预计 4人）", clampedExpected.label)
        assertEquals(1.0f, clampedExpected.progress, 0.0001f)

        val emptyUnbounded = computePartyProgress(
            activeCount = 0,
            totalCount = 0,
            expectedParticipants = null,
        )
        assertEquals("参与名单（0/0人）", emptyUnbounded.label)
        assertEquals(0.0f, emptyUnbounded.progress, 0.0001f)

        val partialUnbounded = computePartyProgress(
            activeCount = 3,
            totalCount = 4,
            expectedParticipants = null,
        )
        assertEquals("参与名单（3/4人）", partialUnbounded.label)
        assertEquals(0.75f, partialUnbounded.progress, 0.0001f)

        assertEquals("12月31日 周四 18:30", formatFriendlyPartyTime("2026-12-31T18:30:00+08:00"))
        assertEquals("5月1日 周五 12:05", formatFriendlyPartyTime("2026-05-01T12:05:00"))
        assertEquals("请选择聚会时间", formatFriendlyPartyTime(""))
        assertEquals("请选择聚会时间", formatFriendlyPartyTime("invalid"))
    }
}
