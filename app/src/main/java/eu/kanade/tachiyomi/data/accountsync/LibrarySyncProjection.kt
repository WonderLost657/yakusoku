package eu.kanade.tachiyomi.data.accountsync

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import tachiyomi.mi.data.AnimeDatabase
import java.util.Date
import java.util.UUID

internal class LibrarySyncProjection {
    fun capture(db: AnimeDatabase, category: SyncCategory, stage: (SyncRecord) -> Unit) = with(db) {
        when (category) {
            SyncCategory.LIBRARY -> {
                captureLibrary(stage)
                captureCategories(stage)
                captureMemberships(stage)
            }
            SyncCategory.PROGRESS -> captureProgress(stage)
            SyncCategory.HISTORY -> captureHistory(stage)
            else -> Unit
        }
    }

    fun apply(db: AnimeDatabase, change: SyncChange): Boolean = with(db) {
        when (change.entity) {
            SyncEntity.LIBRARY_ENTRY.wire -> applyEntry(change)
            SyncEntity.CATEGORY.wire -> applyCategory(change)
            SyncEntity.MEMBERSHIP.wire -> applyMembership(change)
            SyncEntity.PROGRESS.wire -> applyProgress(change)
            SyncEntity.HISTORY.wire -> applyHistory(change)
            else -> false
        }
    }

    fun erase(db: AnimeDatabase, category: SyncCategory, scope: String) = with(db) {
        for (entity in SyncEntity.entries.filter { it.category == category }) {
            for (row in account_syncQueries.baselinesByEntity(entity.wire).executeAsList()) {
                if (row.fingerprint.isEmpty() || scope.isNotEmpty() && row.scope != scope) continue
                apply(this, SyncChange(entity.wire, row.entity_key, row.scope, 0, 0, 0, "delete"))
            }
        }
    }

    private fun AnimeDatabase.captureLibrary(stage: (SyncRecord) -> Unit) {
        val entity = SyncEntity.LIBRARY_ENTRY
        scan({ account_syncQueries.libraryPage(it, PAGE).executeAsList() }, { it._id }) { anime ->
            val key = sourceKey(anime.source, anime.url) ?: return@scan
            stage(SyncRecord(entity, key, key, buildJsonObject {
                put("title", anime.title.take(MAX_TITLE))
                put("status", anime.status)
                put("addedAt", anime.date_added)
            }))
        }
        for (row in account_syncQueries.baselinesByEntity(entity.wire).executeAsList()) {
            if (row.fingerprint.isEmpty()) continue
            val ref = readSourceKey(row.entity_key) ?: continue
            val matches = account_syncQueries.libraryIdentity(ref.first, ref.second).executeAsList()
            if (matches.none { it.favorite }) stage(SyncRecord(entity, row.entity_key, row.scope, intent = "delete"))
        }
    }

    private fun AnimeDatabase.captureCategories(stage: (SyncRecord) -> Unit) {
        val entity = SyncEntity.CATEGORY
        for (category in categoriesQueries.getCategories().executeAsList()) {
            if (category.id <= 0) continue
            val key = account_syncQueries.categoryKey(category.id).executeAsOneOrNull()
                ?: UUID.randomUUID().toString().also { account_syncQueries.saveCategoryKey(category.id, it) }
            stage(SyncRecord(entity, key, payload = buildJsonObject {
                put("name", category.name.take(MAX_TITLE))
                put("order", category.order)
                put("flags", category.flags)
                put("hidden", category.hidden)
            }))
        }
        for (row in account_syncQueries.baselinesByEntity(entity.wire).executeAsList()) {
            if (row.fingerprint.isNotEmpty() && account_syncQueries.categoryId(row.entity_key).executeAsOneOrNull() == null) {
                stage(SyncRecord(entity, row.entity_key, intent = "delete"))
            }
        }
    }

    private fun AnimeDatabase.captureMemberships(stage: (SyncRecord) -> Unit) {
        val entity = SyncEntity.MEMBERSHIP
        val observed = mutableSetOf<String>()
        scan({ account_syncQueries.membershipPage(it, PAGE).executeAsList() }, { it._id }) { membership ->
            val entry = sourceKey(membership.source, membership.url) ?: return@scan
            val category = account_syncQueries.categoryKey(membership.category_id).executeAsOneOrNull() ?: return@scan
            val key = compositeKey(category, entry)
            if (observed.add(key)) stage(SyncRecord(entity, key, entry, buildJsonObject { }))
        }
        for (row in account_syncQueries.baselinesByEntity(entity.wire).executeAsList()) {
            if (row.fingerprint.isNotEmpty() && row.entity_key !in observed) {
                stage(SyncRecord(entity, row.entity_key, row.scope, intent = "delete"))
            }
        }
    }

    private fun AnimeDatabase.captureProgress(stage: (SyncRecord) -> Unit) {
        val entity = SyncEntity.PROGRESS
        scan({ account_syncQueries.progressPage(it, PAGE).executeAsList() }, { it._id }) { episode ->
            val anime = sourceKey(episode.source, episode.anime_url) ?: return@scan
            val episodeUrl = safeLocator(episode.episode_url) ?: return@scan
            val key = compositeKey(anime, episodeUrl)
            val remote = account_syncQueries.record(entity.wire, key).executeAsOneOrNull()?.change_json
                ?.let { Json.decodeFromString<SyncChange>(it) }?.payload
            val intent = when {
                episode.seen && remote?.get("seen")?.jsonPrimitive?.booleanOrNull != true -> "complete"
                !episode.seen && remote?.get("seen")?.jsonPrimitive?.booleanOrNull == true -> "reset"
                else -> "checkpoint"
            }
            stage(SyncRecord(entity, key, anime, buildJsonObject {
                put("name", episode.name.take(MAX_TITLE))
                put("number", episode.episode_number)
                put("sourceOrder", episode.source_order)
                put("seen", episode.seen)
                put("positionMs", episode.last_second_seen)
                put("durationMs", episode.total_seconds)
            }, intent))
        }
        for (row in account_syncQueries.baselinesByEntity(entity.wire).executeAsList()) {
            if (row.fingerprint.isEmpty()) continue
            val keys = splitComposite(row.entity_key) ?: continue
            val id = animeId(keys.first) ?: continue
            val episode = episodesQueries.getEpisodeByUrlAndAnimeId(keys.second, id).executeAsOneOrNull() ?: continue
            if (!episode.seen && episode.last_second_seen == 0L) {
                stage(SyncRecord(entity, row.entity_key, row.scope, buildJsonObject {
                    put("name", episode.name.take(MAX_TITLE))
                    put("number", episode.episode_number)
                    put("sourceOrder", episode.source_order)
                    put("seen", false)
                    put("positionMs", 0)
                    put("durationMs", episode.total_seconds)
                }, "reset"))
            }
        }
    }

    private fun AnimeDatabase.captureHistory(stage: (SyncRecord) -> Unit) {
        val entity = SyncEntity.HISTORY
        val observed = mutableSetOf<String>()
        scan({ account_syncQueries.historyPage(it, PAGE).executeAsList() }, { it._id }) { row ->
            val anime = sourceKey(row.source, row.anime_url) ?: return@scan
            val episode = safeLocator(row.episode_url) ?: return@scan
            val timestamp = row.last_seen?.time ?: return@scan
            val key = compositeKey(anime, episode)
            if (observed.add(key)) stage(SyncRecord(entity, key, anime, buildJsonObject { put("lastSeen", timestamp) }))
        }
        for (row in account_syncQueries.baselinesByEntity(entity.wire).executeAsList()) {
            if (row.fingerprint.isNotEmpty() && row.entity_key !in observed) {
                stage(SyncRecord(entity, row.entity_key, row.scope, intent = "delete"))
            }
        }
    }

    private fun AnimeDatabase.applyEntry(change: SyncChange): Boolean {
        val ref = readSourceKey(change.key) ?: return false
        val matches = account_syncQueries.libraryIdentity(ref.first, ref.second).executeAsList()
        if (matches.size > 1) return false
        val id = matches.singleOrNull()?._id
        val payload = change.payload
        if (payload == null) {
            if (id != null) account_syncQueries.setFavourite(false, id)
            return true
        }
        val title = payload["title"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it.length <= MAX_TITLE } ?: return false
        val status = payload["status"]?.jsonPrimitive?.longOrNull ?: return false
        val dateAdded = payload["addedAt"]?.jsonPrimitive?.longOrNull?.takeIf { it >= 0 } ?: return false
        if (id == null) account_syncQueries.restoreLibraryStub(ref.first, ref.second, title, status, dateAdded)
        else account_syncQueries.updateLibraryEntry(status, id)
        return true
    }

    private fun AnimeDatabase.applyCategory(change: SyncChange): Boolean {
        if (runCatching { UUID.fromString(change.key).toString() }.getOrNull() != change.key) return false
        val categoryId = account_syncQueries.categoryId(change.key).executeAsOneOrNull()
        val payload = change.payload
        if (payload == null) {
            if (categoryId != null) categoriesQueries.delete(categoryId)
            return true
        }
        val name = payload["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it.length <= MAX_TITLE } ?: return false
        val order = payload["order"]?.jsonPrimitive?.longOrNull ?: return false
        val flags = payload["flags"]?.jsonPrimitive?.longOrNull ?: return false
        val hidden = payload["hidden"]?.jsonPrimitive?.longOrNull?.takeIf { it in 0..1 } ?: return false
        val id = categoryId ?: run {
            categoriesQueries.insert(name, order, flags)
            categoriesQueries.selectLastInsertedRowId().executeAsOne().also { account_syncQueries.saveCategoryKey(it, change.key) }
        }
        categoriesQueries.update(name, order, flags, hidden, id)
        return true
    }

    private fun AnimeDatabase.applyMembership(change: SyncChange): Boolean {
        val keys = splitComposite(change.key) ?: return false
        val category = account_syncQueries.categoryId(keys.first).executeAsOneOrNull()
        val anime = animeId(keys.second, requireFavourite = true)
        if (change.payload == null) {
            if (anime != null && category != null) account_syncQueries.deleteMembership(anime, category)
            return true
        }
        if (anime == null || category == null) return false
        account_syncQueries.addMembership(anime, category)
        return true
    }

    private fun AnimeDatabase.applyProgress(change: SyncChange): Boolean {
        val keys = splitComposite(change.key) ?: return false
        val anime = animeId(keys.first) ?: return change.payload == null
        val url = safeLocator(keys.second) ?: return false
        val episode = episodesQueries.getEpisodeByUrlAndAnimeId(url, anime).executeAsOneOrNull()
        val payload = change.payload
        if (payload == null) {
            if (episode != null) account_syncQueries.updateEpisodeProgress(false, 0, episode.total_seconds, episode._id)
            return true
        }
        val seen = payload["seen"]?.jsonPrimitive?.booleanOrNull ?: return false
        val position = payload["positionMs"]?.jsonPrimitive?.longOrNull?.takeIf { it >= 0 } ?: return false
        val duration = payload["durationMs"]?.jsonPrimitive?.longOrNull?.takeIf { it >= 0 } ?: return false
        if (episode != null) {
            account_syncQueries.updateEpisodeProgress(seen, position, duration, episode._id)
        } else {
            val name = payload["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it.length <= MAX_TITLE } ?: return false
            val number = payload["number"]?.jsonPrimitive?.doubleOrNull?.takeIf(Double::isFinite) ?: return false
            val order = payload["sourceOrder"]?.jsonPrimitive?.longOrNull ?: return false
            account_syncQueries.restoreEpisodeStub(anime, url, name, seen, position, duration, number, order)
        }
        return true
    }

    private fun AnimeDatabase.applyHistory(change: SyncChange): Boolean {
        val keys = splitComposite(change.key) ?: return false
        val anime = animeId(keys.first) ?: return change.payload == null
        val url = safeLocator(keys.second) ?: return false
        val episode = episodesQueries.getEpisodeByUrlAndAnimeId(url, anime).executeAsOneOrNull()
            ?: return change.payload == null
        val payload = change.payload
        if (payload == null) {
            account_syncQueries.deleteLegacyHistory(episode._id)
        } else {
            val timestamp = payload["lastSeen"]?.jsonPrimitive?.longOrNull?.takeIf { it > 0 } ?: return false
            animehistoryQueries.upsert(episode._id, Date(timestamp))
        }
        return true
    }

    private fun AnimeDatabase.animeId(key: String, requireFavourite: Boolean = false): Long? {
        val ref = readSourceKey(key) ?: return null
        return account_syncQueries.libraryIdentity(ref.first, ref.second).executeAsList().singleOrNull()
            ?.takeIf { !requireFavourite || it.favorite }?._id
    }

    private inline fun <T> scan(page: (Long) -> List<T>, id: (T) -> Long, action: (T) -> Unit) {
        var last = 0L
        do {
            val rows = page(last)
            rows.forEach(action)
            last = rows.lastOrNull()?.let(id) ?: return
        } while (rows.size == PAGE.toInt())
    }

    private fun sourceKey(id: Long, url: String): String? = if (id == 0L) null else safeLocator(url)?.let { "$id:$it" }

    private fun readSourceKey(key: String): Pair<Long, String>? {
        val id = key.substringBefore(':').toLongOrNull()?.takeIf { it != 0L } ?: return null
        val url = safeLocator(key.substringAfter(':', "")) ?: return null
        return id to url
    }

    private fun safeLocator(value: String): String? {
        if (value.isBlank() || value.length > MAX_LOCATOR || value.any { it.isISOControl() || it == '?' || it == '#' || it == '\\' }) return null
        if (value.startsWith("//") || value.startsWith('/') && value.startsWith("/storage/")) return null
        if ("://" in value) {
            val url = value.toHttpUrlOrNull() ?: return null
            if (url.username.isNotEmpty() || url.password.isNotEmpty()) return null
        }
        return value
    }

    private fun compositeKey(first: String, second: String): String = Json.encodeToString(listOf(first, second))

    private fun splitComposite(key: String): Pair<String, String>? =
        runCatching { Json.decodeFromString<List<String>>(key) }.getOrNull()?.takeIf { it.size == 2 }?.let { it[0] to it[1] }

    companion object {
        private const val PAGE = 200L
        private const val MAX_LOCATOR = 240
        private const val MAX_TITLE = 300
    }
}
