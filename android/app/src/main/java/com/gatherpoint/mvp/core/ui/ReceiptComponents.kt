package com.gatherpoint.mvp.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sqrt

private val DefaultReceiptDividerColor = Color(0x381C1917)
private val SelfMemberTagBg = Color(0xFFFFF9F5)

/**
 * Computes an even integer tooth count spanning [widthPx] cleanly with no half-cut edge teeth.
 * Returns `0` for non-positive or non-finite inputs, and at least `2` for positive widths.
 */
fun computeSawtoothCount(widthPx: Float, targetToothWidthPx: Float): Int {
    if (!widthPx.isFinite() || !targetToothWidthPx.isFinite() || widthPx <= 0f || targetToothWidthPx <= 0f) {
        return 0
    }
    return round(widthPx / targetToothWidthPx).toInt().coerceAtLeast(2)
}

/**
 * Generates pixel-aligned symmetric sawtooth polyline vertices spanning `0f..widthPx`.
 * - When [isTop] is `true`, even indices sit on the paper baseline (`y = toothHeightPx`)
 *   and odd indices point upward (`y = 0f`).
 * - When [isTop] is `false`, even indices sit on the paper baseline (`y = 0f`)
 *   and odd indices point downward (`y = toothHeightPx`).
 */
fun computeSawtoothVertices(
    widthPx: Float,
    toothHeightPx: Float,
    toothCount: Int,
    isTop: Boolean,
): List<Pair<Float, Float>> {
    if (
        !widthPx.isFinite() ||
        !toothHeightPx.isFinite() ||
        widthPx <= 0f ||
        toothHeightPx <= 0f ||
        toothCount < 1
    ) {
        return emptyList()
    }
    val stepCount = toothCount * 2
    val toothWidth = widthPx / toothCount
    val baselineY = if (isTop) toothHeightPx else 0f
    val tipY = if (isTop) 0f else toothHeightPx

    return List(stepCount + 1) { index ->
        val x = when (index) {
            0 -> 0f
            stepCount -> widthPx
            else -> index * (toothWidth * 0.5f)
        }
        val y = if (index % 2 == 0) baselineY else tipY
        x to y
    }
}

/**
 * Deterministically converts an arbitrary [seed] (e.g., party code or date) into a sequence
 * of `(unitWidth, isBar)` segments suitable for vector barcode rendering.
 * Blank seeds fall back cleanly to a stable non-empty sequence.
 */
fun computeReceiptBarcodeBars(seed: String): List<Pair<Int, Boolean>> {
    val normalized = seed.trim().ifEmpty { "GP-RECEIPT" }

    // FNV-1a 32-bit hash + length mix so similar strings diverge sharply.
    var hash = 0x811c9dc5.toInt()
    for (ch in normalized) {
        hash = hash xor ch.code
        hash *= 0x01000193
    }
    hash = hash xor (normalized.length * 0x45d9f3b)
    hash = hash xor (hash ushr 16)
    hash *= 0x7feb352d
    hash = hash xor (hash ushr 15)
    hash *= 0x846ca68b.toInt()
    hash = hash xor (hash ushr 16)

    var state = if (hash == 0) 0x5f3759df else hash

    fun nextUnit(): Int {
        state = state xor (state shl 13)
        state = state xor (state ushr 17)
        state = state xor (state shl 5)
        val bucket = (state and 0x7fffffff) % 10
        return when {
            bucket < 5 -> 1
            bucket < 8 -> 2
            else -> 3
        }
    }

    val segments = ArrayList<Pair<Int, Boolean>>(36)
    // Quiet guard start
    segments.add(2 to true)
    segments.add(1 to false)
    segments.add(1 to true)
    segments.add(1 to false)

    // Deterministic alternating data bars/spaces
    var isBar = true
    repeat(26) {
        segments.add(nextUnit() to isBar)
        isBar = !isBar
    }

    // Ensure final segment before end guard is a space so bars remain visually crisp.
    if (!isBar) {
        segments.add(1 to false)
    }

    // Quiet guard end
    segments.add(1 to true)
    segments.add(1 to false)
    segments.add(2 to true)

    return segments
}

@Composable
private fun ReceiptSawtoothEdge(
    isTop: Boolean,
    modifier: Modifier = Modifier,
    toothHeight: Dp = 6.dp,
    targetToothWidth: Dp = 10.dp,
    fillColor: Color = PaperReceiptBg,
    borderColor: Color = BorderHairline,
    borderWidth: Dp = 1.dp,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(toothHeight + borderWidth),
    ) {
        val strokePx = borderWidth.toPx()
        val halfStroke = strokePx * 0.5f
        val toothHeightPx = toothHeight.toPx()
        val widthPx = size.width
        val count = computeSawtoothCount(widthPx, targetToothWidth.toPx())
        if (count == 0) return@Canvas

        val vertices = computeSawtoothVertices(
            widthPx = widthPx,
            toothHeightPx = toothHeightPx,
            toothCount = count,
            isTop = isTop,
        )
        if (vertices.isEmpty()) return@Canvas

        // Reserve halfStroke along both tip and baseline edges so the 1.dp border is never clipped.
        val yOffset = halfStroke
        val baselineEdgeY = if (isTop) size.height + 0.5f else -0.5f
        val strokePath = Path()
        val fillPath = Path()

        vertices.forEachIndexed { idx, (rawX, rawY) ->
            val x = when (idx) {
                0 -> halfStroke
                vertices.lastIndex -> widthPx - halfStroke
                else -> rawX
            }
            val y = rawY + yOffset
            if (idx == 0) {
                strokePath.moveTo(x, y)
                fillPath.moveTo(0f, y)
            } else {
                strokePath.lineTo(x, y)
                fillPath.lineTo(rawX, y)
            }
        }

        // Extend vertical side edges cleanly to connect with the paper body.
        fillPath.lineTo(widthPx, baselineEdgeY)
        fillPath.lineTo(0f, baselineEdgeY)
        fillPath.close()

        drawPath(path = fillPath, color = fillColor)
        drawPath(
            path = strokePath,
            color = borderColor,
            style = Stroke(width = strokePx, cap = StrokeCap.Square, join = StrokeJoin.Miter),
        )

        // Cap the outer half-stroke segments on the left and right edges down to the body seam.
        val sideStartY = vertices.first().second + yOffset
        drawLine(
            color = borderColor,
            start = Offset(halfStroke, sideStartY),
            end = Offset(halfStroke, baselineEdgeY),
            strokeWidth = strokePx,
        )
        drawLine(
            color = borderColor,
            start = Offset(widthPx - halfStroke, sideStartY),
            end = Offset(widthPx - halfStroke, baselineEdgeY),
            strokeWidth = strokePx,
        )
    }
}

/**
 * Vector paper receipt card with pixel-aligned sawtooth edges and optional
 * true-cutout semicircular tear seam (no background-color masking circles or offscreen layers).
 */
@Composable
fun ReceiptCard(
    modifier: Modifier = Modifier,
    showTopTeeth: Boolean = true,
    showBottomTeeth: Boolean = true,
    tearLabel: String? = null,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    stubContent: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val hasStub = stubContent != null

    Column(modifier = modifier.fillMaxWidth()) {
        if (showTopTeeth) {
            ReceiptSawtoothEdge(isTop = true)
        }

        // Main receipt body
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val strokePx = 1.dp.toPx()
                    val hs = strokePx * 0.5f
                    val connectTop = showTopTeeth
                    val connectBottom = hasStub || showBottomTeeth
                    val topBleed = if (connectTop) -0.75f else 0f
                    val bottomBleed = if (connectBottom) 0.75f else 0f

                    drawRect(
                        color = PaperReceiptBg,
                        topLeft = Offset(0f, topBleed),
                        size = Size(size.width, size.height - topBleed + bottomBleed),
                    )
                    // Left & right hairline borders
                    drawLine(
                        color = BorderHairline,
                        start = Offset(hs, topBleed),
                        end = Offset(hs, size.height + bottomBleed),
                        strokeWidth = strokePx,
                    )
                    drawLine(
                        color = BorderHairline,
                        start = Offset(size.width - hs, topBleed),
                        end = Offset(size.width - hs, size.height + bottomBleed),
                        strokeWidth = strokePx,
                    )
                    if (!showTopTeeth) {
                        drawLine(
                            color = BorderHairline,
                            start = Offset(0f, hs),
                            end = Offset(size.width, hs),
                            strokeWidth = strokePx,
                        )
                    }
                    if (!hasStub && !showBottomTeeth) {
                        drawLine(
                            color = BorderHairline,
                            start = Offset(0f, size.height - hs),
                            end = Offset(size.width, size.height - hs),
                            strokeWidth = strokePx,
                        )
                    }
                }
                .padding(contentPadding),
            content = content,
        )

        // True transparent-cutout semicircular tear seam
        if (hasStub) {
            val notchRadius = 8.dp
            val minSeamHeight = if (tearLabel.isNullOrBlank()) 18.dp else 24.dp

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minSeamHeight)
                    .drawBehind {
                        val strokePx = 1.dp.toPx()
                        val hs = strokePx * 0.5f
                        val cy = size.height * 0.5f
                        val r = notchRadius.toPx().coerceAtMost(size.height * 0.48f)
                        val topBleed = -0.75f
                        val bottomBleed = size.height + 0.75f

                        // Paper fill path with left & right concave semicircular cutouts carved out.
                        val fillPath = Path().apply {
                            moveTo(0f, topBleed)
                            lineTo(size.width, topBleed)
                            lineTo(size.width, cy - r)
                            arcTo(
                                rect = Rect(
                                    left = size.width - r,
                                    top = cy - r,
                                    right = size.width + r,
                                    bottom = cy + r,
                                ),
                                startAngleDegrees = -90f,
                                sweepAngleDegrees = -180f,
                                forceMoveTo = false,
                            )
                            lineTo(size.width, bottomBleed)
                            lineTo(0f, bottomBleed)
                            lineTo(0f, cy + r)
                            arcTo(
                                rect = Rect(
                                    left = -r,
                                    top = cy - r,
                                    right = r,
                                    bottom = cy + r,
                                ),
                                startAngleDegrees = 90f,
                                sweepAngleDegrees = -180f,
                                forceMoveTo = false,
                            )
                            close()
                        }
                        drawPath(path = fillPath, color = PaperReceiptBg)

                        // Exact hairline stroke tracing the left/right edges and concave notches.
                        val arcRadius = r + hs
                        val dy = sqrt(max(0f, arcRadius * arcRadius - hs * hs))
                        val alphaDeg = (atan2(dy, hs) * (180.0 / PI)).toFloat()

                        val leftBorder = Path().apply {
                            moveTo(hs, topBleed)
                            lineTo(hs, cy - dy)
                            arcTo(
                                rect = Rect(
                                    left = -arcRadius,
                                    top = cy - arcRadius,
                                    right = arcRadius,
                                    bottom = cy + arcRadius,
                                ),
                                startAngleDegrees = -alphaDeg,
                                sweepAngleDegrees = 2f * alphaDeg,
                                forceMoveTo = false,
                            )
                            lineTo(hs, bottomBleed)
                        }
                        val rightBorder = Path().apply {
                            moveTo(size.width - hs, topBleed)
                            lineTo(size.width - hs, cy - dy)
                            arcTo(
                                rect = Rect(
                                    left = size.width - arcRadius,
                                    top = cy - arcRadius,
                                    right = size.width + arcRadius,
                                    bottom = cy + arcRadius,
                                ),
                                startAngleDegrees = -(180f - alphaDeg),
                                sweepAngleDegrees = -2f * alphaDeg,
                                forceMoveTo = false,
                            )
                            lineTo(size.width - hs, bottomBleed)
                        }
                        val borderStyle = Stroke(width = strokePx, cap = StrokeCap.Butt, join = StrokeJoin.Round)
                        drawPath(path = leftBorder, color = BorderHairline, style = borderStyle)
                        drawPath(path = rightBorder, color = BorderHairline, style = borderStyle)

                        // Centered horizontal dashed tear line
                        val dashStart = (r + 6.dp.toPx()).coerceAtMost(size.width * 0.5f)
                        val dashEnd = (size.width - r - 6.dp.toPx()).coerceAtLeast(size.width * 0.5f)
                        if (dashEnd > dashStart) {
                            drawLine(
                                color = DefaultReceiptDividerColor,
                                start = Offset(dashStart, cy),
                                end = Offset(dashEnd, cy),
                                strokeWidth = strokePx,
                                pathEffect = PathEffect.dashPathEffect(
                                    floatArrayOf(4.dp.toPx(), 3.dp.toPx()),
                                    0f,
                                ),
                            )
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (!tearLabel.isNullOrBlank()) {
                    Text(
                        text = tearLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            letterSpacing = 0.8.sp,
                        ),
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .background(PaperReceiptBg)
                            .padding(horizontal = 8.dp, vertical = 1.dp),
                    )
                }
            }

            // Tear-off stub section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        val strokePx = 1.dp.toPx()
                        val hs = strokePx * 0.5f
                        val topBleed = -0.75f
                        val bottomBleed = if (showBottomTeeth) 0.75f else 0f

                        drawRect(
                            color = PaperReceiptBg,
                            topLeft = Offset(0f, topBleed),
                            size = Size(size.width, size.height - topBleed + bottomBleed),
                        )
                        drawLine(
                            color = BorderHairline,
                            start = Offset(hs, topBleed),
                            end = Offset(hs, size.height + bottomBleed),
                            strokeWidth = strokePx,
                        )
                        drawLine(
                            color = BorderHairline,
                            start = Offset(size.width - hs, topBleed),
                            end = Offset(size.width - hs, size.height + bottomBleed),
                            strokeWidth = strokePx,
                        )
                        if (!showBottomTeeth) {
                            drawLine(
                                color = BorderHairline,
                                start = Offset(0f, size.height - hs),
                                end = Offset(size.width, size.height - hs),
                                strokeWidth = strokePx,
                            )
                        }
                    }
                    .padding(contentPadding),
                content = stubContent,
            )
        }

        if (showBottomTeeth) {
            ReceiptSawtoothEdge(isTop = false)
        }
    }
}

/**
 * Pixel-aligned dashed horizontal divider for receipt cards and ledgers.
 */
@Composable
fun ReceiptDashedDivider(
    modifier: Modifier = Modifier,
    color: Color = DefaultReceiptDividerColor,
    strokeWidth: Dp = 1.dp,
    dashLength: Dp = 4.dp,
    gapLength: Dp = 3.dp,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(strokeWidth),
    ) {
        val strokePx = strokeWidth.toPx()
        val y = size.height * 0.5f
        drawLine(
            color = color,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = strokePx,
            pathEffect = PathEffect.dashPathEffect(
                floatArrayOf(dashLength.toPx(), gapLength.toPx()),
                0f,
            ),
        )
    }
}

/**
 * Tilted double-bordered rubber stamp badge without offscreen blend layers.
 */
@Composable
fun ReceiptStampBadge(
    text: String,
    modifier: Modifier = Modifier,
    tint: Color = BrandPrimary,
    rotationDegrees: Float = -6f,
) {
    val outerShape = RoundedCornerShape(RadiusTag)
    val innerShape = RoundedCornerShape(2.dp)
    val inkColor = tint.copy(alpha = 0.90f)

    Box(
        modifier = modifier
            .graphicsLayer { rotationZ = rotationDegrees }
            .background(color = tint.copy(alpha = 0.08f), shape = outerShape)
            .border(width = 1.5.dp, color = inkColor, shape = outerShape)
            .padding(2.dp)
            .border(width = 0.8.dp, color = tint.copy(alpha = 0.65f), shape = innerShape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = inkColor,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.sp,
                letterSpacing = 0.8.sp,
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Warm paper ledger box framed by a crisp `4.dp` dashed hairline border.
 */
@Composable
fun ReceiptLedgerBox(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val strokePx = 1.dp.toPx()
                val hs = strokePx * 0.5f
                val cornerPx = RadiusControl.toPx()
                drawRoundRect(
                    color = BgCanvas,
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                )
                drawRoundRect(
                    color = DefaultReceiptDividerColor,
                    topLeft = Offset(hs, hs),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    style = Stroke(
                        width = strokePx,
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(4.dp.toPx(), 3.dp.toPx()),
                            0f,
                        ),
                    ),
                )
            }
            .padding(contentPadding),
        content = content,
    )
}

/**
 * Key-value ledger row connected with a subtle dotted leader.
 * Set [isMonoValue] to `true` ONLY for pure numbers/prices/clocks/codes.
 */
@Composable
fun ReceiptLedgerRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = TextPrimary,
    isMonoValue: Boolean = false,
    showTopDivider: Boolean = false,
) {
    val valueStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold).let {
        if (isMonoValue) it.monoTabularNums() else it.tabularNums()
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (showTopDivider) {
            ReceiptDashedDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = Color(0x281C1917),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ReceiptDashedDivider(
                modifier = Modifier.weight(1f),
                color = Color(0x261C1917),
                dashLength = 2.dp,
                gapLength = 3.dp,
            )
            Text(
                text = value,
                style = valueStyle,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Deterministic pixel-aligned vector barcode strip with optional monospace caption.
 */
@Composable
fun ReceiptBarcode(
    seed: String,
    caption: String? = null,
    modifier: Modifier = Modifier,
    barColor: Color = TextPrimary,
    barHeight: Dp = 28.dp,
) {
    val bars = remember(seed) { computeReceiptBarcodeBars(seed) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight),
        ) {
            val totalUnits = bars.sumOf { it.first }
            if (totalUnits <= 0 || size.width <= 0f) return@Canvas

            val unitPx = size.width / totalUnits.toFloat()
            var unitCursor = 0
            for ((units, isBar) in bars) {
                val startX = (unitCursor * unitPx).roundToInt().toFloat()
                val endX = ((unitCursor + units) * unitPx).roundToInt().toFloat()
                if (isBar && endX > startX) {
                    drawRect(
                        color = barColor,
                        topLeft = Offset(startX, 0f),
                        size = Size(endX - startX, size.height),
                    )
                }
                unitCursor += units
            }
        }
        if (!caption.isNullOrBlank()) {
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall
                    .monoTabularNums()
                    .copy(letterSpacing = 1.2.sp),
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Lightweight member chip. Current user (`isSelf = true`) uses a warm-white tint,
 * subtle Terracotta outline, and a 6.dp Terracotta dot — never a heavy solid black fill.
 */
@Composable
fun GpMemberTag(
    text: String,
    modifier: Modifier = Modifier,
    isSelf: Boolean = false,
) {
    val shape = RoundedCornerShape(RadiusTag)
    val bgColor = if (isSelf) SelfMemberTagBg else BgCanvas
    val borderColor = if (isSelf) BrandPrimary.copy(alpha = 0.45f) else BorderHairline
    val textColor = if (isSelf) TextPrimary else TextSecondary

    Row(
        modifier = modifier
            .background(color = bgColor, shape = shape)
            .border(width = 1.dp, color = borderColor, shape = shape)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (isSelf) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(color = BrandPrimary, shape = CircleShape),
            )
        }
        Text(
            text = text,
            color = textColor,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (isSelf) FontWeight.Bold else FontWeight.SemiBold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
