package com.gatherpoint.mvp.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Clean filled rounded input field with optional external label (never cuts a notch
 * into the background like Material3 OutlinedTextField).
 */
@Composable
fun GpInputField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 4,
    minLines: Int = 1,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    isError: Boolean = false,
    errorText: String? = null,
    leadingIcon: ImageVector? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    showClearButton: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    containerColor: Color = BgSubtle,
    onClick: (() -> Unit)? = null,
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val border = when {
        isError -> BorderStroke(1.5.dp, DangerFg)
        isFocused && enabled && !readOnly -> BorderStroke(1.5.dp, BrandPrimary)
        else -> null
    }
    val textColor = if (enabled) TextPrimary else TextMuted

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isError) DangerFg else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(shape)
                .let { base ->
                    if (onClick != null && enabled) {
                        base.clickable(
                            role = Role.Button,
                            onClick = onClick,
                        )
                    } else {
                        base
                    }
                },
            shape = shape,
            color = if (enabled) containerColor else containerColor.copy(alpha = 0.6f),
            border = border,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = if (singleLine) 0.dp else 10.dp),
                verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = when {
                            isError -> DangerFg
                            isFocused -> BrandPrimary
                            else -> TextSecondary
                        },
                        modifier = Modifier
                            .padding(top = if (singleLine) 0.dp else 2.dp)
                            .size(18.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = if (singleLine) 48.dp else 24.dp),
                    contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
                ) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted,
                            maxLines = if (singleLine) 1 else maxLines,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (onClick != null && readOnly) {
                        if (value.isNotEmpty()) {
                            Text(
                                text = value,
                                style = MaterialTheme.typography.bodyMedium,
                                color = textColor,
                                maxLines = if (singleLine) 1 else maxLines,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        BasicTextField(
                            value = value,
                            onValueChange = onValueChange,
                            enabled = enabled,
                            readOnly = readOnly,
                            singleLine = singleLine,
                            maxLines = maxLines,
                            minLines = minLines,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = textColor),
                            cursorBrush = SolidColor(BrandPrimary),
                            keyboardOptions = keyboardOptions,
                            keyboardActions = keyboardActions,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isFocused = it.isFocused },
                        )
                    }
                }

                when {
                    trailingIcon != null -> trailingIcon()
                    showClearButton && value.isNotEmpty() && enabled && !readOnly -> {
                        IconButton(
                            onClick = { onValueChange("") },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "清除",
                                tint = TextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        if (!errorText.isNullOrBlank()) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodySmall,
                color = DangerFg,
            )
        }
    }
}

/**
 * Unified choice chip: borderless warm gray when unselected, soft brand tint + 1.5dp
 * orange outline + bold dark-orange text when selected.
 */
@Composable
fun GpChoiceChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    selectedContainerColor: Color = BrandTint,
    unselectedContainerColor: Color = BgSubtle,
    selectedBorderColor: Color = BrandPrimary,
    selectedContentColor: Color = BrandPressed,
    unselectedContentColor: Color = TextPrimary,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
    minHeight: Dp = 40.dp,
    cornerRadius: Dp = 12.dp,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val bgColor = when {
        !enabled -> BgSubtle.copy(alpha = 0.55f)
        selected -> selectedContainerColor
        else -> unselectedContainerColor
    }
    val fgColor = when {
        !enabled -> TextMuted
        selected -> selectedContentColor
        else -> unselectedContentColor
    }
    val border = if (selected && enabled) {
        BorderStroke(1.5.dp, selectedBorderColor)
    } else {
        null
    }

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = minHeight)
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.RadioButton,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = BrandPrimary.copy(alpha = 0.12f)),
                onClick = onClick,
            ),
        shape = shape,
        color = bgColor,
        border = border,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fgColor,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = fgColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Soft rounded segmented switch for 2–4 mutually exclusive views.
 */
@Composable
fun GpSegmentedSwitch(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    if (options.isEmpty()) return
    val outerShape = RoundedCornerShape(if (compact) 10.dp else 12.dp)
    val innerShape = RoundedCornerShape(if (compact) 8.dp else 10.dp)
    val trackPadding = if (compact) 3.dp else 4.dp
    val itemMinHeight = if (compact) 32.dp else 38.dp

    Row(
        modifier = modifier
            .clip(outerShape)
            .background(BgSubtle)
            .padding(trackPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { index, label ->
            val isSelected = index == selectedIndex
            Surface(
                modifier = Modifier
                    .let { if (compact) it else it.weight(1f) }
                    .defaultMinSize(minHeight = itemMinHeight)
                    .clip(innerShape)
                    .clickable(
                        role = Role.Tab,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = BrandPrimary.copy(alpha = 0.08f)),
                        onClick = { onSelect(index) },
                    ),
                shape = innerShape,
                color = if (isSelected) BgSurface else Color.Transparent,
                shadowElevation = if (isSelected) 2.dp else 0.dp,
                tonalElevation = 0.dp,
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = if (compact) 12.dp else 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (isSelected) TextPrimary else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Standard top header bar for ModalBottomSheet with title, optional subtitle, and close icon.
 */
@Composable
fun GpSheetHeader(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailingContent != null) {
                trailingContent()
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "关闭",
                    tint = TextSecondary,
                )
            }
        }
        HorizontalDivider(
            thickness = 0.5.dp,
            color = GatherPointThemeTokens.extendedColors.dividerSubtle,
        )
    }
}

/**
 * Fixed bottom action bar for ModalBottomSheet with optional hint/error above the buttons.
 */
@Composable
fun GpSheetActionBar(
    primaryText: String,
    onPrimaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    primaryEnabled: Boolean = true,
    primaryLoading: Boolean = false,
    secondaryText: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    secondaryEnabled: Boolean = true,
    topContent: (@Composable () -> Unit)? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = BgSurface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = GatherPointThemeTokens.extendedColors.dividerSubtle,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (topContent != null) {
                    topContent()
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!secondaryText.isNullOrBlank() && onSecondaryClick != null) {
                        SecondaryActionButton(
                            text = secondaryText,
                            onClick = onSecondaryClick,
                            enabled = secondaryEnabled && !primaryLoading,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (primaryLoading) {
                        Surface(
                            modifier = Modifier
                                .weight(if (secondaryText != null && onSecondaryClick != null) 1.5f else 1f)
                                .defaultMinSize(minHeight = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = BrandPrimary.copy(alpha = 0.75f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                )
                                Text(
                                    text = primaryText,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    } else {
                        PrimaryActionButton(
                            text = primaryText,
                            onClick = onPrimaryClick,
                            enabled = primaryEnabled,
                            modifier = Modifier.weight(
                                if (secondaryText != null && onSecondaryClick != null) 1.5f else 1f,
                            ),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Hidden developer dialog for overriding the backend server base URL.
 * Intended strictly for the 5-tap version easter egg on Tab 4.
 */
@Composable
fun DeveloperServerAddressDialog(
    container: AppContainer,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val serverBaseUrl by container.serverBaseUrl.collectAsState()
    val isChecking by container.isCheckingHealth.collectAsState()
    val isReachable by container.isBackendReachable.collectAsState()
    val lastHealth by container.lastHealth.collectAsState()
    val lastError by container.lastHealthError.collectAsState()

    var draftUrl by remember(serverBaseUrl) { mutableStateOf(serverBaseUrl) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSurface,
        title = {
            Text(
                text = "调试 · 服务地址",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GpInputField(
                    value = draftUrl,
                    onValueChange = {
                        draftUrl = it
                        validationError = null
                    },
                    label = "接口地址（HTTP / HTTPS）",
                    placeholder = "http://10.0.2.2:8000",
                    isError = validationError != null,
                    errorText = validationError,
                )

                val statusText = when {
                    isChecking -> "正在检查连接…"
                    isReachable == true -> {
                        val health = lastHealth
                        buildList {
                            add("已连接")
                            if (health != null) {
                                add(if (health.weatherConfigured) "天气就绪" else "天气待配置")
                                add(if (health.llmConfigured) "助手就绪" else "助手待配置")
                            }
                        }.joinToString(" · ")
                    }
                    isReachable == false -> "无法连接：${lastError ?: "请检查服务地址"}"
                    else -> null
                }

                if (statusText != null && validationError == null) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            isChecking -> TextSecondary
                            isReachable == true -> SafeFg
                            isReachable == false -> DangerFg
                            else -> TextSecondary
                        },
                    )
                }
            }
        },
        confirmButton = {
            PrimaryActionButton(
                text = if (isChecking) "检查中…" else "保存并检查",
                enabled = !isChecking,
                onClick = {
                    val trimmed = draftUrl.trim().trimEnd('/')
                    val parsed = trimmed.toHttpUrlOrNull()
                    if (parsed == null || (parsed.scheme != "http" && parsed.scheme != "https")) {
                        validationError = "请输入有效的地址（以 http:// 或 https:// 开头）"
                    } else {
                        validationError = null
                        scope.launch {
                            container.setServerBaseUrl(trimmed)
                            container.checkBackendHealth(force = true)
                        }
                    }
                },
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp),
            ) {
                Text(
                    text = "关闭",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary,
                )
            }
        },
    )
}
