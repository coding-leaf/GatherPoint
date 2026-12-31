package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.network.AiDegradationEventData
import com.gatherpoint.mvp.core.network.AiDoneEventData
import com.gatherpoint.mvp.core.network.AiMetaEventData
import com.gatherpoint.mvp.core.network.AiPoiCardsEventData
import com.gatherpoint.mvp.core.network.AiStepDoneEventData
import com.gatherpoint.mvp.core.network.AiStepStartEventData
import com.gatherpoint.mvp.core.network.AiStreamEvent
import com.gatherpoint.mvp.core.network.AiTextDeltaEventData
import com.gatherpoint.mvp.core.network.CategoryGroup
import com.gatherpoint.mvp.core.network.DegradationCode
import com.gatherpoint.mvp.core.network.ErrorCode
import com.gatherpoint.mvp.core.network.ErrorDetail
import com.gatherpoint.mvp.core.network.HardAvoidTag
import com.gatherpoint.mvp.core.network.PoiDetail
import com.gatherpoint.mvp.core.network.SseHttpException
import com.gatherpoint.mvp.core.network.TimeSlot
import com.gatherpoint.mvp.core.network.TravelMode
import com.gatherpoint.mvp.feature.assistant.ChatBubbleState
import com.gatherpoint.mvp.feature.assistant.applyAiStreamEventToBubble
import com.gatherpoint.mvp.feature.assistant.formatKitchenAvoidCategoryLabel
import com.gatherpoint.mvp.feature.assistant.friendlyErrorMessage
import com.gatherpoint.mvp.feature.assistant.hardAvoidLabel
import com.gatherpoint.mvp.feature.assistant.timeSlotLabel
import com.gatherpoint.mvp.feature.assistant.travelModeLabel
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class AssistantChatAndKitchenPolishTest {

    @Test
    fun formatKitchenAvoidCategoryLabelSeparatesAllergiesFromDietaryRestrictions() {
        val allergyCases = listOf(
            "花生过敏",
            "坚果",
            "乳糖不耐",
            "Peanut Allergy",
            "芒果过敏",
            "麸质不耐受",
            "蚕豆病",
        )
        allergyCases.forEach { label ->
            assertEquals(
                "Expected allergy label for '$label'",
                "过敏 · 严禁",
                formatKitchenAvoidCategoryLabel(label),
            )
        }

        val dietaryCases = listOf(
            "不吃辣",
            "清真",
            "素食",
            "不吃牛羊",
            "不喝酒",
            "不吃香菜",
            "不吃海鲜",
            "   ",
        )
        dietaryCases.forEach { label ->
            assertEquals(
                "Expected dietary restriction label for '$label'",
                "重点忌口 · 严禁",
                formatKitchenAvoidCategoryLabel(label),
            )
        }
    }

    @Test
    fun applyAiStreamEventToBubbleReducesStreamingLifecycleDeterministically() {
        val initial = ChatBubbleState(
            localId = "a_1",
            role = "assistant",
            content = "",
            hasImage = true,
            isStreaming = true,
            stepsExpanded = true,
            retryPrompt = "帮我查西湖附近晚饭",
            retryImageBytes = byteArrayOf(1, 2, 3),
        )

        // Meta & Unknown are no-ops on bubble state
        val afterMeta = applyAiStreamEventToBubble(
            initial,
            AiStreamEvent.Meta(
                AiMetaEventData(
                    threadId = "th_1",
                    model = "test-model",
                    createdAt = "2026-12-31T12:00:00+08:00",
                    hasImage = true,
                ),
            ),
        )
        assertEquals(initial, afterMeta)
        assertEquals(initial, applyAiStreamEventToBubble(initial, AiStreamEvent.Unknown("ping", "{}")))

        // StepStart adds running step
        val afterStart = applyAiStreamEventToBubble(
            afterMeta,
            AiStreamEvent.StepStart(
                AiStepStartEventData(
                    stepId = "s_1",
                    toolName = "search_poi",
                    label = "正在检索周边口碑店",
                ),
            ),
        )
        assertEquals(1, afterStart.steps.size)
        assertEquals(1, afterStart.stepCount)
        assertEquals("running", afterStart.steps.first().status)

        // StepDone updates the existing step in place with duration & summary
        val afterStepDone = applyAiStreamEventToBubble(
            afterStart,
            AiStreamEvent.StepDone(
                AiStepDoneEventData(
                    stepId = "s_1",
                    toolName = "search_poi",
                    label = "已检索周边口碑店",
                    status = "ok",
                    durationMs = 340,
                    summary = "命中 3 家高分馆子",
                ),
            ),
        )
        assertEquals(1, afterStepDone.steps.size)
        assertEquals("ok", afterStepDone.steps.first().status)
        assertEquals(340, afterStepDone.steps.first().durationMs)
        assertEquals("命中 3 家高分馆子", afterStepDone.steps.first().summary)

        // TextDelta accumulates across chunks
        val afterDelta1 = applyAiStreamEventToBubble(
            afterStepDone,
            AiStreamEvent.TextDelta(AiTextDeltaEventData("今晚推荐")),
        )
        val afterDelta2 = applyAiStreamEventToBubble(
            afterDelta1,
            AiStreamEvent.TextDelta(AiTextDeltaEventData("湖滨银泰杭帮菜。")),
        )
        assertEquals("今晚推荐湖滨银泰杭帮菜。", afterDelta2.content)

        // PoiCards attaches recommended venues
        val samplePoi = PoiDetail(
            poiId = "poi_101",
            name = "知味观·味庄",
            categoryGroup = CategoryGroup.DINING,
            typecode = "050100",
            gcj02Lat = 30.2512,
            gcj02Lng = 120.1567,
            address = "杨公堤 10-12 号",
            costDisplay = "¥128/人",
            opentimeDisplay = "11:00-21:00",
            amapNavUri = "amapuri://route/plan/?dlat=30.2512&dlon=120.1567",
        )
        val afterPoi = applyAiStreamEventToBubble(
            afterDelta2,
            AiStreamEvent.PoiCards(AiPoiCardsEventData(listOf(samplePoi))),
        )
        assertEquals(1, afterPoi.poiCards.size)
        assertEquals("poi_101", afterPoi.poiCards.first().poiId)

        // Degradation records fallback message (and falls back when message is blank)
        val afterDegrade = applyAiStreamEventToBubble(
            afterPoi,
            AiStreamEvent.Degradation(
                AiDegradationEventData(
                    code = DegradationCode.WEATHER_UNAVAILABLE_SKIPPED,
                    message = "天气接口繁忙，暂略降水提醒",
                ),
            ),
        )
        assertEquals("天气接口繁忙，暂略降水提醒", afterDegrade.degradationNote)

        val afterBlankDegrade = applyAiStreamEventToBubble(
            afterPoi,
            AiStreamEvent.Degradation(
                AiDegradationEventData(
                    code = DegradationCode.WEATHER_UNAVAILABLE_SKIPPED,
                    message = "",
                ),
            ),
        )
        assertEquals("部分实时信息暂不可用，已用现有结果整理", afterBlankDegrade.degradationNote)

        // Done stops streaming, collapses steps, keeps max stepCount, and releases ephemeral image bytes
        val afterDone = applyAiStreamEventToBubble(
            afterDegrade,
            AiStreamEvent.Done(
                AiDoneEventData(
                    threadId = "th_1",
                    stepCount = 2,
                    finishedAt = "2026-12-31T12:00:05+08:00",
                ),
            ),
        )
        assertFalse(afterDone.isStreaming)
        assertFalse(afterDone.stepsExpanded)
        assertEquals(2, afterDone.stepCount)
        assertNull(afterDone.retryImageBytes)

        // Error stops streaming and stores error text (with default fallback on blank)
        val afterError = applyAiStreamEventToBubble(
            afterDelta2,
            AiStreamEvent.Error(
                ErrorDetail(
                    code = ErrorCode.VALIDATION_ERROR,
                    message = "上游模型超时，请重试",
                    retryable = true,
                    requestId = "req_1",
                ),
            ),
        )
        assertFalse(afterError.isStreaming)
        assertEquals("上游模型超时，请重试", afterError.errorText)
        assertTrue(afterError.retryImageBytes != null)

        val afterBlankError = applyAiStreamEventToBubble(
            afterDelta2,
            AiStreamEvent.Error(
                ErrorDetail(
                    code = ErrorCode.VALIDATION_ERROR,
                    message = "",
                    retryable = true,
                    requestId = "req_2",
                ),
            ),
        )
        assertEquals("回答中断，请重试", afterBlankError.errorText)
    }

    @Test
    fun migratedAssistantChatHelpersPreserveExactLabelsAndErrorMessages() {
        assertEquals("不吃辣", hardAvoidLabel(HardAvoidTag.NO_SPICY))
        assertEquals("不吃海鲜", hardAvoidLabel(HardAvoidTag.NO_SEAFOOD))
        assertEquals("清真", hardAvoidLabel(HardAvoidTag.HALAL))
        assertEquals("不吃牛羊", hardAvoidLabel(HardAvoidTag.NO_BEEF_LAMB))
        assertEquals("素食", hardAvoidLabel(HardAvoidTag.VEGETARIAN))
        assertEquals("不喝酒", hardAvoidLabel(HardAvoidTag.NO_ALCOHOL))

        assertEquals("午饭", timeSlotLabel(TimeSlot.LUNCH))
        assertEquals("下午茶", timeSlotLabel(TimeSlot.AFTERNOON_TEA))
        assertEquals("晚饭", timeSlotLabel(TimeSlot.DINNER))
        assertEquals("宵夜", timeSlotLabel(TimeSlot.LATE_NIGHT))
        assertEquals("晚饭", timeSlotLabel(null))

        assertEquals("地铁公交", travelModeLabel(TravelMode.TRANSIT))
        assertEquals("打车", travelModeLabel(TravelMode.TAXI))
        assertEquals("自驾", travelModeLabel(TravelMode.DRIVING))
        assertEquals("步行", travelModeLabel(TravelMode.WALKING))

        assertEquals("提问太频繁，请稍后再试", friendlyErrorMessage(SseHttpException(429, "")))
        assertEquals("服务暂不可用，请稍后重试", friendlyErrorMessage(SseHttpException(503, "")))
        assertEquals("请求未成功，请重试", friendlyErrorMessage(SseHttpException(500, "")))

        val http404 = HttpException(
            Response.error<String>(404, "{}".toResponseBody("application/json".toMediaType())),
        )
        val http401 = HttpException(
            Response.error<String>(401, "{}".toResponseBody("application/json".toMediaType())),
        )
        assertEquals("未找到相关记录", friendlyErrorMessage(http404))
        assertEquals("当前聚会权限已过期，请重新打开", friendlyErrorMessage(http401))
        assertEquals("网络连接不稳，请检查网络后重试", friendlyErrorMessage(IOException("timeout")))
        assertEquals("自定义短错", friendlyErrorMessage(IllegalStateException("自定义短错")))
        assertEquals(
            "暂时无法完成操作，请重试",
            friendlyErrorMessage(RuntimeException("a".repeat(60))),
        )
        assertEquals(
            "兜底提示",
            friendlyErrorMessage(RuntimeException(""), fallback = "兜底提示"),
        )
    }
}
