package com.spaceaudio.app.player

import com.spaceaudio.app.data.local.entity.TrackEntity

/**
 * Maintains a stable bidirectional shuffle timeline so going back and then forward
 * revisits the exact same tracks instead of generating new random picks.
 */
class ShuffleNavigator(
    private val maxHistorySize: Int = 200,
    private val recentAvoidCount: Int = 5
) {
    private val timeline = mutableListOf<Int>()
    private var cursor = -1
    private val recentTrackIds = ArrayDeque<Long>()

    fun reset(currentIndex: Int? = null, queueSize: Int = 0) {
        timeline.clear()
        cursor = -1
        if (currentIndex != null && currentIndex in 0 until queueSize) {
            timeline.add(currentIndex)
            cursor = 0
        }
    }

    fun next(
        currentIndex: Int,
        queue: List<TrackEntity>,
        randomPicker: (List<Int>) -> Int = { it.random() }
    ): Int? {
        if (queue.isEmpty()) return null
        if (queue.size == 1) return 0

        ensureAnchored(currentIndex, queue.size)

        if (cursor + 1 < timeline.size) {
            val forwardIndex = timeline[cursor + 1]
            if (forwardIndex in queue.indices) {
                cursor++
                return forwardIndex
            }
            timeline.subList(cursor + 1, timeline.size).clear()
        }

        val picked = pickRandomIndex(currentIndex, queue, randomPicker)
        rememberTrack(queue[picked].id)
        appendToTimeline(picked)
        return picked
    }

    fun previous(currentIndex: Int, queue: List<TrackEntity>): Int? {
        if (queue.isEmpty()) return null
        if (queue.size == 1) return 0

        ensureAnchored(currentIndex, queue.size)

        if (cursor > 0) {
            val backIndex = timeline[cursor - 1]
            if (backIndex in queue.indices) {
                cursor--
                return backIndex
            }
        }

        val deterministicPrev = if (currentIndex > 0) currentIndex - 1 else queue.size - 1
        timeline.add(0, deterministicPrev)
        cursor = 0
        if (timeline.size > maxHistorySize) {
            timeline.removeAt(timeline.lastIndex)
        }
        return deterministicPrev
    }

    fun jumpToNewRandom(
        currentIndex: Int,
        queue: List<TrackEntity>,
        randomPicker: (List<Int>) -> Int = { it.random() }
    ): Int? {
        if (queue.isEmpty()) return null
        if (queue.size == 1) return 0

        ensureAnchored(currentIndex, queue.size)
        if (cursor in timeline.indices && cursor < timeline.lastIndex) {
            timeline.subList(cursor + 1, timeline.size).clear()
        }

        val picked = pickRandomIndex(currentIndex, queue, randomPicker)
        rememberTrack(queue[picked].id)
        appendToTimeline(picked)
        return picked
    }

    private fun ensureAnchored(currentIndex: Int, queueSize: Int) {
        if (currentIndex !in 0 until queueSize) return
        if (cursor !in timeline.indices || timeline[cursor] != currentIndex) {
            if (cursor in timeline.indices && cursor < timeline.lastIndex) {
                timeline.subList(cursor + 1, timeline.size).clear()
            }
            appendToTimeline(currentIndex)
        }
    }

    private fun appendToTimeline(index: Int) {
        timeline.add(index)
        cursor = timeline.lastIndex
        while (timeline.size > maxHistorySize && cursor > 0) {
            timeline.removeAt(0)
            cursor--
        }
    }

    private fun pickRandomIndex(
        currentIndex: Int,
        queue: List<TrackEntity>,
        randomPicker: (List<Int>) -> Int
    ): Int {
        val valid = queue.indices.filter { it != currentIndex }
        if (valid.isEmpty()) return currentIndex.coerceAtLeast(0)
        val cooled = valid.filter { queue[it].id !in recentTrackIds }
        return randomPicker(cooled.ifEmpty { valid })
    }

    private fun rememberTrack(trackId: Long) {
        recentTrackIds.remove(trackId)
        recentTrackIds.addLast(trackId)
        while (recentTrackIds.size > recentAvoidCount) {
            recentTrackIds.removeFirst()
        }
    }
}
