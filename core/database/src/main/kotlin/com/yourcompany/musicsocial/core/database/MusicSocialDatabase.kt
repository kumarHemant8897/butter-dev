package com.yourcompany.musicsocial.core.database

import androidx.room.AutoMigration
import com.yourcompany.musicsocial.core.database.dao.OutboxDao
import com.yourcompany.musicsocial.core.database.entity.OutboxMessageEntity
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.yourcompany.musicsocial.core.database.dao.SongDao
import com.yourcompany.musicsocial.core.database.entity.CachedSongEntity

/**
 * Schema changes must bump [version] and add a Migration (or an AutoMigration). The exported
 * schema JSON in core/database/schemas is committed so migrations can be reviewed and tested.
 * The outbox holds messages that exist nowhere else, so destructive migration is not an option.
 */
@Database(
    entities = [CachedSongEntity::class, OutboxMessageEntity::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class MusicSocialDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao

    abstract fun outboxDao(): OutboxDao

    companion object {
        const val NAME = "musicsocial.db"
    }
}
