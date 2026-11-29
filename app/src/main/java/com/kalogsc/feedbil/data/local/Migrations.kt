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

/**
 * Tags are global labels; `feed_tags` attaches them to feeds. Both the tag
 * name and the assignment pair are unique, and both foreign keys cascade so
 * removing a feed or a tag cannot leave a dangling assignment.
 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `tags` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL COLLATE NOCASE, " +
                "`color` TEXT NOT NULL)",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `feed_tags` (" +
                "`feedId` INTEGER NOT NULL, " +
                "`tagId` INTEGER NOT NULL, " +
                "PRIMARY KEY(`feedId`, `tagId`), " +
                "FOREIGN KEY(`feedId`) REFERENCES `feeds`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE, " +
                "FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_feed_tags_tagId` ON `feed_tags` (`tagId`)")
    }
}

/**
 * An article can now be identified by its guid alone, so feeds that omit item
 * links are stored instead of dropped. SQLite cannot alter column nullability,
 * so the table is rebuilt; the existing data, indexes and child rows are kept.
 */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `articles_new` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`feedId` INTEGER NOT NULL, " +
                "`guid` TEXT, " +
                "`link` TEXT, " +
                "`title` TEXT, " +
                "`description` TEXT, " +
                "`contentHtml` TEXT, " +
                "`author` TEXT, " +
                "`publishedAt` INTEGER NOT NULL, " +
                "`lastReadAt` INTEGER, " +
                "`summary` TEXT, " +
                "`audioUrl` TEXT, " +
                "FOREIGN KEY(`feedId`) REFERENCES `feeds`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "INSERT INTO `articles_new` " +
                "(`id`, `feedId`, `guid`, `link`, `title`, `description`, `contentHtml`, " +
                "`author`, `publishedAt`, `lastReadAt`, `summary`, `audioUrl`) " +
                "SELECT `id`, `feedId`, `guid`, `link`, `title`, `description`, `contentHtml`, " +
                "`author`, `publishedAt`, `lastReadAt`, `summary`, `audioUrl` FROM `articles`",
        )
        db.execSQL("DROP TABLE `articles`")
        db.execSQL("ALTER TABLE `articles_new` RENAME TO `articles`")
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_articles_feedId_link` " +
                "ON `articles` (`feedId`, `link`)",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_articles_feedId_guid` " +
                "ON `articles` (`feedId`, `guid`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_articles_feedId_publishedAt` " +
                "ON `articles` (`feedId`, `publishedAt`)",
        )
    }
}

/**
 * Articles can now carry a feed-provided image URL. Existing articles start
 * without an image; the next refresh fills the column for entries that have
 * one, just as it does for audio URLs.
 */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE articles ADD COLUMN imageUrl TEXT")
    }
}

/**
 * Background downloads are tracked per article (or by a fixed id for the
 * single model file). Episode rows cascade with their article, so retention
 * cannot leave a download row pointing at content that no longer exists.
 */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `downloads` (" +
                "`id` INTEGER PRIMARY KEY NOT NULL, " +
                "`kind` TEXT NOT NULL, " +
                "`articleId` INTEGER, " +
                "`url` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`relativePath` TEXT NOT NULL, " +
                "`expectedBytes` INTEGER, " +
                "`status` TEXT NOT NULL, " +
                "`bytes` INTEGER NOT NULL, " +
                "`total` INTEGER, " +
                "`failure` TEXT, " +
                "`failureDetail` INTEGER, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`articleId`) REFERENCES `articles`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_downloads_articleId` ON `downloads` (`articleId`)")
    }
}

/**
 * Daily recommendation attempts cascade with their article, so retention can
 * never leave a record pointing at content that no longer exists.
 */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `recommendations` (" +
                "`articleId` INTEGER NOT NULL, " +
                "`selectedAt` INTEGER NOT NULL, " +
                "`deliveredAt` INTEGER, " +
                "`openedAt` INTEGER, " +
                "`explanation` TEXT, " +
                "`score` REAL, " +
                "`skipReason` TEXT, " +
                "PRIMARY KEY(`articleId`), " +
                "FOREIGN KEY(`articleId`) REFERENCES `articles`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
    }
}

/**
 * Cached article vectors cascade with their article, so retention cannot leave
 * an embedding row pointing at content that no longer exists.
 */
val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `article_embeddings` (" +
                "`articleId` INTEGER NOT NULL, " +
                "`modelId` TEXT NOT NULL, " +
                "`dimension` INTEGER NOT NULL, " +
                "`vector` BLOB NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`articleId`), " +
                "FOREIGN KEY(`articleId`) REFERENCES `articles`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
    }
}
