package com.spaceaudio.app.core.source

/**
 * Extracts HTTP/HTTPS URLs line-by-line in strict top-to-bottom order.
 * Supports plain .txt URL lists as well as TikTok data export (.txt / .json) files.
 */
object UrlListParser {

    private val URL_REGEX = Regex("""https?://[^\s"'<>\])]+""")

    fun parseUrls(rawText: String): List<String> {
        if (rawText.isBlank()) return emptyList()
        val ordered = LinkedHashSet<String>()
        rawText.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) {
                return@forEach
            }
            URL_REGEX.findAll(line).forEach { match ->
                val cleaned = match.value.trimEnd(',', ';', '.')
                if (cleaned.startsWith("http://") || cleaned.startsWith("https://")) {
                    ordered.add(cleaned)
                }
            }
        }
        return ordered.toList()
    }
}
