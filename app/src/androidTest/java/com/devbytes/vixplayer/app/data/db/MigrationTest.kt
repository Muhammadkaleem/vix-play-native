package com.devbytes.vixplayer.app.data.db

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.devbytes.vixplayer.app.di.ALL_MIGRATIONS
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Every database upgrade an installed app can meet. Each old schema is built from the JSON
 * Room exported to app/schemas, filled with a row where it matters, migrated, and checked
 * against the next schema (Room's validation compares every table, column and index). The
 * last test opens a version-1 database with the real app setup, as an update from the very
 * first release would.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    private val latest = ALL_MIGRATIONS.last().endVersion

    @Test fun eachStepMigratesToItsSchema() {
        for (migration in ALL_MIGRATIONS) {
            val name = "step-${migration.startVersion}"
            helper.createDatabase(name, migration.startVersion).close()
            helper.runMigrationsAndValidate(name, migration.endVersion, true, migration).close()
        }
    }

    @Test fun resumeHistorySurvivesEveryUpgrade() {
        val name = "history"
        helper.createDatabase(name, 1).use { db ->
            db.execSQL(
                "INSERT INTO playback_positions (mediaStoreId, positionMs, lastPlayedAt) VALUES (42, 61000, 1700000000000)",
            )
        }
        helper.runMigrationsAndValidate(name, latest, true, *ALL_MIGRATIONS).use { db ->
            db.query("SELECT positionMs FROM playback_positions WHERE mediaStoreId = 42").use { c ->
                assertEquals(1, c.count)
                c.moveToFirst()
                assertEquals(61000L, c.getLong(0))
            }
        }
    }

    @Test fun theAppOpensAVersionOneDatabase() {
        val name = "app-open"
        helper.createDatabase(name, 1).close()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(*ALL_MIGRATIONS)
            .build()
        try {
            db.openHelper.writableDatabase.version.let { assertEquals(latest, it) }
        } finally {
            db.close()
        }
    }

    private inline fun <T> SupportSQLiteDatabase.use(block: (SupportSQLiteDatabase) -> T): T =
        try { block(this) } finally { close() }
}
