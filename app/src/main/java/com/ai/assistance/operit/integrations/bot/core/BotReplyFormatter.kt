package com.ai.assistance.operit.integrations.bot.core

/**
 * QQ 不渲染 Markdown，送出去之前做轻度清理，并按平台上限分段。
 * 分段规则：先按空行，再按换行，再按句末标点，最后硬切。
 */
object BotReplyFormatter {

    private const val DEFAULT_MAX_CHARS = 1_200

    private val THINKING_BLOCK = Regex("(?is)<(thinking|think|reasoning)>.*?</\\1>")
    private val TOOL_TAG_BLOCK = Regex("(?is)<\\|?tool[^>]*>.*?</\\|?tool[^>]*>")
    private val CODE_FENCE = Regex("```[a-zA-Z0-9_+-]*\\n?")

    fun sanitize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var text = raw
        text = THINKING_BLOCK.replace(text, "")
        text = TOOL_TAG_BLOCK.replace(text, "")
        text = CODE_FENCE.replace(text, "")
        text = text.replace("**", "").replace("__", "")
        text = text.replace(Regex("^#{1,6}\\s*", RegexOption.MULTILINE), "")
        text = text.replace("`", "")
        text = text.replace("\r\n", "\n")
        text = text.lines().joinToString("\n") { line -> line.trimEnd() }
        text = text.replace(Regex("\\n{3,}"), "\n\n")
        return text.trim()
    }

    fun split(raw: String?, maxChars: Int = DEFAULT_MAX_CHARS): List<String> {
        val text = sanitize(raw)
        if (text.isEmpty()) return emptyList()
        val limit = maxChars.coerceIn(200, 4_000)
        if (text.length <= limit) return listOf(text)

        val result = mutableListOf<String>()
        var remaining = text

        while (remaining.length > limit) {
            val window = remaining.substring(0, limit)
            val cutIndex = listOf(
                window.lastIndexOf("\n\n"),
                window.lastIndexOf('\n'),
                window.lastIndexOf("。"),
                window.lastIndexOf("！"),
                window.lastIndexOf("？"),
                window.lastIndexOf(". "),
                window.lastIndexOf("，")
            ).maxOrNull()?.let { if (it > limit / 3) it + 1 else limit } ?: limit

            val piece = remaining.substring(0, cutIndex).trim()
            if (piece.isNotEmpty()) result.add(piece)
            remaining = remaining.substring(cutIndex).trim()
        }

        if (remaining.isNotEmpty()) result.add(remaining)
        return result
    }
}
