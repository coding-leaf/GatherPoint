package com.gatherpoint.mvp.feature.assistant

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.gatherpoint.mvp.core.network.AiCommuteCardEventData
import com.gatherpoint.mvp.core.network.AiSessionDraftCard
import com.gatherpoint.mvp.core.network.ParticipantDraft
import com.gatherpoint.mvp.core.network.PoiDetail
import com.gatherpoint.mvp.core.network.SessionMode
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BorderTintedSubtle
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.DangerBg
import com.gatherpoint.mvp.core.ui.DangerFg
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.GpSegmentedSwitch
import com.gatherpoint.mvp.core.ui.HeroActionButton
import com.gatherpoint.mvp.core.ui.InkPrimary
import com.gatherpoint.mvp.core.ui.MissingPhotoPlaceholder
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.RadiusCard
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusTag
import com.gatherpoint.mvp.core.ui.ReceiptDashedDivider
import com.gatherpoint.mvp.core.ui.SafeFg
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.tabularNums
import java.util.Locale
import kotlin.math.max

@Composable
internal fun UserChatBubble(msg: ChatBubbleState) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        Surface(
            shape = RoundedCornerShape(RadiusCard),
            color = InkPrimary,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            modifier = Modifier.widthIn(max = 260.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (msg.hasImage) {
                    WarmPill(
                        text = "已附图片",
                        tone = WarmPillTone.Brand,
                        leadingIcon = Icons.Outlined.Image,
                    )
                }
                Text(
                    text = msg.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
internal fun AssistantChatCard(
    msg: ChatBubbleState,
    busyDraftId: String?,
    busyPoiId: String?,
    wishlistPoiIds: Set<String>,
    onToggleWishlistPoi: (PoiDetail) -> Unit,
    onToggleSteps: () -> Unit,
    onNavigateCommute: (AiCommuteCardEventData) -> Unit,
    onNavigatePoi: (PoiDetail) -> Unit,
    onStartPartyFromPoi: (PoiDetail) -> Unit,
    onConfirmDraft: (AiSessionDraftCard, DraftUpdateMergeMode) -> Unit,
    onOpenConfirmedSession: (String) -> Unit,
    onRetry: () -> Unit,
) {
    val ext = GatherPointThemeTokens.extendedColors
    val displayStepCount = max(msg.stepCount, msg.steps.size)
    val latestStep = msg.steps.lastOrNull()

    PorcelainCard(
        contentPadding = PaddingValues(14.dp),
    ) {
        // Streaming live step progress bar OR collapsed completed capsule
        if (msg.isStreaming) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BgSubtle, RoundedCornerShape(RadiusTag))
                    .border(1.dp, BorderHairline, RoundedCornerShape(RadiusTag))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = BrandPrimary)
                Text(
                    text = latestStep?.label ?: "正在核查实时信息…",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (displayStepCount > 0) {
                    Text(
                        text = "$displayStepCount 项",
                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                        color = TextMuted,
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        } else if (displayStepCount > 0) {
            Row(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(RadiusTag))
                    .background(BgSubtle)
                    .border(1.dp, BorderHairline, RoundedCornerShape(RadiusTag))
                    .clickable(enabled = msg.steps.isNotEmpty(), role = Role.Button, onClick = onToggleSteps)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = SafeFg, modifier = Modifier.size(14.dp))
                Text(
                    text = "已完成 $displayStepCount 项实时核查",
                    style = MaterialTheme.typography.labelMedium.tabularNums(),
                    color = TextSecondary,
                )
                if (msg.steps.isNotEmpty()) {
                    Icon(
                        imageVector = if (msg.stepsExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            AnimatedVisibility(visible = msg.stepsExpanded && msg.steps.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .background(BgCanvas, RoundedCornerShape(RadiusControl))
                        .border(1.dp, BorderHairline, RoundedCornerShape(RadiusControl))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    msg.steps.forEach { step ->
                        val dotColor = when (step.status) {
                            "ok" -> SafeFg
                            "degraded" -> ext.warnFg
                            "error" -> DangerFg
                            else -> BrandPrimary
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(modifier = Modifier.padding(top = 6.dp).size(7.dp).background(dotColor, CircleShape))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = step.label, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                                if (!step.summary.isNullOrBlank()) {
                                    Text(
                                        text = step.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            step.durationMs?.let { ms ->
                                Text(
                                    text = String.format(Locale.US, "%.1fs", ms / 1000.0),
                                    style = MaterialTheme.typography.labelMedium.tabularNums(),
                                    color = TextMuted,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Honest degradation notice
        if (!msg.degradationNote.isNullOrBlank()) {
            WarmPill(text = msg.degradationNote, tone = WarmPillTone.Warn)
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Rich cards placed right below check-steps capsule and ABOVE Markdown body
        if (msg.weatherCard != null) {
            AssistantWeatherCard(card = msg.weatherCard)
            Spacer(modifier = Modifier.height(10.dp))
        }
        if (msg.commuteCard != null) {
            AssistantCommuteCard(card = msg.commuteCard, onNavigate = { onNavigateCommute(msg.commuteCard) })
            Spacer(modifier = Modifier.height(10.dp))
        }

        // AI reply body rendered with CommonMark AST + GFM tables in full
        if (msg.content.isNotBlank()) {
            AssistantMarkdownText(markdown = msg.content.trim())
        } else if (msg.isStreaming) {
            Text(text = "正在整理建议…", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
        }

        // Friendly inline error & retry
        if (!msg.errorText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DangerBg, RoundedCornerShape(RadiusControl))
                    .border(1.dp, BorderTintedSubtle, RoundedCornerShape(RadiusControl))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = DangerFg, modifier = Modifier.size(18.dp))
                Text(
                    text = msg.errorText,
                    style = MaterialTheme.typography.bodySmall,
                    color = DangerFg,
                    modifier = Modifier.weight(1f),
                )
                if (msg.retryPrompt != null) {
                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(RadiusControl))
                            .clickable(role = Role.Button, onClick = onRetry),
                        shape = RoundedCornerShape(RadiusControl),
                        color = BgSurface,
                        border = BorderStroke(1.dp, DangerFg.copy(alpha = 0.35f)),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, tint = DangerFg, modifier = Modifier.size(14.dp))
                            Text(text = "重试", style = MaterialTheme.typography.labelMedium, color = DangerFg)
                        }
                    }
                }
            }
        }

        // Compact grouped real POI list (zero bloat, zero "人均待定" noise)
        if (msg.poiCards.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(RadiusCard),
                color = BgCanvas,
                border = BorderStroke(1.dp, BorderHairline),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    msg.poiCards.forEachIndexed { index, poi ->
                        if (index > 0) {
                            ReceiptDashedDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                        }
                        AssistantPoiRow(
                            poi = poi,
                            isCreatingParty = busyPoiId == poi.poiId,
                            isWishlisted = poi.poiId in wishlistPoiIds,
                            onToggleWishlist = { onToggleWishlistPoi(poi) },
                            onNavigate = { onNavigatePoi(poi) },
                            onStartParty = { onStartPartyFromPoi(poi) },
                        )
                    }
                }
            }
        }

        // Human-in-the-Loop session draft confirmation card
        if (msg.sessionDraft != null) {
            Spacer(modifier = Modifier.height(12.dp))
            SessionDraftConfirmCard(
                draft = msg.sessionDraft,
                confirmedSessionId = msg.confirmedSessionId,
                isSubmitting = busyDraftId == msg.sessionDraft.draftId,
                onConfirm = { mergeMode -> onConfirmDraft(msg.sessionDraft, mergeMode) },
                onOpenSession = onOpenConfirmedSession,
            )
        }
    }
}

@Composable
private fun AssistantPoiRow(
    poi: PoiDetail,
    isCreatingParty: Boolean,
    isWishlisted: Boolean,
    onToggleWishlist: () -> Unit,
    onNavigate: () -> Unit,
    onStartParty: () -> Unit,
) {
    val validCost = poi.costDisplay
        .trim()
        .takeIf { it.isNotBlank() && !it.contains("待定") && !it.contains("未知") && poi.avgCost != null }
    val addressText = poi.address.ifBlank { poi.businessArea.orEmpty() }.trim()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val photoUrl = poi.photoUrls.firstOrNull()?.takeIf { it.isNotBlank() }
            val fallbackThumb: @Composable () -> Unit = {
                MissingPhotoPlaceholder(
                    icon = Icons.Outlined.Restaurant,
                    size = 40.dp,
                    cornerRadius = RadiusControl,
                    iconSize = 18.dp,
                )
            }
            if (photoUrl != null) {
                SubcomposeAsyncImage(
                    model = photoUrl,
                    contentDescription = poi.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(RadiusControl)),
                    loading = { fallbackThumb() },
                    error = { fallbackThumb() },
                )
            } else {
                fallbackThumb()
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = poi.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val metaParts = buildList {
                    if (poi.rating != null) {
                        add(String.format(Locale.US, "★ %.1f", poi.rating))
                    }
                    if (validCost != null) {
                        add(validCost)
                    }
                    if (addressText.isNotBlank()) {
                        add(addressText)
                    }
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PoiActionChip(
                icon = if (isWishlisted) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                label = if (isWishlisted) "已想去" else "存想去",
                containerColor = if (isWishlisted) BrandTint else BgSurface,
                borderColor = if (isWishlisted) BrandPrimary else BorderHairline,
                iconTint = if (isWishlisted) BrandPrimary else TextSecondary,
                textColor = if (isWishlisted) BrandPrimary else TextPrimary,
                onClick = onToggleWishlist,
            )
            PoiActionChip(
                icon = Icons.Outlined.Navigation,
                label = "导航",
                containerColor = BgSurface,
                borderColor = BorderHairline,
                iconTint = TextSecondary,
                textColor = TextPrimary,
                onClick = onNavigate,
            )
            PoiActionChip(
                icon = Icons.Outlined.Groups,
                label = if (isCreatingParty) "发起中…" else "约这里",
                containerColor = BrandTint,
                borderColor = BrandPrimary.copy(alpha = 0.45f),
                iconTint = BrandPrimary,
                textColor = BrandPrimary,
                fontWeight = FontWeight.SemiBold,
                enabled = !isCreatingParty,
                onClick = onStartParty,
            )
        }
    }
}

@Composable
private fun PoiActionChip(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    borderColor: Color,
    iconTint: Color,
    textColor: Color,
    fontWeight: FontWeight? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(RadiusControl)
    Surface(
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = Modifier
            .defaultMinSize(minHeight = 32.dp)
            .clip(shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = textColor,
                fontWeight = fontWeight,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SessionDraftConfirmCard(
    draft: AiSessionDraftCard,
    confirmedSessionId: String?,
    isSubmitting: Boolean,
    onConfirm: (DraftUpdateMergeMode) -> Unit,
    onOpenSession: (String) -> Unit,
) {
    val isUpdate = isUpdateDraft(draft)
    var mergeMode by remember(draft.draftId) { mutableStateOf(DraftUpdateMergeMode.SMART_MERGE) }

    Surface(
        shape = RoundedCornerShape(RadiusCard),
        color = BrandTint,
        border = BorderStroke(1.5.dp, BrandPrimary),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WarmPill(
                    text = when {
                        confirmedSessionId != null && isUpdate -> "已更新聚会"
                        confirmedSessionId != null -> "已发起聚会"
                        isUpdate -> "更新提议"
                        else -> "聚会提议"
                    },
                    tone = if (confirmedSessionId != null) WarmPillTone.Safe else WarmPillTone.Warn,
                )
                Text(
                    text = draft.city,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                )
            }

            Text(
                text = draft.title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WarmPill(
                    text = when (draft.mode) {
                        SessionMode.DINING_ONLY -> "只吃顿饭"
                        SessionMode.COMBO, null -> "吃完顺便玩"
                    },
                    tone = WarmPillTone.Subtle,
                )
                val timeLabel = draft.targetTime?.let {
                    NativeHelpers.formatIsoTimeShort(it).takeIf { f -> f != "--" }
                } ?: timeSlotLabel(draft.timeSlot)
                WarmPill(text = timeLabel, tone = WarmPillTone.Subtle)
            }

            if (draft.summary.isNotBlank()) {
                Text(
                    text = draft.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }

            if (isUpdate && draft.participants.isNotEmpty() && confirmedSessionId == null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    GpSegmentedSwitch(
                        options = listOf("智能合并", "覆盖原名单"),
                        selectedIndex = if (mergeMode == DraftUpdateMergeMode.REPLACE_NON_WEB) 1 else 0,
                        onSelect = { idx ->
                            mergeMode = if (idx == 1) {
                                DraftUpdateMergeMode.REPLACE_NON_WEB
                            } else {
                                DraftUpdateMergeMode.SMART_MERGE
                            }
                        },
                        compact = true,
                    )
                    Text(
                        text = if (mergeMode == DraftUpdateMergeMode.SMART_MERGE) {
                            "按昵称匹配更新，默认保护已自助填表的同伴与团长标记"
                        } else {
                            "移除旧手动/群聊成员并按新名单重排，仍保护已自助填表的同伴"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
            }

            if (draft.participants.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "识别到 ${draft.participants.size} 位同伴",
                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                        color = TextPrimary,
                    )
                    draft.participants.forEach { p ->
                        DraftParticipantRow(participant = p)
                    }
                }
            }

            if (confirmedSessionId != null) {
                PrimaryActionButton(
                    text = "查看这场聚会",
                    onClick = { onOpenSession(confirmedSessionId) },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                HeroActionButton(
                    text = draftActionButtonLabel(draft, isSubmitting),
                    enabled = !isSubmitting,
                    onClick = { onConfirm(mergeMode) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun DraftParticipantRow(participant: ParticipantDraft) {
    val originDisplay = (participant.originName ?: participant.originText).orEmpty().trim()
    val missingCoords = participant.originGcj02Lat == null || participant.originGcj02Lng == null
    val metaLine = buildList {
        add(travelModeLabel(participant.travelMode))
        participant.budgetMax?.let { add("≤¥$it") }
    }.joinToString(" · ")
    val avoidText = participant.hardAvoidTags.map(::hardAvoidLabel).joinToString(" / ")

    Surface(
        shape = RoundedCornerShape(RadiusControl),
        color = BgSurface,
        border = BorderStroke(1.dp, BorderHairline),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = participant.nickname,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                )
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.labelMedium.tabularNums(),
                    color = TextSecondary,
                )
            }
            if (originDisplay.isNotBlank() || missingCoords) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = originDisplay.ifBlank { "出发地待补充" },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (missingCoords) TextMuted else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (missingCoords && originDisplay.isNotBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "待补定位",
                            style = MaterialTheme.typography.labelMedium,
                            color = BrandPrimary,
                        )
                    }
                }
            }
            if (avoidText.isNotBlank()) {
                Text(
                    text = "忌口：$avoidText",
                    style = MaterialTheme.typography.bodySmall,
                    color = DangerFg,
                )
            }
        }
    }
}
