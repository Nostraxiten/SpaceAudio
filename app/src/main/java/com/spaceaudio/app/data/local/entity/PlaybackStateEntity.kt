package com.spaceaudio.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "playback_state")
data class PlaybackStateEntity(
    @PrimaryKey
    val id: Int = SINGLETON_ID,
    val trackId: Long,
    val positionMs: Long,
    val queueTrackIds: String = "",
    val isShuffleEnabled: Boolean = false,
    val repeatModeName: String = "OFF",
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
