package com.devbytes.vixplayer.app.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.devbytes.vixplayer.app.data.db.AppDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Adds the equalizer tables. Purely additive — written as a real migration rather than a
 * destructive fallback because v1 holds the resume-position history that Continue
 * Watching and the History screen are built on, and dropping it would silently erase
 * every saved playback position.
 */
internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `eq_profile` (" +
                "`output` TEXT NOT NULL, " +
                "`enabled` INTEGER NOT NULL, " +
                "`bandLevels` TEXT NOT NULL, " +
                "`presetName` TEXT NOT NULL, " +
                "`bassBoost` INTEGER NOT NULL, " +
                "`virtualizer` INTEGER NOT NULL, " +
                "`preampMb` INTEGER NOT NULL, " +
                "PRIMARY KEY(`output`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `eq_preset` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, " +
                "`bandLevels` TEXT NOT NULL, " +
                "`bassBoost` INTEGER NOT NULL, " +
                "`virtualizer` INTEGER NOT NULL, " +
                "`preampMb` INTEGER NOT NULL)"
        )
    }
}

/**
 * Adds the playlist tables. Additive like [MIGRATION_1_2], and the DDL below is copied
 * verbatim from Room's exported `schemas/3.json` rather than hand-written — schema
 * validation compares them exactly, and the foreign key and index are easy to omit by
 * hand.
 */
internal val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `playlist` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `playlist_item` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`playlistId` INTEGER NOT NULL, " +
                "`mediaStoreId` INTEGER NOT NULL, " +
                "`uri` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`artist` TEXT NOT NULL, " +
                "`position` INTEGER NOT NULL, " +
                "FOREIGN KEY(`playlistId`) REFERENCES `playlist`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_playlist_item_playlistId` " +
                "ON `playlist_item` (`playlistId`)"
        )
    }
}

/**
 * Adds the network-stream recents table. Additive like the migrations above; the DDL is
 * copied verbatim from Room's exported `schemas/4.json` so schema validation matches
 * exactly.
 */
internal val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `network_stream` (" +
                "`url` TEXT NOT NULL, " +
                "`label` TEXT NOT NULL, " +
                "`lastPlayedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`url`))"
        )
    }
}

/**
 * Adds the network-shares (SMB/FTP) server table. Additive; DDL copied from Room's
 * exported `schemas/5.json`. The password is NOT a column — it lives in
 * EncryptedSharedPreferences (see `CredentialStore`).
 */
internal val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `network_server` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`protocol` TEXT NOT NULL, " +
                "`host` TEXT NOT NULL, " +
                "`port` INTEGER NOT NULL, " +
                "`share` TEXT NOT NULL, " +
                "`path` TEXT NOT NULL, " +
                "`username` TEXT NOT NULL, " +
                "`domain` TEXT NOT NULL, " +
                "`isGuest` INTEGER NOT NULL, " +
                "`displayName` TEXT NOT NULL, " +
                "`addedAt` INTEGER NOT NULL)"
        )
    }
}

/** Adds the favourites table. Additive; DDL matches Room's generated schema. */
internal val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `favorite` (" +
                "`mediaStoreId` INTEGER NOT NULL, " +
                "`addedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`mediaStoreId`))"
        )
    }
}

/** Adds the per-show remembered audio/subtitle choice. Additive; DDL copied from Room's schemas/7.json. */
// Series Mode phase 3a: a show's intro window and auto-skip choice. Additive.
internal val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `show_preference` ADD COLUMN `introStartMs` INTEGER")
        db.execSQL("ALTER TABLE `show_preference` ADD COLUMN `introEndMs` INTEGER")
        db.execSQL("ALTER TABLE `show_preference` ADD COLUMN `introAutoSkip` INTEGER NOT NULL DEFAULT 0")
    }
}

internal val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `show_preference` (" +
                "`showKey` TEXT NOT NULL, " +
                "`audioLanguage` TEXT, " +
                "`subtitleMode` TEXT, " +
                "`subtitleLanguage` TEXT, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`showKey`))"
        )
    }
}

/** Every migration, oldest first — the app and MigrationTest both use this list. */
internal val ALL_MIGRATIONS = arrayOf(
    MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8,
)

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "vixplay.db")
            .addMigrations(*ALL_MIGRATIONS)
            .build()

    @Provides
    fun providePlaybackPositionDao(db: AppDatabase) = db.playbackPositionDao()

    @Provides
    fun provideEqDao(db: AppDatabase) = db.eqDao()

    @Provides
    fun providePlaylistDao(db: AppDatabase) = db.playlistDao()

    @Provides
    fun provideNetworkStreamDao(db: AppDatabase) = db.networkStreamDao()

    @Provides
    fun provideNetworkServerDao(db: AppDatabase) = db.networkServerDao()

    @Provides
    fun provideFavoriteDao(db: AppDatabase) = db.favoriteDao()

    @Provides
    fun provideShowPreferenceDao(db: AppDatabase) = db.showPreferenceDao()
}
