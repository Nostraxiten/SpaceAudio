package com.spaceaudio.app.core.source

import org.junit.Assert.assertEquals
import org.junit.Test

class UrlListParserTest {

    @Test
    fun `preserves exact line order and skips comments and blanks`() {
        val input = """
            # Lista de canciones
            https://www.tiktok.com/@a/video/1

            https://youtu.be/abc123
            // comentario
            https://vm.tiktok.com/ZM123/
            https://www.tiktok.com/@a/video/1
        """.trimIndent()

        val parsed = UrlListParser.parseUrls(input)
        assertEquals(
            listOf(
                "https://www.tiktok.com/@a/video/1",
                "https://youtu.be/abc123",
                "https://vm.tiktok.com/ZM123/"
            ),
            parsed
        )
    }

    @Test
    fun `extracts urls from tiktok data export format in order`() {
        val exportText = """
            Date: 2026-11-28 18:00:00
            Link: https://www.tiktokv.com/share/video/7000000000000000001/
            Date: 2026-11-28 18:05:00
            Link: https://www.tiktokv.com/share/video/7000000000000000002/
        """.trimIndent()

        val parsed = UrlListParser.parseUrls(exportText)
        assertEquals(
            listOf(
                "https://www.tiktokv.com/share/video/7000000000000000001/",
                "https://www.tiktokv.com/share/video/7000000000000000002/"
            ),
            parsed
        )
    }
}
