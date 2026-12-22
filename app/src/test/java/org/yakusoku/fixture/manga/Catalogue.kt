package org.yakusoku.fixture.manga

import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import eu.kanade.tachiyomi.source.online.HttpSource
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.ByteString.Companion.decodeBase64

/** Test APK only. Terminate every request locally, including image requests. */
open class Catalogue : HttpSource() {
    override val id = 77992001503001L
    override val name = "Controlled catalogue"
    override val lang = "en"
    override val supportsLatest = true
    override val baseUrl = "https://fixture.invalid"
    override fun headersBuilder() = Headers.Builder()
    override val client = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        val bytes = if (request.url.encodedPath.endsWith(".png")) {
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
                .decodeBase64()!!.toByteArray()
        } else {
            request.url.encodedPath.toByteArray()
        }
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200)
            .message("OK").body(bytes.toResponseBody()).build()
    }.build()

    override fun getFilterList() = FilterList(object : Filter.CheckBox("Second volume only") {})
    private fun request(path: String) = Request.Builder().url(baseUrl + path).build()
    override fun popularMangaRequest(page: Int) = request("/$page")
    override fun latestUpdatesRequest(page: Int) = request("/${3 - page}")
    override fun searchMangaRequest(page: Int, query: String, filters: FilterList): Request {
        val selected = filters.firstOrNull()?.state == true
        return request(
            when {
                !("Orbit".contains(query, true)) -> "/0"
                selected -> "/2"
                else -> "/$page"
            },
        )
    }
    private fun work(path: String) = SManga.create().apply {
        url = path
        title = "Orbit $path"
        author = "Fixture"
        description = "An original test volume."
        genre = "Science fiction"
    }
    override fun popularMangaParse(response: Response): MangasPage {
        val path = response.body.string()
        return MangasPage(if (path in listOf("/1", "/2")) listOf(work(path)) else emptyList(), path == "/1")
    }
    override fun latestUpdatesParse(response: Response) = popularMangaParse(response).copy(hasNextPage = false)
    override fun searchMangaParse(response: Response) = popularMangaParse(response)
    override fun mangaDetailsParse(response: Response) = work(response.body.string())
    override fun chapterListParse(response: Response) = listOf(chapterPageParse(response))
    override fun chapterPageParse(response: Response) = SChapter.create().apply {
        url = response.body.string() + "/chapter"
        name = "Chapter 1"
        chapter_number = 1f
        scanlator = "Fixture"
    }
    override fun pageListParse(response: Response): List<Page> {
        val path = response.body.string()
        return List(6) { Page(it, imageUrl = "$baseUrl$path/$it.png") }
    }
    override fun imageUrlParse(response: Response) = baseUrl + response.body.string()
}

/** Exercise the combined update and require the reader to round-trip the provider's memo. */
class MemoCatalogue : Catalogue() {
    override suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        val details = if (fetchDetails) getMangaDetails(manga) else manga
        val pages = if (fetchChapters) getChapterList(manga) else chapters
        pages.forEach { chapter ->
            chapter.memo = kotlinx.serialization.json.buildJsonObject {
                put("fixture", kotlinx.serialization.json.JsonPrimitive("v16"))
            }
        }
        return SMangaUpdate(details, pages)
    }

    override suspend fun getPageList(chapter: SChapter): List<Page> {
        check(chapter.memo["fixture"] == kotlinx.serialization.json.JsonPrimitive("v16"))
        return List(6) { Page("", "$baseUrl${chapter.url}/$it.png") }
    }
}
