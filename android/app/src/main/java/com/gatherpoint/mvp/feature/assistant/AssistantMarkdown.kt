package com.gatherpoint.mvp.feature.assistant

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPressed
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.RadiusCard
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmOutlineVariant
import com.gatherpoint.mvp.core.ui.tabularNums
import org.commonmark.ext.gfm.strikethrough.Strikethrough
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.ext.gfm.tables.TableBody
import org.commonmark.ext.gfm.tables.TableCell
import org.commonmark.ext.gfm.tables.TableHead
import org.commonmark.ext.gfm.tables.TableRow
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.node.BlockQuote
import org.commonmark.node.BulletList
import org.commonmark.node.Code
import org.commonmark.node.Emphasis
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.Text as MdTextNode
import org.commonmark.node.ThematicBreak
import org.commonmark.parser.Parser
import kotlin.math.max

// =========================================================================
// Pure JVM Markdown AST -> UI Model (CommonMark + GFM Tables + Strikethrough)
// =========================================================================

sealed interface MdInline {
    data class Text(val value: String) : MdInline
    data class Bold(val children: List<MdInline>) : MdInline
    data class Italic(val children: List<MdInline>) : MdInline
    data class Strikethrough(val children: List<MdInline>) : MdInline
    data class Code(val value: String) : MdInline
    data class Link(val url: String, val children: List<MdInline>) : MdInline
    data object LineBreak : MdInline
}

enum class MdTableAlignment {
    LEFT,
    CENTER,
    RIGHT,
}

data class MdTableCell(
    val inlines: List<MdInline>,
    val alignment: MdTableAlignment = MdTableAlignment.LEFT,
)

data class MdListItem(
    val blocks: List<MdBlock>,
)

sealed interface MdBlock {
    data class Heading(val level: Int, val inlines: List<MdInline>) : MdBlock
    data class Paragraph(val inlines: List<MdInline>) : MdBlock
    data class BulletList(val items: List<MdListItem>) : MdBlock
    data class OrderedList(val startNumber: Int, val items: List<MdListItem>) : MdBlock
    data class BlockQuote(val blocks: List<MdBlock>) : MdBlock
    data class CodeBlock(val language: String?, val code: String) : MdBlock
    data object ThematicBreak : MdBlock
    data class Table(
        val headers: List<MdTableCell>,
        val rows: List<List<MdTableCell>>,
    ) : MdBlock
}

private val assistantMarkdownParser: Parser by lazy {
    val extensions = listOf(
        TablesExtension.create(),
        StrikethroughExtension.create(),
    )
    Parser.builder()
        .extensions(extensions)
        .build()
}

/**
 * Pure JVM parser converting Markdown (including GFM tables, strikethrough, nested lists,
 * blockquotes, fenced code blocks, and partial/unclosed streaming tokens) into [MdBlock]s.
 */
fun parseAssistantMarkdown(markdown: String): List<MdBlock> {
    if (markdown.isBlank()) return emptyList()
    return runCatching {
        val document = assistantMarkdownParser.parse(markdown)
        extractBlocks(document)
    }.getOrElse {
        listOf(MdBlock.Paragraph(listOf(MdInline.Text(markdown))))
    }
}

private fun extractBlocks(parent: Node): List<MdBlock> {
    val result = mutableListOf<MdBlock>()
    var child = parent.firstChild
    while (child != null) {
        when (child) {
            is Heading -> result.add(
                MdBlock.Heading(
                    level = child.level.coerceIn(1, 6),
                    inlines = extractInlines(child),
                ),
            )
            is Paragraph -> {
                val inlines = extractInlines(child)
                if (inlines.isNotEmpty()) {
                    result.add(MdBlock.Paragraph(inlines))
                }
            }
            is BulletList -> {
                val items = extractListItems(child)
                if (items.isNotEmpty()) {
                    result.add(MdBlock.BulletList(items))
                }
            }
            is OrderedList -> {
                val items = extractListItems(child)
                if (items.isNotEmpty()) {
                    result.add(
                        MdBlock.OrderedList(
                            startNumber = child.markerStartNumber ?: 1,
                            items = items,
                        ),
                    )
                }
            }
            is BlockQuote -> {
                val inner = extractBlocks(child)
                if (inner.isNotEmpty()) {
                    result.add(MdBlock.BlockQuote(inner))
                }
            }
            is FencedCodeBlock -> {
                val lang = child.info?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.takeIf { it.isNotEmpty() }
                result.add(
                    MdBlock.CodeBlock(
                        language = lang,
                        code = child.literal.orEmpty().trimEnd('\n', '\r'),
                    ),
                )
            }
            is IndentedCodeBlock -> {
                result.add(
                    MdBlock.CodeBlock(
                        language = null,
                        code = child.literal.orEmpty().trimEnd('\n', '\r'),
                    ),
                )
            }
            is ThematicBreak -> result.add(MdBlock.ThematicBreak)
            is TableBlock -> extractTable(child)?.let(result::add)
            is HtmlBlock -> {
                val text = child.literal.orEmpty().trim()
                if (text.isNotEmpty()) {
                    result.add(MdBlock.Paragraph(listOf(MdInline.Text(text))))
                }
            }
            else -> {
                // Keep content safe instead of dropping unexpected AST blocks.
                val nested = extractBlocks(child)
                if (nested.isNotEmpty()) {
                    result.addAll(nested)
                }
            }
        }
        child = child.next
    }
    return result
}

private fun extractListItems(listNode: Node): List<MdListItem> {
    val items = mutableListOf<MdListItem>()
    var child = listNode.firstChild
    while (child != null) {
        if (child is ListItem) {
            items.add(MdListItem(extractBlocks(child)))
        }
        child = child.next
    }
    return items
}

private fun extractTable(tableBlock: TableBlock): MdBlock.Table? {
    val headers = mutableListOf<MdTableCell>()
    val rows = mutableListOf<List<MdTableCell>>()

    var section = tableBlock.firstChild
    while (section != null) {
        when (section) {
            is TableHead -> {
                var row = section.firstChild
                while (row != null) {
                    if (row is TableRow && headers.isEmpty()) {
                        headers.addAll(extractTableRow(row))
                    }
                    row = row.next
                }
            }
            is TableBody -> {
                var row = section.firstChild
                while (row != null) {
                    if (row is TableRow) {
                        rows.add(extractTableRow(row))
                    }
                    row = row.next
                }
            }
        }
        section = section.next
    }

    if (headers.isEmpty() && rows.isEmpty()) return null
    val colCount = max(headers.size, rows.maxOfOrNull { it.size } ?: 0)
    val paddedHeaders = padTableRow(headers, colCount)
    val paddedRows = rows.map { padTableRow(it, colCount, paddedHeaders) }
    return MdBlock.Table(headers = paddedHeaders, rows = paddedRows)
}

private fun extractTableRow(rowNode: TableRow): List<MdTableCell> {
    val cells = mutableListOf<MdTableCell>()
    var cell = rowNode.firstChild
    while (cell != null) {
        if (cell is TableCell) {
            val alignment = when (cell.alignment) {
                TableCell.Alignment.CENTER -> MdTableAlignment.CENTER
                TableCell.Alignment.RIGHT -> MdTableAlignment.RIGHT
                TableCell.Alignment.LEFT, null -> MdTableAlignment.LEFT
            }
            cells.add(
                MdTableCell(
                    inlines = extractInlines(cell, softBreakAsSpace = true),
                    alignment = alignment,
                ),
            )
        }
        cell = cell.next
    }
    return cells
}

private fun padTableRow(
    cells: List<MdTableCell>,
    targetCount: Int,
    referenceHeaders: List<MdTableCell>? = null,
): List<MdTableCell> {
    if (cells.size >= targetCount) return cells
    val padded = cells.toMutableList()
    while (padded.size < targetCount) {
        val align = referenceHeaders?.getOrNull(padded.size)?.alignment ?: MdTableAlignment.LEFT
        padded.add(MdTableCell(emptyList(), align))
    }
    return padded
}

private fun extractInlines(parent: Node, softBreakAsSpace: Boolean = false): List<MdInline> {
    val result = mutableListOf<MdInline>()
    var child = parent.firstChild
    while (child != null) {
        when (child) {
            is MdTextNode -> {
                val value = child.literal.orEmpty()
                if (value.isNotEmpty()) result.add(MdInline.Text(value))
            }
            is StrongEmphasis -> result.add(MdInline.Bold(extractInlines(child, softBreakAsSpace)))
            is Emphasis -> result.add(MdInline.Italic(extractInlines(child, softBreakAsSpace)))
            is Strikethrough -> result.add(MdInline.Strikethrough(extractInlines(child, softBreakAsSpace)))
            is Code -> result.add(MdInline.Code(child.literal.orEmpty()))
            is Link -> result.add(
                MdInline.Link(
                    url = child.destination.orEmpty(),
                    children = extractInlines(child, softBreakAsSpace),
                ),
            )
            is SoftLineBreak -> {
                result.add(if (softBreakAsSpace) MdInline.Text(" ") else MdInline.LineBreak)
            }
            is HardLineBreak -> result.add(MdInline.LineBreak)
            is Image -> {
                val alt = extractInlines(child, softBreakAsSpace)
                if (alt.isNotEmpty()) result.addAll(alt)
            }
            is HtmlInline -> {
                val literal = child.literal.orEmpty()
                if (literal.isNotEmpty()) result.add(MdInline.Text(literal))
            }
            else -> result.addAll(extractInlines(child, softBreakAsSpace))
        }
        child = child.next
    }
    return result
}

internal fun flattenInlinesToPlainText(inlines: List<MdInline>): String = buildString {
    inlines.forEach { inline ->
        when (inline) {
            is MdInline.Text -> append(inline.value)
            is MdInline.Bold -> append(flattenInlinesToPlainText(inline.children))
            is MdInline.Italic -> append(flattenInlinesToPlainText(inline.children))
            is MdInline.Strikethrough -> append(flattenInlinesToPlainText(inline.children))
            is MdInline.Code -> append(inline.value)
            is MdInline.Link -> append(flattenInlinesToPlainText(inline.children))
            MdInline.LineBreak -> append('\n')
        }
    }
}

// =========================================================================
// Warm Hearth Compose Renderer
// =========================================================================

@Composable
fun AssistantMarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(markdown) { parseAssistantMarkdown(markdown) }
    if (blocks.isEmpty()) return

    val uriHandler = LocalUriHandler.current
    val onOpenLink: (String) -> Unit = remember(uriHandler) {
        { url ->
            val trimmed = url.trim()
            if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
                runCatching { uriHandler.openUri(trimmed) }
            }
        }
    }

    MarkdownBlocksColumn(
        blocks = blocks,
        depth = 0,
        onOpenLink = onOpenLink,
        modifier = modifier,
    )
}

@Composable
private fun MarkdownBlocksColumn(
    blocks: List<MdBlock>,
    depth: Int,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = GatherPointThemeTokens.extendedColors
    val spacing = if (depth == 0) 8.dp else 5.dp

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> MarkdownHeadingBlock(block = block, onOpenLink = onOpenLink)
                is MdBlock.Paragraph -> {
                    val annotated = remember(block.inlines, onOpenLink) {
                        buildMarkdownAnnotatedString(block.inlines, onOpenLink)
                    }
                    Text(
                        text = annotated,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                    )
                }
                is MdBlock.BulletList -> MarkdownBulletListBlock(
                    items = block.items,
                    depth = depth,
                    onOpenLink = onOpenLink,
                )
                is MdBlock.OrderedList -> MarkdownOrderedListBlock(
                    startNumber = block.startNumber,
                    items = block.items,
                    depth = depth,
                    onOpenLink = onOpenLink,
                )
                is MdBlock.BlockQuote -> MarkdownBlockQuote(
                    blocks = block.blocks,
                    depth = depth,
                    onOpenLink = onOpenLink,
                )
                is MdBlock.CodeBlock -> MarkdownCodeBlock(block = block)
                MdBlock.ThematicBreak -> HorizontalDivider(
                    modifier = Modifier.padding(vertical = 2.dp),
                    thickness = 0.8.dp,
                    color = ext.dividerSubtle,
                )
                is MdBlock.Table -> MarkdownTableCard(table = block, onOpenLink = onOpenLink)
            }
        }
    }
}

@Composable
private fun MarkdownHeadingBlock(
    block: MdBlock.Heading,
    onOpenLink: (String) -> Unit,
) {
    val style = when (block.level) {
        1 -> MaterialTheme.typography.titleMedium.copy(
            fontSize = 16.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Bold,
        )
        2 -> MaterialTheme.typography.titleSmall.copy(
            fontSize = 15.sp,
            lineHeight = 21.sp,
            fontWeight = FontWeight.Bold,
        )
        3 -> MaterialTheme.typography.bodyLarge.copy(
            fontWeight = FontWeight.Bold,
        )
        else -> MaterialTheme.typography.bodyMedium.copy(
            fontWeight = FontWeight.Bold,
        )
    }
    val annotated = remember(block.inlines, onOpenLink) {
        buildMarkdownAnnotatedString(block.inlines, onOpenLink)
    }
    Text(
        text = annotated,
        style = style,
        color = TextPrimary,
        modifier = Modifier.padding(top = if (block.level <= 2) 2.dp else 0.dp),
    )
}

@Composable
private fun MarkdownBulletListBlock(
    items: List<MdListItem>,
    depth: Int,
    onOpenLink: (String) -> Unit,
) {
    val bulletChar = if (depth % 2 == 0) "•" else "◦"
    val bulletColor = if (depth == 0) BrandPrimary else TextSecondary

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (depth > 0) 4.dp else 0.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        items.forEach { item ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = bulletChar,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = bulletColor,
                    modifier = Modifier.width(16.dp),
                )
                Box(modifier = Modifier.weight(1f)) {
                    MarkdownBlocksColumn(
                        blocks = item.blocks,
                        depth = depth + 1,
                        onOpenLink = onOpenLink,
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkdownOrderedListBlock(
    startNumber: Int,
    items: List<MdListItem>,
    depth: Int,
    onOpenLink: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (depth > 0) 4.dp else 0.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        items.forEachIndexed { idx, item ->
            val label = "${startNumber + idx}."
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold).tabularNums(),
                    color = BrandPrimary,
                    modifier = Modifier.width(24.dp),
                )
                Box(modifier = Modifier.weight(1f)) {
                    MarkdownBlocksColumn(
                        blocks = item.blocks,
                        depth = depth + 1,
                        onOpenLink = onOpenLink,
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkdownBlockQuote(
    blocks: List<MdBlock>,
    depth: Int,
    onOpenLink: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(RadiusControl))
            .background(BgCanvas),
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(if (depth == 0) BrandPrimary.copy(alpha = 0.65f) else WarmOutlineVariant),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            MarkdownBlocksColumn(
                blocks = blocks,
                depth = depth + 1,
                onOpenLink = onOpenLink,
            )
        }
    }
}

@Composable
private fun MarkdownCodeBlock(block: MdBlock.CodeBlock) {
    Surface(
        shape = RoundedCornerShape(RadiusControl),
        color = BgCanvas,
        border = BorderStroke(1.dp, BorderHairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (!block.language.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BgSubtle.copy(alpha = 0.7f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text(
                        text = block.language,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = TextMuted,
                    )
                }
            }
            Text(
                text = block.code,
                style = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = TextPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun MarkdownTableCard(
    table: MdBlock.Table,
    onOpenLink: (String) -> Unit,
) {
    val ext = GatherPointThemeTokens.extendedColors
    val columnCount = table.headers.size
    val columnWidths = remember(table) {
        List(columnCount) { col -> estimateTableColumnWidth(table, col) }
    }

    Surface(
        shape = RoundedCornerShape(RadiusCard),
        color = BgSurface,
        border = BorderStroke(1.dp, BorderHairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            Column {
                // Header row
                if (table.headers.isNotEmpty()) {
                    Row(
                        modifier = Modifier.background(BgSubtle),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        table.headers.forEachIndexed { colIdx, cell ->
                            val annotated = remember(cell.inlines, onOpenLink) {
                                buildMarkdownAnnotatedString(cell.inlines, onOpenLink)
                            }
                            Text(
                                text = annotated,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 12.5.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                ).tabularNums(),
                                color = TextPrimary,
                                textAlign = cell.alignment.toComposeAlign(),
                                modifier = Modifier
                                    .width(columnWidths[colIdx])
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = BorderHairline,
                    )
                }

                // Body rows
                table.rows.forEachIndexed { rowIdx, row ->
                    if (rowIdx > 0) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = ext.dividerSubtle,
                        )
                    }
                    val rowBg = if (rowIdx % 2 == 1) Color(0xFFFAF8F4) else BgSurface
                    Row(
                        modifier = Modifier.background(rowBg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        row.forEachIndexed { colIdx, cell ->
                            val annotated = remember(cell.inlines, onOpenLink) {
                                buildMarkdownAnnotatedString(cell.inlines, onOpenLink)
                            }
                            Text(
                                text = annotated,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.5.sp,
                                    lineHeight = 17.sp,
                                ).tabularNums(),
                                color = TextPrimary,
                                textAlign = cell.alignment.toComposeAlign(),
                                modifier = Modifier
                                    .width(columnWidths.getOrElse(colIdx) { 96.dp })
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun estimateTableColumnWidth(table: MdBlock.Table, colIndex: Int): Dp {
    var maxWeight = 0f
    val candidates = buildList {
        table.headers.getOrNull(colIndex)?.let(::add)
        table.rows.forEach { row -> row.getOrNull(colIndex)?.let(::add) }
    }
    for (cell in candidates) {
        val text = flattenInlinesToPlainText(cell.inlines)
        var weight = 0f
        for (ch in text) {
            weight += if (ch.code > 0x7F) 1.75f else 0.95f
        }
        if (weight > maxWeight) maxWeight = weight
    }
    val estimatedDp = (maxWeight * 7.8f + 24f).coerceIn(72f, 200f)
    return estimatedDp.dp
}

private fun MdTableAlignment.toComposeAlign(): TextAlign = when (this) {
    MdTableAlignment.LEFT -> TextAlign.Start
    MdTableAlignment.CENTER -> TextAlign.Center
    MdTableAlignment.RIGHT -> TextAlign.End
}

private fun buildMarkdownAnnotatedString(
    inlines: List<MdInline>,
    onOpenLink: (String) -> Unit,
): AnnotatedString = buildAnnotatedString {
    appendInlines(inlines, onOpenLink)
}

private fun AnnotatedString.Builder.appendInlines(
    inlines: List<MdInline>,
    onOpenLink: (String) -> Unit,
) {
    inlines.forEach { inline ->
        when (inline) {
            is MdInline.Text -> append(inline.value)
            is MdInline.Bold -> {
                val start = length
                appendInlines(inline.children, onOpenLink)
                addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, length)
            }
            is MdInline.Italic -> {
                val start = length
                appendInlines(inline.children, onOpenLink)
                addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
            }
            is MdInline.Strikethrough -> {
                val start = length
                appendInlines(inline.children, onOpenLink)
                addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = TextMuted), start, length)
            }
            is MdInline.Code -> {
                val start = length
                append(" ")
                append(inline.value)
                append(" ")
                addStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = BrandPressed,
                        background = BgSubtle,
                    ),
                    start,
                    length,
                )
            }
            is MdInline.Link -> {
                val start = length
                val linkStyle = TextLinkStyles(
                    style = SpanStyle(
                        color = BrandPrimary,
                        textDecoration = TextDecoration.Underline,
                        fontWeight = FontWeight.Medium,
                    ),
                )
                val safeUrl = inline.url.trim()
                if (safeUrl.startsWith("https://", ignoreCase = true) || safeUrl.startsWith("http://", ignoreCase = true)) {
                    pushLink(
                        LinkAnnotation.Url(
                            url = safeUrl,
                            styles = linkStyle,
                            linkInteractionListener = { onOpenLink(safeUrl) },
                        ),
                    )
                    appendInlines(inline.children, onOpenLink)
                    pop()
                } else {
                    appendInlines(inline.children, onOpenLink)
                    addStyle(
                        SpanStyle(
                            color = BrandPrimary,
                            textDecoration = TextDecoration.Underline,
                        ),
                        start,
                        length,
                    )
                }
            }
            MdInline.LineBreak -> append("\n")
        }
    }
}
