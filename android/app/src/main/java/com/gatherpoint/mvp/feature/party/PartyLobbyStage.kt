package com.gatherpoint.mvp.feature.party

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.network.ConflictPayload
import com.gatherpoint.mvp.core.network.GenerationJobResponse
import com.gatherpoint.mvp.core.network.ParticipantItem
import com.gatherpoint.mvp.core.network.RelaxationPatch
import com.gatherpoint.mvp.core.network.SessionDetailResponse
import com.gatherpoint.mvp.core.network.SessionStatus
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.GpMemberTag
import com.gatherpoint.mvp.core.ui.HeroAccent
import com.gatherpoint.mvp.core.ui.HeroActionButton
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusTag
import com.gatherpoint.mvp.core.ui.ReceiptCard
import com.gatherpoint.mvp.core.ui.ReceiptDashedDivider
import com.gatherpoint.mvp.core.ui.ReceiptLedgerBox
import com.gatherpoint.mvp.core.ui.ReceiptLedgerRow
import com.gatherpoint.mvp.core.ui.ReceiptStampBadge
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.isOrganizerInParticipants
import com.gatherpoint.mvp.core.ui.monoTabularNums
import com.gatherpoint.mvp.core.ui.tabularNums

internal enum class LobbyCtaVisualState {
    GUIDE_WAIT,
    GENERATING,
    READY_HERO,
}

internal fun resolveLobbyCtaVisualState(
    activeCount: Int,
    isGenerating: Boolean,
): LobbyCtaVisualState = when {
    isGenerating -> LobbyCtaVisualState.GENERATING
    canStartPlanGeneration(activeCount) -> LobbyCtaVisualState.READY_HERO
    else -> LobbyCtaVisualState.GUIDE_WAIT
}

@Composable
internal fun Stage1LobbyContent(
    localSession: LocalSessionEntity,
    detail: SessionDetailResponse?,
    myNickname: String,
    isSelfJoining: Boolean,
    plansAvailable: Boolean,
    isLoading: Boolean,
    isAutoSyncing: Boolean,
    isGenerating: Boolean,
    isFinishingProgress: Boolean,
    generatingJob: GenerationJobResponse?,
    conflictPayload: ConflictPayload?,
    errorMessage: String?,
    onDismissError: () -> Unit,
    onRetry: () -> Unit,
    onDismissConflict: () -> Unit,
    onApplyRelaxation: (RelaxationPatch) -> Unit,
    onJoinSelf: () -> Unit,
    onOpenAddMember: () -> Unit,
    onEditMember: (ParticipantItem) -> Unit,
    onToggleMemberActive: (ParticipantItem, Boolean) -> Unit,
    onDeleteMember: (ParticipantItem) -> Unit,
    onOpenImportDrawer: () -> Unit,
    onCopyInviteLink: () -> Unit,
    onCopyInviteCopy: () -> Unit,
    onOpenQrModal: () -> Unit,
    onOpenEditSession: () -> Unit,
    onViewPlans: () -> Unit,
    onStartGenerate: () -> Unit,
) {
    val participants = detail?.participants.orEmpty()
    val activeCount = participants.count { it.isActive }
    val session = detail?.session
    val effectiveStatus = session?.status
        ?: runCatching { SessionStatus.valueOf(localSession.status) }.getOrDefault(SessionStatus.COLLECTING)
    val canEditSession = effectiveStatus == SessionStatus.COLLECTING || effectiveStatus == SessionStatus.GENERATED
    val effectiveExpected = if (session != null) {
        session.expectedParticipants
    } else {
        localSession.expectedParticipants
    }
    val progressState = computePartyProgress(
        activeCount = activeCount,
        totalCount = participants.size,
        expectedParticipants = effectiveExpected,
    )
    val isSelfJoined = isOrganizerInParticipants(participants, myNickname)
    val generationStartMs = remember(isGenerating) {
        if (isGenerating) System.nanoTime() / 1_000_000L else 0L
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Signature receipt session overview card
            item {
                val receiptCode = (session?.shareCode ?: localSession.shareCode)
                    .trim()
                    .takeIf { it.isNotEmpty() }
                    ?.let { "NO.${it.take(8).uppercase()}" }
                val modeLabel = if ((session?.mode?.name ?: localSession.mode) == "COMBO") {
                    "吃完顺便玩"
                } else {
                    "只吃顿饭"
                }
                val stampText = if (effectiveStatus == SessionStatus.COLLECTING) {
                    "收集中"
                } else {
                    statusLabel(effectiveStatus.name)
                }
                val stampTint = when (effectiveStatus) {
                    SessionStatus.COLLECTING -> HeroAccent
                    SessionStatus.COMPLETED -> TextMuted
                    else -> GatherPointThemeTokens.extendedColors.safeFg
                }
                val countLabel = if (effectiveExpected != null && effectiveExpected > 0) {
                    "${participants.size}/$effectiveExpected"
                } else {
                    "$activeCount/${participants.size}"
                }

                ReceiptCard(
                    showTopTeeth = true,
                    showBottomTeeth = true,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Masthead
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "聚点 · 聚会清单",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp,
                                ),
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (receiptCode != null) {
                                Text(
                                    text = receiptCode,
                                    style = MaterialTheme.typography.labelSmall.monoTabularNums(),
                                    color = TextMuted,
                                    maxLines = 1,
                                )
                            }
                            if (canEditSession) {
                                Surface(
                                    shape = RoundedCornerShape(RadiusControl),
                                    color = BgSubtle,
                                    border = BorderStroke(1.dp, BorderHairline),
                                    shadowElevation = 0.dp,
                                    tonalElevation = 0.dp,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 32.dp)
                                        .clip(RoundedCornerShape(RadiusControl))
                                        .clickable(onClick = onOpenEditSession),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(Icons.Outlined.Edit, contentDescription = "编辑聚会", tint = TextSecondary, modifier = Modifier.size(13.dp))
                                        Text("编辑", style = MaterialTheme.typography.labelMedium, color = TextPrimary, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }

                        ReceiptDashedDivider()

                        // Title + stamp badge
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = session?.title ?: localSession.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            ReceiptStampBadge(
                                text = stampText,
                                tint = stampTint,
                            )
                        }

                        // Key-value receipt ledger
                        ReceiptLedgerBox {
                            ReceiptLedgerRow(label = "城市", value = session?.city ?: localSession.city)
                            ReceiptLedgerRow(
                                label = "时间",
                                value = NativeHelpers.formatIsoTimeShort(session?.targetTime ?: localSession.targetTime),
                                showTopDivider = true,
                            )
                            ReceiptLedgerRow(label = "玩法", value = modeLabel, valueColor = BrandPrimary, showTopDivider = true)
                            if (detail?.weatherSnapshot != null) {
                                val w = detail.weatherSnapshot
                                ReceiptLedgerRow(
                                    label = "天气",
                                    value = "${w.text} ${w.tempC.toInt()}°",
                                    valueColor = if (w.isRainyOrExtreme) GatherPointThemeTokens.extendedColors.warnFg else GatherPointThemeTokens.extendedColors.safeFg,
                                    showTopDivider = true,
                                )
                            }
                            ReceiptLedgerRow(label = "当前人数", value = countLabel, isMonoValue = true, showTopDivider = true)
                        }

                        if (detail?.weatherSnapshot != null && detail.weatherSnapshot.advice.isNotBlank()) {
                            val w = detail.weatherSnapshot
                            WarmPill(
                                text = w.advice,
                                tone = if (w.isRainyOrExtreme) WarmPillTone.Warn else WarmPillTone.Safe,
                            )
                        }

                        ReceiptDashedDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SecondaryActionButton(text = "复制链接", onClick = onCopyInviteLink, leadingIcon = Icons.Outlined.ContentCopy, modifier = Modifier.weight(1f))
                            SecondaryActionButton(text = "扫码填表", onClick = onOpenQrModal, leadingIcon = Icons.Outlined.QrCode2, modifier = Modifier.weight(1f))
                        }
                        SecondaryActionButton(text = "复制催填文案", onClick = onCopyInviteCopy, leadingIcon = Icons.Outlined.Group, modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            // Quick import entry
            item {
                PorcelainCard(backgroundColor = BrandTint, onClick = onOpenImportDrawer) {
                    Row(
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = BrandPrimary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "导入群聊文字 / 截图",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = BrandPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text("自动提取出发地、预算和忌口，确认后再加入名单", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
            }

            // View generated plans shortcut when returning to lobby
            if (plansAvailable) {
                item {
                    PorcelainCard(backgroundColor = GatherPointThemeTokens.extendedColors.safeBg, onClick = onViewPlans) {
                        Row(
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("已有算好的公平方案", style = MaterialTheme.typography.titleMedium, color = GatherPointThemeTokens.extendedColors.safeFg)
                            Text("去查看 ›", style = MaterialTheme.typography.labelLarge, color = GatherPointThemeTokens.extendedColors.safeFg)
                        }
                    }
                }
            }

            // Async generation progress card (visible immediately on click with slow-first fake curve)
            if (isGenerating) {
                item(key = "generation_progress") {
                    PartyGenerationProgressCard(
                        backendStage = generatingJob?.stage,
                        backendStageMessage = generatingJob?.stageMessage,
                        backendProgressPercent = generatingJob?.progressPercent ?: 0,
                        isFinishing = isFinishingProgress,
                        startedAtMs = generationStartMs,
                    )
                }
            }

            // Conflict relaxation card (up to 3 actionable buttons!)
            if (conflictPayload != null) {
                item {
                    PorcelainCard(
                        backgroundColor = GatherPointThemeTokens.extendedColors.warnBg,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.WarningAmber,
                                        contentDescription = null,
                                        tint = GatherPointThemeTokens.extendedColors.warnFg,
                                    )
                                    Text(
                                        text = "当前条件暂时凑不出合适好店",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = GatherPointThemeTokens.extendedColors.warnFg,
                                    )
                                }
                                IconButton(onClick = onDismissConflict, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = TextSecondary)
                                }
                            }
                            Text(
                                text = conflictPayload.reason,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                            )
                            conflictPayload.relaxationOptions.take(3).forEach { opt ->
                                PrimaryActionButton(
                                    text = opt.label,
                                    onClick = { onApplyRelaxation(opt.patchPayload) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            // Dismissible error notice with retry
            if (!errorMessage.isNullOrBlank()) {
                item {
                    DismissibleErrorBanner(
                        message = errorMessage,
                        onDismiss = onDismissError,
                        onRetry = onRetry,
                    )
                }
            }

            // Progress & members header
            item {
                PorcelainCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = progressState.label,
                                    style = MaterialTheme.typography.titleMedium.tabularNums(),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (isAutoSyncing && participants.isNotEmpty()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(GatherPointThemeTokens.extendedColors.safeFg),
                                        )
                                        Text(
                                            text = "自动同步中",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted,
                                        )
                                    }
                                }
                            }
                            TextButton(
                                onClick = onOpenAddMember,
                                contentPadding = PaddingValues(start = 8.dp, top = 4.dp, end = 0.dp, bottom = 4.dp),
                                modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 36.dp),
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, tint = BrandPrimary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("添加同伴", style = MaterialTheme.typography.labelLarge, color = BrandPrimary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        LinearProgressIndicator(
                            progress = { progressState.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(RadiusTag)),
                            color = BrandPrimary,
                            trackColor = BgSubtle,
                        )
                        if (!isSelfJoined && !(isLoading && participants.isEmpty())) {
                            Surface(
                                shape = RoundedCornerShape(RadiusControl),
                                color = BrandTint.copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, BrandPrimary.copy(alpha = 0.25f)),
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(RadiusControl))
                                    .clickable(enabled = !isSelfJoining, onClick = onJoinSelf),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "你还没在名单里",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                    )
                                    Text(
                                        text = if (isSelfJoining) "加入中…" else "把我加入名单 ›",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = BrandPrimary,
                                    )
                                }
                            }
                        }
                        if (isLoading && participants.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = BrandPrimary, modifier = Modifier.size(28.dp))
                            }
                        } else if (participants.isEmpty()) {
                            Text(
                                text = "还没有人加入，点「把我加入名单」、导入群聊或分享链接邀请大家填写。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    }
                }
            }

            items(participants, key = { it.id }) { member ->
                val isSelf = member.nickname.trim().equals(myNickname.trim(), ignoreCase = true)
                ParticipantRowCard(
                    member = member,
                    isSelf = isSelf,
                    onEdit = { onEditMember(member) },
                    onToggleActive = { checked -> onToggleMemberActive(member, checked) },
                    onDelete = { onDeleteMember(member) },
                )
            }
        }

        // Sticky bottom CTA
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter),
            color = BgCanvas.copy(alpha = 0.96f),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(thickness = 1.dp, color = BorderHairline)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    val ctaShape = RoundedCornerShape(RadiusControl)
                    when (resolveLobbyCtaVisualState(activeCount, isGenerating)) {
                        LobbyCtaVisualState.GUIDE_WAIT -> {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 44.dp),
                                shape = ctaShape,
                                color = BgCanvas,
                                border = BorderStroke(1.dp, BorderHairline),
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Groups,
                                        contentDescription = null,
                                        tint = TextMuted,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = startPlanButtonLabel(activeCount, isGenerating = false),
                                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                                        color = TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        LobbyCtaVisualState.GENERATING -> {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 44.dp),
                                shape = ctaShape,
                                color = BrandTint,
                                border = BorderStroke(1.dp, BrandPrimary.copy(alpha = 0.35f)),
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp,
                                        color = HeroAccent,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = startPlanButtonLabel(activeCount, isGenerating = true),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = HeroAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        LobbyCtaVisualState.READY_HERO -> {
                            HeroActionButton(
                                text = startPlanButtonLabel(activeCount, isGenerating = false),
                                onClick = onStartGenerate,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParticipantRowCard(
    member: ParticipantItem,
    isSelf: Boolean = false,
    onEdit: () -> Unit,
    onToggleActive: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    PorcelainCard(
        backgroundColor = if (member.isActive) BgSurface else BgSubtle,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (member.isActive) BrandTint else BorderHairline),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = member.nickname.take(1).ifBlank { "友" },
                        style = MaterialTheme.typography.titleMedium,
                        color = if (member.isActive) BrandPrimary else TextSecondary,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = member.nickname,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (member.isActive) TextPrimary else TextMuted,
                        )
                        if (isSelf) {
                            GpMemberTag(text = "我", isSelf = true)
                        }
                        WarmPill(text = sourceLabel(member.source), tone = WarmPillTone.Subtle)
                    }
                    Text(
                        text = "${member.originName} · ${travelModeLabel(member.travelMode)} · 人均≤¥${member.budgetMax}",
                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(
                    checked = member.isActive,
                    onCheckedChange = onToggleActive,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = BrandPrimary,
                    ),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (member.hardAvoidTags.isEmpty()) {
                        WarmPill(text = "无忌口", tone = WarmPillTone.Safe)
                    } else {
                        member.hardAvoidTags.forEach { tag ->
                            WarmPill(text = hardAvoidLabel(tag), tone = WarmPillTone.Danger)
                        }
                    }
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Edit, contentDescription = "编辑", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "移除", tint = TextMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
