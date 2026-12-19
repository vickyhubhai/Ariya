package moe.rukamori.archivetune.utils

object MarkdownCleaner {
    /**
     * ÐžÑ‡Ð¸Ñ‰Ð°ÐµÑ‚ GitHub Markdown Ð¾Ñ‚ ÑÐ¿ÐµÑ†ÑÐ¸Ð¼Ð²Ð¾Ð»Ð¾Ð², Ð¾ÑÑ‚Ð°Ð²Ð»ÑÑ Ñ‚Ð¾Ð»ÑŒÐºÐ¾ Ñ‡Ð¸ÑÑ‚Ñ‹Ð¹ Ñ‚ÐµÐºÑÑ‚ Ð¸ Ð¿ÐµÑ€ÐµÐ½Ð¾ÑÑ‹ ÑÑ‚Ñ€Ð¾Ðº.
 */
    fun clean(text: String?): String {
        if (text.isNullOrBlank()) return ""
        return text
            .replace(Regex("(?m)^#{1,6}\\s*"), "")      // Ð£Ð±Ð¸Ñ€Ð°ÐµÐ¼ # Ð—Ð°Ð³Ð¾Ð»Ð¾Ð²ÐºÐ¸
            .replace(Regex("\\*\\*(.*?)\\*\\*"), "$1")  // **Bold** -> Bold
            .replace(Regex("\\*(.*?)\\*"), "$1")        // *Italic* -> Italic
            .replace(Regex("_(.*?)_"), "$1")            // _Italic_ -> Italic
            .replace(Regex("`(.*?)`"), "$1")            // `Code` -> Code
            .replace(Regex("\\[(.*?)\\]\\(.*?\\)"), "$1") // [Link](url) -> Link
            .replace(Regex("^\\s*[-*+]\\s+", RegexOption.MULTILINE), "• ") // Ð¡Ð¿Ð¸ÑÐºÐ¸ -> Ð±ÑƒÐ»Ð»Ð¸Ñ‚Ñ‹
            .lines()
            .joinToString("\n") { it.trimEnd() }
            .replace(Regex("\n{3,}"), "\n\n")           // Ð£Ð±Ð¸Ñ€Ð°ÐµÐ¼ Ð»Ð¸ÑˆÐ½Ð¸Ðµ Ð¿ÑƒÑÑ‚Ñ‹Ðµ ÑÑ‚Ñ€Ð¾ÐºÐ¸
            .trim()
    }
}
