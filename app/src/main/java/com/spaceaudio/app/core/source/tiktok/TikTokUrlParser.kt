package com.spaceaudio.app.core.source.tiktok

import java.net.URI

/**
 * Parses and normalizes TikTok video and music URLs.
 *
 * Handles all known TikTok URL formats including:
 *  - Standard:   https://www.tiktok.com/@user/video/{id}
 *  - Short:      https://vm.tiktok.com/xxx  /  https://vt.tiktok.com/xxx
 *  - Music page: https://www.tiktok.com/music/Title-{id}
 *  - Share HTML: https://m.tiktok.com/h5/share/music/{id}.html  (TikTok data export format)
 *  - Share HTML: https://m.tiktok.com/h5/share/usr/{id}.html
 */
object TikTokUrlParser {

    private val TIKTOK_HOSTS = setOf(
        "tiktok.com",
        "www.tiktok.com",
        "m.tiktok.com",
        "vm.tiktok.com",
        "vt.tiktok.com",
        "tiktokv.com",
        "www.tiktokv.com"
    )

    // Matches h5/share/music/{id}.html  (TikTok data-export "Sound Link" format)
    private val H5_MUSIC_REGEX = Regex("""/h5/share/music/(\d+)(?:\.html)?""")

    fun isTikTokUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return false
        val host = extractHost(trimmed) ?: return false
        return host in TIKTOK_HOSTS || host.endsWith(".tiktok.com") || host.endsWith(".tiktokv.com")
    }

    fun isMusicUrl(url: String): Boolean {
        if (!isTikTokUrl(url)) return false
        return url.contains("/music/", ignoreCase = true) ||
            url.contains("/h5/share/music/", ignoreCase = true)
    }

    fun isVideoUrl(url: String): Boolean {
        if (!isTikTokUrl(url)) return false
        return !isMusicUrl(url)
    }

    /**
     * Normalizes a TikTok URL to a canonical form that yt-dlp can extract.
     *
     * Key conversion: TikTok data-export "Sound Link" format
     *   https://m.tiktok.com/h5/share/music/7670091442664049430.html
     *   → https://www.tiktok.com/music/x-7670091442664049430
     *
     * yt-dlp's TikTok extractor matches the /music/ path on www.tiktok.com.
     */
    fun normalize(url: String): String {
        val trimmed = url.trim()

        // Convert h5/share/music/{id}.html → canonical music URL
        val h5Match = H5_MUSIC_REGEX.find(trimmed)
        if (h5Match != null) {
            val musicId = h5Match.groupValues[1]
            return "https://www.tiktok.com/music/x-$musicId"
        }

        // Strip tracking query parameters, keep path
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme ?: "https"
            val host = uri.host ?: return trimmed.substringBefore("?")
            val path = uri.rawPath ?: ""
            "$scheme://$host$path"
        } catch (_: Exception) {
            trimmed.substringBefore("?")
        }
    }

    private fun extractHost(url: String): String? {
        return try {
            val withScheme = if (url.startsWith("http://") || url.startsWith("https://")) {
                url
            } else {
                "https://$url"
            }
            URI(withScheme).host?.lowercase()
        } catch (_: Exception) {
            null
        }
    }
}
