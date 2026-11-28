package com.spaceaudio.app.core.source.tiktok

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TikTokUrlParserTest {

    @Test
    fun `detects standard video, short vm-vt, and music tiktok urls`() {
        assertTrue(TikTokUrlParser.isTikTokUrl("https://www.tiktok.com/@creator/video/7123456789012345678"))
        assertTrue(TikTokUrlParser.isTikTokUrl("https://vm.tiktok.com/ZM6xYz123/"))
        assertTrue(TikTokUrlParser.isTikTokUrl("https://vt.tiktok.com/ZS8abc123/"))
        assertTrue(TikTokUrlParser.isTikTokUrl("https://www.tiktok.com/music/Original-Sound-7123456789"))
        assertFalse(TikTokUrlParser.isTikTokUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertFalse(TikTokUrlParser.isTikTokUrl("not a url"))
    }

    @Test
    fun `distinguishes music urls from video urls`() {
        val musicUrl = "https://www.tiktok.com/music/Cool-Song-123456"
        val videoUrl = "https://www.tiktok.com/@user/video/123456"

        assertTrue(TikTokUrlParser.isMusicUrl(musicUrl))
        assertFalse(TikTokUrlParser.isVideoUrl(musicUrl))

        assertTrue(TikTokUrlParser.isVideoUrl(videoUrl))
        assertFalse(TikTokUrlParser.isMusicUrl(videoUrl))
    }

    @Test
    fun `normalize strips tracking query parameters`() {
        val raw = "https://www.tiktok.com/@user/video/7123456789?is_from_webapp=1&sender_device=pc"
        assertEquals("https://www.tiktok.com/@user/video/7123456789", TikTokUrlParser.normalize(raw))
    }
}
