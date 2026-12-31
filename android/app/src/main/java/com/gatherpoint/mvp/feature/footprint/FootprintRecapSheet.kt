package com.gatherpoint.mvp.feature.footprint

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.database.PartyFootprintEntity
import com.gatherpoint.mvp.core.network.FootprintRecapRequest
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.network.RecapStyle
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.GpSegmentedSwitch
import com.gatherpoint.mvp.core.ui.GpSheetHeader
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.RadiusSheet
import com.gatherpoint.mvp.core.ui.ReceiptDashedDivider
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.CancellationException
import kotlin.math.roundToInt

/**
 * Pure JVM offline deterministic fallback generator matching the server's 3 recap styles.
 */
fun buildLocalFootprintRecap(req: FootprintRecapRequest): String {
    val cleanNames = req.participantNames.map { it.trim() }.filter { it.isNotEmpty() }
    val peoplePhrase = if (cleanNames.isNotEmpty()) {
        val preview = cleanNames.take(4).joinToString("、")
        val suffix = if (cleanNames.size > 4) "等" else ""
        "和$preview$suffix${cleanNames.size}位搭子"
    } else {
        "和几位好友"
    }
    val venue = req.diningName.trim()
    val afterSuffix = req.afterName?.trim()?.takeIf { it.isNotEmpty() }?.let { "，饭后又顺路去了$it" }.orEmpty()
    val costPart = req.actualCostPerPerson?.takeIf { it > 0.0 }?.let { "，人均约 ¥${it.roundToInt()}" }.orEmpty()
    val ratingPart = when (req.ratingLevel?.trim()?.uppercase()) {
        "RECOMMEND", "WORTH_REVISIT" -> "一致觉得值得二刷"
        "NORMAL", "JUST_OK" -> "整体中规中矩"
        "AVOID" -> "稍微有点踩雷下次换一家"
        else -> "吃得非常开心"
    }
    val notePart = req.summaryNote?.trim()?.takeIf { it.isNotEmpty() }?.let { "（$it）" }.orEmpty()

    return when (req.style) {
        RecapStyle.MOMENTS ->
            "「${req.title.trim()}」在${req.city.trim()}${req.hubName.trim()}圆满收官！打卡了$venue$afterSuffix$costPart，$ratingPart。$notePart"
        RecapStyle.REVIEW -> {
            val afterLine = req.afterName?.trim()?.takeIf { it.isNotEmpty() }?.let { "饭后衔接${it}很顺路。" }.orEmpty()
            "【${req.hubName.trim()}探店记录｜$venue】本次${peoplePhrase}小聚$costPart，$ratingPart。$afterLine$notePart"
        }
        RecapStyle.GROUP_CHAT ->
            "今天这场「${req.title.trim()}」圆满收官啦！感谢${peoplePhrase}准时赴约，在${req.hubName.trim()}吃了$venue$afterSuffix$costPart，$ratingPart！$notePart 下次继续约起～"
    }.trim()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FootprintRecapSheet(
    container: AppContainer,
    footprint: PartyFootprintEntity,
    onApplyToNote: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedStyle by remember { mutableStateOf(RecapStyle.GROUP_CHAT) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var recapText by remember { mutableStateOf("") }
    var isOfflineFallback by remember { mutableStateOf(false) }

    val participantNames = remember(footprint.attendedMembersJson, footprint.participantsJson) {
        val attended = runCatching {
            GatherPointJson.decodeFromString<List<String>>(footprint.attendedMembersJson)
        }.getOrDefault(emptyList()).filter { it.isNotBlank() }
        if (attended.isNotEmpty()) {
            attended
        } else {
            runCatching {
                GatherPointJson.decodeFromString<List<String>>(footprint.participantsJson)
            }.getOrDefault(emptyList()).filter { it.isNotBlank() }
        }
    }

    LaunchedEffect(footprint.footprintId, selectedStyle, refreshKey) {
        isLoading = true
        val req = FootprintRecapRequest(
            title = footprint.title.ifBlank { "好友小聚" }.take(64),
            city = footprint.city.ifBlank { "同城" }.take(32),
            hubName = footprint.hubName.ifBlank { footprint.diningPoiName }.take(64),
            diningName = footprint.diningPoiName.take(80),
            afterName = footprint.afterPoiName?.takeIf { it.isNotBlank() }?.take(80),
            participantNames = participantNames.take(12),
            actualCostPerPerson = footprint.actualCostPerPerson ?: footprint.budgetPerPerson,
            ratingLevel = footprint.ratingLevel?.take(24),
            summaryNote = footprint.summaryNote?.take(300),
            style = selectedStyle,
        )
        try {
            val deviceId = container.getOrEnsureDeviceId()
            val res = container.api.generateFootprintRecap(deviceId = deviceId, request = req)
            recapText = res.recapText.ifBlank { buildLocalFootprintRecap(req) }
            isOfflineFallback = res.usedFallback
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            recapText = buildLocalFootprintRecap(req)
            isOfflineFallback = true
        } finally {
            isLoading = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BgCanvas,
        shape = RoundedCornerShape(topStart = RadiusSheet, topEnd = RadiusSheet),
        modifier = Modifier.statusBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GpSheetHeader(
                title = "AI 聚会复盘文案",
                subtitle = "仅用文字摘要生成，合照留在手机本机不上传",
                onDismiss = onDismiss,
            )

            GpSegmentedSwitch(
                options = listOf("群聊感谢", "朋友圈", "探店短评"),
                selectedIndex = when (selectedStyle) {
                    RecapStyle.GROUP_CHAT -> 0
                    RecapStyle.MOMENTS -> 1
                    RecapStyle.REVIEW -> 2
                },
                onSelect = { idx ->
                    selectedStyle = when (idx) {
                        0 -> RecapStyle.GROUP_CHAT
                        1 -> RecapStyle.MOMENTS
                        else -> RecapStyle.REVIEW
                    }
                },
            )

            PorcelainCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        WarmPill(
                            text = if (isOfflineFallback) "模板速成" else "智能润色",
                            tone = if (isOfflineFallback) WarmPillTone.Subtle else WarmPillTone.Brand,
                            leadingIcon = Icons.Outlined.AutoAwesome,
                        )
                        Text(
                            text = "${footprint.hubName} · ${footprint.diningPoiName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                        )
                    }

                    ReceiptDashedDivider()

                    if (isLoading) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = BrandPrimary,
                            )
                            Spacer(modifier = Modifier.size(10.dp))
                            Text(
                                text = "正在整理这场聚会的回忆…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    } else {
                        Text(
                            text = recapText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextPrimary,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryActionButton(
                    text = "换一版",
                    leadingIcon = Icons.Outlined.Refresh,
                    enabled = !isLoading,
                    onClick = { refreshKey += 1 },
                    modifier = Modifier.weight(0.9f),
                )
                SecondaryActionButton(
                    text = "填入备注",
                    leadingIcon = Icons.Outlined.EditNote,
                    enabled = !isLoading && recapText.isNotBlank(),
                    onClick = {
                        onApplyToNote(recapText)
                        Toast.makeText(context, "已写入本次足迹备注", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1.1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryActionButton(
                    text = "复制文案",
                    leadingIcon = Icons.Outlined.ContentCopy,
                    enabled = !isLoading && recapText.isNotBlank(),
                    onClick = {
                        NativeHelpers.copyToClipboard(context, "聚会复盘文案", recapText)
                        Toast.makeText(context, "已复制到剪贴板", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f),
                )
                PrimaryActionButton(
                    text = "分享发群/朋友圈",
                    leadingIcon = Icons.Outlined.Share,
                    enabled = !isLoading && recapText.isNotBlank(),
                    onClick = {
                        NativeHelpers.sharePlainText(
                            context = context,
                            text = recapText,
                            chooserTitle = "分享聚会复盘文案",
                        )
                    },
                    modifier = Modifier.weight(1.2f),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
