package com.example.data.ai

/**
 * Prepares Markdown-formatted chatbot responses for natural speech synthesis by removing
 * formatting markers (such as **bold**, backticks, headings, fenced code blocks, HTML tags,
 * and raw URLs) while preserving natural conversational pauses and real linguistic examples.
 */
object ChatbotSpeechSanitizer {

    private val FENCE_LINE_REGEX = Regex("""^\s*```.*$""")
    private val HEADING_PREFIX_REGEX = Regex("""^\s{0,3}#{1,6}\s+""")
    private val BLOCKQUOTE_PREFIX_REGEX = Regex("""^\s*>\s?""")
    private val HORIZONTAL_RULE_REGEX = Regex("""^\s*([-*_])(\s*\1){2,}\s*$""")
    private val UNORDERED_BULLET_REGEX = Regex("""^\s*[-*•+]\s+""")
    private val ORDERED_BULLET_REGEX = Regex("""^\s*(\d+)[.)]\s+""")
    private val MARKDOWN_IMAGE_REGEX = Regex("""!\[([^\]]*)]\([^)]+\)""")
    private val MARKDOWN_LINK_REGEX = Regex("""\[([^\]]+)]\([^)]+\)""")
    private val BARE_URL_REGEX = Regex("""https?://\S+""")
    private val HTML_TAG_REGEX = Regex("""</?[a-zA-Z][^>]*>""")
    private val BOLD_ASTERISK_REGEX = Regex("""\*\*(.+?)\*\*""")
    private val BOLD_UNDERSCORE_REGEX = Regex("""__(.+?)__""")
    private val STRIKETHROUGH_REGEX = Regex("""~~(.+?)~~""")
    private val INLINE_CODE_REGEX = Regex("""`([^`]+)`""")
    private val ITALIC_ASTERISK_REGEX = Regex("""(?<!\*)\*(?!\s)([^*\n]+?)(?<!\s)\*(?!\*)""")
    private val ITALIC_UNDERSCORE_REGEX = Regex("""(?<!\w)_(?!\s)([^_\n]+?)(?<!\s)_(?!\w)""")
    private val MULTI_SPACE_REGEX = Regex("""[ \t]{2,}""")
    private val MULTI_DOT_REGEX = Regex("""\.{2,}""")

    fun prepareForSpeech(rawMarkdown: String): String {
        if (rawMarkdown.isBlank()) return ""

        val lines = rawMarkdown.replace("\r\n", "\n").split('\n')
        val spokenSentences = mutableListOf<String>()
        var insideCodeFence = false

        for (rawLine in lines) {
            if (FENCE_LINE_REGEX.matches(rawLine)) {
                insideCodeFence = !insideCodeFence
                continue
            }
            if (insideCodeFence || HORIZONTAL_RULE_REGEX.matches(rawLine)) {
                continue
            }

            var line = rawLine
                .replace(HEADING_PREFIX_REGEX, "")
                .replace(BLOCKQUOTE_PREFIX_REGEX, "")

            val isListLine = UNORDERED_BULLET_REGEX.containsMatchIn(line) || ORDERED_BULLET_REGEX.containsMatchIn(line)
            line = line
                .replace(UNORDERED_BULLET_REGEX, "")
                .replace(ORDERED_BULLET_REGEX, "$1. ")

            line = line
                .replace(MARKDOWN_IMAGE_REGEX) { match -> match.groupValues[1].trim() }
                .replace(MARKDOWN_LINK_REGEX) { match -> match.groupValues[1].trim() }
                .replace(BARE_URL_REGEX, "")
                .replace(HTML_TAG_REGEX, " ")
                .replace(INLINE_CODE_REGEX) { match -> match.groupValues[1] }
                .replace(BOLD_ASTERISK_REGEX) { match -> match.groupValues[1] }
                .replace(BOLD_UNDERSCORE_REGEX) { match -> match.groupValues[1] }
                .replace(STRIKETHROUGH_REGEX) { match -> match.groupValues[1] }
                .replace(ITALIC_ASTERISK_REGEX) { match -> match.groupValues[1] }
                .replace(ITALIC_UNDERSCORE_REGEX) { match -> match.groupValues[1] }
                .replace("**", "")
                .replace("__", "")
                .replace("`", "")
                .replace(Regex("""(?<!\S)\*+|\*+(?!\S)"""), "")
                .replace(Regex("""\s+([.,!?;:])"""), "$1")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()

            if (line.isBlank()) continue

            val endsWithPausePunctuation = line.lastOrNull() in setOf('.', '!', '?', ':', ';', ',')
            val needsPause = !endsWithPausePunctuation && (isListLine || lines.size > 1)
            val normalizedLine = if (needsPause) "$line." else line
            spokenSentences.add(normalizedLine)
        }

        return spokenSentences
            .joinToString(separator = " ")
            .replace(MULTI_DOT_REGEX, ".")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }
}
