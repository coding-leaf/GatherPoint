package com.gatherpoint.mvp.feature.party

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.tabularNums
import com.gatherpoint.mvp.core.work.StaggeredDeparturePlan

/**
 * Displays every participant's staggered absolute departure clock (`HH:mm`) so the group
 * can leave at different times and arrive together around `targetTime`.
 */
@Composable
internal fun StaggeredDepartureCard(
    plan: StaggeredDeparturePlan,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    PorcelainCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = BrandPrimary,
                    )
                    Text(
                        text = "全员错峰出发时刻表",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                }
                WarmPill(
                    text = "${plan.targetTimeLabel} 汇合",
                    tone = WarmPillTone.Brand,
                )
            }

            Text(
                text = if (plan.myDeparture != null) {
                    "按每人预估路程 + ${plan.bufferMinutes} 分钟缓冲倒推，你的建议出发时间已同步给提醒与桌面卡"
                } else {
                    "按每人预估路程 + ${plan.bufferMinutes} 分钟缓冲倒推；在上方点选本人身份即可自动适配你的提醒提前量"
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                plan.items.forEach { item ->
                    val rowBg = if (item.isMe) BrandTint else BgSubtle
                    Surface(
                        color = rowBg,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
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
                                        text = item.nickname,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (item.isMe) {
                                        WarmPill(text = "我", tone = WarmPillTone.Brand)
                                    } else if (item.isEarliest) {
                                        WarmPill(text = "最先出发", tone = WarmPillTone.Warn)
                                    }
                                }
                                Text(
                                    text = "${item.travelModeLabel}约 ${item.durationMinutes} 分钟",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${item.departAtLabel} 前",
                                    style = MaterialTheme.typography.titleSmall.tabularNums(),
                                    fontWeight = FontWeight.Bold,
                                    color = if (item.isMe) BrandPrimary else TextPrimary,
                                )
                                Text(
                                    text = "建议出门",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                )
                            }
                        }
                    }
                }
            }

            SecondaryActionButton(
                text = "复制错峰表发群",
                leadingIcon = Icons.Rounded.ContentCopy,
                onClick = {
                    NativeHelpers.copyToClipboard(context, "错峰出发时刻表", plan.summaryCopyText)
                    Toast.makeText(context, "已复制全员错峰出发时刻表", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
