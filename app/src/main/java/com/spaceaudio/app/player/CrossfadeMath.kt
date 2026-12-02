package com.spaceaudio.app.player

internal object CrossfadeMath {
    fun effectiveDuration(configuredMs: Long, trackDurationMs: Long): Long? {
        if (configuredMs <= 0L || trackDurationMs <= 0L) return null
        return configuredMs.coerceAtMost((trackDurationMs / 2L).coerceAtLeast(1L))
    }

    fun fadeOutVolume(remainingMs: Long, fadeDurationMs: Long): Float = when {
        fadeDurationMs <= 0L || remainingMs >= fadeDurationMs -> 1f
        remainingMs <= 0L -> 0f
        else -> (remainingMs.toFloat() / fadeDurationMs).coerceIn(0f, 1f)
    }
}
