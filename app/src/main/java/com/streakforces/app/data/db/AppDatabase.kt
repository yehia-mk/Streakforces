package com.streakforces.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * The app's single database.
 *
 * Changing the schema: bump [version], add a Migration in [MIGRATIONS], commit the new
 * schema JSON from app/schemas, and add a migration test. Destructive fallback is never used.
 */
@Database(
    entities = [HabitEntity::class, HabitGoalEntity::class, CompletionEntity::class, SlipEntity::class],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun habitDao(): HabitDao
    abstract fun completionDao(): CompletionDao
    abstract fun slipDao(): SlipDao
    abstract fun backupDao(): BackupDao

    companion object {
        const val NAME = "streakforces.db"

        /** All migrations, oldest first. Empty while the schema is still at version 1. */
        val MIGRATIONS = emptyArray<androidx.room.migration.Migration>()

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                .addMigrations(*MIGRATIONS)
                .build()
    }
}
