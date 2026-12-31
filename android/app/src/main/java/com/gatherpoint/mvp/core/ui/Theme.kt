package com.gatherpoint.mvp.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Warm Hearth exact palette tokens (.stitch/DESIGN.md & docs/ui-spec.md)
val BgCanvas = Color(0xFFF6F4EF)
val BgSurface = Color(0xFFFFFFFF)
val BgSubtle = Color(0xFFEFECE6)
val BgStage = Color(0xFFEAE6DE)
val BgPressed = Color(0xFFE4DFD5)
val WarmStone = Color(0xFFD6CFC4)
val WarmOutlineVariant = Color(0xFFCFC8BC)

val BrandPrimary = Color(0xFFC2410C)
val BrandPressed = Color(0xFF9A3412)
val BrandTint = Color(0xFFFFF1E8)
val InversePrimaryWarm = Color(0xFFFED7AA)

val TextPrimary = Color(0xFF1C1917)
val TextSecondary = Color(0xFF57534E)
val TextMuted = Color(0xFF6B6560)

val SafeBg = Color(0xFFE8F5EE)
val SafeFg = Color(0xFF146C4B)
val WarnBg = Color(0xFFFEF3C7)
val WarnFg = Color(0xFF92400E)
val DangerBg = Color(0xFFFEE2E2)
val DangerFg = Color(0xFFB91C1C)

val WaiterBg = Color(0xFF111111)
val WaiterFg = Color(0xFFFFFFFF)
val WaiterAlert = Color(0xFFEF4444)
val WaiterAlertBg = Color(0xFF2A1215)

// Paper-receipt print semantics & radius hierarchy
val BorderHairline = WarmStone
val BorderTintedSubtle = Color(0x221C1917)
val InkPrimary = TextPrimary
val HeroAccent = BrandPrimary
val PaperReceiptBg = BgSurface

val RadiusCard = 5.dp
val RadiusControl = 4.dp
val RadiusTag = 3.dp
val RadiusSheet = 10.dp
val RadiusDialog = 6.dp

/**
 * Pure helper mapping button emphasis to its container fill.
 * Default actions use Charcoal Ink; only the screen's single Hero CTA uses Terracotta.
 */
fun actionButtonContainerColor(isHero: Boolean): Color = if (isHero) HeroAccent else InkPrimary

@Immutable
data class ExtendedColors(
    val bgCanvas: Color = BgCanvas,
    val bgSurface: Color = BgSurface,
    val bgSubtle: Color = BgSubtle,
    val bgStage: Color = BgStage,
    val bgPressed: Color = BgPressed,
    val brandPrimary: Color = BrandPrimary,
    val brandPressed: Color = BrandPressed,
    val brandTint: Color = BrandTint,
    val textPrimary: Color = TextPrimary,
    val textSecondary: Color = TextSecondary,
    val textMuted: Color = TextMuted,
    val safeBg: Color = SafeBg,
    val safeFg: Color = SafeFg,
    val warnBg: Color = WarnBg,
    val warnFg: Color = WarnFg,
    val dangerBg: Color = DangerBg,
    val dangerFg: Color = DangerFg,
    val waiterBg: Color = WaiterBg,
    val waiterFg: Color = WaiterFg,
    val waiterAlert: Color = WaiterAlert,
    val waiterAlertBg: Color = WaiterAlertBg,
    val dividerSubtle: Color = Color(0x121C1917),
    val grabber: Color = WarmOutlineVariant,
)

val LocalExtendedColors = staticCompositionLocalOf { ExtendedColors() }

val TnumStyle = TextStyle(
    fontFeatureSettings = "tnum",
)

fun TextStyle.tabularNums(): TextStyle = copy(fontFeatureSettings = "tnum")

/**
 * Monospace tabular numeral style.
 * Use ONLY for pure numbers, prices, clocks, and order/receipt codes;
 * keep Chinese prose on SansSerif with [tabularNums] to avoid blurry ROM CJK fallbacks.
 */
fun TextStyle.monoTabularNums(): TextStyle = copy(
    fontFamily = FontFamily.Monospace,
    fontFeatureSettings = "tnum",
)

const val MIN_FONT_SCALE = 0.85f
const val MAX_FONT_SCALE = 1.08f

/**
 * Clamps system fontScale to keep fixed-width rows and pills crisp across devices/ROMs.
 * Non-finite or non-positive values fall back safely to `1.0f`.
 */
fun clampFontScale(raw: Float): Float {
    if (!raw.isFinite() || raw <= 0f) return 1.0f
    return raw.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
}

// 5-tier Warm Hearth compact type scale
private val DisplayStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.ExtraBold,
    fontSize = 28.sp,
    lineHeight = 32.sp,
    letterSpacing = (-0.84).sp,
)

private val TitleStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Bold,
    fontSize = 18.sp,
    lineHeight = 24.sp,
    letterSpacing = (-0.36).sp,
)

private val CardTitleStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Bold,
    fontSize = 15.sp,
    lineHeight = 20.sp,
    letterSpacing = (-0.15).sp,
)

private val BodyStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Medium,
    fontSize = 13.5.sp,
    lineHeight = 19.sp,
    letterSpacing = 0.sp,
)

private val CaptionStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.SemiBold,
    fontSize = 11.5.sp,
    lineHeight = 15.sp,
    letterSpacing = 0.sp,
)

val GatherPointTypography = Typography(
    displayLarge = DisplayStyle,
    displayMedium = DisplayStyle,
    displaySmall = TitleStyle,
    headlineLarge = TitleStyle,
    headlineMedium = TitleStyle,
    headlineSmall = TitleStyle,
    titleLarge = TitleStyle,
    titleMedium = CardTitleStyle,
    titleSmall = BodyStyle.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = BodyStyle,
    bodyMedium = BodyStyle.copy(fontWeight = FontWeight.Normal),
    bodySmall = CaptionStyle.copy(fontWeight = FontWeight.Normal),
    labelLarge = BodyStyle.copy(fontWeight = FontWeight.SemiBold),
    labelMedium = CaptionStyle,
    labelSmall = CaptionStyle,
)

private val GatherPointColorScheme = lightColorScheme(
    primary = BrandPrimary,
    onPrimary = Color.White,
    primaryContainer = BrandTint,
    onPrimaryContainer = BrandPressed,
    inversePrimary = InversePrimaryWarm,
    secondary = SafeFg,
    onSecondary = Color.White,
    secondaryContainer = SafeBg,
    onSecondaryContainer = SafeFg,
    tertiary = WarnFg,
    onTertiary = Color.White,
    tertiaryContainer = WarnBg,
    onTertiaryContainer = WarnFg,
    background = BgCanvas,
    onBackground = TextPrimary,
    surface = BgSurface,
    onSurface = TextPrimary,
    surfaceVariant = BgSubtle,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = BgSurface,
    surfaceContainerLow = BgCanvas,
    surfaceContainer = BgSubtle,
    surfaceContainerHigh = BgPressed,
    surfaceContainerHighest = WarmStone,
    inverseSurface = WaiterBg,
    inverseOnSurface = WaiterFg,
    outline = WarmStone,
    outlineVariant = WarmOutlineVariant,
    error = DangerFg,
    onError = Color.White,
    errorContainer = DangerBg,
    onErrorContainer = DangerFg,
    surfaceTint = BrandPrimary,
)

object GatherPointThemeTokens {
    val extendedColors: ExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalExtendedColors.current
}

@Composable
fun GatherPointTheme(
    extendedColors: ExtendedColors = ExtendedColors(),
    content: @Composable () -> Unit,
) {
    val baseDensity = LocalDensity.current
    val clampedDensity = remember(baseDensity.density, baseDensity.fontScale) {
        Density(
            density = baseDensity.density,
            fontScale = clampFontScale(baseDensity.fontScale),
        )
    }
    CompositionLocalProvider(
        LocalDensity provides clampedDensity,
        LocalExtendedColors provides extendedColors,
    ) {
        MaterialTheme(
            colorScheme = GatherPointColorScheme,
            typography = GatherPointTypography,
            content = content,
        )
    }
}

/**
 * Flat paper-print card (`5.dp` radius, `0.dp` shadow, `1.dp` hairline border).
 * Uses [BorderHairline] on white/canvas paper and [BorderTintedSubtle] on semantic tinted fills.
 * Highlights with `1.5.dp #C2410C` outline strictly when [selected] is true.
 */
@Composable
fun PorcelainCard(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    backgroundColor: Color = BgSurface,
    contentPadding: PaddingValues = PaddingValues(12.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(RadiusCard)
    val border = when {
        selected -> BorderStroke(1.5.dp, BrandPrimary)
        backgroundColor == BgSurface || backgroundColor == BgCanvas -> BorderStroke(1.dp, BorderHairline)
        else -> BorderStroke(1.dp, BorderTintedSubtle)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .let { base ->
                if (onClick != null) {
                    base.clip(shape).clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = androidx.compose.material3.ripple(color = BrandPrimary.copy(alpha = 0.12f)),
                        onClick = onClick,
                    )
                } else {
                    base
                }
            },
        shape = shape,
        color = backgroundColor,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        border = border,
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

@Composable
fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    isHero: Boolean = false,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.defaultMinSize(minHeight = 44.dp),
        shape = RoundedCornerShape(RadiusControl),
        colors = ButtonDefaults.buttonColors(
            containerColor = actionButtonContainerColor(isHero),
            contentColor = Color.White,
            disabledContainerColor = WarmStone,
            disabledContentColor = TextSecondary,
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Convenience wrapper for the single highest-priority Hero CTA on a screen (Terracotta `#C2410C`).
 */
@Composable
fun HeroActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    PrimaryActionButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = leadingIcon,
        isHero = true,
    )
}

@Composable
fun SecondaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.defaultMinSize(minHeight = 44.dp),
        shape = RoundedCornerShape(RadiusControl),
        border = BorderStroke(1.dp, if (enabled) BorderHairline else WarmStone.copy(alpha = 0.55f)),
        colors = ButtonDefaults.buttonColors(
            containerColor = BgSurface,
            contentColor = TextPrimary,
            disabledContainerColor = BgSubtle,
            disabledContentColor = TextMuted,
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

enum class WarmPillTone {
    Safe,
    Warn,
    Danger,
    Subtle,
    Brand,
}

@Composable
fun WarmPill(
    text: String,
    modifier: Modifier = Modifier,
    tone: WarmPillTone = WarmPillTone.Subtle,
    leadingIcon: ImageVector? = null,
) {
    val ext = GatherPointThemeTokens.extendedColors
    val (bg, fg, borderColor) = when (tone) {
        WarmPillTone.Safe -> Triple(ext.safeBg, ext.safeFg, ext.safeFg.copy(alpha = 0.25f))
        WarmPillTone.Warn -> Triple(ext.warnBg, ext.warnFg, ext.warnFg.copy(alpha = 0.25f))
        WarmPillTone.Danger -> Triple(ext.dangerBg, ext.dangerFg, ext.dangerFg.copy(alpha = 0.25f))
        WarmPillTone.Subtle -> Triple(ext.bgSubtle, ext.textSecondary, BorderHairline)
        WarmPillTone.Brand -> Triple(ext.brandTint, ext.brandPrimary, ext.brandPrimary.copy(alpha = 0.25f))
    }
    val shape = RoundedCornerShape(RadiusTag)

    Row(
        modifier = modifier
            .background(color = bg, shape = shape)
            .border(width = 1.dp, color = borderColor, shape = shape)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp),
            )
        }
        Text(
            text = text,
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Quiet paper-toned placeholder tile for venues without live Amap photos (~45% of POIs).
 */
@Composable
fun MissingPhotoPlaceholder(
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.Restaurant,
    size: Dp = 56.dp,
    cornerRadius: Dp = RadiusControl,
    iconSize: Dp = 24.dp,
    contentDescription: String? = null,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(BgSubtle)
            .border(width = 1.dp, color = BorderHairline, shape = shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = TextSecondary,
            modifier = Modifier.size(iconSize),
        )
    }
}
