package com.mcj130101.randplayer.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.mcj130101.randplayer.data.local.dao.PlaybackHistoryDao
import com.mcj130101.randplayer.data.local.dao.SyncLogDao
import com.mcj130101.randplayer.data.local.dao.VideoDao
import com.mcj130101.randplayer.data.local.dao.VideoSourceDao
import com.mcj130101.randplayer.data.local.entity.PlaybackHistoryEntity
import com.mcj130101.randplayer.data.local.entity.SyncLogEntity
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity

@Database(
    entities = [
        VideoEntity::class,
        VideoSourceEntity::class,
        PlaybackHistoryEntity::class,
        SyncLogEntity::class
    ],
    version = 2,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun videoDao(): VideoDao
    abstract fun videoSourceDao(): VideoSourceDao
    abstract fun playbackHistoryDao(): PlaybackHistoryDao
    abstract fun syncLogDao(): SyncLogDao

    companion object {
        const val DATABASE_NAME = "rand_player_db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE videos ADD COLUMN resumePositionMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_videos_folderPath` ON `videos` (`folderPath`)")
            }
        }

        val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2)
    }
}
