package com.gatherpoint.mvp

import androidx.exifinterface.media.ExifInterface
import com.gatherpoint.mvp.core.network.AiStreamEvent
import com.gatherpoint.mvp.core.network.AssistantMessageItem
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.ParticipantItem
import com.gatherpoint.mvp.core.network.ParticipantSource
import com.gatherpoint.mvp.core.network.ParticipantUpsertRequest
import com.gatherpoint.mvp.core.network.ParsedSseEvent
import com.gatherpoint.mvp.core.network.SseChatClient
import com.gatherpoint.mvp.core.network.TravelMode
import com.gatherpoint.mvp.core.network.exifRotationDegrees
import com.gatherpoint.mvp.core.network.resolveExifTransform
import com.gatherpoint.mvp.core.ui.SupportedMapApp
import com.gatherpoint.mvp.core.ui.buildNativeMapNavTargets
import com.gatherpoint.mvp.core.ui.purgeStaleCameraTempFiles
import com.gatherpoint.mvp.feature.assistant.AssistantThreadRecord
import com.gatherpoint.mvp.feature.assistant.DraftUpdateMergeMode
import com.gatherpoint.mvp.feature.assistant.MAX_THREAD_HISTORY_ENTRIES
import com.gatherpoint.mvp.feature.assistant.MdBlock
import com.gatherpoint.mvp.feature.assistant.MdInline
import com.gatherpoint.mvp.feature.assistant.MdTableAlignment
import com.gatherpoint.mvp.feature.assistant.canNavigateCommuteCard
import com.gatherpoint.mvp.feature.assistant.decodeThreadHistoryIndex
import com.gatherpoint.mvp.feature.assistant.encodeThreadHistoryIndex
import com.gatherpoint.mvp.feature.assistant.formatCommuteCost
import com.gatherpoint.mvp.feature.assistant.formatCommuteDistance
import com.gatherpoint.mvp.feature.assistant.formatDraftMergeResultToast
import com.gatherpoint.mvp.feature.assistant.formatForecastShortDate
import com.gatherpoint.mvp.feature.assistant.parseAssistantMarkdown
import com.gatherpoint.mvp.feature.assistant.planDraftParticipantUpdate
import com.gatherpoint.mvp.feature.assistant.removeThreadFromIndex
import com.gatherpoint.mvp.feature.assistant.resolveChatGpsForCity
import com.gatherpoint.mvp.feature.assistant.upsertThreadHistoryIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedWriter
import java.io.File
import java.io.OutputStreamWriter
import java.net.ServerSocket
import java.nio.file.Files
import java.util.concurrent.Executors

class AssistantFlowAndImageTest {

    @Test
    fun threadHistoryIndexUpsertDedupOrderingCapRemoveAndRoundTrip() {
        var index = emptyList<AssistantThreadRecord>()

        // Insert 12 distinct records; cap must keep latest 10 in reverse insertion order
        for (i in 1..12) {
            index = upsertThreadHistoryIndex(
                existing = index,
                record = AssistantThreadRecord(
                    threadId = "t_$i",
                    title = "话题 $i",
                    city = "杭州市",
                    updatedAt = "2026-12-30T10:00:${i.toString().padStart(2, '0')}+08:00",
                ),
            )
        }
        assertEquals(MAX_THREAD_HISTORY_ENTRIES, index.size)
        assertEquals("t_12", index.first().threadId)
        assertEquals("t_3", index.last().threadId)

        // Updating an existing thread moves it to the front and preserves title if blank
        index = upsertThreadHistoryIndex(
            existing = index,
            record = AssistantThreadRecord(
                threadId = "t_5",
                title = "   ",
                city = "",
                updatedAt = "2026-12-30T11:00:00+08:00",
            ),
        )
        assertEquals(MAX_THREAD_HISTORY_ENTRIES, index.size)
        assertEquals("t_5", index.first().threadId)
        assertEquals("话题 5", index.first().title)
        assertEquals("杭州市", index.first().city)
        assertEquals(1, index.count { it.threadId == "t_5" })

        // JSON round-trip preserves exact order and fields
        val encoded = encodeThreadHistoryIndex(index)
        val decoded = decodeThreadHistoryIndex(encoded)
        assertEquals(index, decoded)

        // Remove drops target thread cleanly
        val afterRemove = removeThreadFromIndex(decoded, "t_5")
        assertEquals(MAX_THREAD_HISTORY_ENTRIES - 1, afterRemove.size)
        assertTrue(afterRemove.none { it.threadId == "t_5" })

        // Blank or corrupt JSON falls back cleanly
        assertTrue(decodeThreadHistoryIndex(null).isEmpty())
        assertTrue(decodeThreadHistoryIndex("   ").isEmpty())
        assertTrue(decodeThreadHistoryIndex("{not-json").isEmpty())
    }

    @Test
    fun resolveChatGpsForCityAcceptsSameCityAndRejectsCrossCityOrInvalidCoords() {
        val validHangzhou = GeoCandidate(
            poiId = null,
            name = "武林广场",
            address = "拱墅区",
            district = "杭州",
            gcj02Lat = 30.2715,
            gcj02Lng = 120.1635,
        )

        // Same city with and without "市" suffix
        val matched = resolveChatGpsForCity("杭州市", validHangzhou)
        assertNotNull(matched)
        assertEquals(30.2715, matched!!.first, 1e-6)
        assertEquals(120.1635, matched.second, 1e-6)

        // Cross-city must return null
        assertNull(resolveChatGpsForCity("上海市", validHangzhou))

        // Blank city or null location must return null
        assertNull(resolveChatGpsForCity("  ", validHangzhou))
        assertNull(resolveChatGpsForCity("杭州市", null))

        // Zero, NaN, Infinite, out-of-range coordinates must return null
        assertNull(resolveChatGpsForCity("杭州市", validHangzhou.copy(gcj02Lat = 0.0, gcj02Lng = 0.0)))
        assertNull(resolveChatGpsForCity("杭州市", validHangzhou.copy(gcj02Lat = Double.NaN)))
        assertNull(resolveChatGpsForCity("杭州市", validHangzhou.copy(gcj02Lng = Double.POSITIVE_INFINITY)))
        assertNull(resolveChatGpsForCity("杭州市", validHangzhou.copy(gcj02Lat = 91.0)))
        assertNull(resolveChatGpsForCity("杭州市", validHangzhou.copy(gcj02Lng = 181.0)))
    }

    @Test
    fun exifOrientationMapsExpectedRotationAndFlips() {
        assertEquals(0, exifRotationDegrees(ExifInterface.ORIENTATION_NORMAL))
        assertEquals(90, exifRotationDegrees(ExifInterface.ORIENTATION_ROTATE_90))
        assertEquals(180, exifRotationDegrees(ExifInterface.ORIENTATION_ROTATE_180))
        assertEquals(270, exifRotationDegrees(ExifInterface.ORIENTATION_ROTATE_270))
        assertEquals(0, exifRotationDegrees(ExifInterface.ORIENTATION_UNDEFINED))

        val flipH = resolveExifTransform(ExifInterface.ORIENTATION_FLIP_HORIZONTAL)
        assertEquals(0, flipH.rotationDegrees)
        assertTrue(flipH.flipHorizontal)
        assertFalse(flipH.flipVertical)

        val transpose = resolveExifTransform(ExifInterface.ORIENTATION_TRANSPOSE)
        assertEquals(90, transpose.rotationDegrees)
        assertTrue(transpose.flipHorizontal)
        assertFalse(transpose.flipVertical)

        val transverse = resolveExifTransform(ExifInterface.ORIENTATION_TRANSVERSE)
        assertEquals(270, transverse.rotationDegrees)
        assertTrue(transverse.flipHorizontal)
        assertFalse(transverse.flipVertical)
    }

    @Test
    fun purgeStaleCameraTempFilesDeletesOnlyGpCamJpgFiles() {
        val tempDir = Files.createTempDirectory("gp_cam_test").toFile()
        try {
            val stale1 = File(tempDir, "gp_cam_111.jpg").apply { writeText("a") }
            val stale2 = File(tempDir, "gp_cam_222.jpg").apply { writeText("b") }
            val keepPng = File(tempDir, "gp_cam_333.png").apply { writeText("c") }
            val keepOther = File(tempDir, "other_photo.jpg").apply { writeText("d") }

            val deletedCount = purgeStaleCameraTempFiles(tempDir)
            assertEquals(2, deletedCount)
            assertFalse(stale1.exists())
            assertFalse(stale2.exists())
            assertTrue(keepPng.exists())
            assertTrue(keepOther.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun sseChatClientNeverDropsRapidFramesUnderSlowCollector() = runBlocking {
        val totalFrames = 150
        val serverSocket = ServerSocket(0)
        val executor = Executors.newSingleThreadExecutor()
        try {
            executor.submit {
                serverSocket.accept().use { socket ->
                    // Drain HTTP request headers until blank line
                    val reader = socket.getInputStream().bufferedReader()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    // Consume small multipart body if Content-Length provided
                    val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                    writer.write("HTTP/1.1 200 OK\r\n")
                    writer.write("Content-Type: text/event-stream; charset=utf-8\r\n")
                    writer.write("Cache-Control: no-cache\r\n")
                    writer.write("Connection: close\r\n")
                    writer.write("\r\n")
                    for (i in 1..totalFrames) {
                        writer.write("event: text_delta\n")
                        writer.write("data: {\"delta\":\"chunk_$i\"}\n\n")
                    }
                    writer.flush()
                }
            }

            val baseUrl = "http://127.0.0.1:${serverSocket.localPort}"
            val client = SseChatClient(
                okHttpClient = OkHttpClient(),
                baseUrlProvider = { baseUrl },
            )

            val received = mutableListOf<String>()
            client.streamChat(
                deviceId = "test-device",
                message = "hi",
                city = "杭州市",
            ).collect { event ->
                assertEquals("text_delta", event.event)
                received.add(event.data)
                // Intentionally slow collector to force backpressure past default buffer (64)
                delay(5)
            }

            assertEquals(totalFrames, received.size)
            for (i in 1..totalFrames) {
                assertEquals("{\"delta\":\"chunk_$i\"}", received[i - 1])
            }
        } finally {
            serverSocket.close()
            executor.shutdownNow()
        }
    }

    @Test
    fun assistantMarkdownParsesHeadingsInlinesListsCodeQuoteAndGfmTable() {
        val sample = """
            # 今日聚餐建议
            推荐 **川菜** 或 *粤菜*，~~不推荐露天~~，暗号 `GP-1024`，[查看攻略](https://example.com/guide)。

            - 避雨方案
              - 商场室内
            - 预算友好

            3. 先查天气
            4. 再约地点

            > 雨天优先选地铁直达商场。

            ```json
            {"mode": "COMBO"}
            ```

            ---

            | 方案 | 耗时 | 费用 |
            | :--- | :---: | ---: |
            | **地铁** | 25分钟 | `¥4` |
            | 驾车 | 18分钟 | ¥22 |
        """.trimIndent()

        val blocks = parseAssistantMarkdown(sample)
        val heading = blocks.filterIsInstance<MdBlock.Heading>().first()
        assertEquals(1, heading.level)
        assertTrue(heading.inlines.any { it is MdInline.Text && it.value == "今日聚餐建议" })

        val paragraph = blocks.filterIsInstance<MdBlock.Paragraph>().first()
        assertTrue(paragraph.inlines.any { it is MdInline.Bold })
        assertTrue(paragraph.inlines.any { it is MdInline.Italic })
        assertTrue(paragraph.inlines.any { it is MdInline.Strikethrough })
        assertTrue(paragraph.inlines.any { it is MdInline.Code && it.value == "GP-1024" })
        assertTrue(paragraph.inlines.any { it is MdInline.Link && it.url == "https://example.com/guide" })

        val bulletList = blocks.filterIsInstance<MdBlock.BulletList>().first()
        assertEquals(2, bulletList.items.size)
        assertTrue(bulletList.items[0].blocks.any { it is MdBlock.BulletList })

        val orderedList = blocks.filterIsInstance<MdBlock.OrderedList>().first()
        assertEquals(3, orderedList.startNumber)
        assertEquals(2, orderedList.items.size)

        assertEquals(1, blocks.filterIsInstance<MdBlock.BlockQuote>().size)
        val codeBlock = blocks.filterIsInstance<MdBlock.CodeBlock>().first()
        assertEquals("json", codeBlock.language)
        assertTrue(codeBlock.code.contains("\"mode\": \"COMBO\""))
        assertEquals(1, blocks.filterIsInstance<MdBlock.ThematicBreak>().size)

        val table = blocks.filterIsInstance<MdBlock.Table>().first()
        assertEquals(3, table.headers.size)
        assertEquals(MdTableAlignment.LEFT, table.headers[0].alignment)
        assertEquals(MdTableAlignment.CENTER, table.headers[1].alignment)
        assertEquals(MdTableAlignment.RIGHT, table.headers[2].alignment)
        assertEquals(2, table.rows.size)
        assertTrue(table.rows[0][0].inlines.any { it is MdInline.Bold })
        assertTrue(table.rows[0][2].inlines.any { it is MdInline.Code && it.value == "¥4" })
    }

    @Test
    fun assistantMarkdownHandlesPartialUnclosedStreamingTokensWithoutCrashing() {
        val partials = listOf(
            "",
            "   ",
            "正在推荐 **海底捞",
            "试试 `code_without_end",
            "~~删除一半",
            "[未闭合链接](https://example.com",
            "```kotlin\nval x = 1",
            "| 方案 | 耗时 |\n| --- |",
            "| 方案 | 耗时 |\n| --- | --- |\n| 地铁 | 20",
        )
        for (raw in partials) {
            val parsed = parseAssistantMarkdown(raw)
            if (raw.isBlank()) {
                assertTrue(parsed.isEmpty())
            } else {
                assertTrue("Expected non-empty parse for: $raw", parsed.isNotEmpty())
            }
        }
    }

    @Test
    fun sseDecodesWeatherCardAndCommuteCardEventsAndLegacyHistoryMessages() {
        val weatherJson = """
            {
              "city": "福州市",
              "temp_c": 19,
              "text": "小雨",
              "icon_code": "305",
              "wind_scale": "3",
              "precip_mm": 1.2,
              "is_rainy_or_extreme": true,
              "advice": "建议带伞并优先选室内商场",
              "alerts": ["暴雨蓝色预警"],
              "is_stale": false,
              "daily_forecast": [
                {
                  "date": "2026-12-31",
                  "weekday_label": "周四",
                  "day_tag": "工作日",
                  "text_day": "多云",
                  "icon_day": "101",
                  "temp_min": 14,
                  "temp_max": 22,
                  "precip_mm": 0.0,
                  "is_rainy": false
                },
                {
                  "date": "2027-01-01",
                  "weekday_label": "周五",
                  "day_tag": "元旦假",
                  "text_day": "小雨",
                  "icon_day": "305",
                  "temp_min": 12,
                  "temp_max": 18,
                  "precip_mm": 2.4,
                  "is_rainy": true
                }
              ]
            }
        """.trimIndent()
        val weatherEvent = ParsedSseEvent("weather_card", weatherJson).toTypedEventOrNull()
        assertTrue(weatherEvent is AiStreamEvent.WeatherCard)
        val weatherCard = (weatherEvent as AiStreamEvent.WeatherCard).data
        assertEquals("福州市", weatherCard.city)
        assertEquals(19, weatherCard.tempC)
        assertEquals(2, weatherCard.dailyForecast.size)
        assertEquals("元旦假", weatherCard.dailyForecast[1].dayTag)
        assertTrue(weatherCard.dailyForecast[1].isRainy)
        assertEquals("12-31", formatForecastShortDate(weatherCard.dailyForecast[0].date))

        val fullCommuteJson = """
            {
              "city": "福州市",
              "origin_name": "福州站",
              "dest_name": "福建师范大学仓山校区",
              "origin_gcj02_lat": 26.1149,
              "origin_gcj02_lng": 119.3204,
              "dest_gcj02_lat": 26.0361,
              "dest_gcj02_lng": 119.3106,
              "navigation_only": false,
              "amap_nav_uri": "https://uri.amap.com/marker?position=119.3106,26.0361&name=test&coordinate=gaode&callnative=1",
              "options": [
                {
                  "mode": "TRANSIT",
                  "mode_label": "地铁公交",
                  "duration_minutes": 42,
                  "distance_meters": 12500,
                  "summary": "地铁1号线换乘公交",
                  "cost_yuan": 4.0
                },
                {
                  "mode": "DRIVING",
                  "mode_label": "驾车",
                  "duration_minutes": 26,
                  "distance_meters": 11800,
                  "summary": "经二环路",
                  "cost_yuan": 28.5
                }
              ]
            }
        """.trimIndent()
        val fullCommuteEvent = ParsedSseEvent("commute_card", fullCommuteJson).toTypedEventOrNull()
        assertTrue(fullCommuteEvent is AiStreamEvent.CommuteCard)
        val fullCard = (fullCommuteEvent as AiStreamEvent.CommuteCard).data
        assertFalse(fullCard.navigationOnly)
        assertEquals(2, fullCard.options.size)
        assertEquals("12.5km", formatCommuteDistance(fullCard.options[0].distanceMeters))
        assertEquals("850m", formatCommuteDistance(850))
        assertEquals("¥4", formatCommuteCost(fullCard.options[0].costYuan))
        assertEquals("¥28.5", formatCommuteCost(fullCard.options[1].costYuan))
        assertTrue(canNavigateCommuteCard(fullCard))

        val navOnlyJson = """
            {
              "city": "福州市",
              "dest_name": "仓山万达",
              "dest_gcj02_lat": 26.0532,
              "dest_gcj02_lng": 119.2869,
              "navigation_only": true,
              "amap_nav_uri": "https://uri.amap.com/marker?position=119.2869,26.0532&coordinate=gaode&callnative=1"
            }
        """.trimIndent()
        val navOnlyEvent = ParsedSseEvent("commute_card", navOnlyJson).toTypedEventOrNull()
        assertTrue(navOnlyEvent is AiStreamEvent.CommuteCard)
        val navOnlyCard = (navOnlyEvent as AiStreamEvent.CommuteCard).data
        assertTrue(navOnlyCard.navigationOnly)
        assertNull(navOnlyCard.originName)
        assertTrue(navOnlyCard.options.isEmpty())
        assertTrue(canNavigateCommuteCard(navOnlyCard))

        // History item with new rich card & step fields
        val newHistoryJson = """
            {
              "message_id": "m_new",
              "role": "assistant",
              "content": "已为你查好。",
              "has_image": false,
              "step_count": 2,
              "steps": [
                {
                  "tool_name": "get_weather",
                  "label": "已核查福州市天气与7日预报",
                  "status": "ok",
                  "duration_ms": 420,
                  "summary": "小雨 19°C"
                }
              ],
              "weather_card": $weatherJson,
              "commute_card": $navOnlyJson,
              "created_at": "2026-12-30T20:00:00+08:00"
            }
        """.trimIndent()
        val newHistoryItem = GatherPointJson.decodeFromString<AssistantMessageItem>(newHistoryJson)
        assertEquals(1, newHistoryItem.steps.size)
        assertEquals("已核查福州市天气与7日预报", newHistoryItem.steps[0].label)
        assertNotNull(newHistoryItem.weatherCard)
        assertNotNull(newHistoryItem.commuteCard)

        // Legacy history JSON missing weather_card / commute_card / steps
        val legacyHistoryJson = """
            {
              "message_id": "m_old",
              "role": "assistant",
              "content": "历史消息",
              "has_image": false,
              "step_count": 1,
              "created_at": "2026-12-29T18:00:00+08:00"
            }
        """.trimIndent()
        val legacyItem = GatherPointJson.decodeFromString<AssistantMessageItem>(legacyHistoryJson)
        assertTrue(legacyItem.steps.isEmpty())
        assertNull(legacyItem.weatherCard)
        assertNull(legacyItem.commuteCard)
    }

    @Test
    fun commuteCardNavigationTargetsUseGcj02DevZero() {
        val targets = buildNativeMapNavTargets(
            name = "福建师范大学仓山校区",
            lat = 26.0361,
            lng = 119.3106,
        )
        assertEquals(3, targets.size)

        val amap = targets.first { it.app == SupportedMapApp.AMAP }
        assertTrue(amap.uriString.contains("dev=0"))
        assertTrue(amap.uriString.contains("dlat=26.0361"))
        assertTrue(amap.uriString.contains("dlon=119.3106"))

        val baidu = targets.first { it.app == SupportedMapApp.BAIDU }
        assertTrue(baidu.uriString.contains("coord_type=gcj02"))
        assertTrue(baidu.uriString.contains("26.0361,119.3106"))

        val tencent = targets.first { it.app == SupportedMapApp.TENCENT }
        assertTrue(tencent.uriString.contains("tocoord=26.0361,119.3106"))
    }

    private fun testParticipant(
        id: String,
        nickname: String,
        source: ParticipantSource,
        budgetMax: Int = 120,
    ) = ParticipantItem(
        id = id,
        sessionId = "s1",
        nickname = nickname,
        originName = "东街口",
        originGcj02Lat = 26.08,
        originGcj02Lng = 119.29,
        travelMode = TravelMode.TRANSIT,
        budgetMax = budgetMax,
        isActive = true,
        source = source,
        createdAt = "2026-12-30T10:00:00+08:00",
        updatedAt = "2026-12-30T10:00:00+08:00",
    )

    private fun testIncoming(
        nickname: String,
        budgetMax: Int = 150,
    ) = ParticipantUpsertRequest(
        nickname = nickname,
        originName = "仓山万达",
        originGcj02Lat = 26.05,
        originGcj02Lng = 119.28,
        travelMode = TravelMode.DRIVING,
        budgetMax = budgetMax,
        isActive = true,
        source = ParticipantSource.CHAT_AI,
    )

    @Test
    fun smartMergeProtectsWebFormMapsSelfToOrganizerAndAppendsNew() {
        val existing = listOf(
            testParticipant("p1", "1", ParticipantSource.WEB_FORM),
            testParticipant("p2", "团长", ParticipantSource.MANUAL),
            testParticipant("p3", "2", ParticipantSource.WEB_FORM),
            testParticipant("p4", "老王", ParticipantSource.CHAT_AI),
        )
        val incoming = listOf(
            testIncoming("我", budgetMax = 180),
            testIncoming("1", budgetMax = 99),
            testIncoming("老王", budgetMax = 160),
            testIncoming("新朋友A"),
        )

        val plan = planDraftParticipantUpdate(
            existing = existing,
            incoming = incoming,
            myNickname = "团长",
            mode = DraftUpdateMergeMode.SMART_MERGE,
        )

        assertTrue(plan.toDelete.isEmpty())
        assertEquals(listOf("1"), plan.protectedWebFormNicknames)
        assertEquals(2, plan.toPatch.size)
        val selfPatch = plan.toPatch.first { it.participantId == "p2" }
        assertTrue(selfPatch.matchedAsOrganizer)
        assertEquals("团长", selfPatch.request.nickname)
        assertEquals(180, selfPatch.request.budgetMax)
        val oldFriendPatch = plan.toPatch.first { it.participantId == "p4" }
        assertEquals(160, oldFriendPatch.request.budgetMax)
        assertEquals(listOf("新朋友A"), plan.toAdd.map { it.nickname })
        assertEquals(5, plan.projectedTotalCount)
        assertFalse(plan.hasOverflow)
        assertEquals("团长", plan.preservedOrganizerNickname)

        val toast = formatDraftMergeResultToast(plan, skippedCount = 0)
        assertTrue(toast.contains("更新 2 人"))
        assertTrue(toast.contains("新增 1 人"))
        assertTrue(toast.contains("已保留填表同伴 1 人"))
    }

    @Test
    fun replaceNonWebDeletesOldManualChatRowsButProtectsWebFormAndOrganizerBinding() {
        val existing = listOf(
            testParticipant("p1", "小美", ParticipantSource.WEB_FORM),
            testParticipant("p2", "团长", ParticipantSource.MANUAL),
            testParticipant("p3", "旧群友", ParticipantSource.CHAT_AI),
        )
        val incoming = listOf(
            testIncoming("我", budgetMax = 200),
            testIncoming("小美", budgetMax = 50),
            testIncoming("新群友"),
        )

        val plan = planDraftParticipantUpdate(
            existing = existing,
            incoming = incoming,
            myNickname = "团长",
            mode = DraftUpdateMergeMode.REPLACE_NON_WEB,
        )

        assertEquals(listOf("p3"), plan.toDelete.map { it.id })
        assertEquals(listOf("小美"), plan.protectedWebFormNicknames)
        assertEquals(listOf("p2"), plan.toPatch.map { it.participantId })
        assertEquals("团长", plan.toPatch.first().request.nickname)
        assertEquals(listOf("新群友"), plan.toAdd.map { it.nickname })
        assertEquals("团长", plan.preservedOrganizerNickname)
        assertEquals(3, plan.projectedTotalCount)
        assertFalse(plan.hasOverflow)
    }

    @Test
    fun smartMergeDetectsOverflowPastEightParticipants() {
        val existing = (1..6).map { idx ->
            testParticipant("p$idx", "成员$idx", ParticipantSource.WEB_FORM)
        }
        val incoming = listOf(
            testIncoming("新A"),
            testIncoming("新B"),
            testIncoming("新C"),
        )

        val plan = planDraftParticipantUpdate(
            existing = existing,
            incoming = incoming,
            myNickname = "团长",
            mode = DraftUpdateMergeMode.SMART_MERGE,
        )

        assertTrue(plan.hasOverflow)
        assertEquals(9, plan.projectedTotalCount)
        assertEquals(1, plan.overflowCount)
    }

    @Test
    fun smartMergeDedupsDuplicateSelfIncomingWhenMyNicknameIsNull() {
        val existing = listOf(
            testParticipant("p1", "团长", ParticipantSource.MANUAL),
        )
        val incoming = listOf(
            testIncoming("我", budgetMax = 150),
            testIncoming("我", budgetMax = 180),
            testIncoming("团长", budgetMax = 200),
            testIncoming("朋友A"),
        )

        val plan = planDraftParticipantUpdate(
            existing = existing,
            incoming = incoming,
            myNickname = null,
            mode = DraftUpdateMergeMode.SMART_MERGE,
        )

        assertEquals(1, plan.toPatch.size)
        assertEquals("p1", plan.toPatch.first().participantId)
        assertEquals("团长", plan.toPatch.first().request.nickname)
        assertEquals(150, plan.toPatch.first().request.budgetMax)
        assertEquals(listOf("朋友A"), plan.toAdd.map { it.nickname })
        assertEquals(2, plan.projectedTotalCount)
    }
}
