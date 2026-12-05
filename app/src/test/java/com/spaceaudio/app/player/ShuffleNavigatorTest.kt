package com.spaceaudio.app.player

import com.spaceaudio.app.data.local.entity.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ShuffleNavigatorTest {

    private fun sampleQueue(size: Int = 8): List<TrackEntity> =
        (0 until size).map { idx ->
            TrackEntity(
                id = idx.toLong() + 1L,
                title = "Track $idx",
                filePath = "/tmp/track_$idx.mp3"
            )
        }

    @Test
    fun goingBackAndForwardRevisitsExactSameTracksBeforePickingNewOnes() {
        val queue = sampleQueue(8)
        val nav = ShuffleNavigator()
        nav.reset(currentIndex = 0, queueSize = queue.size)

        val picks = ArrayDeque(listOf(1, 2, 6))
        val picker: (List<Int>) -> Int = { candidates ->
            val preferred = picks.removeFirstOrNull()
            if (preferred != null && preferred in candidates) preferred else candidates.first()
        }

        // 0 -> 1 -> 2
        val firstNext = nav.next(0, queue, picker)
        assertEquals(1, firstNext)
        val secondNext = nav.next(1, queue, picker)
        assertEquals(2, secondNext)

        // Back: 2 -> 1 -> 0
        assertEquals(1, nav.previous(2, queue))
        assertEquals(0, nav.previous(1, queue))

        // Forward again: 0 -> 1 -> 2 (must NOT generate 6 yet)
        assertEquals(1, nav.next(0, queue, picker))
        assertEquals(2, nav.next(1, queue, picker))

        // Beyond frontier: 2 -> 6
        assertEquals(6, nav.next(2, queue, picker))
    }

    @Test
    fun goingBackPastStartPrependsAndForwardReturnsToStart() {
        val queue = sampleQueue(5)
        val nav = ShuffleNavigator()
        nav.reset(currentIndex = 0, queueSize = queue.size)

        val prev = nav.previous(0, queue)
        assertEquals(4, prev)
        assertEquals(0, nav.next(4, queue))
    }

    @Test
    fun jumpToNewRandomNeverPicksCurrentTrack() {
        val queue = sampleQueue(4)
        val nav = ShuffleNavigator()
        nav.reset(currentIndex = 1, queueSize = queue.size)

        val next = nav.jumpToNewRandom(1, queue)
        assertNotEquals(1, next)
    }
}
