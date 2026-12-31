package com.gatherpoint.mvp.feature.assistant

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.network.AiSessionDraftCard
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.ParticipantDraft
import com.gatherpoint.mvp.core.network.TravelMode
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.DangerFg
import com.gatherpoint.mvp.core.ui.GpInputField
import com.gatherpoint.mvp.core.ui.GpSheetActionBar
import com.gatherpoint.mvp.core.ui.GpSheetHeader
import com.gatherpoint.mvp.core.ui.InkPrimary
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.RadiusCard
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusSheet
import com.gatherpoint.mvp.core.ui.SafeFg
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.tabularNums
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ThreadHistorySheet(
    records: List<AssistantThreadRecord>,
    activeThreadId: String?,
    onSelectThread: (String) -> Unit,
    onDeleteThread: (String) -> Unit,
    onNewThread: () -> Unit,
    onRefreshCurrent: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = RadiusSheet, topEnd = RadiusSheet),
        containerColor = BgCanvas,
        modifier = Modifier.statusBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.7f),
        ) {
            GpSheetHeader(
                title = "最近对话",
                subtitle = "本机保留近 10 条话题，云端记录保存 7 天",
                onDismiss = onDismiss,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SecondaryActionButton(
                    text = "新对话",
                    leadingIcon = Icons.Outlined.Add,
                    onClick = {
                        onDismiss()
                        onNewThread()
                    },
                    modifier = Modifier.weight(1f),
                )
                if (!activeThreadId.isNullOrBlank()) {
                    SecondaryActionButton(
                        text = "刷新当前对话",
                        leadingIcon = Icons.Outlined.History,
                        onClick = {
                            onDismiss()
                            onRefreshCurrent()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (records.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "暂无最近对话记录",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(items = records, key = { it.threadId }) { record ->
                        val isActive = record.threadId == activeThreadId
                        Surface(
                            shape = RoundedCornerShape(RadiusCard),
                            color = if (isActive) BrandTint else BgSurface,
                            border = if (isActive) BorderStroke(1.5.dp, BrandPrimary) else BorderStroke(1.dp, BorderHairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(RadiusCard))
                                .clickable(role = Role.Button) {
                                    onDismiss()
                                    onSelectThread(record.threadId)
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = record.title.ifBlank { "对话" },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (isActive) {
                                            WarmPill(text = "当前", tone = WarmPillTone.Brand)
                                        }
                                    }
                                    val meta = buildList {
                                        if (record.city.isNotBlank()) add(record.city)
                                        record.updatedAt.takeIf { it.isNotBlank() }?.let { raw ->
                                            val formatted = NativeHelpers.formatIsoTimeShort(raw)
                                            if (formatted != "--") add(formatted)
                                        }
                                    }.joinToString(" · ")
                                    if (meta.isNotBlank()) {
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelMedium.tabularNums(),
                                            color = TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onDeleteThread(record.threadId) },
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "删除此对话",
                                        tint = TextMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LinkSessionSheet(
    sessions: List<LocalSessionEntity>,
    linkedSessionId: String?,
    onSelectSession: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = RadiusSheet, topEnd = RadiusSheet),
        containerColor = BgCanvas,
        modifier = Modifier.statusBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.65f),
        ) {
            GpSheetHeader(
                title = "关联聚会",
                subtitle = "关联后助手可读取该场忌口与预算，也能直接更新",
                onDismiss = onDismiss,
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (linkedSessionId != null) {
                    item(key = "unlink_row") {
                        Surface(
                            shape = RoundedCornerShape(RadiusCard),
                            color = BgSurface,
                            border = BorderStroke(1.dp, BorderHairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(RadiusCard))
                                .clickable(role = Role.Button) {
                                    onSelectSession(null)
                                    onDismiss()
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LinkOff,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "取消关联（切回自由对话）",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary,
                                )
                            }
                        }
                    }
                }

                if (sessions.isEmpty()) {
                    item(key = "empty_sessions") {
                        PorcelainCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Groups,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "本机暂无聚会，可先在聚点页发起一场",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                } else {
                    items(items = sessions, key = { it.sessionId }) { session ->
                        val isSelected = session.sessionId == linkedSessionId
                        Surface(
                            shape = RoundedCornerShape(RadiusCard),
                            color = if (isSelected) BrandTint else BgSurface,
                            border = if (isSelected) BorderStroke(1.5.dp, BrandPrimary) else BorderStroke(1.dp, BorderHairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(RadiusCard))
                                .clickable(role = Role.Button) {
                                    onSelectSession(session.sessionId)
                                    onDismiss()
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = session.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val statusLabel = when (session.status) {
                                        "COLLECTING" -> "收集中"
                                        "GENERATED" -> "已出方案"
                                        "CONFIRMED" -> "已定案"
                                        else -> session.status
                                    }
                                    Text(
                                        text = "${session.city} · $statusLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (isSelected) {
                                    WarmPill(text = "已关联", tone = WarmPillTone.Brand)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DraftOriginConfirmSheet(
    draft: AiSessionDraftCard,
    resolvedCity: String,
    isSubmitting: Boolean,
    onSearchGeo: suspend (city: String, keyword: String) -> List<GeoCandidate>,
    onConfirm: (resolvedParticipants: List<ParticipantDraft>, skippedCount: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val participants = remember(draft.draftId) {
        mutableStateListOf<ParticipantDraft>().apply { addAll(draft.participants) }
    }
    var skippedIndices by remember(draft.draftId) { mutableStateOf(setOf<Int>()) }
    var editingIndex by remember(draft.draftId) { mutableStateOf<Int?>(null) }
    var searchKeyword by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<GeoCandidate>>(emptyList()) }
    var searchError by remember { mutableStateOf<String?>(null) }

    val readyCount = participants.indices.count { idx ->
        idx !in skippedIndices && hasValidOriginCoords(participants[idx])
    }
    val unresolvedActiveCount = participants.indices.count { idx ->
        idx !in skippedIndices && !hasValidOriginCoords(participants[idx])
    }

    fun triggerSearch() {
        val kw = searchKeyword.trim()
        if (kw.isEmpty() || isSearching) return
        scope.launch {
            isSearching = true
            searchError = null
            runCatching {
                onSearchGeo(resolvedCity, kw)
            }.onSuccess { list ->
                searchResults = list
                if (list.isEmpty()) {
                    searchError = "未找到匹配地点，请换个关键词"
                }
            }.onFailure { err ->
                searchResults = emptyList()
                searchError = err.message?.takeIf { it.isNotBlank() && it.length < 30 }
                    ?: "搜索暂不可用，请重试"
            }
            isSearching = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = RadiusSheet, topEnd = RadiusSheet),
        containerColor = BgCanvas,
        modifier = Modifier.statusBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f),
        ) {
            GpSheetHeader(
                title = "确认同伴出发地",
                subtitle = "$resolvedCity · 补齐坐标后才会参与公平测算",
                onDismiss = onDismiss,
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(participants) { idx, p ->
                    val isSkipped = idx in skippedIndices
                    val hasCoords = hasValidOriginCoords(p)
                    val isEditing = editingIndex == idx
                    val originHint = (p.originName ?: p.originText).orEmpty().trim()

                    PorcelainCard(
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = p.nickname,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isSkipped) TextMuted else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val meta = buildList {
                                    add(
                                        when (p.travelMode) {
                                            TravelMode.TRANSIT -> "地铁公交"
                                            TravelMode.TAXI -> "打车"
                                            TravelMode.DRIVING -> "自驾"
                                            TravelMode.WALKING -> "步行"
                                        },
                                    )
                                    p.budgetMax?.let { add("≤¥$it") }
                                }.joinToString(" · ")
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.labelMedium.tabularNums(),
                                    color = TextSecondary,
                                )
                            }
                            when {
                                isSkipped -> WarmPill(text = "暂不带入", tone = WarmPillTone.Subtle)
                                hasCoords -> WarmPill(text = "已定位", tone = WarmPillTone.Safe)
                                else -> WarmPill(text = "待补出发地", tone = WarmPillTone.Warn)
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        if (isSkipped) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = originHint.ifBlank { "未填出发地" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = { skippedIndices = skippedIndices - idx },
                                    modifier = Modifier.defaultMinSize(minHeight = 36.dp),
                                ) {
                                    Text(
                                        text = "恢复",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = BrandPrimary,
                                    )
                                }
                            }
                        } else if (hasCoords) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = SafeFg,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = originHint.ifBlank { "已选出发地" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = {
                                        editingIndex = if (isEditing) null else idx
                                        searchKeyword = originHint
                                        searchResults = emptyList()
                                        searchError = null
                                    },
                                    modifier = Modifier.defaultMinSize(minHeight = 36.dp),
                                ) {
                                    Text(
                                        text = if (isEditing) "收起" else "更换",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextSecondary,
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LocationOn,
                                    contentDescription = null,
                                    tint = BrandPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = originHint.ifBlank { "未识别到出发地" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(RadiusControl),
                                    color = BrandTint,
                                    border = BorderStroke(1.dp, BrandPrimary.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 34.dp)
                                        .clip(RoundedCornerShape(RadiusControl))
                                        .clickable(role = Role.Button) {
                                            editingIndex = if (isEditing) null else idx
                                            searchKeyword = originHint
                                            searchResults = emptyList()
                                            searchError = null
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Search,
                                            contentDescription = null,
                                            tint = BrandPrimary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = if (isEditing) "收起搜索" else "搜索出发地",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = BrandPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(RadiusControl),
                                    color = BgSubtle,
                                    border = BorderStroke(1.dp, BorderHairline),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 34.dp)
                                        .clip(RoundedCornerShape(RadiusControl))
                                        .clickable(role = Role.Button) {
                                            skippedIndices = skippedIndices + idx
                                            if (editingIndex == idx) editingIndex = null
                                        },
                                ) {
                                    Text(
                                        text = "先跳过",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextSecondary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    )
                                }
                            }
                        }

                        if (isEditing && !isSkipped) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                GpInputField(
                                    value = searchKeyword,
                                    onValueChange = { searchKeyword = it },
                                    placeholder = "输入${resolvedCity}内地铁站或地标",
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { triggerSearch() }),
                                    modifier = Modifier.weight(1f),
                                )
                                Surface(
                                    shape = RoundedCornerShape(RadiusControl),
                                    color = if (searchKeyword.isNotBlank() && !isSearching) InkPrimary else BgSubtle,
                                    border = if (searchKeyword.isNotBlank() && !isSearching) null else BorderStroke(1.dp, BorderHairline),
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 56.dp, minHeight = 44.dp)
                                        .clip(RoundedCornerShape(RadiusControl))
                                        .clickable(
                                            enabled = searchKeyword.isNotBlank() && !isSearching,
                                            role = Role.Button,
                                        ) { triggerSearch() },
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (isSearching) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = BrandPrimary,
                                            )
                                        } else {
                                            Text(
                                                text = "搜索",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (searchKeyword.isNotBlank()) Color.White else TextMuted,
                                            )
                                        }
                                    }
                                }
                            }

                            if (!searchError.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = searchError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DangerFg,
                                )
                            }

                            if (searchResults.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(RadiusCard),
                                    color = BgCanvas,
                                    border = BorderStroke(1.dp, BorderHairline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        searchResults.take(5).forEachIndexed { rIdx, candidate ->
                                            if (rIdx > 0) {
                                                HorizontalDivider(
                                                    thickness = 1.dp,
                                                    color = BorderHairline,
                                                )
                                            }
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable(role = Role.Button) {
                                                        participants[idx] = p.copy(
                                                            originName = candidate.name,
                                                            originGcj02Lat = candidate.gcj02Lat,
                                                            originGcj02Lng = candidate.gcj02Lng,
                                                            needsOriginConfirm = false,
                                                        )
                                                        editingIndex = null
                                                        searchResults = emptyList()
                                                        searchError = null
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                            ) {
                                                Text(
                                                    text = candidate.name,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = TextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                val sub = listOf(candidate.district, candidate.address)
                                                    .filter { it.isNotBlank() }
                                                    .joinToString(" · ")
                                                if (sub.isNotBlank()) {
                                                    Text(
                                                        text = sub,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = TextSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            GpSheetActionBar(
                primaryText = draftActionButtonLabel(draft, isSubmitting),
                primaryLoading = isSubmitting,
                onPrimaryClick = {
                    val readyList = participants.filterIndexed { idx, p ->
                        idx !in skippedIndices && hasValidOriginCoords(p)
                    }
                    val skippedCount = participants.size - readyList.size
                    onConfirm(readyList, skippedCount)
                },
                secondaryText = "取消",
                onSecondaryClick = onDismiss,
                topContent = if (unresolvedActiveCount > 0 || readyCount > 0) {
                    {
                        Text(
                            text = if (unresolvedActiveCount > 0) {
                                "已就绪 $readyCount 人，仍有 $unresolvedActiveCount 人未定位（直接确认将跳过）"
                            } else {
                                "已就绪 $readyCount 人，确认后自动带入聚会名单"
                            },
                            style = MaterialTheme.typography.bodySmall.tabularNums(),
                            color = if (unresolvedActiveCount > 0) TextSecondary else SafeFg,
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}
