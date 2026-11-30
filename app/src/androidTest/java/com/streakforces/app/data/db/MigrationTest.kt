package com.streakforces.app.data.db

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * Proves that data written by every old database version survives an upgrade to the
 * current version. When the schema changes (version 2, 3, ...), add a test here that
 * creates the old version with real rows, upgrades it, and checks the rows.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val testDb = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    @After
    fun cleanUp() {
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(testDb)
    }

    @Test
    fun version1DataOpensWithAllMigrations() = runTest {
        // Write rows exactly as schema v1 stores them (dates = epoch days, moments = epoch millis).
        val dayEpoch = LocalDate.of(2026, 11, 28).toEpochDay()
        helper.createDatabase(testDb, 1).apply {
            execSQL(
                "INSERT INTO habit (id, type, name, emoji, color_key, sort_order, created_at, " +
                    "archived_at, clean_since, clean_since_zone) " +
                    "VALUES (1, 'BUILD', 'Read', '📚', 'teal', 0, 1795852800000, NULL, NULL, NULL)",
            )
            execSQL(
                "INSERT INTO habit_goal (id, habit_id, effective_from, period, times) " +
                    "VALUES (1, 1, $dayEpoch, 'WEEK', 3)",
            )
            execSQL("INSERT INTO completion (habit_id, date) VALUES (1, $dayEpoch)")
            close()
        }

        val db = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
            testDb,
        ).addMigrations(*AppDatabase.MIGRATIONS).build()
        try {
            val habit = db.habitDao().observeActiveHabits().first().single()
            assertEquals("Read", habit.name)
            val goal = db.habitDao().observeGoals(1).first().single()
            assertEquals(3, goal.times)
            assertEquals(LocalDate.of(2026, 11, 28), db.completionDao().observeAll().first().single().date)
        } finally {
            db.close()
        }
    }
}
