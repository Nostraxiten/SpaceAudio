package com.spaceaudio.app.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CrossfadeMathTest {
    @Test
    fun shortTrackNeverStartsAtReducedGain() {
        val fade = CrossfadeMath.effectiveDuration(10_000L, 8_000L)
        assertEquals(4_000L, fade)
        assertEquals(1f, CrossfadeMath.fadeOutVolume(8_000L, fade!!), 0.001f)
        assertEquals(0.5f, CrossfadeMath.fadeOutVolume(2_000L, fade), 0.001f)
        assertEquals(0f, CrossfadeMath.fadeOutVolume(0L, fade), 0.001f)
    }

    @Test
    fun disabledAndUnknownDurationDoNotCreateAFade() {
        assertNull(CrossfadeMath.effectiveDuration(0L, 180_000L))
        assertNull(CrossfadeMath.effectiveDuration(4_000L, 0L))
        assertEquals(1f, CrossfadeMath.fadeOutVolume(1_000L, 0L), 0.001f)
    }
}
