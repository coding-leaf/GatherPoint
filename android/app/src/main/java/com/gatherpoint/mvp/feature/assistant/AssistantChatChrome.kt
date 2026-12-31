package com.gatherpoint.mvp.feature.assistant

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.RestaurantMenu
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Umbrella
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BorderTintedSubtle
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.GpChoiceChip
import com.gatherpoint.mvp.core.ui.GpInputField
import com.gatherpoint.mvp.core.ui.InkPrimary
import com.gatherpoint.mvp.core.ui.MissingPhotoPlaceholder
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.RadiusCard
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary

/**
 * Compact top utility strip for Tab 3 Life Chat:
 * city label + explicit linked-session chip + new thread / history / clear controls,
 * all standardized to strict 32.dp equal height and RadiusControl corners.
 */
@Composable
internal fun AssistantUtilityStrip(
    city: String,
    linkedSession: LocalSessionEntity?,
    onOpenLinkSessionSheet: () -> Unit,
    onUnlinkSession: () -> Unit,
    onStartNewConversation: () -> Unit,
    onOpenHistorySheet: () -> Unit,
    onRequestClearMemory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val controlShape = RoundedCornerShape(RadiusControl)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = city,
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (linkedSession != null) {
                Surface(
                    shape = controlShape,
                    color = BrandTint,
                    border = BorderStroke(1.dp, BrandPrimary.copy(alpha = 0.55f)),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .height(32.dp)
                        .clip(controlShape)
                        .clickable(role = Role.Button, onClick = onOpenLinkSessionSheet),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = "已关联：${linkedSession.title.take(8)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = BrandPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(controlShape)
                                .clickable(role = Role.Button, onClick = onUnlinkSession),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "取消关联聚会",
                                tint = BrandPrimary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            } else {
                Surface(
                    shape = controlShape,
                    color = BgSurface,
                    border = BorderStroke(1.dp, BorderHairline),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .height(32.dp)
                        .clip(controlShape)
                        .clickable(role = Role.Button, onClick = onOpenLinkSessionSheet),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Link,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "关联聚会",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            maxLines = 1,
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
                color = BgSurface,
                border = BorderStroke(1.dp, BorderHairline),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .height(32.dp)
                    .clip(controlShape)
                    .clickable(role = Role.Button, onClick = onStartNewConversation),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "新对话",
                        tint = TextPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "新对话",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        maxLines = 1,
                    )
                }
            }

            UtilityIconTile(
                icon = Icons.Outlined.History,
                contentDescription = "最近对话",
                onClick = onOpenHistorySheet,
            )
            UtilityIconTile(
                icon = Icons.Outlined.DeleteOutline,
                contentDescription = "清空对话记忆",
                onClick = onRequestClearMemory,
            )
        }
    }
}

@Composable
private fun UtilityIconTile(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val controlShape = RoundedCornerShape(RadiusControl)
    Surface(
        shape = controlShape,
        color = BgSurface,
        border = BorderStroke(1.dp, BorderHairline),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = Modifier
            .size(32.dp)
            .clip(controlShape)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = TextSecondary,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

/**
 * Clean bordered status strip shown while loading thread history or after session link/thread notices.
 */
@Composable
internal fun AssistantHistoryNoticeBar(
    isLoadingHistory: Boolean,
    historyNotice: String?,
    modifier: Modifier = Modifier,
) {
    if (!isLoadingHistory && historyNotice.isNullOrBlank()) return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        shape = RoundedCornerShape(RadiusControl),
        color = BgSurface,
        border = BorderStroke(1.dp, BorderHairline),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (isLoadingHistory) {
                CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    strokeWidth = 2.dp,
                    color = BrandPrimary,
                )
            }
            Text(
                text = if (isLoadingHistory) "正在载入对话记录…" else historyNotice.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun EmptyChatCard(
    city: String,
    onSendQuickPrompt: (String) -> Unit,
    onPickChatScreenshot: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeCity = city.trim().ifBlank { "附近" }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PorcelainCard(contentPadding = PaddingValues(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MissingPhotoPlaceholder(icon = Icons.Outlined.AutoAwesome, size = 36.dp, iconSize = 18.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "生活问答与聚会参谋", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "查${activeCity}天气与真实好店，或传群聊截图自动生成聚会提议。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AssistantToolGridCard(
                    icon = Icons.Outlined.Restaurant,
                    title = "今天去哪吃",
                    subtitle = "查天气与高口碑好店",
                    onClick = { onSendQuickPrompt("今天在${activeCity}去哪吃？帮我查实时天气并推荐真实高口碑聚餐好店") },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                AssistantToolGridCard(
                    icon = Icons.Outlined.RestaurantMenu,
                    title = "预算配菜参谋",
                    subtitle = "按人数预算给搭配",
                    onClick = { onSendQuickPrompt("在${activeCity}4个人聚餐，人均120元左右，帮我给一套不踩雷的点菜搭配思路") },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AssistantToolGridCard(
                    icon = Icons.Outlined.AddPhotoAlternate,
                    title = "截图发起聚会",
                    subtitle = "选微信截图出提议",
                    onClick = onPickChatScreenshot,
                    highlight = true,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                AssistantToolGridCard(
                    icon = Icons.Outlined.Umbrella,
                    title = "雨天室内去处",
                    subtitle = "避雨餐厅与玩乐去处",
                    onClick = { onSendQuickPrompt("${activeCity}雨天适合聚会的室内去处，推荐避雨餐厅和吃完顺便玩的桌游或咖啡") },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun AssistantToolGridCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
) {
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 88.dp)
            .clip(RoundedCornerShape(RadiusCard))
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(RadiusCard),
        color = if (highlight) BrandTint else BgSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (highlight) BrandPrimary.copy(alpha = 0.45f) else BorderHairline,
        ),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(RadiusControl))
                    .background(if (highlight) BgSurface else BrandTint)
                    .border(1.dp, BorderTintedSubtle, RoundedCornerShape(RadiusControl)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = BrandPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (highlight) BrandPrimary else TextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun QuickPromptsRow(
    city: String,
    onSendQuickPrompt: (String) -> Unit,
    onPickChatScreenshot: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeCity = city.trim().ifBlank { "附近" }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GpChoiceChip(
            text = "今天在${activeCity}去哪吃",
            selected = false,
            onClick = { onSendQuickPrompt("今天在${activeCity}去哪吃？帮我查实时天气并推荐真实高口碑聚餐好店") },
            unselectedContainerColor = BgSurface,
        )
        GpChoiceChip(
            text = "截图发起聚会",
            selected = true,
            onClick = onPickChatScreenshot,
        )
        GpChoiceChip(
            text = "雨天室内去处",
            selected = false,
            onClick = { onSendQuickPrompt("${activeCity}雨天适合聚会的室内去处，推荐避雨餐厅和吃完顺便玩的桌游或咖啡") },
            unselectedContainerColor = BgSurface,
        )
    }
}

/**
 * Bottom chat composer bar with top 1.dp hairline separator, ephemeral in-memory image preview strip,
 * and 44.dp-aligned attachment + input + send/voice controls.
 */
@Composable
internal fun AssistantComposerBar(
    inputText: String,
    onInputTextChange: (String) -> Unit,
    hasAttachedImage: Boolean,
    attachedImageBitmap: ImageBitmap?,
    isEncodingImage: Boolean,
    isStreaming: Boolean,
    onClearAttachment: () -> Unit,
    onOpenAttachSheet: () -> Unit,
    onSend: () -> Unit,
    onLaunchVoiceInput: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val controlShape = RoundedCornerShape(RadiusControl)
    val hasContent = inputText.isNotBlank() || hasAttachedImage
    val canSend = hasContent && !isStreaming && !isEncodingImage

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(BgSurface),
    ) {
        HorizontalDivider(thickness = 1.dp, color = BorderHairline)

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AnimatedVisibility(visible = hasAttachedImage || isEncodingImage) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BrandTint, controlShape)
                        .border(1.dp, BorderTintedSubtle, controlShape)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (isEncodingImage) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = BrandPrimary)
                        Text(
                            text = "正在处理图片...",
                            style = MaterialTheme.typography.bodySmall,
                            color = BrandPrimary,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        if (attachedImageBitmap != null) {
                            Image(
                                bitmap = attachedImageBitmap,
                                contentDescription = "待发送图片预览",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(40.dp).clip(controlShape),
                            )
                        } else {
                            MissingPhotoPlaceholder(
                                icon = Icons.Outlined.Image,
                                size = 40.dp,
                                cornerRadius = RadiusControl,
                                iconSize = 20.dp,
                            )
                        }
                        Text(
                            text = "照片仅用于本次识别，不会保存",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onClearAttachment, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "移除图片",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(controlShape)
                        .clickable(role = Role.Button, onClick = onOpenAttachSheet),
                    shape = controlShape,
                    color = BgSubtle,
                    border = BorderStroke(1.dp, BorderHairline),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.AddPhotoAlternate,
                            contentDescription = "拍照、选图或拍菜单",
                            tint = TextPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                GpInputField(
                    value = inputText,
                    onValueChange = onInputTextChange,
                    placeholder = "问天气、找店或贴群聊",
                    singleLine = false,
                    maxLines = 3,
                    showClearButton = false,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
                    modifier = Modifier.weight(1f),
                )

                if (hasContent) {
                    ComposerActionButton(
                        icon = Icons.Outlined.Send,
                        iconContentDescription = "发送",
                        label = "发送",
                        containerColor = if (canSend) InkPrimary else BgSubtle,
                        contentColor = if (canSend) Color.White else TextMuted,
                        border = if (canSend) null else BorderStroke(1.dp, BorderHairline),
                        enabled = canSend,
                        onClick = onSend,
                    )
                } else {
                    ComposerActionButton(
                        icon = Icons.Outlined.Mic,
                        iconContentDescription = "语音输入",
                        label = "语音",
                        containerColor = BgSubtle,
                        contentColor = TextPrimary,
                        border = BorderStroke(1.dp, BorderHairline),
                        enabled = true,
                        onClick = onLaunchVoiceInput,
                    )
                }
            }
        }
    }
}

@Composable
private fun ComposerActionButton(
    icon: ImageVector,
    iconContentDescription: String,
    label: String,
    containerColor: Color,
    contentColor: Color,
    border: BorderStroke?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val controlShape = RoundedCornerShape(RadiusControl)
    Surface(
        modifier = Modifier
            .defaultMinSize(minWidth = 56.dp, minHeight = 44.dp)
            .height(44.dp)
            .clip(controlShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        shape = controlShape,
        color = containerColor,
        border = border,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = iconContentDescription,
                tint = contentColor,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}
