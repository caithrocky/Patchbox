package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalPatchBoxColors
import com.example.ui.theme.MonoCodeStyle
import com.example.util.ExternalIntents

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Bullet(val text: String, val indent: Int) : MdBlock
    data class Numbered(val marker: String, val text: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class CodeBlock(val code: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data object Divider : MdBlock
}

@Suppress("DEPRECATION")
@Composable
fun MarkdownLiteText(
    markdown: String,
    maxBlocks: Int = Int.MAX_VALUE,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val extColors = LocalPatchBoxColors.current
    val primary = MaterialTheme.colorScheme.primary
    val codeBg = extColors.codeSurface
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onMuted = MaterialTheme.colorScheme.onSurfaceVariant

    val blocks = remember(markdown, maxBlocks) {
        parseMarkdownBlocks(markdown).take(maxBlocks)
    }

    if (blocks.isEmpty()) {
        Text(
            text = "No release notes provided for this version.",
            style = MaterialTheme.typography.bodyMedium,
            fontStyle = FontStyle.Italic,
            color = onMuted,
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    Spacer(modifier = Modifier.height(if (block.level <= 2) 4.dp else 1.dp))
                    Text(
                        text = buildInlineAnnotated(block.text, primary, codeBg, onSurface),
                        style = when (block.level) {
                            1 -> MaterialTheme.typography.titleLarge
                            2 -> MaterialTheme.typography.titleMedium
                            else -> MaterialTheme.typography.titleSmall
                        },
                        color = onSurface
                    )
                }
                is MdBlock.Bullet -> {
                    Row(modifier = Modifier.padding(start = (block.indent * 10).dp)) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium,
                            color = primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(14.dp)
                        )
                        val annotated = buildInlineAnnotated(block.text, primary, codeBg, onSurface)
                        ClickableText(
                            text = annotated,
                            style = MaterialTheme.typography.bodyMedium.copy(color = onSurface),
                            modifier = Modifier.weight(1f),
                            onClick = { offset ->
                                annotated.getStringAnnotations("URL", offset, offset)
                                    .firstOrNull()?.let { ExternalIntents.openExternalUrl(context, it.item) }
                            }
                        )
                    }
                }
                is MdBlock.Numbered -> {
                    Row {
                        Text(
                            text = block.marker,
                            style = MonoCodeStyle,
                            color = primary,
                            modifier = Modifier.padding(end = 6.dp, top = 2.dp)
                        )
                        val annotated = buildInlineAnnotated(block.text, primary, codeBg, onSurface)
                        ClickableText(
                            text = annotated,
                            style = MaterialTheme.typography.bodyMedium.copy(color = onSurface),
                            modifier = Modifier.weight(1f),
                            onClick = { offset ->
                                annotated.getStringAnnotations("URL", offset, offset)
                                    .firstOrNull()?.let { ExternalIntents.openExternalUrl(context, it.item) }
                            }
                        )
                    }
                }
                is MdBlock.Quote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(codeBg)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(20.dp)
                                .background(primary, RoundedCornerShape(2.dp))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = buildInlineAnnotated(block.text, primary, codeBg, onMuted),
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            color = onMuted
                        )
                    }
                }
                is MdBlock.CodeBlock -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(codeBg)
                            .border(1.dp, extColors.cardBorder, RoundedCornerShape(12.dp))
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        Text(
                            text = block.code,
                            style = MonoCodeStyle,
                            color = onSurface
                        )
                    }
                }
                is MdBlock.Divider -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .height(1.dp)
                            .background(extColors.cardBorder)
                    )
                }
                is MdBlock.Paragraph -> {
                    val annotated = buildInlineAnnotated(block.text, primary, codeBg, onSurface)
                    ClickableText(
                        text = annotated,
                        style = MaterialTheme.typography.bodyMedium.copy(color = onMuted),
                        onClick = { offset ->
                            annotated.getStringAnnotations("URL", offset, offset)
                                .firstOrNull()?.let { ExternalIntents.openExternalUrl(context, it.item) }
                        }
                    )
                }
            }
        }
    }
}

private fun parseMarkdownBlocks(raw: String): List<MdBlock> {
    if (raw.isBlank()) return emptyList()
    val lines = raw.replace("\r\n", "\n").split("\n")
    val out = mutableListOf<MdBlock>()
    var inCode = false
    val codeBuf = StringBuilder()

    for (line in lines) {
        val trimmed = line.trim()
        if (trimmed.startsWith("```")) {
            if (inCode) {
                out.add(MdBlock.CodeBlock(codeBuf.toString().trimEnd()))
                codeBuf.clear()
                inCode = false
            } else {
                inCode = true
            }
            continue
        }
        if (inCode) {
            codeBuf.appendLine(line)
            continue
        }
        if (trimmed.isEmpty()) continue
        if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
            out.add(MdBlock.Divider)
            continue
        }
        val headingMatch = Regex("^(#{1,6})\\s+(.+)$").find(trimmed)
        if (headingMatch != null) {
            out.add(MdBlock.Heading(headingMatch.groupValues[1].length, headingMatch.groupValues[2].trim()))
            continue
        }
        val bulletMatch = Regex("^(\\s*)[-*+]\\s+(.+)$").find(line)
        if (bulletMatch != null) {
            val indent = (bulletMatch.groupValues[1].length / 2).coerceAtMost(2)
            out.add(MdBlock.Bullet(bulletMatch.groupValues[2].trim(), indent))
            continue
        }
        val numMatch = Regex("^(\\d+\\.)\\s+(.+)$").find(trimmed)
        if (numMatch != null) {
            out.add(MdBlock.Numbered(numMatch.groupValues[1], numMatch.groupValues[2].trim()))
            continue
        }
        if (trimmed.startsWith(">")) {
            out.add(MdBlock.Quote(trimmed.removePrefix(">").trim()))
            continue
        }
        // Skip HTML comments like <!-- auto generated -->
        if (trimmed.startsWith("<!--") && trimmed.endsWith("-->")) continue
        out.add(MdBlock.Paragraph(trimmed))
    }
    if (inCode && codeBuf.isNotEmpty()) {
        out.add(MdBlock.CodeBlock(codeBuf.toString().trimEnd()))
    }
    return out
}

private val inlineTokenRegex = Regex(
    """\[([^\]]+)]\((https://[^\s)]+)\)|`([^`]+)`|\*\*([^*]+)\*\*|(?<!\*)\*([^*]+)\*(?!\*)|(https://[^\s)]+)"""
)

private fun buildInlineAnnotated(
    text: String,
    linkColor: androidx.compose.ui.graphics.Color,
    codeBg: androidx.compose.ui.graphics.Color,
    textColor: androidx.compose.ui.graphics.Color
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in inlineTokenRegex.findAll(text)) {
        if (match.range.first > cursor) {
            append(text.substring(cursor, match.range.first))
        }
        val mdLinkLabel = match.groupValues[1]
        val mdLinkUrl = match.groupValues[2]
        val codeSpan = match.groupValues[3]
        val boldSpan = match.groupValues[4]
        val italicSpan = match.groupValues[5]
        val bareUrl = match.groupValues[6]

        when {
            mdLinkLabel.isNotEmpty() && mdLinkUrl.isNotEmpty() -> {
                val start = length
                append(mdLinkLabel)
                addStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline, fontWeight = FontWeight.Medium), start, length)
                addStringAnnotation("URL", mdLinkUrl, start, length)
            }
            codeSpan.isNotEmpty() -> {
                val start = length
                append(" $codeSpan ")
                addStyle(SpanStyle(fontFamily = JetBrainsMonoFamily, background = codeBg, color = textColor), start, length)
            }
            boldSpan.isNotEmpty() -> {
                val start = length
                append(boldSpan)
                addStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = textColor), start, length)
            }
            italicSpan.isNotEmpty() -> {
                val start = length
                append(italicSpan)
                addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
            }
            bareUrl.isNotEmpty() -> {
                val start = length
                val shortLabel = bareUrl.removePrefix("https://").take(42) + if (bareUrl.length > 50) "…" else ""
                append(shortLabel)
                addStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline), start, length)
                addStringAnnotation("URL", bareUrl, start, length)
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}
