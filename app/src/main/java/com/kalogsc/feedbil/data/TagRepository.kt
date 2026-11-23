package com.kalogsc.feedbil.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.kalogsc.feedbil.data.local.FeedbilDatabase
import com.kalogsc.feedbil.data.local.entity.FeedTagEntity
import com.kalogsc.feedbil.data.local.entity.TagEntity
import com.kalogsc.feedbil.data.local.entity.toDomain
import com.kalogsc.feedbil.domain.TAG_COLOR_PALETTE
import com.kalogsc.feedbil.domain.TagInputValidator
import com.kalogsc.feedbil.domain.isValidTagColorHex
import com.kalogsc.feedbil.domain.model.Tag
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.random.Random

/**
 * Owns the global tag list and the tags attached to each feed. Repositories are
 * the only storage boundary the UI uses; colours are assigned here so screens
 * never have to decide them.
 *
 * [random] is injectable so colour assignment is deterministic in tests.
 */
class TagRepository(
    private val database: FeedbilDatabase,
    private val random: Random = Random.Default,
) {
    private val tagDao = database.tagDao()

    /** Every tag, in picker order. Re-emits when tags are created or removed. */
    fun observeAll(): Flow<List<Tag>> = tagDao.observeAll().map { tags ->
        tags.map { it.toDomain() }
    }

    suspend fun getAll(): List<Tag> = tagDao.getAll().map { it.toDomain() }

    /** Tags currently attached to one feed, in picker order. */
    suspend fun getByFeed(feedId: Long): List<Tag> = tagDao.getByFeed(feedId).map { it.toDomain() }

    /**
     * Returns the existing tag when the trimmed name matches (ignoring case),
     * otherwise stores a new one with a colour picked from the unused part of
     * the palette. A concurrent create that loses the name race re-reads the
     * winner instead of showing an error.
     */
    suspend fun create(rawName: String): Tag = database.withTransaction {
        check(TagInputValidator.nameError(rawName) == null) { "Invalid tag name" }
        val name = rawName.trim()
        tagDao.findByName(name)?.let { return@withTransaction it.toDomain() }

        val usedColors = tagDao.getAll().map { it.color }.toSet()
        val unused = TAG_COLOR_PALETTE.filter { it !in usedColors }
        val candidates = unused.ifEmpty { TAG_COLOR_PALETTE }
        val color = candidates[random.nextInt(candidates.size)]

        val id = tagDao.insert(TagEntity(name = name, color = color))
        if (id != -1L) {
            Tag(id = id, name = name, colorHex = color)
        } else {
            tagDao.findByName(name)!!.toDomain()
        }
    }

    /** Replaces a feed's whole tag selection in one transaction. */
    suspend fun setFeedTags(feedId: Long, tagIds: Set<Long>) {
        database.withTransaction {
            tagDao.deleteFeedTags(feedId)
            val existingIds = tagDao.getAll().map { it.id }.toSet()
            val links = tagIds
                .filter { it in existingIds }
                .map { FeedTagEntity(feedId = feedId, tagId = it) }
            if (links.isNotEmpty()) tagDao.insertFeedTags(links)
        }
    }

    suspend fun getById(id: Long): Tag? = tagDao.findById(id)?.toDomain()

    /**
     * Saves a tag edit. Names are trimmed and checked against other tags before
     * the write so the UI gets a typed error instead of a SQLite exception.
     */
    suspend fun update(id: Long, rawName: String, colorHex: String): TagUpdateResult {
        if (TagInputValidator.nameError(rawName) != null) {
            return TagUpdateResult.Failure(TagUpdateError.INVALID_NAME)
        }
        if (!isValidTagColorHex(colorHex)) {
            return TagUpdateResult.Failure(TagUpdateError.INVALID_COLOR)
        }
        val name = rawName.trim()
        return try {
            database.withTransaction {
                if (tagDao.findById(id) == null) {
                    return@withTransaction TagUpdateResult.Failure(TagUpdateError.NOT_FOUND)
                }
                if (tagDao.countByNameExcept(name, id) > 0) {
                    return@withTransaction TagUpdateResult.Failure(TagUpdateError.DUPLICATE_NAME)
                }
                val changed = tagDao.update(id, name, colorHex)
                if (changed == 0) {
                    TagUpdateResult.Failure(TagUpdateError.NOT_FOUND)
                } else {
                    TagUpdateResult.Success(Tag(id = id, name = name, colorHex = colorHex))
                }
            }
        } catch (conflict: SQLiteConstraintException) {
            // A concurrent rename can still win the unique-name race.
            TagUpdateResult.Failure(TagUpdateError.DUPLICATE_NAME)
        }
    }

    /** Deleting a tag cascades to every feed assignment through the foreign key. */
    suspend fun delete(id: Long) = tagDao.deleteById(id)

    /** Feeds currently carrying this tag, for the attach picker. */
    suspend fun getFeedIds(tagId: Long): Set<Long> = tagDao.getFeedIdsForTag(tagId).toSet()

    /** Replaces only this tag's assignments; other tags on the feeds stay put. */
    suspend fun setTagFeeds(tagId: Long, feedIds: Set<Long>) {
        database.withTransaction {
            if (tagDao.findById(tagId) == null) return@withTransaction
            val existingFeedIds = database.feedDao().getAll().map { it.id }.toSet()
            tagDao.deleteTagFeeds(tagId)
            val links = feedIds
                .filter { it in existingFeedIds }
                .map { FeedTagEntity(feedId = it, tagId = tagId) }
            if (links.isNotEmpty()) tagDao.insertFeedTags(links)
        }
    }
}
