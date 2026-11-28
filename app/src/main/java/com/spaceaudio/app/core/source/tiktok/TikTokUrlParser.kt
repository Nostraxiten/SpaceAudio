package com.spaceaudio.app.core.source.tiktok

import java.net.URI

/**
 * Parses and normalizes TikTok video and music URLs.
 */
object TikTokUrlParser {

    private val TIKTOK_HOSTS = setOf(
        "tiktok.com",
        "www.tiktok.com",
        "m.tiktok.com",
        "vm.tiktok.com",
        "vt.tiktok.com"
    )

    fun isTikTokUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return false
        val host = extractHost(trimmed) ?: return false
        return host in TIKTOK_HOSTS || host.endsWith(".tiktok.com")
    }

    fun isMusicUrl(url: String): Boolean {
        if (!isTikTokUrl(url)) return false
        return url.contains("/music/", ignoreCase = true)
    }

    fun isVideoUrl(url: String): Boolean {
        if (!isTikTokUrl(url)) return false
        return !isMusicUrl(url)
    }

    /**
     * Strips tracking query parameters while preserving the canonical TikTok path.
     */
    fun normalize(url: String): String {
        val trimmed = url.trim()
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme ?: "https"
            val host = uri.host ?: return trimmed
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
