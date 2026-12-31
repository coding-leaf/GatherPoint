package com.gatherpoint.mvp.feature.party

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.SessionMode
import com.gatherpoint.mvp.core.network.TimeSlot
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.CityPickerSheet
import com.gatherpoint.mvp.core.ui.DEFAULT_ORGANIZER_NICKNAME
import com.gatherpoint.mvp.core.ui.GpChoiceChip
import com.gatherpoint.mvp.core.ui.GpInputField
import com.gatherpoint.mvp.core.ui.GpMemberTag
import com.gatherpoint.mvp.core.ui.GpSegmentedSwitch
import com.gatherpoint.mvp.core.ui.HeroAccent
import com.gatherpoint.mvp.core.ui.HeroActionButton
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.OrganizerProfile
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.RadiusCard
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusTag
import com.gatherpoint.mvp.core.ui.SavedQuickPlace
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.tabularNums
import java.time.LocalDateTime
import java.time.ZoneId

private val PartyTopControlHeight = 40.dp
private val DecisionWheelBlushBg = Color(0xFFFFF7F2)

@Composable
internal fun PartyTopSwitcherBar(
    sessions: List<LocalSessionEntity>,
    activeSession: LocalSessionEntity?,
    menuExpanded: Boolean,
    onToggleMenu: (Boolean) -> Unit,
    onSelectSession: (LocalSessionEntity) -> Unit,
    onCreateNew: () -> Unit,
    onRefresh: (() -> Unit)?,
    onOpenDecisionWheel: () -> Unit,
    isRefreshing: Boolean = false,
) {
    val controlShape = RoundedCornerShape(RadiusControl)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            Surface(
                shape = controlShape,
                color = BgSurface,
                border = BorderStroke(1.dp, BorderHairline),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .height(PartyTopControlHeight)
                    .clip(controlShape)
                    .clickable(role = Role.Button) { onToggleMenu(true) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Outlined.Group, contentDescription = null, tint = HeroAccent, modifier = Modifier.size(16.dp))
                    Text(
                        text = activeSession?.title ?: "新建聚会",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "切换聚会", tint = TextSecondary, modifier = Modifier.size(16.dp))
                }
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { onToggleMenu(false) },
                containerColor = BgSurface,
            ) {
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, tint = BrandPrimary)
                            Text("新建聚会", color = BrandPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    },
                    onClick = onCreateNew,
                )
                if (sessions.isNotEmpty()) {
                    HorizontalDivider(color = BgSubtle)
                    sessions.forEach { item ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = if (item.sessionId == activeSession?.sessionId) BrandPrimary else TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${item.city} · ${statusLabel(item.status)} · ${NativeHelpers.formatIsoTimeShort(item.targetTime)}",
                                        style = MaterialTheme.typography.labelSmall.tabularNums(),
                                        color = TextMuted,
                                    )
                                }
                            },
                            onClick = { onSelectSession(item) },
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                shape = controlShape,
                color = DecisionWheelBlushBg,
                border = BorderStroke(1.dp, HeroAccent.copy(alpha = 0.40f)),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .height(PartyTopControlHeight)
                    .clip(controlShape)
                    .clickable(role = Role.Button, onClick = onOpenDecisionWheel),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Outlined.Casino, contentDescription = null, tint = HeroAccent, modifier = Modifier.size(16.dp))
                    Text(
                        text = "今天吃什么",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = HeroAccent,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            if (onRefresh != null) {
                Surface(
                    shape = controlShape,
                    color = BgSurface,
                    border = BorderStroke(1.dp, BorderHairline),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .size(PartyTopControlHeight)
                        .clip(controlShape)
                        .clickable(enabled = !isRefreshing, role = Role.Button, onClick = onRefresh),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isRefreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = HeroAccent)
                        } else {
                            Icon(Icons.Outlined.Refresh, contentDescription = "刷新", tint = TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CreateSessionLobbyContent(
    title: String,
    onTitleChange: (String) -> Unit,
    city: String,
    onCityChange: (String) -> Unit,
    presetIndex: Int,
    onPresetSelect: (Int) -> Unit,
    customTargetTime: String,
    onCustomTargetTimeChange: (String) -> Unit,
    timeSlot: TimeSlot,
    onTimeSlotChange: (TimeSlot) -> Unit,
    mode: SessionMode,
    onModeChange: (SessionMode) -> Unit,
    expectedParticipants: Int?,
    onExpectedParticipantsChange: (Int?) -> Unit,
    includeSelf: Boolean,
    onIncludeSelfChange: (Boolean) -> Unit,
    organizerProfile: OrganizerProfile,
    resolvedOrigin: GeoCandidate?,
    sameCityPinnedPlaces: List<SavedQuickPlace>,
    isLocatingOrigin: Boolean,
    onLocateSelfOrigin: () -> Unit,
    onSelectQuickPlaceOrigin: (SavedQuickPlace) -> Unit,
    onEditSelfProfile: () -> Unit,
    isCreating: Boolean,
    isParsingImage: Boolean,
    errorMessage: String?,
    onDismissError: () -> Unit,
    onCancel: (() -> Unit)?,
    onPickScreenshot: () -> Unit,
    onCreate: () -> Unit,
) {
    val context = LocalContext.current
    var showCityPicker by remember { mutableStateOf(false) }
    val presetLabels = listOf("今晚 18:30", "明午 12:00", "周六 18:30")
    val friendlyTimeText = remember(customTargetTime) { formatFriendlyPartyTime(customTargetTime) }

    fun openDateTimePickers() {
        val currentLdt = parseIsoToLocalDateTimeOrNull(customTargetTime)
            ?: LocalDateTime.now(ZoneId.of("Asia/Shanghai")).withSecond(0).withNano(0)
        DatePickerDialog(
            context,
            { _, year, monthZeroBased, dayOfMonth ->
                TimePickerDialog(
                    context,
                    { _, hourOfDay, minute ->
                        onCustomTargetTimeChange(
                            buildIsoFromLocalDateTime(
                                year = year,
                                month = monthZeroBased + 1,
                                dayOfMonth = dayOfMonth,
                                hour = hourOfDay,
                                minute = minute,
                            ),
                        )
                    },
                    currentLdt.hour,
                    currentLdt.minute,
                    true,
                ).show()
            },
            currentLdt.year,
            currentLdt.monthValue - 1,
            currentLdt.dayOfMonth,
        ).show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Quick scenario templates to eliminate cold empty-form feel
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("快捷模板", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PARTY_QUICK_TEMPLATES.forEach { tpl ->
                    val isSelected = title == tpl.title && timeSlot == tpl.timeSlot && mode == tpl.mode
                    Surface(
                        shape = RoundedCornerShape(RadiusCard),
                        color = if (isSelected) BrandTint else BgSurface,
                        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) BrandPrimary else BorderHairline),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                        modifier = Modifier
                            .width(152.dp)
                            .defaultMinSize(minHeight = 84.dp)
                            .clip(RoundedCornerShape(RadiusCard))
                            .clickable {
                                onTitleChange(tpl.title)
                                onPresetSelect(tpl.presetTimeIndex)
                                onTimeSlotChange(tpl.timeSlot)
                                onModeChange(tpl.mode)
                                Toast.makeText(context, "已填入「${tpl.title}」", Toast.LENGTH_SHORT).show()
                            },
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            WarmPill(text = tpl.badge, tone = if (isSelected) WarmPillTone.Brand else WarmPillTone.Subtle)
                            Text(
                                text = tpl.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isSelected) BrandPrimary else TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = tpl.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Screenshot pre-session quick import card (zero empty sessions!)
        PorcelainCard(backgroundColor = BrandTint, onClick = if (isParsingImage) null else onPickScreenshot) {
            Row(
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(RadiusControl))
                        .background(BgSurface)
                        .border(1.dp, BorderHairline, RoundedCornerShape(RadiusControl)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isParsingImage) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = BrandPrimary, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.Image, contentDescription = null, tint = BrandPrimary)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isParsingImage) "正在识别群聊截图…" else "上传微信群聊截图一键发起",
                        style = MaterialTheme.typography.titleMedium,
                        color = BrandPrimary,
                    )
                    Text("先预览提取名单，确认后再创建聚会", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }

        PorcelainCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GpInputField(
                    value = title,
                    onValueChange = onTitleChange,
                    label = "聚会名称",
                    placeholder = "例如：周五湖滨吃牛肉锅",
                    singleLine = true,
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("城市", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Surface(
                        shape = RoundedCornerShape(RadiusControl),
                        color = BgSubtle,
                        border = BorderStroke(1.dp, BorderHairline),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 42.dp)
                            .clip(RoundedCornerShape(RadiusControl))
                            .clickable { showCityPicker = true },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = BrandPrimary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = city.ifBlank { "请选择城市" },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (city.isBlank()) TextMuted else TextPrimary,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("切换", style = MaterialTheme.typography.labelMedium, color = BrandPrimary)
                                Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = BrandPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("聚会时间", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        presetLabels.forEachIndexed { idx, label ->
                            GpChoiceChip(
                                text = label,
                                selected = presetIndex == idx,
                                onClick = { onPresetSelect(idx) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                minHeight = 36.dp,
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(RadiusControl),
                        color = BgSubtle,
                        border = BorderStroke(1.dp, BorderHairline),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 42.dp)
                            .clip(RoundedCornerShape(RadiusControl))
                            .clickable(onClick = ::openDateTimePickers),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Outlined.Schedule, contentDescription = null, tint = BrandPrimary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = friendlyTimeText,
                                    style = MaterialTheme.typography.bodyMedium.tabularNums(),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text("改时间 ▾", style = MaterialTheme.typography.labelMedium, color = BrandPrimary)
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("时段", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TimeSlot.entries.forEach { slot ->
                            GpChoiceChip(
                                text = timeSlotLabel(slot),
                                selected = timeSlot == slot,
                                onClick = { onTimeSlotChange(slot) },
                                modifier = Modifier.weight(1f),
                                minHeight = 40.dp,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("这次怎么约", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    GpSegmentedSwitch(
                        options = listOf("只吃顿饭", "吃完顺便玩"),
                        selectedIndex = if (mode == SessionMode.COMBO) 1 else 0,
                        onSelect = { idx -> onModeChange(if (idx == 1) SessionMode.COMBO else SessionMode.DINING_ONLY) },
                    )
                    Text(
                        text = if (mode == SessionMode.COMBO) "正餐 + 步行可达的咖啡/KTV/桌游/电影等" else "专心聚餐，按大家出发地找公平好店",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("预计人数", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        EXPECTED_PARTICIPANT_PRESETS.forEach { preset ->
                            GpChoiceChip(
                                text = preset?.let { "${it}人" } ?: "不限",
                                selected = expectedParticipants == preset,
                                onClick = { onExpectedParticipantsChange(preset) },
                                minHeight = 36.dp,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                    Text("仅作凑局进度参考，临时多来朋友最多仍可加至 8 人", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }

        PorcelainCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "我的参与信息",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        Text(
                            text = if (includeSelf) "我也参加，自动加入名单" else "本次仅帮忙组织，暂不入列",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    Switch(
                        checked = includeSelf,
                        onCheckedChange = onIncludeSelfChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = BrandPrimary,
                        ),
                    )
                }

                AnimatedVisibility(visible = includeSelf) {
                    val cleanNickname = organizerProfile.nickname.trim().ifBlank { DEFAULT_ORGANIZER_NICKNAME }
                    val isDefaultNickname = cleanNickname == DEFAULT_ORGANIZER_NICKNAME
                    val avoidSummary = if (organizerProfile.hardAvoidTags.isEmpty()) {
                        "无忌口"
                    } else {
                        organizerProfile.hardAvoidTags.joinToString("、") { hardAvoidLabel(it) }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HorizontalDivider(thickness = 1.dp, color = BorderHairline)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = cleanNickname,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                GpMemberTag(text = "我", isSelf = true)
                                if (isDefaultNickname) {
                                    Text(
                                        text = "改为微信常用昵称 ›",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BrandPrimary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(RadiusTag))
                                            .clickable(onClick = onEditSelfProfile)
                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Text(
                                text = "改资料",
                                style = MaterialTheme.typography.labelMedium,
                                color = BrandPrimary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(RadiusControl))
                                    .clickable(onClick = onEditSelfProfile)
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = if (resolvedOrigin != null) BrandPrimary else TextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = resolvedOrigin?.name
                                    ?: "未选「${city.ifBlank { "当前城市" }}」出发地",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (resolvedOrigin != null) TextPrimary else TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "${travelModeLabel(organizerProfile.travelMode)} · 人均≤¥${organizerProfile.budgetMax} · $avoidSummary",
                            style = MaterialTheme.typography.bodySmall.tabularNums(),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GpChoiceChip(
                                text = if (isLocatingOrigin) "定位中…" else "当前定位",
                                selected = false,
                                enabled = !isLocatingOrigin,
                                onClick = onLocateSelfOrigin,
                                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
                                minHeight = 36.dp,
                            )
                            sameCityPinnedPlaces.forEach { place ->
                                GpChoiceChip(
                                    text = place.label,
                                    selected = resolvedOrigin?.name == place.name &&
                                        resolvedOrigin.gcj02Lat == place.gcj02Lat &&
                                        resolvedOrigin.gcj02Lng == place.gcj02Lng,
                                    onClick = { onSelectQuickPlaceOrigin(place) },
                                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
                                    minHeight = 36.dp,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            DismissibleErrorBanner(
                message = errorMessage,
                onDismiss = onDismissError,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (onCancel != null) {
                SecondaryActionButton(
                    text = "返回当前聚会",
                    onClick = onCancel,
                    modifier = Modifier.weight(1f),
                )
            }
            HeroActionButton(
                text = if (isCreating) "创建中…" else "发起聚会",
                onClick = onCreate,
                enabled = !isCreating,
                modifier = Modifier.weight(1.4f),
            )
        }

        Spacer(Modifier.height(16.dp))
    }

    if (showCityPicker) {
        CityPickerSheet(
            currentCity = city,
            onSelectCity = { picked ->
                onCityChange(picked)
                showCityPicker = false
            },
            onDismiss = { showCityPicker = false },
        )
    }
}
