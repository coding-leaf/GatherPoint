package com.gatherpoint.mvp.feature.party

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.location.LocationHelper
import com.gatherpoint.mvp.core.network.SessionMode
import com.gatherpoint.mvp.core.network.TimeSlot
import com.gatherpoint.mvp.core.network.UpdateSessionRequest
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.GpChoiceChip
import com.gatherpoint.mvp.core.ui.GpInputField
import com.gatherpoint.mvp.core.ui.GpSegmentedSwitch
import com.gatherpoint.mvp.core.ui.GpSheetActionBar
import com.gatherpoint.mvp.core.ui.GpSheetHeader
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusSheet
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.CityPickerSheet
import com.gatherpoint.mvp.core.ui.tabularNums
import java.time.LocalDateTime
import java.time.ZoneId

internal val EXPECTED_PARTICIPANT_PRESETS: List<Int?> = listOf(3, 4, 5, 6, 8, null)
private val EDIT_EXPECTED_PARTICIPANT_OPTIONS: List<Int?> = listOf(2, 3, 4, 5, 6, 7, 8, null)

internal fun buildEditSessionUpdateRequest(
    title: String,
    city: String,
    targetTime: String,
    timeSlot: TimeSlot,
    mode: SessionMode,
    expectedParticipants: Int?,
    originalExpectedParticipants: Int?,
): UpdateSessionRequest {
    val shouldClear = expectedParticipants == null && originalExpectedParticipants != null
    return UpdateSessionRequest(
        title = title.trim().ifBlank { "朋友小聚" },
        city = LocationHelper.ensureCitySuffix(city.trim().ifBlank { "杭州市" }),
        targetTime = normalizeIsoWithOffset(targetTime),
        timeSlot = timeSlot,
        mode = mode,
        expectedParticipants = expectedParticipants,
        clearExpectedParticipants = if (shouldClear) true else null,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun PartyEditSessionSheet(
    initialTitle: String,
    initialCity: String,
    initialTargetTime: String,
    initialTimeSlot: TimeSlot,
    initialMode: SessionMode,
    initialExpectedParticipants: Int?,
    participantsCount: Int,
    isSaving: Boolean,
    errorMessage: String?,
    onSave: (UpdateSessionRequest) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var city by remember(initialCity) { mutableStateOf(initialCity) }
    var targetTime by remember(initialTargetTime) { mutableStateOf(initialTargetTime) }
    var timeSlot by remember(initialTimeSlot) { mutableStateOf(initialTimeSlot) }
    var mode by remember(initialMode) { mutableStateOf(initialMode) }
    var expectedParticipants by remember(initialExpectedParticipants) {
        mutableStateOf(initialExpectedParticipants)
    }
    var showCityPicker by remember { mutableStateOf(false) }

    val cityChangedWithMembers = participantsCount > 0 &&
        LocationHelper.ensureCitySuffix(city) != LocationHelper.ensureCitySuffix(initialCity)
    val friendlyTimeText = remember(targetTime) { formatFriendlyPartyTime(targetTime) }

    fun openDateTimePickers() {
        val currentLdt = parseIsoToLocalDateTimeOrNull(targetTime)
            ?: LocalDateTime.now(ZoneId.of("Asia/Shanghai")).withSecond(0).withNano(0)
        DatePickerDialog(
            context,
            { _, year, monthZeroBased, dayOfMonth ->
                TimePickerDialog(
                    context,
                    { _, hourOfDay, minute ->
                        targetTime = buildIsoFromLocalDateTime(
                            year = year,
                            month = monthZeroBased + 1,
                            dayOfMonth = dayOfMonth,
                            hour = hourOfDay,
                            minute = minute,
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

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        containerColor = BgCanvas,
        shape = RoundedCornerShape(topStart = RadiusSheet, topEnd = RadiusSheet),
        modifier = Modifier.statusBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f),
        ) {
            GpSheetHeader(
                title = "编辑聚会",
                subtitle = "随时调整时间、人数或玩法",
                onDismiss = { if (!isSaving) onDismiss() },
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PorcelainCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        GpInputField(
                            value = title,
                            onValueChange = { title = it },
                            label = "聚会名称",
                            placeholder = "例如：周五湖滨吃牛肉锅",
                            singleLine = true,
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "城市",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                            )
                            Surface(
                                shape = RoundedCornerShape(RadiusControl),
                                color = BgSubtle,
                                border = BorderStroke(1.dp, BorderHairline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 42.dp)
                                    .clip(RoundedCornerShape(RadiusControl))
                                    .clickable { showCityPicker = true },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.LocationOn,
                                            contentDescription = null,
                                            tint = BrandPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = city.ifBlank { "请选择城市" },
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = if (city.isBlank()) TextMuted else TextPrimary,
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = "切换",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = BrandPrimary,
                                        )
                                        Icon(
                                            imageVector = Icons.Outlined.ChevronRight,
                                            contentDescription = null,
                                            tint = BrandPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }

                        if (cityChangedWithMembers) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(RadiusControl))
                                    .background(GatherPointThemeTokens.extendedColors.warnBg)
                                    .border(
                                        width = 1.dp,
                                        color = GatherPointThemeTokens.extendedColors.warnFg.copy(alpha = 0.25f),
                                        shape = RoundedCornerShape(RadiusControl),
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = GatherPointThemeTokens.extendedColors.warnFg,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "切换城市后，请核对已加入的 ${participantsCount} 位同伴出发地是否在同一城市",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = GatherPointThemeTokens.extendedColors.warnFg,
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "聚会时间",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                            )
                            Surface(
                                shape = RoundedCornerShape(RadiusControl),
                                color = BgSubtle,
                                border = BorderStroke(1.dp, BorderHairline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 42.dp)
                                    .clip(RoundedCornerShape(RadiusControl))
                                    .clickable(onClick = ::openDateTimePickers),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Schedule,
                                            contentDescription = null,
                                            tint = BrandPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = friendlyTimeText,
                                            style = MaterialTheme.typography.bodyMedium.tabularNums(),
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "改时间 ▾",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = BrandPrimary,
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "时段",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TimeSlot.entries.forEach { slot ->
                                    GpChoiceChip(
                                        text = timeSlotLabel(slot),
                                        selected = timeSlot == slot,
                                        onClick = { timeSlot = slot },
                                        modifier = Modifier.weight(1f),
                                        minHeight = 38.dp,
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "这次怎么约",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                            )
                            GpSegmentedSwitch(
                                options = listOf("只吃顿饭", "吃完顺便玩"),
                                selectedIndex = if (mode == SessionMode.COMBO) 1 else 0,
                                onSelect = { idx ->
                                    mode = if (idx == 1) SessionMode.COMBO else SessionMode.DINING_ONLY
                                },
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "预计人数（仅作进度参考，最多仍可加至 8 人）",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                EDIT_EXPECTED_PARTICIPANT_OPTIONS.forEach { option ->
                                    GpChoiceChip(
                                        text = option?.let { "${it}人" } ?: "不限",
                                        selected = expectedParticipants == option,
                                        onClick = { expectedParticipants = option },
                                        minHeight = 36.dp,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            GpSheetActionBar(
                primaryText = if (isSaving) "保存中…" else "保存修改",
                primaryLoading = isSaving,
                onPrimaryClick = {
                    onSave(
                        buildEditSessionUpdateRequest(
                            title = title,
                            city = city,
                            targetTime = targetTime,
                            timeSlot = timeSlot,
                            mode = mode,
                            expectedParticipants = expectedParticipants,
                            originalExpectedParticipants = initialExpectedParticipants,
                        ),
                    )
                },
                secondaryText = "取消",
                onSecondaryClick = onDismiss,
                topContent = if (!errorMessage.isNullOrBlank()) {
                    {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = GatherPointThemeTokens.extendedColors.dangerFg,
                        )
                    }
                } else {
                    null
                },
            )
        }
    }

    if (showCityPicker) {
        CityPickerSheet(
            currentCity = city,
            onSelectCity = { picked ->
                city = picked
                showCityPicker = false
            },
            onDismiss = { showCityPicker = false },
        )
    }
}
