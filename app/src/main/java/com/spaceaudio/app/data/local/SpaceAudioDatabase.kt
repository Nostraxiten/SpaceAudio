package com.spaceaudio.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.spaceaudio.app.data.local.dao.FolderDao
import com.spaceaudio.app.data.local.dao.PlaybackStateDao
import com.spaceaudio.app.data.local.dao.PlaylistDao
import com.spaceaudio.app.data.local.dao.TrackDao
import com.spaceaudio.app.data.local.entity.FolderEntity
import com.spaceaudio.app.data.local.entity.PlaybackStateEntity
import com.spaceaudio.app.data.local.entity.PlaylistEntity
import com.spaceaudio.app.data.local.entity.PlaylistTrackCrossRef
import com.spaceaudio.app.data.local.entity.TrackEntity

@Database(
    entities = [
        TrackEntity::class,
        FolderEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        PlaybackStateEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class SpaceAudioDatabase : RoomDatabase() {

    abstract fun trackDao(): TrackDao
    abstract fun folderDao(): FolderDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun playbackStateDao(): PlaybackStateDao

    companion object {
        @Volatile
        private var INSTANCE: SpaceAudioDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playback_state (
                        id INTEGER NOT NULL PRIMARY KEY,
                        trackId INTEGER NOT NULL,
                        positionMs INTEGER NOT NULL,
                        queueTrackIds TEXT NOT NULL,
                        isShuffleEnabled INTEGER NOT NULL,
                        repeatModeName TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): SpaceAudioDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    SpaceAudioDatabase::class.java,
                    "space_audio.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
