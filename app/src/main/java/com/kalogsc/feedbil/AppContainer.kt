package com.kalogsc.feedbil

import android.content.Context
import androidx.room.Room
import androidx.work.WorkManager
import com.kalogsc.feedbil.ai.ArticleSemanticSearch
import com.kalogsc.feedbil.ai.EmbeddingCacheService
import com.kalogsc.feedbil.ai.LiteRtArticleEmbedder
import com.kalogsc.feedbil.ai.LiteRtArticleSummarizer
import com.kalogsc.feedbil.ai.ModelFileImporter
import com.kalogsc.feedbil.ai.ModelIdentity
import com.kalogsc.feedbil.ai.ModelManager
import com.kalogsc.feedbil.ai.ModelSpec
import com.kalogsc.feedbil.ai.SearchIndexCoordinator
import com.kalogsc.feedbil.ai.SemanticSearcher
import com.kalogsc.feedbil.ai.contentDisplayName
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.data.ArticleEmbeddingRepository
import com.kalogsc.feedbil.data.ArticleRepository
import com.kalogsc.feedbil.data.BackgroundSyncPreferences
import com.kalogsc.feedbil.data.BackgroundSyncSettingsStore
import com.kalogsc.feedbil.data.DailyRecommendationService
import com.kalogsc.feedbil.data.DailyRecommendationSettingsPreferences
import com.kalogsc.feedbil.data.DailyRecommendationSettingsStore
import com.kalogsc.feedbil.data.ModelPreferences
import com.kalogsc.feedbil.data.FeedRefreshService
import com.kalogsc.feedbil.data.FeedRepository
import com.kalogsc.feedbil.data.RetentionPreferences
import com.kalogsc.feedbil.data.RetentionSettingsStore
import com.kalogsc.feedbil.data.RecommendationRepository
import com.kalogsc.feedbil.data.SearchModelPromptPreferences
import com.kalogsc.feedbil.data.SearchModelPromptStore
import com.kalogsc.feedbil.data.TagRepository
import com.kalogsc.feedbil.data.canPostNotifications
import com.kalogsc.feedbil.data.download.BackgroundFileDownloader
import com.kalogsc.feedbil.data.download.DownloadNotifier
import com.kalogsc.feedbil.data.download.DownloadPreferences
import com.kalogsc.feedbil.data.download.DownloadRepository
import com.kalogsc.feedbil.data.download.WorkManagerDownloadScheduler
import com.kalogsc.feedbil.data.file.DocumentTextStore
import com.kalogsc.feedbil.data.recommendation.DailyRecommendationDelivery
import com.kalogsc.feedbil.data.recommendation.DailyRecommendationNotifier
import com.kalogsc.feedbil.data.recommendation.WorkManagerDailyRecommendationScheduler
import com.kalogsc.feedbil.data.local.FeedbilDatabase
import com.kalogsc.feedbil.data.opml.OpmlService
import com.kalogsc.feedbil.data.local.MIGRATION_1_2
import com.kalogsc.feedbil.data.local.MIGRATION_2_3
import com.kalogsc.feedbil.data.local.MIGRATION_3_4
import com.kalogsc.feedbil.data.local.MIGRATION_4_5
import com.kalogsc.feedbil.data.local.MIGRATION_5_6
import com.kalogsc.feedbil.data.local.MIGRATION_6_7
import com.kalogsc.feedbil.data.local.MIGRATION_7_8
import com.kalogsc.feedbil.data.local.MIGRATION_8_9
import com.kalogsc.feedbil.data.local.MIGRATION_9_10
import com.kalogsc.feedbil.data.local.MIGRATION_10_11
import com.kalogsc.feedbil.data.remote.FeedDownloader
import com.kalogsc.feedbil.data.remote.FeedFetcher
import com.kalogsc.feedbil.data.remote.FeedHttp
import com.kalogsc.feedbil.data.remote.FeedXmlSource
import com.kalogsc.feedbil.data.sync.FeedSyncNotifier
import com.kalogsc.feedbil.data.sync.FeedSyncScheduler
import com.kalogsc.feedbil.data.sync.SyncNotificationPreferences
import com.kalogsc.feedbil.data.sync.SyncNotificationPreferenceStore
import com.kalogsc.feedbil.data.sync.WorkManagerFeedSyncScheduler
import com.kalogsc.feedbil.domain.recommendation.DailyGreeting
import com.kalogsc.feedbil.playback.PlaybackController
import com.prof18.rssparser.RssParserBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Manual dependency container (see `DECISIONS.md`). One instance is created by
 * [FeedbilApplication] and used for the lifetime of the process.
 */
class AppContainer(
    context: Context,
    val clock: () -> Long = System::currentTimeMillis,
    private val applicationScope: CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val database: FeedbilDatabase = Room
        .databaseBuilder(context.applicationContext, FeedbilDatabase::class.java, DATABASE_NAME)
        .addMigrations(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11,
        )
        .build()

    val feedRepository = FeedRepository(database.feedDao(), clock)

    /** One store shared by the repository and the settings screen. */
    val retentionSettingsStore: RetentionSettingsStore = RetentionPreferences(context.applicationContext)

    val articleRepository = ArticleRepository(database, clock, retentionSettingsStore)

    val recommendationRepository = RecommendationRepository(database, clock)

    val tagRepository = TagRepository(database)

    /** Used by the feeds page to read and write OPML documents via SAF. */
    val documentTextStore = DocumentTextStore(context.applicationContext.contentResolver)

    val opmlService = OpmlService(feedRepository, tagRepository)

    private val httpClient = FeedHttp.newClient()

    private val downloadFeedText: suspend (String) -> String = { url ->
        FeedDownloader.get(httpClient, url)
    }
    private val feedXmlSource = FeedXmlSource(
        download = downloadFeedText,
        parser = RssParserBuilder(callFactory = httpClient).build(),
        downloadJson = downloadFeedText,
    )

    val feedFetcher = FeedFetcher(feedXmlSource::fetch)

    /**
     * Model downloads need much longer timeouts than feed requests. The native
     * engine is created lazily by the summarizer, not at app startup.
     */
    private val modelHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.MINUTES)
        .writeTimeout(5, TimeUnit.MINUTES)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", FeedHttp.USER_AGENT)
                .build()
            chain.proceed(request)
        }
        .build()

    /** Same long-timeout client serves media files and the on-device model. */
    val backgroundFileDownloader = BackgroundFileDownloader(modelHttpClient)

    val downloadNotifier = DownloadNotifier(context.applicationContext)

    val downloadPreferences = DownloadPreferences(context.applicationContext)

    private val downloadScheduler = WorkManagerDownloadScheduler {
        WorkManager.getInstance(context.applicationContext)
    }

    val downloadRepository = DownloadRepository(
        dao = database.downloadDao(),
        filesDir = context.applicationContext.filesDir,
        scheduler = downloadScheduler,
    )

    /**
     * Trigger-agnostic refresh unit. The article list calls it today; a future
     * background worker can call the same instance without touching UI code.
     * Declared after [downloadRepository] because retention prunes its files.
     */
    val feedRefreshService = FeedRefreshService(
        feedRepository = feedRepository,
        articleRepository = articleRepository,
        fetchFeed = feedFetcher::fetch,
        clock = clock,
        afterRetention = {
            downloadRepository.pruneOrphanedFiles { id -> articleRepository.getById(id) != null }
        },
    )

    /** Opt-in periodic sync; WorkManager persists the schedule across restarts. */
    val backgroundSyncSettingsStore: BackgroundSyncSettingsStore =
        BackgroundSyncPreferences(context.applicationContext)

    val feedSyncScheduler: FeedSyncScheduler = WorkManagerFeedSyncScheduler {
        WorkManager.getInstance(context.applicationContext)
    }

    val feedSyncNotifier = FeedSyncNotifier(context.applicationContext)

    val syncNotificationPreferences: SyncNotificationPreferenceStore =
        SyncNotificationPreferences(context.applicationContext)

    val hasSyncNotificationPermission: () -> Boolean = {
        canPostNotifications(context.applicationContext)
    }

    val modelSelectionStore = ModelPreferences(context.applicationContext)

    val modelFileImporter = ModelFileImporter(
        openStream = { uri -> context.applicationContext.contentResolver.openInputStream(uri) },
        displayName = { uri -> contentDisplayName(context.applicationContext.contentResolver, uri) },
        filesDir = context.applicationContext.filesDir,
    )

    val modelManager = ModelManager(
        filesDir = context.applicationContext.filesDir,
        downloads = downloadRepository,
        selectionStore = modelSelectionStore,
        onActiveModelChanged = { articleRepository.clearSummaries() },
    )

    val articleSummarizer = LiteRtArticleSummarizer { modelManager.activeIdentity }

    /** Separate engine and file from the summary model; no LLM is loaded here. */
    val articleEmbedder = LiteRtArticleEmbedder(
        modelProvider = {
            val file = modelManager.embeddingFile
            ModelIdentity(file.path, "embedding:${file.length()}")
        },
        cacheDir = context.applicationContext.cacheDir,
    )

    val articleEmbeddingRepository = ArticleEmbeddingRepository(database)

    /** Used by the daily run; it never posts a notification itself. */
    val embeddingCacheService = EmbeddingCacheService(
        articles = { articleRepository.all() },
        cache = articleEmbeddingRepository,
        embedder = articleEmbedder,
        clock = clock,
    )

    /** Query-side semantic retrieval over the same cached vectors. */
    val semanticSearcher: SemanticSearcher = ArticleSemanticSearch(
        embeddings = articleEmbeddingRepository,
        embedder = articleEmbedder,
    )

    /**
     * Bounded backfill for search. It reuses the daily cache service with a
     * larger per-batch limit and stops after a few batches per call.
     */
    val searchIndexCoordinator = SearchIndexCoordinator(
        fillBatch = { limit -> embeddingCacheService.ensureEmbeddings(limit) },
        modelAvailable = modelManager::isEmbeddingAvailable,
    )

    val searchModelPromptStore: SearchModelPromptStore =
        SearchModelPromptPreferences(context.applicationContext)

    /** No scheduler or notification here; only the daily pipeline and its state. */
    val dailyRecommendationService = DailyRecommendationService(
        refresh = { feedRefreshService.refreshAll() },
        articles = articleRepository::all,
        article = articleRepository::getById,
        vectors = {
            articleEmbeddingRepository.valid(
                ModelSpec.EMBEDDING.fileName,
                checkNotNull(ModelSpec.EMBEDDING.dimension),
            )
        },
        recommendations = recommendationRepository::all,
        playbackPositions = articleRepository::allPlaybackPositions,
        feedNames = { feedRepository.getAll().associate { it.id to it.name } },
        record = recommendationRepository::record,
        delete = recommendationRepository::delete,
        ensureEmbeddings = embeddingCacheService::ensureEmbeddings,
        summarizer = articleSummarizer,
        hasSummaryModel = modelManager::isAvailable,
        clock = clock,
    )

    val dailyRecommendationSettingsStore: DailyRecommendationSettingsStore =
        DailyRecommendationSettingsPreferences(context.applicationContext)

    val dailyRecommendationNotifier = DailyRecommendationNotifier(context.applicationContext)

    /**
     * Permission plus the dedicated channel: both must allow a post. Checking
     * only the runtime permission would still mark the day as delivered when the
     * user disabled the channel, and the notification would silently vanish.
     */
    val canPostDailyRecommendation: () -> Boolean = {
        hasSyncNotificationPermission() && !dailyRecommendationNotifier.isChannelBlocked()
    }

    /** The only bridge from a `Ready` run to the notification platform. */
    val dailyRecommendationDelivery = DailyRecommendationDelivery(
        article = articleRepository::getById,
        markDelivered = recommendationRepository::markDelivered,
        clearDelivery = recommendationRepository::clearDelivery,
        poster = dailyRecommendationNotifier,
        titleForNow = {
            val hour = Instant.ofEpochMilli(clock())
                .atZone(ZoneId.systemDefault())
                .hour
            context.getString(
                when (DailyGreeting.forHour(hour)) {
                    DailyGreeting.MORNING -> R.string.daily_recommendation_title_morning
                    DailyGreeting.AFTERNOON -> R.string.daily_recommendation_title_afternoon
                    DailyGreeting.EVENING -> R.string.daily_recommendation_title_evening
                },
            )
        },
        isEnabled = dailyRecommendationSettingsStore::isEnabled,
        canPostNotifications = canPostDailyRecommendation,
    )

    /** One independent work item per schedule occurrence; WorkManager persists it. */
    val dailyRecommendationScheduler = WorkManagerDailyRecommendationScheduler(
        workManager = { WorkManager.getInstance(context.applicationContext) },
        settings = dailyRecommendationSettingsStore,
        clock = clock,
        zoneId = ZoneId.systemDefault(),
    )

    /** Built on first use; the media service is not started at app launch. */
    val playbackController = PlaybackController(context.applicationContext)

    private companion object {
        const val DATABASE_NAME = "feedbil.db"
    }
}
