package id.gayuh.musehub.studio.ui.screens

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.gayuh.musehub.studio.ui.icons.MuseIcons
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.webview.MuseWebProfilePool
import kotlinx.coroutines.launch

sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class Bullet(val text: String, val indexLabel: String? = null) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class CodeBlock(val lang: String, val code: String) : MdBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock
}

fun stripMarkdownForPlainCopy(raw: String): String {
    return raw
        .replace(Regex("^#{1,6}\\s+", RegexOption.MULTILINE), "")
        .replace(Regex("\\*\\*(.*?)\\*\\*"), "$1")
        .replace(Regex("`([^`]*)`"), "$1")
        .replace(Regex("^>\\s?", RegexOption.MULTILINE), "")
        .replace(Regex("^[-*]\\s+", RegexOption.MULTILINE), "• ")
        .trim()
}

fun extractProtocolTags(rawContent: String): List<String> {
    val matches = Regex("\\[MH_[^\\]]+]").findAll(rawContent)
    return matches.map { it.value }.distinct().toList()
}

fun parseMarkdownBlocks(raw: String): List<MdBlock> {
    val lines = raw.replace("\r\n", "\n").split("\n")
    val blocks = mutableListOf<MdBlock>()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()
        if (trimmed.isEmpty()) {
            i++
            continue
        }
        if (trimmed.startsWith("```")) {
            val lang = trimmed.removePrefix("```").trim()
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines.add(lines[i])
                i++
            }
            if (i < lines.size) i++
            blocks.add(MdBlock.CodeBlock(lang, codeLines.joinToString("\n")))
            continue
        }
        if (trimmed.startsWith("|") && trimmed.indexOf('|', startIndex = 1) >= 0) {
            val tableLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith("|")) {
                tableLines.add(lines[i].trim())
                i++
            }
            val parsedRows = tableLines
                .filterNot { row -> row.replace("|", "").replace("-", "").replace(":", "").isBlank() }
                .map { row ->
                    row.trim('|').split("|").map { it.trim() }
                }
            if (parsedRows.isNotEmpty()) {
                val headers = parsedRows.first()
                val body = if (parsedRows.size > 1) parsedRows.drop(1) else emptyList()
                blocks.add(MdBlock.Table(headers, body))
            }
            continue
        }
        when {
            trimmed.startsWith("### ") -> blocks.add(MdBlock.Heading(3, trimmed.removePrefix("### ").trim()))
            trimmed.startsWith("## ") -> blocks.add(MdBlock.Heading(2, trimmed.removePrefix("## ").trim()))
            trimmed.startsWith("# ") -> blocks.add(MdBlock.Heading(1, trimmed.removePrefix("# ").trim()))
            trimmed.startsWith("> ") -> blocks.add(MdBlock.Quote(trimmed.removePrefix("> ").trim()))
            trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") -> {
                blocks.add(MdBlock.Bullet(trimmed.drop(2).trim()))
            }
            Regex("^\\d+\\.\\s+.*").matches(trimmed) -> {
                val idx = trimmed.substringBefore(".").trim()
                val body = trimmed.substringAfter(". ").trim()
                blocks.add(MdBlock.Bullet(body, indexLabel = "$idx."))
            }
            else -> {
                val para = mutableListOf(trimmed)
                i++
                while (i < lines.size) {
                    val next = lines[i].trim()
                    if (next.isEmpty() || next.startsWith("#") || next.startsWith("```") ||
                        next.startsWith("|") || next.startsWith("> ") ||
                        next.startsWith("- ") || next.startsWith("* ")
                    ) break
                    para.add(next)
                    i++
                }
                blocks.add(MdBlock.Paragraph(para.joinToString(" ")))
                continue
            }
        }
        i++
    }
    return blocks
}

@Composable
fun buildRichInlineAnnotatedString(
    text: String,
    baseColor: Color,
    codeBg: Color,
    highlightQuery: String = ""
): AnnotatedString {
    return buildAnnotatedString {
        var idx = 0
        val tokenRegex = Regex("(\\*\\*[^*]+\\*\\*|`[^`]+`)")
        for (m in tokenRegex.findAll(text)) {
            if (m.range.first > idx) {
                appendHighlighted(text.substring(idx, m.range.first), baseColor, highlightQuery)
            }
            val token = m.value
            if (token.startsWith("**") && token.endsWith("**")) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = baseColor)) {
                    append(token.substring(2, token.length - 2))
                }
            } else if (token.startsWith("`") && token.endsWith("`")) {
                withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg, color = baseColor)) {
                    append(" ${token.substring(1, token.length - 1)} ")
                }
            }
            idx = m.range.last + 1
        }
        if (idx < text.length) {
            appendHighlighted(text.substring(idx), baseColor, highlightQuery)
        }
    }
}

private fun AnnotatedString.Builder.appendHighlighted(
    segment: String,
    baseColor: Color,
    query: String
) {
    if (query.isBlank()) {
        append(segment)
        return
    }
    val lowerSeg = segment.lowercase()
    val lowerQ = query.lowercase()
    var pos = 0
    while (pos < segment.length) {
        val hit = lowerSeg.indexOf(lowerQ, pos)
        if (hit < 0) {
            append(segment.substring(pos))
            break
        }
        if (hit > pos) append(segment.substring(pos, hit))
        withStyle(SpanStyle(background = Color(0x66F59E0B), fontWeight = FontWeight.Bold, color = baseColor)) {
            append(segment.substring(hit, hit + query.length))
        }
        pos = hit + query.length
    }
}

@Composable
fun RichMarkdownBlockList(
    blocks: List<MdBlock>,
    fontScale: Float = 1.0f,
    highlightQuery: String = "",
    onCopyCode: (String) -> Unit
) {
    val palette = LocalMusePalette.current
    val textColor = if (palette.isDark) Color(0xFFE6EDF3) else palette.inkPrimary
    val codeBg = if (palette.isDark) Color(0xFF0D1117) else palette.well
    val bodySize = (14.5f * fontScale).sp
    val bodyLineHeight = (14.5f * 1.5f * fontScale).sp

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    val sz = when (block.level) {
                        1 -> (18f * fontScale).sp
                        2 -> (16.5f * fontScale).sp
                        else -> (15f * fontScale).sp
                    }
                    Text(
                        text = buildRichInlineAnnotatedString(block.text, textColor, codeBg, highlightQuery),
                        style = TextStyle(fontSize = sz, fontWeight = FontWeight.Bold, lineHeight = (sz.value * 1.35f).sp),
                        color = textColor,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                is MdBlock.Paragraph -> {
                    Text(
                        text = buildRichInlineAnnotatedString(block.text, textColor, codeBg, highlightQuery),
                        style = TextStyle(fontSize = bodySize, lineHeight = bodyLineHeight),
                        color = textColor
                    )
                }
                is MdBlock.Bullet -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = block.indexLabel ?: "•",
                            style = TextStyle(fontSize = bodySize, fontWeight = FontWeight.Bold, lineHeight = bodyLineHeight),
                            color = palette.accent
                        )
                        Text(
                            text = buildRichInlineAnnotatedString(block.text, textColor, codeBg, highlightQuery),
                            style = TextStyle(fontSize = bodySize, lineHeight = bodyLineHeight),
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is MdBlock.Quote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.well)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(modifier = Modifier.width(3.dp).height(20.dp).background(palette.accent))
                        Text(
                            text = buildRichInlineAnnotatedString(block.text, palette.inkSecondary, codeBg, highlightQuery),
                            style = TextStyle(fontSize = bodySize, lineHeight = bodyLineHeight),
                            color = palette.inkSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is MdBlock.CodeBlock -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(codeBg)
                            .border(0.75.dp, palette.hairline, RoundedCornerShape(12.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.well)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = block.lang.ifBlank { "code" },
                                style = MuseType.Meta,
                                color = palette.inkMuted
                            )
                            Text(
                                text = "Salin Kode",
                                style = MuseType.Meta,
                                color = palette.accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.accentSoft)
                                    .clickable { onCopyCode(block.code) }
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Box(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(10.dp)) {
                            Text(
                                text = block.code,
                                style = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = (12.5f * fontScale).sp,
                                    lineHeight = (18f * fontScale).sp
                                ),
                                color = textColor
                            )
                        }
                    }
                }
                is MdBlock.Table -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .clip(RoundedCornerShape(10.dp))
                            .border(0.75.dp, palette.hairline, RoundedCornerShape(10.dp))
                    ) {
                        Row(modifier = Modifier.background(palette.well)) {
                            block.headers.forEach { h ->
                                Text(
                                    text = h,
                                    style = TextStyle(fontSize = (12.5f * fontScale).sp, fontWeight = FontWeight.Bold),
                                    color = textColor,
                                    modifier = Modifier
                                        .width(120.dp)
                                        .border(0.5.dp, palette.hairline)
                                        .padding(8.dp)
                                )
                            }
                        }
                        block.rows.forEach { row ->
                            Row {
                                block.headers.indices.forEach { colIdx ->
                                    Text(
                                        text = row.getOrElse(colIdx) { "" },
                                        style = TextStyle(fontSize = (12.5f * fontScale).sp),
                                        color = textColor,
                                        modifier = Modifier
                                            .width(120.dp)
                                            .border(0.5.dp, palette.hairline)
                                            .padding(8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RichChatMessageCard(
    senderName: String,
    senderRole: String,
    containerId: String,
    timestamp: String,
    displayContent: String,
    rawContent: String,
    fontScale: Float,
    onOpenReaderMode: () -> Unit,
    onShowBanner: (String) -> Unit
) {
    val palette = LocalMusePalette.current
    val context = LocalContext.current
    val isUser = senderRole == "user"
    val cardBg = if (isUser) palette.accentSoft else if (palette.isDark) Color(0xFF161B22) else palette.surface
    val accentBar = when (containerId) {
        "CTR-01" -> Color(0xFF3B82F6)
        "CTR-02" -> Color(0xFF10B981)
        "CTR-03" -> Color(0xFFF59E0B)
        "CTR-04" -> Color(0xFF8B5CF6)
        "CTR-05" -> Color(0xFFEC4899)
        else -> palette.accent
    }

    val lines = remember(displayContent) { displayContent.lines() }
    val wordCount = remember(displayContent) { displayContent.split(Regex("\\s+")).count { it.isNotBlank() } }
    val isLong = !isUser && (lines.size > 10 || wordCount > 150)
    var expanded by remember { mutableStateOf(!isLong) }
    var showDelegationTags by remember { mutableStateOf(false) }

    val protocolTags = remember(rawContent) { extractProtocolTags(rawContent) }
    val visibleText = remember(displayContent, expanded, isLong) {
        if (!isLong || expanded) displayContent
        else {
            val preview = lines.take(4).joinToString("\n").take(320)
            if (preview.length < displayContent.length) "$preview..." else preview
        }
    }
    val blocks = remember(visibleText) { parseMarkdownBlocks(visibleText) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isUser) 0.88f else 0.96f)
                .clip(RoundedCornerShape(18.dp))
                .background(cardBg)
                .border(0.75.dp, if (isUser) palette.accent else palette.hairline, RoundedCornerShape(18.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    if (containerId.isNotBlank()) {
                        Text(
                            text = containerId,
                            style = MuseType.Meta,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(accentBar)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = "$senderName · $timestamp",
                        style = MuseType.Meta,
                        color = if (isUser) palette.accent else palette.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!isUser) {
                        Text(
                            text = "Mode Baca",
                            style = MuseType.Meta,
                            color = palette.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.accentSoft)
                                .clickable { onOpenReaderMode() }
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = "Salin",
                        style = MuseType.Meta,
                        color = palette.inkPrimary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.well)
                            .combinedClickable(
                                onClick = {
                                    MuseWebProfilePool.copyToClipboard(
                                        context,
                                        "MuseHub",
                                        stripMarkdownForPlainCopy(displayContent)
                                    )
                                    onShowBanner("Teks bersih disalin.")
                                },
                                onLongClick = {
                                    MuseWebProfilePool.copyToClipboard(context, "MuseHub Markdown", displayContent)
                                    onShowBanner("Markdown mentah disalin.")
                                }
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (isLong && !expanded) {
                Text(
                    text = "Ringkasan Cepat (TL;DR)",
                    style = MuseType.Meta,
                    fontWeight = FontWeight.Bold,
                    color = palette.accent
                )
            }

            SelectionContainer {
                RichMarkdownBlockList(
                    blocks = blocks,
                    fontScale = fontScale,
                    onCopyCode = { code ->
                        MuseWebProfilePool.copyToClipboard(context, "MuseHub Code", code)
                        onShowBanner("Blok kode disalin.")
                    }
                )
            }

            if (isLong) {
                Text(
                    text = if (expanded) "Ringkas Tampilan" else "Baca Selengkapnya ($wordCount kata)",
                    style = MuseType.Meta,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.accent,
                    modifier = Modifier.clickable { expanded = !expanded }.padding(vertical = 2.dp)
                )
            }

            if (protocolTags.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.well)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (showDelegationTags) "▾ Detail Delegasi (${protocolTags.size})" else "▸ Detail Delegasi (${protocolTags.size})",
                        style = MuseType.Meta,
                        color = palette.inkSecondary,
                        modifier = Modifier.clickable { showDelegationTags = !showDelegationTags }
                    )
                    if (showDelegationTags) {
                        Text(
                            text = protocolTags.joinToString("\n"),
                            style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                            color = palette.inkMuted
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModeBacaBottomSheet(
    title: String,
    markdownContent: String,
    fontScale: Float,
    onChangeFontScale: (Float) -> Unit,
    onExportMarkdown: (String, String) -> Unit,
    onDismiss: () -> Unit,
    onShowBanner: (String) -> Unit
) {
    val palette = LocalMusePalette.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }

    val blocks = remember(markdownContent) { parseMarkdownBlocks(markdownContent) }
    val headings = remember(blocks) {
        blocks.mapIndexedNotNull { idx, b ->
            if (b is MdBlock.Heading) idx to b.text else null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (palette.isDark) Color(0xFF0D1117) else palette.canvas
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MuseType.Title, color = palette.inkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "A-",
                        style = MuseType.Meta,
                        color = palette.inkPrimary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.well)
                            .clickable {
                                val next = when {
                                    fontScale > 1.2f -> 1.15f
                                    else -> 1.0f
                                }
                                onChangeFontScale(next)
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    Text(
                        text = "${(fontScale * 100).toInt()}%",
                        style = MuseType.Meta,
                        color = palette.inkMuted
                    )
                    Text(
                        text = "A+",
                        style = MuseType.Meta,
                        color = palette.inkPrimary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.well)
                            .clickable {
                                val next = when {
                                    fontScale < 1.1f -> 1.15f
                                    else -> 1.30f
                                }
                                onChangeFontScale(next)
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    Icon(
                        MuseIcons.Close,
                        contentDescription = "Tutup Mode Baca",
                        tint = palette.inkPrimary,
                        modifier = Modifier.size(20.dp).clickable { onDismiss() }
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Salin Semua",
                    style = MuseType.Meta,
                    color = palette.inkPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.well)
                        .clickable {
                            MuseWebProfilePool.copyToClipboard(context, title, markdownContent)
                            onShowBanner("Markdown disalin ke clipboard.")
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
                Text(
                    text = "Bagikan",
                    style = MuseType.Meta,
                    color = palette.inkPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.well)
                        .clickable {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, title)
                                putExtra(Intent.EXTRA_TEXT, markdownContent)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Bagikan $title"))
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
                Text(
                    text = "Simpan .md",
                    style = MuseType.Meta,
                    color = palette.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.accentSoft)
                        .clickable { onExportMarkdown(title, markdownContent) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            BasicTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                textStyle = MuseType.Meta.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.well)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                decorationBox = { inner ->
                    if (searchQuery.isEmpty()) Text("Cari kata di jawaban...", style = MuseType.Meta, color = palette.inkMuted)
                    inner()
                }
            )

            if (headings.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    headings.forEach { (blockIdx, headingText) ->
                        Text(
                            text = headingText.take(26),
                            style = MuseType.Meta,
                            color = palette.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.accentSoft)
                                .clickable {
                                    scope.launch { listState.animateScrollToItem(blockIdx) }
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            SelectionContainer(modifier = Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(blocks) { _, block ->
                        RichMarkdownBlockList(
                            blocks = listOf(block),
                            fontScale = fontScale,
                            highlightQuery = searchQuery,
                            onCopyCode = { code ->
                                MuseWebProfilePool.copyToClipboard(context, "Code", code)
                                onShowBanner("Kode disalin.")
                            }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(24.dp)) }
                }
            }
        }
    }
}
