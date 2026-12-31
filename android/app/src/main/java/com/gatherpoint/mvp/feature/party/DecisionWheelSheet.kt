package com.gatherpoint.mvp.feature.party

import android.graphics.Paint
import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.database.MerchantPreferenceEntity
import com.gatherpoint.mvp.core.network.RecommendationPlan
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.GpSegmentedSwitch
import com.gatherpoint.mvp.core.ui.GpSheetHeader
import com.gatherpoint.mvp.core.ui.HeroActionButton
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.RadiusSheet
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

enum class WheelPoolSource {
    SESSION_PLANS,
    SAVED_PLACES,
    CUISINE_PRESETS,
}

data class WheelOption(
    val id: String,
    val label: String,
    val subtitle: String,
    val source: WheelPoolSource,
    val planId: String? = null,
    val city: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val navUri: String? = null,
    val categoryPrompt: String? = null,
) {
    val hasValidCoords: Boolean
        get() = lat != null && lng != null && lat.isFinite() && lng.isFinite() && (lat != 0.0 || lng != 0.0)
}

internal val BuiltInCuisineWheelOptions: List<WheelOption> = listOf(
    WheelOption("preset_hotpot", "火锅", "热气腾腾最适合三五好友", WheelPoolSource.CUISINE_PRESETS, categoryPrompt = "附近口碑好的火锅店"),
    WheelOption("preset_bbq", "烤肉", "炭火烤肉氛围拉满", WheelPoolSource.CUISINE_PRESETS, categoryPrompt = "附近适合聚餐的烤肉店"),
    WheelOption("preset_sichuan", "川湘菜", "下饭过瘾，丰俭由人", WheelPoolSource.CUISINE_PRESETS, categoryPrompt = "附近评价好的川菜湘菜馆"),
    WheelOption("preset_cantonese", "粤菜茶点", "清淡鲜美不踩雷", WheelPoolSource.CUISINE_PRESETS, categoryPrompt = "附近适合小聚的粤菜或早茶"),
    WheelOption("preset_jpkr", "日韩料理", "寿喜烧/烤鳗鱼/部队锅", WheelPoolSource.CUISINE_PRESETS, categoryPrompt = "附近高口碑日料或韩料"),
    WheelOption("preset_jiangzhe", "本帮江浙菜", "长辈同学都爱吃", WheelPoolSource.CUISINE_PRESETS, categoryPrompt = "附近本地特色菜或江浙菜"),
    WheelOption("preset_bistro", "西餐简餐", "轻食意面配小酌很舒服", WheelPoolSource.CUISINE_PRESETS, categoryPrompt = "附近氛围好的西餐或小酒馆"),
    WheelOption("preset_cafe", "甜品咖啡", "下午茶轻社交慢慢聊", WheelPoolSource.CUISINE_PRESETS, categoryPrompt = "附近环境安静的咖啡馆或甜品店"),
)

private val WheelSectorColors = listOf(
    Color(0xFFC2410C),
    Color(0xFFD97706),
    Color(0xFF0F766E),
    Color(0xFF9A3412),
    Color(0xFF1D4ED8),
    Color(0xFF15803D),
    Color(0xFF7C3AED),
    Color(0xFFB45309),
)

/**
 * Picks the highest-value non-empty default wheel source so empty devices never stall.
 */
fun resolveDefaultWheelSource(
    plans: List<RecommendationPlan>,
    merchantPreferences: List<MerchantPreferenceEntity>,
): WheelPoolSource {
    if (plans.size >= 2) return WheelPoolSource.SESSION_PLANS
    val savedCount = merchantPreferences.count {
        it.verdict.equals("WISHLIST", ignoreCase = true) ||
            it.verdict.equals("WHITELIST", ignoreCase = true)
    }
    if (savedCount > 0) return WheelPoolSource.SAVED_PLACES
    return WheelPoolSource.CUISINE_PRESETS
}

/**
 * Pure JVM builder producing a guaranteed non-empty option list (max 8 sectors) for any pool.
 */
fun buildDecisionWheelPool(
    source: WheelPoolSource,
    plans: List<RecommendationPlan>,
    merchantPreferences: List<MerchantPreferenceEntity>,
    defaultCity: String,
): List<WheelOption> {
    return when (source) {
        WheelPoolSource.SESSION_PLANS -> {
            plans.take(8).map { plan ->
                WheelOption(
                    id = "plan_${plan.planId}",
                    label = plan.diningPoi.name,
                    subtitle = buildString {
                        append(plan.hubName)
                        append(" · ")
                        append(plan.totalCostDisplay)
                        plan.afterPoi?.let { append(" + ${it.name}") }
                    },
                    source = WheelPoolSource.SESSION_PLANS,
                    planId = plan.planId,
                    city = defaultCity,
                    lat = plan.diningPoi.gcj02Lat,
                    lng = plan.diningPoi.gcj02Lng,
                    navUri = plan.diningPoi.amapNavUri,
                )
            }
        }
        WheelPoolSource.SAVED_PLACES -> {
            merchantPreferences
                .filter {
                    it.verdict.equals("WISHLIST", ignoreCase = true) ||
                        it.verdict.equals("WHITELIST", ignoreCase = true)
                }
                .take(8)
                .map { pref ->
                    val tag = if (pref.verdict.equals("WISHLIST", ignoreCase = true)) "想去草单" else "常去红榜"
                    WheelOption(
                        id = "saved_${pref.poiId}",
                        label = pref.poiName,
                        subtitle = listOfNotNull(
                            tag,
                            pref.city?.takeIf { it.isNotBlank() },
                            pref.address?.takeIf { it.isNotBlank() },
                        ).joinToString(" · "),
                        source = WheelPoolSource.SAVED_PLACES,
                        city = pref.city?.takeIf { it.isNotBlank() } ?: defaultCity,
                        lat = pref.gcj02Lat,
                        lng = pref.gcj02Lng,
                    )
                }
        }
        WheelPoolSource.CUISINE_PRESETS -> BuiltInCuisineWheelOptions
    }
}

/**
 * Pure JVM helper computing which sector index sits under the top 12-o'clock pointer
 * for a given clockwise wheel rotation angle in degrees.
 */
fun resolveWheelWinnerIndex(rotationDegrees: Float, sectorCount: Int): Int {
    if (sectorCount <= 0) return 0
    val sweep = 360f / sectorCount
    // Sector 0 starts at -90 deg (12 o'clock) when rotation = 0.
    // After rotating clockwise by `rotationDegrees`, pointer at -90 deg lands at (-rotationDegrees mod 360).
    val normalized = (((-rotationDegrees) % 360f) + 360f) % 360f
    return floor(normalized / sweep).toInt().coerceIn(0, sectorCount - 1)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DecisionWheelSheet(
    defaultCity: String,
    plans: List<RecommendationPlan>,
    merchantPreferences: List<MerchantPreferenceEntity>,
    onDismiss: () -> Unit,
    onSelectPlan: (planId: String) -> Unit,
    onCreatePartyWithTopic: (city: String, topic: String) -> Unit,
    onAskAiForCuisine: (prompt: String) -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedSource by remember {
        mutableStateOf(resolveDefaultWheelSource(plans, merchantPreferences))
    }
    val rawOptions = remember(selectedSource, plans, merchantPreferences, defaultCity) {
        buildDecisionWheelPool(selectedSource, plans, merchantPreferences, defaultCity)
    }
    val effectiveOptions = remember(rawOptions) {
        if (rawOptions.isNotEmpty()) rawOptions else BuiltInCuisineWheelOptions
    }
    val isFallbackToPreset = rawOptions.isEmpty() && selectedSource != WheelPoolSource.CUISINE_PRESETS

    val rotationAnim = remember { Animatable(0f) }
    var isSpinning by remember { mutableStateOf(false) }
    var pickedOption by remember(selectedSource) { mutableStateOf<WheelOption?>(null) }

    // Trigger tactile tick whenever pointer crosses a sector boundary while spinning
    var lastHapticSector by remember { mutableStateOf(-1) }
    LaunchedEffect(rotationAnim.value, isSpinning, effectiveOptions.size) {
        if (isSpinning && effectiveOptions.isNotEmpty()) {
            val currentIdx = resolveWheelWinnerIndex(rotationAnim.value, effectiveOptions.size)
            if (currentIdx != lastHapticSector) {
                lastHapticSector = currentIdx
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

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
                .fillMaxHeight(0.86f)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GpSheetHeader(
                title = "今天吃什么 · 盲盒转盘",
                subtitle = "不纠结，从当前备选、想去清单或热门品类秒抽一家",
                onDismiss = onDismiss,
            )

            GpSegmentedSwitch(
                options = listOf("本局方案", "想去常去", "热门品类"),
                selectedIndex = when (selectedSource) {
                    WheelPoolSource.SESSION_PLANS -> 0
                    WheelPoolSource.SAVED_PLACES -> 1
                    WheelPoolSource.CUISINE_PRESETS -> 2
                },
                onSelect = { idx ->
                    if (!isSpinning) {
                        selectedSource = when (idx) {
                            0 -> WheelPoolSource.SESSION_PLANS
                            1 -> WheelPoolSource.SAVED_PLACES
                            else -> WheelPoolSource.CUISINE_PRESETS
                        }
                    }
                },
            )

            if (isFallbackToPreset) {
                WarmPill(
                    text = if (selectedSource == WheelPoolSource.SESSION_PLANS) {
                        "当前还没有生成备选方案，已自动切换热门品类池"
                    } else {
                        "你还没有收藏想去/常去门店，已自动切换热门品类池"
                    },
                    tone = WarmPillTone.Subtle,
                )
            }

            // Compose Canvas wheel
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(264.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(248.dp)) {
                    val count = effectiveOptions.size.coerceAtLeast(1)
                    val sweep = 360f / count
                    val radius = size.minDimension / 2f - 10f
                    val topLeft = Offset(center.x - radius, center.y - radius)
                    val arcSize = Size(radius * 2f, radius * 2f)

                    val textPaint = Paint().apply {
                        color = android.graphics.Color.WHITE
                        textSize = if (count <= 5) 34f else 28f
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        textAlign = Paint.Align.CENTER
                        isAntiAlias = true
                    }

                    effectiveOptions.forEachIndexed { idx, opt ->
                        val startAngle = -90f + rotationAnim.value + idx * sweep
                        drawArc(
                            color = WheelSectorColors[idx % WheelSectorColors.size],
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = true,
                            topLeft = topLeft,
                            size = arcSize,
                        )
                        drawArc(
                            color = Color.White.copy(alpha = 0.55f),
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = true,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = 2.5f),
                        )

                        // Draw truncated label along the sector midpoint
                        val midRad = ((startAngle + sweep / 2f) * PI / 180.0)
                        val labelRadius = radius * 0.62f
                        val lx = center.x + (labelRadius * cos(midRad)).toFloat()
                        val ly = center.y + (labelRadius * sin(midRad)).toFloat() + 10f
                        val shortLabel = if (opt.label.length > 5) opt.label.take(4) + "…" else opt.label
                        drawContext.canvas.nativeCanvas.drawText(shortLabel, lx, ly, textPaint)
                    }

                    // Outer warm ring & center cap
                    drawCircle(
                        color = Color(0xFFEDE9E0),
                        radius = radius,
                        center = center,
                        style = Stroke(width = 6f),
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 28f,
                        center = center,
                    )
                    drawCircle(
                        color = BrandPrimary,
                        radius = 12f,
                        center = center,
                    )

                    // Fixed top 12-o'clock pointer triangle
                    val pointerPath = Path().apply {
                        moveTo(center.x, center.y - radius + 16f)
                        lineTo(center.x - 16f, center.y - radius - 14f)
                        lineTo(center.x + 16f, center.y - radius - 14f)
                        close()
                    }
                    drawPath(path = pointerPath, color = BrandPrimary)
                }
            }

            HeroActionButton(
                text = if (isSpinning) "抽签旋转中…" else "开始抽签",
                leadingIcon = Icons.Outlined.Casino,
                enabled = !isSpinning,
                onClick = {
                    scope.launch {
                        isSpinning = true
                        pickedOption = null
                        val extraSpins = (4 + Random.nextInt(3)) * 360f
                        val randomOffset = Random.nextFloat() * 360f
                        val targetAngle = rotationAnim.value + extraSpins + randomOffset
                        rotationAnim.animateTo(
                            targetValue = targetAngle,
                            animationSpec = tween(
                                durationMillis = 2400,
                                easing = FastOutSlowInEasing,
                            ),
                        )
                        val winnerIdx = resolveWheelWinnerIndex(rotationAnim.value, effectiveOptions.size)
                        pickedOption = effectiveOptions[winnerIdx]
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        isSpinning = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            pickedOption?.let { winner ->
                PorcelainCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            WarmPill(text = "抽中啦", tone = WarmPillTone.Brand)
                            Text(
                                text = when (winner.source) {
                                    WheelPoolSource.SESSION_PLANS -> "来自本局备选"
                                    WheelPoolSource.SAVED_PLACES -> "来自你的私藏"
                                    WheelPoolSource.CUISINE_PRESETS -> "热门品类推荐"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                            )
                        }
                        Text(
                            text = winner.label,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = winner.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            when (winner.source) {
                                WheelPoolSource.SESSION_PLANS -> {
                                    SecondaryActionButton(
                                        text = "复制结果发群",
                                        leadingIcon = Icons.Outlined.ContentCopy,
                                        onClick = {
                                            NativeHelpers.copyToClipboard(
                                                context,
                                                "盲盒抽签结果",
                                                "【聚点盲盒抽签】就决定去「${winner.label}」（${winner.subtitle}）啦！",
                                            )
                                            Toast.makeText(context, "已复制抽签结果", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    PrimaryActionButton(
                                        text = "看这家方案",
                                        onClick = {
                                            winner.planId?.let(onSelectPlan)
                                            onDismiss()
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                WheelPoolSource.SAVED_PLACES -> {
                                    val wLat = winner.lat
                                    val wLng = winner.lng
                                    if (winner.hasValidCoords && wLat != null && wLng != null) {
                                        SecondaryActionButton(
                                            text = "高德导航",
                                            leadingIcon = Icons.Outlined.Navigation,
                                            onClick = {
                                                NativeHelpers.openAmapNavigation(
                                                    context = context,
                                                    navUri = winner.navUri,
                                                    name = winner.label,
                                                    lat = wLat,
                                                    lng = wLng,
                                                )
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    PrimaryActionButton(
                                        text = "约人去这",
                                        leadingIcon = Icons.Outlined.Groups,
                                        onClick = {
                                            onDismiss()
                                            onCreatePartyWithTopic(winner.city ?: defaultCity, winner.label)
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                WheelPoolSource.CUISINE_PRESETS -> {
                                    SecondaryActionButton(
                                        text = "约这品类局",
                                        leadingIcon = Icons.Outlined.Groups,
                                        onClick = {
                                            onDismiss()
                                            onCreatePartyWithTopic(defaultCity, winner.label)
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    PrimaryActionButton(
                                        text = "问 AI 找真店",
                                        leadingIcon = Icons.Outlined.AutoAwesome,
                                        onClick = {
                                            onDismiss()
                                            onAskAiForCuisine(winner.categoryPrompt ?: "推荐附近好吃的${winner.label}")
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
