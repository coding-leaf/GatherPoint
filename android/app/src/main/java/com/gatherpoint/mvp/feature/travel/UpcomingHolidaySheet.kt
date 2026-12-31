package com.gatherpoint.mvp.feature.travel

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.network.UpcomingWindowItem
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BorderTintedSubtle
import com.gatherpoint.mvp.core.ui.GpSheetHeader
import com.gatherpoint.mvp.core.ui.InkPrimary
import com.gatherpoint.mvp.core.ui.RadiusCard
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusSheet
import com.gatherpoint.mvp.core.ui.RadiusTag
import com.gatherpoint.mvp.core.ui.SafeBg
import com.gatherpoint.mvp.core.ui.SafeFg
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarnBg
import com.gatherpoint.mvp.core.ui.WarnFg
import com.gatherpoint.mvp.core.ui.tabularNums

/**
 * Displays the next 14 days of offline-computed holidays, weekends, and makeup workdays
 * with one-tap handoff to Tab 2 pre-filled with the selected date.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UpcomingHolidaySheet(
    city: String,
    windows: List<UpcomingWindowItem>,
    onSelectDateForParty: (isoDate: String, label: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                .fillMaxHeight(0.72f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            GpSheetHeader(
                title = "未来 14 天可约局窗口",
                subtitle = "提前看清休假与调休补班日，选一天直接发起小聚",
                onDismiss = onDismiss,
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (windows.isEmpty()) {
                Surface(
                    color = BgSurface,
                    shape = RoundedCornerShape(RadiusCard),
                    border = BorderStroke(1.dp, BorderHairline),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = null,
                            tint = TextMuted,
                        )
                        Text(
                            text = "暂未获取到近期休假窗口，稍后下拉刷新即可查看",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(windows, key = { it.date }) { item ->
                        UpcomingWindowRow(
                            item = item,
                            onPlanClick = {
                                onDismiss()
                                onSelectDateForParty(item.date, "${city} · ${item.label}")
                            },
                        )
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun UpcomingWindowRow(
    item: UpcomingWindowItem,
    onPlanClick: () -> Unit,
) {
    val isMakeup = item.isMakeupWorkday && !item.isHoliday
    val dayHint = when (item.daysFromToday) {
        0 -> "今天"
        1 -> "明天"
        2 -> "后天"
        else -> "${item.daysFromToday} 天后"
    }
    val shortDate = item.date.takeLast(5) // MM-dd

    Surface(
        color = if (isMakeup) WarnBg else BgSurface,
        shape = RoundedCornerShape(RadiusCard),
        border = BorderStroke(1.dp, if (isMakeup) BorderTintedSubtle else BorderHairline),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "$shortDate ${item.weekdayLabel}",
                        style = MaterialTheme.typography.titleSmall.tabularNums(),
                        fontWeight = FontWeight.SemiBold,
                        color = if (isMakeup) WarnFg else TextPrimary,
                    )
                    Surface(
                        shape = RoundedCornerShape(RadiusTag),
                        color = if (isMakeup) BgSurface.copy(alpha = 0.72f) else SafeBg,
                        border = BorderStroke(
                            1.dp,
                            if (isMakeup) WarnFg.copy(alpha = 0.25f) else SafeFg.copy(alpha = 0.25f),
                        ),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                    ) {
                        Text(
                            text = dayHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isMakeup) WarnFg else SafeFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (isMakeup) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = WarnFg,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        text = if (isMakeup) "${item.label}（注意别忘定闹钟）" else item.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isMakeup) WarnFg else TextSecondary,
                    )
                }
            }

            if (item.isHoliday) {
                val actionShape = RoundedCornerShape(RadiusControl)
                Surface(
                    shape = actionShape,
                    color = InkPrimary,
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(actionShape)
                        .clickable(role = Role.Button, onClick = onPlanClick),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Groups,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "约这天局",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}
