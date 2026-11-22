package com.kalogsc.feedbil.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Feeds now remember when they were last fetched successfully. Existing feeds
 * start with `NULL`, which means "never fetched"; the first refresh fills it.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE feeds ADD COLUMN lastFetchedAt INTEGER")
    }
}

/**
 * Generated summaries are cached on the article row so reopening an article
 * does not run inference again. Existing articles start without a summary.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE articles ADD COLUMN summary TEXT")
    }
}

/**
 * Podcast support adds two article-owned tables: structured chapters and the
 * saved playback offset. Both cascade when their article is removed by retention
 * or feed deletion, so no orphan rows survive.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `chapters` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`articleId` INTEGER NOT NULL, " +
                "`startMs` INTEGER NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`source` TEXT NOT NULL, " +
                "FOREIGN KEY(`articleId`) REFERENCES `articles`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_chapters_articleId_startMs` " +
                "ON `chapters` (`articleId`, `startMs`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `playback_positions` (" +
                "`articleId` INTEGER NOT NULL, " +
                "`positionMs` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`articleId`), " +
                "FOREIGN KEY(`articleId`) REFERENCES `articles`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
    }
}

/**
 * Articles can now carry a validated audio enclosure URL so the player can
 * stream podcast episodes. Existing articles start without audio; a refresh
 * fills the column for rows that already exist.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE articles ADD COLUMN audioUrl TEXT")
    }
}
