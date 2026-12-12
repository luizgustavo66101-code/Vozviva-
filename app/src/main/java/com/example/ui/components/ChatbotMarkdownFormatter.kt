package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import com.example.data.ExternalUrlValidator

/**
 * Renders assistant Markdown responses as clean editorial rich text (never raw ** asterisks),
 * and produces clean plaintext for clipboard copying while preserving examples and structure.
 */
object ChatbotMarkdownFormatter {

    private val HEADING_REGEX = Regex("""^\s{0,3}(#{1,6})\s+(.+)$""")
    private val UNORDERED_LIST_REGEX = Regex("""^\s*[-*+]\s+(.+)$""")
    private val ORDERED_LIST_REGEX = Regex("""^\s*(\d+)[.)]\s+(.+)$""")
    private val BLOCKQUOTE_REGEX = Regex("""^\s*>\s?(.*)$""")
    private val FENCE_REGEX = Regex("""^\s*```.*$""")

    // Ordered alternation for inline Markdown tokens.
    private val INLINE_TOKEN_REGEX = Regex(
        """(`[^`\n]+`)|(\[[^\]\n]+]\([^)\s]+\))|(\*\*[^*\n]+?\*\*)|(__[^_\n]+?__)|(~~[^~\n]+?~~)|((?<!\*)\*(?!\s)[^*\n]+?(?<!\s)\*(?!\*))|((?<!\w)_(?!\s)[^_\n]+?(?<!\s)_(?!\w))"""
    )

    fun parseToAnnotatedString(
        rawMarkdown: String,
        textPrimary: Color = Color(0xFFF5FAFF),
        textSecondary: Color = Color(0xFF8DAFCB),
        accentColor: Color = Color(0xFF69DFFF),
        codeBackground: Color = Color(0x2469DFFF)
    ): AnnotatedString {
        if (rawMarkdown.isEmpty()) return AnnotatedString("")

        val lines = rawMarkdown.replace("\r\n", "\n").split('\n')
        return buildAnnotatedString {
            var inCodeBlock = false
            var hasWrittenLine = false

            for (rawLine in lines) {
                if (FENCE_REGEX.matches(rawLine)) {
                    inCodeBlock = !inCodeBlock
                    continue
                }

                if (hasWrittenLine) {
                    append('\n')
                }
                hasWrittenLine = true

                if (inCodeBlock) {
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            color = accentColor,
                            background = codeBackground
                        )
                    ) {
                        append(rawLine)
                    }
                    continue
                }

                val headingMatch = HEADING_REGEX.matchEntire(rawLine)
                if (headingMatch != null) {
                    val level = headingMatch.groupValues[1].length
                    val headingText = headingMatch.groupValues[2].trim()
                    val headingSize = when (level) {
                        1 -> 18.sp
                        2 -> 17.sp
                        else -> 16.sp
                    }
                    withStyle(
                        SpanStyle(
                            fontSize = headingSize,
                            fontWeight = FontWeight.Bold,
                            color = textPrimary
                        )
                    ) {
                        appendInlineFormatted(
                            text = headingText,
                            accentColor = accentColor,
                            codeBackground = codeBackground,
                            baseWeight = FontWeight.Bold
                        )
                    }
                    continue
                }

                val unorderedMatch = UNORDERED_LIST_REGEX.matchEntire(rawLine)
                if (unorderedMatch != null) {
                    withStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.SemiBold)) {
                        append("  •  ")
                    }
                    appendInlineFormatted(
                        text = unorderedMatch.groupValues[1].trim(),
                        accentColor = accentColor,
                        codeBackground = codeBackground
                    )
                    continue
                }

                val orderedMatch = ORDERED_LIST_REGEX.matchEntire(rawLine)
                if (orderedMatch != null) {
                    val num = orderedMatch.groupValues[1]
                    withStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.SemiBold)) {
                        append("  $num. ")
                    }
                    appendInlineFormatted(
                        text = orderedMatch.groupValues[2].trim(),
                        accentColor = accentColor,
                        codeBackground = codeBackground
                    )
                    continue
                }

                val quoteMatch = BLOCKQUOTE_REGEX.matchEntire(rawLine)
                if (quoteMatch != null) {
                    withStyle(SpanStyle(color = textSecondary, fontStyle = FontStyle.Italic)) {
                        append("│ ")
                        appendInlineFormatted(
                            text = quoteMatch.groupValues[1],
                            accentColor = accentColor,
                            codeBackground = codeBackground
                        )
                    }
                    continue
                }

                appendInlineFormatted(
                    text = rawLine,
                    accentColor = accentColor,
                    codeBackground = codeBackground
                )
            }
        }
    }

    private fun AnnotatedString.Builder.appendInlineFormatted(
        text: String,
        accentColor: Color,
        codeBackground: Color,
        baseWeight: FontWeight? = null
    ) {
        var cursor = 0
        for (match in INLINE_TOKEN_REGEX.findAll(text)) {
            if (match.range.first > cursor) {
                appendUnmatchedClean(text.substring(cursor, match.range.first))
            }
            val token = match.value
            when {
                token.startsWith("`") && token.endsWith("`") && token.length >= 2 -> {
                    val inner = token.substring(1, token.length - 1)
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            color = accentColor,
                            background = codeBackground,
                            fontSize = 13.5.sp
                        )
                    ) {
                        append(inner)
                    }
                }
                token.startsWith("[") && token.contains("](") && token.endsWith(")") -> {
                    val splitIdx = token.indexOf("](")
                    val label = token.substring(1, splitIdx)
                    val url = token.substring(splitIdx + 2, token.length - 1).trim()
                    val safeUrl = ExternalUrlValidator.parseSafeHttpsUrl(url)
                    if (safeUrl != null) {
                        pushLink(
                            LinkAnnotation.Url(
                                url = safeUrl,
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = accentColor,
                                        textDecoration = TextDecoration.Underline,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                            )
                        )
                        append(label)
                        pop()
                    } else {
                        append(label)
                    }
                }
                (token.startsWith("**") && token.endsWith("**") && token.length >= 4) ||
                    (token.startsWith("__") && token.endsWith("__") && token.length >= 4) -> {
                    val inner = token.substring(2, token.length - 2)
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                        appendInlineFormatted(inner, accentColor, codeBackground, FontWeight.SemiBold)
                    }
                }
                token.startsWith("~~") && token.endsWith("~~") && token.length >= 4 -> {
                    val inner = token.substring(2, token.length - 2)
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        append(inner)
                    }
                }
                (token.startsWith("*") && token.endsWith("*") && token.length >= 2) ||
                    (token.startsWith("_") && token.endsWith("_") && token.length >= 2) -> {
                    val inner = token.substring(1, token.length - 1)
                    withStyle(
                        SpanStyle(
                            fontStyle = FontStyle.Italic,
                            fontWeight = baseWeight
                        )
                    ) {
                        append(inner)
                    }
                }
                else -> append(token)
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            appendUnmatchedClean(text.substring(cursor))
        }
    }

    private fun AnnotatedString.Builder.appendUnmatchedClean(segment: String) {
        // Guard against stray unclosed ** during incremental streaming chunks.
        append(segment.replace("**", "").replace("__", ""))
    }

    fun stripMarkdownForClipboard(rawMarkdown: String): String {
        if (rawMarkdown.isBlank()) return ""
        val lines = rawMarkdown.replace("\r\n", "\n").split('\n')
        val out = mutableListOf<String>()
        for (rawLine in lines) {
            if (FENCE_REGEX.matches(rawLine)) continue
            var line = rawLine
                .replace(Regex("""^\s{0,3}#{1,6}\s+"""), "")
                .replace(Regex("""^\s*>\s?"""), "")
                .replace(Regex("""^\s*[-*+]\s+"""), "• ")
                .replace(Regex("""!\[([^\]]*)]\([^)]+\)"""), "$1")
                .replace(Regex("""\[([^\]]+)]\(([^)]+)\)""")) { match ->
                    val label = match.groupValues[1]
                    val url = match.groupValues[2]
                    val safeUrl = ExternalUrlValidator.parseSafeHttpsUrl(url)
                    if (safeUrl != null) "$label ($safeUrl)" else label
                }
                .replace(Regex("""`([^`]+)`"""), "$1")
                .replace(Regex("""\*\*(.+?)\*\*"""), "$1")
                .replace(Regex("""__(.+?)__"""), "$1")
                .replace(Regex("""~~(.+?)~~"""), "$1")
                .replace(Regex("""(?<!\*)\*(?!\s)([^*\n]+?)(?<!\s)\*(?!\*)"""), "$1")
                .replace(Regex("""(?<!\w)_(?!\s)([^_\n]+?)(?<!\s)_(?!\w)"""), "$1")
                .replace("**", "")
                .replace("__", "")
            out.add(line)
        }
        return out.joinToString("\n").trim()
    }
}
