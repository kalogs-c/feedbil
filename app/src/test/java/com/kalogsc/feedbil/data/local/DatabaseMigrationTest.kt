package com.kalogsc.feedbil.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import com.kalogsc.feedbil.data.ArticleRepository
import com.kalogsc.feedbil.data.FakeRetentionSettingsStore
import com.kalogsc.feedbil.data.TagRepository
import com.kalogsc.feedbil.data.local.entity.ArticleEmbeddingEntity
import com.kalogsc.feedbil.data.local.entity.RecommendationEntity
import com.kalogsc.feedbil.domain.model.Chapter
import com.kalogsc.feedbil.domain.model.ChapterSource
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.random.Random

/**
 * Builds real version 1 and version 2 databases, inserts data, and opens them
 * with Room plus the hand-written migrations. Room validates each schema.
 */
@RunWith(RobolectricTestRunner::class)
class DatabaseMigrationTest {

    private companion object {
        const val DATABASE_NAME = "migration-test.db"
    }

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = testContext()
        databaseFile().delete()
        databaseFile().parentFile?.mkdirs()
    }

    @After
    fun tearDown() {
        databaseFile().delete()
    }

    private fun databaseFile(): File = context.getDatabasePath(DATABASE_NAME)

    /** The articles table and its indexes are identical in v1 and v2. */
    private fun SQLiteDatabase.createArticlesSchema() {
        execSQL(
            "CREATE TABLE IF NOT EXISTS articles (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "feedId INTEGER NOT NULL, guid TEXT, link TEXT NOT NULL, title TEXT, " +
                "description TEXT, contentHtml TEXT, author TEXT, publishedAt INTEGER NOT NULL, " +
                "lastReadAt INTEGER, " +
                "FOREIGN KEY(feedId) REFERENCES feeds(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_articles_feedId_link ON articles (feedId, link)",
        )
        execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_articles_feedId_guid ON articles (feedId, guid)",
        )
        execSQL(
            "CREATE INDEX IF NOT EXISTS index_articles_feedId_publishedAt " +
                "ON articles (feedId, publishedAt)",
        )
    }

    @Test
    fun `version 1 data survives the migration and gains a null fetch time`() = runBlocking {
        val legacy = SQLiteDatabase.openOrCreateDatabase(databaseFile(), null)
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS feeds (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "name TEXT NOT NULL, url TEXT NOT NULL, addedAt INTEGER NOT NULL)",
        )
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_feeds_url ON feeds (url)")
        legacy.createArticlesSchema()
        legacy.execSQL(
            "INSERT INTO feeds (id, name, url, addedAt) " +
                "VALUES (1, 'Kotlin Blog', 'https://blog.example.com/rss', 1000)",
        )
        legacy.execSQL(
            "INSERT INTO articles " +
                "(id, feedId, guid, link, title, description, contentHtml, author, publishedAt, lastReadAt) " +
                "VALUES (1, 1, NULL, 'https://blog.example.com/post', 'Post', NULL, NULL, NULL, 2000, NULL)",
        )
        legacy.version = 1
        legacy.close()

        val migrated = Room.databaseBuilder(context, FeedbilDatabase::class.java, DATABASE_NAME)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
            .allowMainThreadQueries()
            .build()
        try {
            val feed = migrated.feedDao().findById(1)
            assertEquals("Kotlin Blog", feed?.name)
            assertNull(feed?.lastFetchedAt)
            assertEquals(1, migrated.articleDao().countByFeed(1))
            assertEquals("https://blog.example.com/post", migrated.articleDao().getByFeed(1).single().link)

            migrated.feedDao().markFetched(id = 1, fetchedAtEpochMillis = 5_000)
            assertEquals(5_000L, migrated.feedDao().findById(1)?.lastFetchedAt)
        } finally {
            migrated.close()
        }
    }

    @Test
    fun `version 2 data survives the migration and gains a null summary`() = runBlocking {
        val legacy = SQLiteDatabase.openOrCreateDatabase(databaseFile(), null)
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS feeds (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "name TEXT NOT NULL, url TEXT NOT NULL, addedAt INTEGER NOT NULL, " +
                "lastFetchedAt INTEGER)",
        )
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_feeds_url ON feeds (url)")
        legacy.createArticlesSchema()
        legacy.execSQL(
            "INSERT INTO feeds (id, name, url, addedAt, lastFetchedAt) " +
                "VALUES (1, 'Kotlin Blog', 'https://blog.example.com/rss', 1000, 5000)",
        )
        legacy.execSQL(
            "INSERT INTO articles " +
                "(id, feedId, guid, link, title, description, contentHtml, author, publishedAt, lastReadAt) " +
                "VALUES (1, 1, NULL, 'https://blog.example.com/post', 'Post', NULL, NULL, NULL, 2000, NULL)",
        )
        legacy.version = 2
        legacy.close()

        val migrated = Room.databaseBuilder(context, FeedbilDatabase::class.java, DATABASE_NAME)
            .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals("Kotlin Blog", migrated.feedDao().findById(1)?.name)
            assertEquals(5_000L, migrated.feedDao().findById(1)?.lastFetchedAt)
            assertEquals("https://blog.example.com/post", migrated.articleDao().findById(1)?.link)
            assertNull(migrated.articleDao().getSummary(1))

            // Room validates the migrated schema on open; a write proves the
            // new column is usable, not just present.
            migrated.articleDao().saveSummary(1, "Resumo salvo")
            assertEquals("Resumo salvo", migrated.articleDao().getSummary(1))
        } finally {
            migrated.close()
        }
    }

    @Test
    fun `version 3 data survives the migration and gains podcast tables`() = runBlocking {
        val legacy = SQLiteDatabase.openOrCreateDatabase(databaseFile(), null)
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS feeds (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "name TEXT NOT NULL, url TEXT NOT NULL, addedAt INTEGER NOT NULL, " +
                "lastFetchedAt INTEGER)",
        )
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_feeds_url ON feeds (url)")
        legacy.createArticlesSchema()
        legacy.execSQL("ALTER TABLE articles ADD COLUMN summary TEXT")
        legacy.execSQL(
            "INSERT INTO feeds (id, name, url, addedAt, lastFetchedAt) " +
                "VALUES (1, 'Podcast', 'https://example.com/podcast.xml', 1000, 5000)",
        )
        legacy.execSQL(
            "INSERT INTO articles " +
                "(id, feedId, guid, link, title, description, contentHtml, author, publishedAt, lastReadAt, summary) " +
                "VALUES (1, 1, NULL, 'https://example.com/ep', 'Ep', NULL, NULL, NULL, 2000, NULL, 'Resumo')",
        )
        legacy.version = 3
        legacy.close()

        val migrated = Room.databaseBuilder(context, FeedbilDatabase::class.java, DATABASE_NAME)
            .addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals("Podcast", migrated.feedDao().findById(1)?.name)
            assertEquals("Resumo", migrated.articleDao().getSummary(1))

            val repository = ArticleRepository(
                migrated,
                clock = { 9_000L },
                retentionSettings = FakeRetentionSettingsStore(),
            )
            val chapter = Chapter(
                articleId = 1,
                startMs = 215_000L,
                title = "Barbenheimer",
                source = ChapterSource.PODLOVE,
            )
            repository.replaceChapters(1, listOf(chapter))
            assertEquals(listOf(chapter.copy(id = 1L)), repository.getChapters(1))

            repository.savePlaybackPosition(1, 42_000L)
            assertEquals(42_000L, repository.getPlaybackPosition(1)?.positionMs)
            assertEquals(9_000L, repository.getPlaybackPosition(1)?.updatedAt)

            // Deleting the article must remove both new rows through the cascade.
            migrated.openHelper.writableDatabase.execSQL("DELETE FROM articles WHERE id = 1")
            assertEquals(emptyList<Chapter>(), repository.getChapters(1))
            assertNull(repository.getPlaybackPosition(1))
        } finally {
            migrated.close()
        }
    }

    @Test
    fun `version 4 articles gain an updatable null audio url`() = runBlocking {
        val legacy = SQLiteDatabase.openOrCreateDatabase(databaseFile(), null)
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS feeds (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "name TEXT NOT NULL, url TEXT NOT NULL, addedAt INTEGER NOT NULL, " +
                "lastFetchedAt INTEGER)",
        )
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_feeds_url ON feeds (url)")
        legacy.createArticlesSchema()
        legacy.execSQL("ALTER TABLE articles ADD COLUMN summary TEXT")
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS chapters (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, articleId INTEGER NOT NULL, " +
                "startMs INTEGER NOT NULL, title TEXT NOT NULL, source TEXT NOT NULL, " +
                "FOREIGN KEY(articleId) REFERENCES articles(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL(
            "CREATE INDEX IF NOT EXISTS index_chapters_articleId_startMs ON chapters (articleId, startMs)",
        )
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS playback_positions (" +
                "articleId INTEGER NOT NULL, positionMs INTEGER NOT NULL, updatedAt INTEGER NOT NULL, " +
                "PRIMARY KEY(articleId), " +
                "FOREIGN KEY(articleId) REFERENCES articles(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL(
            "INSERT INTO feeds (id, name, url, addedAt, lastFetchedAt) " +
                "VALUES (1, 'Podcast', 'https://example.com/podcast.xml', 1000, 5000)",
        )
        legacy.execSQL(
            "INSERT INTO articles " +
                "(id, feedId, guid, link, title, description, contentHtml, author, publishedAt, lastReadAt, summary) " +
                "VALUES (1, 1, NULL, 'https://example.com/ep', 'Ep', NULL, NULL, NULL, 2000, NULL, 'Resumo')",
        )
        legacy.version = 4
        legacy.close()

        val migrated = Room.databaseBuilder(context, FeedbilDatabase::class.java, DATABASE_NAME)
            .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
            .allowMainThreadQueries()
            .build()
        try {
            assertNull(migrated.articleDao().findById(1)?.audioUrl)
            migrated.articleDao().updateAudioUrl(1, "https://media.example.com/ep.mp3")
            assertEquals("https://media.example.com/ep.mp3", migrated.articleDao().findById(1)?.audioUrl)
        } finally {
            migrated.close()
        }
    }

    @Test
    fun `version 5 data survives the migration and gains tag tables`() = runBlocking {
        val legacy = SQLiteDatabase.openOrCreateDatabase(databaseFile(), null)
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS feeds (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "name TEXT NOT NULL, url TEXT NOT NULL, addedAt INTEGER NOT NULL, " +
                "lastFetchedAt INTEGER)",
        )
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_feeds_url ON feeds (url)")
        legacy.createArticlesSchema()
        legacy.execSQL("ALTER TABLE articles ADD COLUMN summary TEXT")
        legacy.execSQL("ALTER TABLE articles ADD COLUMN audioUrl TEXT")
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS chapters (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, articleId INTEGER NOT NULL, " +
                "startMs INTEGER NOT NULL, title TEXT NOT NULL, source TEXT NOT NULL, " +
                "FOREIGN KEY(articleId) REFERENCES articles(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL(
            "CREATE INDEX IF NOT EXISTS index_chapters_articleId_startMs ON chapters (articleId, startMs)",
        )
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS playback_positions (" +
                "articleId INTEGER NOT NULL, positionMs INTEGER NOT NULL, updatedAt INTEGER NOT NULL, " +
                "PRIMARY KEY(articleId), " +
                "FOREIGN KEY(articleId) REFERENCES articles(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL(
            "INSERT INTO feeds (id, name, url, addedAt, lastFetchedAt) " +
                "VALUES (1, 'Tagged', 'https://example.com/feed.xml', 1000, 5000)",
        )
        legacy.execSQL(
            "INSERT INTO articles " +
                "(id, feedId, guid, link, title, description, contentHtml, author, publishedAt, lastReadAt, summary, audioUrl) " +
                "VALUES (1, 1, NULL, 'https://example.com/post', 'Post', NULL, NULL, NULL, 2000, NULL, 'Resumo', 'https://media.example.com/ep.mp3')",
        )
        legacy.version = 5
        legacy.close()

        val migrated = Room.databaseBuilder(context, FeedbilDatabase::class.java, DATABASE_NAME)
            .addMigrations(MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals("Tagged", migrated.feedDao().findById(1)?.name)
            assertEquals("https://media.example.com/ep.mp3", migrated.articleDao().findById(1)?.audioUrl)

            val repository = TagRepository(migrated, Random(7))
            assertTrue(repository.getAll().isEmpty())
            val tag = repository.create("Tech")
            repository.setFeedTags(1, setOf(tag.id))
            assertEquals(listOf(tag), repository.getByFeed(1))

            // The new join table must cascade with feeds as well.
            migrated.openHelper.writableDatabase.execSQL("DELETE FROM feeds WHERE id = 1")
            assertTrue(repository.getByFeed(1).isEmpty())
        } finally {
            migrated.close()
        }
    }

    @Test
    fun `version 6 data survives the nullable link migration`() = runBlocking {
        val legacy = SQLiteDatabase.openOrCreateDatabase(databaseFile(), null)
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS feeds (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, " +
                "url TEXT NOT NULL, addedAt INTEGER NOT NULL, lastFetchedAt INTEGER)",
        )
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_feeds_url ON feeds (url)")
        legacy.createArticlesSchema()
        legacy.execSQL("ALTER TABLE articles ADD COLUMN summary TEXT")
        legacy.execSQL("ALTER TABLE articles ADD COLUMN audioUrl TEXT")
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS chapters (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, articleId INTEGER NOT NULL, " +
                "startMs INTEGER NOT NULL, title TEXT NOT NULL, source TEXT NOT NULL, " +
                "FOREIGN KEY(articleId) REFERENCES articles(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL("CREATE INDEX IF NOT EXISTS index_chapters_articleId_startMs ON chapters (articleId, startMs)")
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS playback_positions (" +
                "articleId INTEGER NOT NULL, positionMs INTEGER NOT NULL, updatedAt INTEGER NOT NULL, " +
                "PRIMARY KEY(articleId), " +
                "FOREIGN KEY(articleId) REFERENCES articles(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS tags (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "name TEXT NOT NULL COLLATE NOCASE, color TEXT NOT NULL)",
        )
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_tags_name ON tags (name)")
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS feed_tags (" +
                "feedId INTEGER NOT NULL, tagId INTEGER NOT NULL, PRIMARY KEY(feedId, tagId), " +
                "FOREIGN KEY(feedId) REFERENCES feeds(id) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                "FOREIGN KEY(tagId) REFERENCES tags(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL("CREATE INDEX IF NOT EXISTS index_feed_tags_tagId ON feed_tags (tagId)")
        legacy.execSQL(
            "INSERT INTO feeds (id, name, url, addedAt, lastFetchedAt) " +
                "VALUES (1, 'Podcast', 'https://example.com/podcast.xml', 1000, 5000)",
        )
        legacy.execSQL(
            "INSERT INTO articles " +
                "(id, feedId, guid, link, title, publishedAt, summary, audioUrl) " +
                "VALUES (1, 1, 'guid-1', 'https://example.com/ep', 'Ep', 2000, 'Resumo', " +
                "'https://media.example.com/ep.mp3')",
        )
        legacy.execSQL(
            "INSERT INTO chapters (articleId, startMs, title, source) " +
                "VALUES (1, 0, 'Intro', 'PODLOVE')",
        )
        legacy.execSQL("INSERT INTO playback_positions (articleId, positionMs, updatedAt) VALUES (1, 42, 99)")
        legacy.version = 6
        legacy.close()

        val migrated = Room.databaseBuilder(context, FeedbilDatabase::class.java, DATABASE_NAME)
            .addMigrations(MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
            .allowMainThreadQueries()
            .build()
        try {
            val stored = migrated.articleDao().findById(1)
            assertEquals("https://example.com/ep", stored?.link)
            assertEquals("Resumo", stored?.summary)
            assertEquals("https://media.example.com/ep.mp3", stored?.audioUrl)
            val repository = ArticleRepository(
                migrated,
                retentionSettings = FakeRetentionSettingsStore(),
            )
            assertEquals("Intro", repository.getChapters(1).single().title)
            assertEquals(42L, migrated.playbackPositionDao().get(1)?.positionMs)

            val linklessId = migrated.articleDao().insertAll(
                listOf(articleEntity(feedId = 1, link = null, guid = "guid-2", publishedAt = 3000)),
            ).single()
            assertNull(migrated.articleDao().findById(linklessId)?.link)

            migrated.openHelper.writableDatabase.execSQL("DELETE FROM feeds WHERE id = 1")
            assertTrue(repository.getChapters(1).isEmpty())
            assertNull(migrated.playbackPositionDao().get(1))
        } finally {
            migrated.close()
        }
    }

    @Test
    fun `version 7 articles gain a null image url column`() = runBlocking {
        val legacy = SQLiteDatabase.openOrCreateDatabase(databaseFile(), null)
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS feeds (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, " +
                "url TEXT NOT NULL, addedAt INTEGER NOT NULL, lastFetchedAt INTEGER)",
        )
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_feeds_url ON feeds (url)")
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS articles (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, feedId INTEGER NOT NULL, " +
                "guid TEXT, link TEXT, title TEXT, description TEXT, contentHtml TEXT, author TEXT, " +
                "publishedAt INTEGER NOT NULL, lastReadAt INTEGER, summary TEXT, audioUrl TEXT, " +
                "FOREIGN KEY(feedId) REFERENCES feeds(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_articles_feedId_link ON articles (feedId, link)")
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_articles_feedId_guid ON articles (feedId, guid)")
        legacy.execSQL(
            "CREATE INDEX IF NOT EXISTS index_articles_feedId_publishedAt " +
                "ON articles (feedId, publishedAt)",
        )
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS chapters (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, articleId INTEGER NOT NULL, " +
                "startMs INTEGER NOT NULL, title TEXT NOT NULL, source TEXT NOT NULL, " +
                "FOREIGN KEY(articleId) REFERENCES articles(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL("CREATE INDEX IF NOT EXISTS index_chapters_articleId_startMs ON chapters (articleId, startMs)")
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS playback_positions (" +
                "articleId INTEGER NOT NULL, positionMs INTEGER NOT NULL, updatedAt INTEGER NOT NULL, " +
                "PRIMARY KEY(articleId), " +
                "FOREIGN KEY(articleId) REFERENCES articles(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS tags (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "name TEXT NOT NULL COLLATE NOCASE, color TEXT NOT NULL)",
        )
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_tags_name ON tags (name)")
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS feed_tags (" +
                "feedId INTEGER NOT NULL, tagId INTEGER NOT NULL, PRIMARY KEY(feedId, tagId), " +
                "FOREIGN KEY(feedId) REFERENCES feeds(id) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                "FOREIGN KEY(tagId) REFERENCES tags(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL("CREATE INDEX IF NOT EXISTS index_feed_tags_tagId ON feed_tags (tagId)")
        legacy.execSQL(
            "INSERT INTO feeds (id, name, url, addedAt, lastFetchedAt) " +
                "VALUES (1, 'Blog', 'https://example.com/feed.xml', 1000, 5000)",
        )
        legacy.execSQL(
            "INSERT INTO articles " +
                "(id, feedId, guid, link, title, publishedAt, summary, audioUrl) " +
                "VALUES (1, 1, 'guid-1', 'https://example.com/post', 'Post', 2000, 'Resumo', " +
                "'https://media.example.com/ep.mp3')",
        )
        legacy.version = 7
        legacy.close()

        val migrated = Room.databaseBuilder(context, FeedbilDatabase::class.java, DATABASE_NAME)
            .addMigrations(MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
            .allowMainThreadQueries()
            .build()
        try {
            val stored = migrated.articleDao().findById(1)
            assertEquals("https://example.com/post", stored?.link)
            assertEquals("https://media.example.com/ep.mp3", stored?.audioUrl)
            assertNull(stored?.imageUrl)

            migrated.articleDao().updateImageUrl(1, "https://img.example.com/cover.jpg")
            assertEquals("https://img.example.com/cover.jpg", migrated.articleDao().findById(1)?.imageUrl)
        } finally {
            migrated.close()
        }
    }

    @Test
    fun `version 8 data survives the migration and downloads cascade with articles`() = runBlocking {
        val legacy = SQLiteDatabase.openOrCreateDatabase(databaseFile(), null)
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS feeds (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, " +
                "url TEXT NOT NULL, addedAt INTEGER NOT NULL, lastFetchedAt INTEGER)",
        )
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_feeds_url ON feeds (url)")
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS articles (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, feedId INTEGER NOT NULL, " +
                "guid TEXT, link TEXT, title TEXT, description TEXT, contentHtml TEXT, " +
                "author TEXT, publishedAt INTEGER NOT NULL, lastReadAt INTEGER, " +
                "summary TEXT, audioUrl TEXT, imageUrl TEXT, " +
                "FOREIGN KEY(feedId) REFERENCES feeds(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_articles_feedId_link ON articles (feedId, link)")
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_articles_feedId_guid ON articles (feedId, guid)")
        legacy.execSQL(
            "CREATE INDEX IF NOT EXISTS index_articles_feedId_publishedAt ON articles (feedId, publishedAt)",
        )
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS chapters (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, articleId INTEGER NOT NULL, " +
                "startMs INTEGER NOT NULL, title TEXT NOT NULL, source TEXT NOT NULL, " +
                "FOREIGN KEY(articleId) REFERENCES articles(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL("CREATE INDEX IF NOT EXISTS index_chapters_articleId_startMs ON chapters (articleId, startMs)")
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS playback_positions (" +
                "articleId INTEGER NOT NULL, positionMs INTEGER NOT NULL, updatedAt INTEGER NOT NULL, " +
                "PRIMARY KEY(articleId), " +
                "FOREIGN KEY(articleId) REFERENCES articles(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS tags (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "name TEXT NOT NULL COLLATE NOCASE, color TEXT NOT NULL)",
        )
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_tags_name ON tags (name)")
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS feed_tags (" +
                "feedId INTEGER NOT NULL, tagId INTEGER NOT NULL, PRIMARY KEY(feedId, tagId), " +
                "FOREIGN KEY(feedId) REFERENCES feeds(id) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                "FOREIGN KEY(tagId) REFERENCES tags(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL("CREATE INDEX IF NOT EXISTS index_feed_tags_tagId ON feed_tags (tagId)")
        legacy.execSQL(
            "INSERT INTO feeds (id, name, url, addedAt) VALUES (1, 'Blog', 'https://example.com/feed.xml', 1000)",
        )
        legacy.execSQL(
            "INSERT INTO articles (id, feedId, guid, link, title, publishedAt) " +
                "VALUES (1, 1, 'guid-1', 'https://example.com/post', 'Post', 2000)",
        )
        legacy.version = 8
        legacy.close()

        val migrated = Room.databaseBuilder(context, FeedbilDatabase::class.java, DATABASE_NAME)
            .addMigrations(MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals("Post", migrated.articleDao().findById(1)?.title)

            val dao = migrated.downloadDao()
            dao.upsert(
                com.kalogsc.feedbil.data.local.entity.DownloadEntity(
                    id = 1L,
                    kind = "EPISODE",
                    articleId = 1L,
                    url = "https://example.com/episode.mp3",
                    title = "Episódio",
                    relativePath = "downloads/episode-1.bin",
                    expectedBytes = null,
                    status = "COMPLETED",
                    createdAt = 0L,
                    updatedAt = 0L,
                ),
            )
            assertEquals(1, dao.all().size)

            migrated.articleDao().deleteExpiredEverywhere(Long.MAX_VALUE)
            assertTrue(dao.all().isEmpty())
        } finally {
            migrated.close()
        }
    }

    @Test
    fun `version 9 data survives the migration and recommendations cascade with articles`() = runBlocking {
        val legacy = SQLiteDatabase.openOrCreateDatabase(databaseFile(), null)
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS feeds (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, " +
                "url TEXT NOT NULL, addedAt INTEGER NOT NULL, lastFetchedAt INTEGER)",
        )
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_feeds_url ON feeds (url)")
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS articles (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, feedId INTEGER NOT NULL, " +
                "guid TEXT, link TEXT, title TEXT, description TEXT, contentHtml TEXT, " +
                "author TEXT, publishedAt INTEGER NOT NULL, lastReadAt INTEGER, " +
                "summary TEXT, audioUrl TEXT, imageUrl TEXT, " +
                "FOREIGN KEY(feedId) REFERENCES feeds(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_articles_feedId_link ON articles (feedId, link)")
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_articles_feedId_guid ON articles (feedId, guid)")
        legacy.execSQL(
            "CREATE INDEX IF NOT EXISTS index_articles_feedId_publishedAt ON articles (feedId, publishedAt)",
        )
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS chapters (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, articleId INTEGER NOT NULL, " +
                "startMs INTEGER NOT NULL, title TEXT NOT NULL, source TEXT NOT NULL, " +
                "FOREIGN KEY(articleId) REFERENCES articles(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL("CREATE INDEX IF NOT EXISTS index_chapters_articleId_startMs ON chapters (articleId, startMs)")
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS playback_positions (" +
                "articleId INTEGER NOT NULL, positionMs INTEGER NOT NULL, updatedAt INTEGER NOT NULL, " +
                "PRIMARY KEY(articleId), " +
                "FOREIGN KEY(articleId) REFERENCES articles(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS tags (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "name TEXT NOT NULL COLLATE NOCASE, color TEXT NOT NULL)",
        )
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_tags_name ON tags (name)")
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS feed_tags (" +
                "feedId INTEGER NOT NULL, tagId INTEGER NOT NULL, PRIMARY KEY(feedId, tagId), " +
                "FOREIGN KEY(feedId) REFERENCES feeds(id) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                "FOREIGN KEY(tagId) REFERENCES tags(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL("CREATE INDEX IF NOT EXISTS index_feed_tags_tagId ON feed_tags (tagId)")
        legacy.execSQL(
            "INSERT INTO feeds (id, name, url, addedAt) VALUES (1, 'Blog', 'https://example.com/feed.xml', 1000)",
        )
        legacy.execSQL(
            "INSERT INTO articles (id, feedId, guid, link, title, publishedAt) " +
                "VALUES (1, 1, 'guid-1', 'https://example.com/post', 'Post', 2000)",
        )
        legacy.execSQL(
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
        legacy.execSQL("CREATE INDEX IF NOT EXISTS `index_downloads_articleId` ON `downloads` (`articleId`)")
        legacy.version = 9
        legacy.close()

        val migrated = Room.databaseBuilder(context, FeedbilDatabase::class.java, DATABASE_NAME)
            .addMigrations(MIGRATION_9_10, MIGRATION_10_11)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals("Post", migrated.articleDao().findById(1)?.title)
            val dao = migrated.recommendationDao()
            dao.insert(
                RecommendationEntity(
                    articleId = 1L,
                    selectedAt = 5_000L,
                    explanation = "Pode interessar",
                    score = 0.8,
                ),
            )
            assertEquals(1, dao.all().size)
            assertEquals(0.8, dao.get(1)?.score)

            migrated.articleDao().deleteExpiredEverywhere(Long.MAX_VALUE)
            assertTrue(dao.all().isEmpty())
        } finally {
            migrated.close()
        }
    }

    @Test
    fun `version 10 data survives the migration and embeddings cascade with articles`() = runBlocking {
        val legacy = SQLiteDatabase.openOrCreateDatabase(databaseFile(), null)
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS feeds (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, " +
                "url TEXT NOT NULL, addedAt INTEGER NOT NULL, lastFetchedAt INTEGER)",
        )
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_feeds_url ON feeds (url)")
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS articles (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, feedId INTEGER NOT NULL, " +
                "guid TEXT, link TEXT, title TEXT, description TEXT, contentHtml TEXT, " +
                "author TEXT, publishedAt INTEGER NOT NULL, lastReadAt INTEGER, " +
                "summary TEXT, audioUrl TEXT, imageUrl TEXT, " +
                "FOREIGN KEY(feedId) REFERENCES feeds(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_articles_feedId_link ON articles (feedId, link)")
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_articles_feedId_guid ON articles (feedId, guid)")
        legacy.execSQL(
            "CREATE INDEX IF NOT EXISTS index_articles_feedId_publishedAt ON articles (feedId, publishedAt)",
        )
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS chapters (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, articleId INTEGER NOT NULL, " +
                "startMs INTEGER NOT NULL, title TEXT NOT NULL, source TEXT NOT NULL, " +
                "FOREIGN KEY(articleId) REFERENCES articles(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL("CREATE INDEX IF NOT EXISTS index_chapters_articleId_startMs ON chapters (articleId, startMs)")
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS playback_positions (" +
                "articleId INTEGER NOT NULL, positionMs INTEGER NOT NULL, updatedAt INTEGER NOT NULL, " +
                "PRIMARY KEY(articleId), " +
                "FOREIGN KEY(articleId) REFERENCES articles(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS tags (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "name TEXT NOT NULL COLLATE NOCASE, color TEXT NOT NULL)",
        )
        legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_tags_name ON tags (name)")
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS feed_tags (" +
                "feedId INTEGER NOT NULL, tagId INTEGER NOT NULL, PRIMARY KEY(feedId, tagId), " +
                "FOREIGN KEY(feedId) REFERENCES feeds(id) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                "FOREIGN KEY(tagId) REFERENCES tags(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL("CREATE INDEX IF NOT EXISTS index_feed_tags_tagId ON feed_tags (tagId)")
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS `downloads` (" +
                "`id` INTEGER PRIMARY KEY NOT NULL, `kind` TEXT NOT NULL, `articleId` INTEGER, " +
                "`url` TEXT NOT NULL, `title` TEXT NOT NULL, `relativePath` TEXT NOT NULL, " +
                "`expectedBytes` INTEGER, `status` TEXT NOT NULL, `bytes` INTEGER NOT NULL, " +
                "`total` INTEGER, `failure` TEXT, `failureDetail` INTEGER, " +
                "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`articleId`) REFERENCES `articles`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        legacy.execSQL("CREATE INDEX IF NOT EXISTS `index_downloads_articleId` ON `downloads` (`articleId`)")
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS `recommendations` (" +
                "`articleId` INTEGER NOT NULL, `selectedAt` INTEGER NOT NULL, " +
                "`deliveredAt` INTEGER, `openedAt` INTEGER, `explanation` TEXT, " +
                "`score` REAL, `skipReason` TEXT, PRIMARY KEY(`articleId`), " +
                "FOREIGN KEY(`articleId`) REFERENCES `articles`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        legacy.execSQL(
            "INSERT INTO feeds (id, name, url, addedAt) VALUES (1, 'Blog', 'https://example.com/feed.xml', 1000)",
        )
        legacy.execSQL(
            "INSERT INTO articles (id, feedId, guid, link, title, publishedAt) " +
                "VALUES (1, 1, 'guid-1', 'https://example.com/post', 'Post', 2000)",
        )
        legacy.version = 10
        legacy.close()

        val migrated = Room.databaseBuilder(context, FeedbilDatabase::class.java, DATABASE_NAME)
            .addMigrations(MIGRATION_10_11)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals("Post", migrated.articleDao().findById(1)?.title)
            val dao = migrated.articleEmbeddingDao()
            dao.upsert(
                ArticleEmbeddingEntity(
                    articleId = 1L,
                    modelId = "model.litertlm",
                    dimension = 2,
                    vector = com.kalogsc.feedbil.domain.model.VectorCodec.encode(floatArrayOf(1f, 0f)),
                    createdAt = 5_000L,
                ),
            )
            assertEquals(1, dao.all().size)

            migrated.articleDao().deleteExpiredEverywhere(Long.MAX_VALUE)
            assertTrue(dao.all().isEmpty())
        } finally {
            migrated.close()
        }
    }
}
