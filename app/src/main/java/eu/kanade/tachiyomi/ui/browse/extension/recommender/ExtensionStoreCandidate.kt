/*
 * Copyright 2026 Yakusoku Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.tachiyomi.ui.browse.extension.recommender

import androidx.compose.runtime.Immutable
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension

enum class CandidateMediaType {
    ANIME,
    MANGA,
}

@Immutable
data class CandidateSource(
    val id: Long,
    val name: String,
    val lang: String,
    val baseUrl: String,
)

@Immutable
data class ExtensionStoreCandidate(
    val mediaType: CandidateMediaType,
    val pkgName: String,
    val name: String,
    val lang: String,
    val versionCode: Long,
    val versionName: String,
    val libVersion: Double,
    val isNsfw: Boolean,
    val isTorrent: Boolean = false,
    val iconUrl: String,
    val sources: List<CandidateSource>,
    val storeId: String,
)

enum class ProbeStatus {
    LIVE,
    BLOCKED_OR_CHALLENGED,
    UNREACHABLE,
    SKIPPED,
}

@Immutable
data class RecommendedExtension(
    val candidate: ExtensionStoreCandidate,
    val overallScore: Float,
    val contentScore: Float,
    val stabilityScore: Float,
    val qualityScore: Float = 0f,
    val probeStatus: ProbeStatus,
    val latencyMs: Long?,
    val reasons: List<String>,
)

fun AnimeExtension.Available.toCandidate(): ExtensionStoreCandidate = ExtensionStoreCandidate(
    mediaType = CandidateMediaType.ANIME,
    pkgName = pkgName,
    name = name,
    lang = lang,
    versionCode = versionCode,
    versionName = versionName,
    libVersion = libVersion,
    isNsfw = isNsfw,
    isTorrent = isTorrent,
    iconUrl = iconUrl,
    sources = sources.map { source ->
        CandidateSource(
            id = source.id,
            name = source.name,
            lang = source.lang,
            baseUrl = source.baseUrl,
        )
    },
    storeId = store.indexUrl,
)

fun MangaExtension.Available.toCandidate(): ExtensionStoreCandidate = ExtensionStoreCandidate(
    mediaType = CandidateMediaType.MANGA,
    pkgName = pkgName,
    name = name,
    lang = lang,
    versionCode = versionCode,
    versionName = versionName,
    libVersion = libVersion,
    isNsfw = isNsfw,
    isTorrent = false,
    iconUrl = iconUrl,
    sources = sources.map { source ->
        CandidateSource(
            id = source.id,
            name = source.name,
            lang = source.lang,
            baseUrl = source.baseUrl,
        )
    },
    storeId = repoUrl,
)
