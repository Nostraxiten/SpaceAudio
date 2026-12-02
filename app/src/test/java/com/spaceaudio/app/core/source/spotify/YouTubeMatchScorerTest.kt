package com.spaceaudio.app.core.source.spotify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeMatchScorerTest {
    @Test
    fun durationDifferenceGetsMoreWeightThanTitleOnlySimilarity() {
        val metadata = SongMetadata("Neon River", "Mira Vale", "Night Drive", 200_000L, null)
        val textOnly = YouTubeCandidate("https://www.youtube.com/watch?v=aaaaaaaaaaa", "Neon River", "Unknown", 200_000L)
        val titleAndArtistButWrongCut = YouTubeCandidate("https://www.youtube.com/watch?v=bbbbbbbbbbb", "Neon River (Live Extended)", "Mira Vale", 205_000L)

        val ranked = YouTubeMatchScorer.rank(metadata, listOf(titleAndArtistButWrongCut, textOnly))

        assertEquals(textOnly, ranked.first().candidate)
        assertEquals(0L, ranked.first().durationDeltaMs)
    }

    @Test
    fun missingDurationFallsBackToTextScoring() {
        val metadata = SongMetadata("Camellia - Flamewall", "Chisai", null, null, null)
        val match = YouTubeCandidate("https://www.youtube.com/watch?v=aaaaaaaaaaa", "Camellia - Flamewall", "Chisai", null)
        val unrelated = YouTubeCandidate("https://www.youtube.com/watch?v=bbbbbbbbbbb", "Unrelated song", "Someone", null)

        val ranked = YouTubeMatchScorer.rank(metadata, listOf(unrelated, match))

        assertEquals(match, ranked.first().candidate)
        assertEquals(listOf(match), ranked.map { it.candidate })
    }

    @Test
    fun rejectsUnrelatedShortEvenWhenItsDurationMatchesSpotify() {
        val metadata = SongMetadata("Leave Me Alone", "Flipp Dinero", null, 196_000L, null)
        val unrelatedShort = YouTubeCandidate(
            "https://www.youtube.com/watch?v=bbbbbbbbbbb",
            "French Reggaeton Funk #shorts",
            "Other Artist",
            196_000L
        )
        val trueTrack = YouTubeCandidate(
            "https://www.youtube.com/watch?v=aaaaaaaaaaa",
            "Flipp Dinero - Leave Me Alone (Official Video)",
            "Flipp Dinero",
            194_000L
        )

        val ranked = YouTubeMatchScorer.rank(metadata, listOf(unrelatedShort, trueTrack))

        assertEquals(listOf(trueTrack), ranked.map { it.candidate })
    }

    @Test
    fun rejectsShortVersionWhenDurationIsFarFromOriginalSong() {
        val metadata = SongMetadata("Leave Me Alone", "Flipp Dinero", null, 196_000L, null)
        val short = YouTubeCandidate(
            "https://www.youtube.com/watch?v=aaaaaaaaaaa",
            "Flipp Dinero - Leave Me Alone #shorts",
            "Flipp Dinero",
            43_000L
        )

        assertTrue(YouTubeMatchScorer.rank(metadata, listOf(short)).isEmpty())
    }
}
