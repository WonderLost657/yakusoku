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

package eu.kanade.domain.recommendation.service

import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum
import tachiyomi.domain.tasterank.model.TasteRankEngineMode
import tachiyomi.domain.tasterank.model.UnknownLanguagePolicy

class RecommendationPreferences(
    private val preferenceStore: PreferenceStore,
) {
    /**
     * Stored IDs and normalized identities of anime dismissed by the user ("Not Interested").
     * Dismissed anime are excluded from local recommendation engine candidates.
     */
    fun dismissedAnimeIds(): Preference<Set<String>> = preferenceStore.getStringSet(
        "pref_recommendation_dismissed_ids",
        emptySet(),
    )

    fun showPersonalizedReasons(): Preference<Boolean> = preferenceStore.getBoolean(
        "pref_show_personalized_reasons",
        true,
    )

    fun tasteRankEngineMode(): Preference<TasteRankEngineMode> = preferenceStore.getEnum(
        "pref_tasterank_engine_mode",
        TasteRankEngineMode.TASTERANK_STATISTICAL,
    )

    fun unknownLanguagePolicy(): Preference<UnknownLanguagePolicy> = preferenceStore.getEnum(
        "pref_tasterank_unknown_language_policy",
        UnknownLanguagePolicy.ALLOW_UNKNOWN_EXCLUDE_CONFIRMED_MISMATCH,
    )

    /**
     * Exploration weight for TasteRank's MMR-style diversity reranking.
     * Higher values favour variety across the result set; the engine clamps it to [0.55, 0.95].
     */
    fun diversityLambda(): Preference<Float> = preferenceStore.getFloat(
        "pref_tasterank_diversity_lambda",
        DEFAULT_DIVERSITY_LAMBDA,
    )

    companion object {
        const val DEFAULT_DIVERSITY_LAMBDA: Float = 0.78f
        const val MIN_DIVERSITY_LAMBDA: Float = 0.55f
        const val MAX_DIVERSITY_LAMBDA: Float = 0.95f
    }

    /**
     * Dismisses an anime title from recommendations by its candidate ID and optional title.
     * Persists canonical ID variations and title identity to prevent reappearance across provider formats.
     */
    fun dismissAnime(animeId: String, title: String? = null) {
        val pref = dismissedAnimeIds()
        val current = pref.get()
        val toAdd = buildDismissalTokens(animeId, title)
        if (toAdd.isNotEmpty()) {
            pref.set(current + toAdd)
        }
    }

    /**
     * Undoes a dismissal or restores a previously dismissed anime.
     */
    fun restoreAnime(animeId: String, title: String? = null) {
        val pref = dismissedAnimeIds()
        val current = pref.get()
        val toRemove = buildDismissalTokens(animeId, title)
        if (toRemove.isNotEmpty()) {
            pref.set(current - toRemove)
        }
    }

    /**
     * Clears all dismissed anime IDs, restoring all recommendations.
     */
    fun clearDismissedAnime() {
        dismissedAnimeIds().set(emptySet())
    }

    private fun buildDismissalTokens(animeId: String, title: String?): Set<String> {
        val tokens = mutableSetOf<String>()
        val trimmedId = animeId.trim()
        if (trimmedId.isNotEmpty()) {
            tokens.add(trimmedId)
        }
        if (!title.isNullOrBlank()) {
            val normTitle = title.lowercase().replace(Regex("[^a-z0-9]"), "")
            if (normTitle.isNotEmpty()) {
                tokens.add("title:$normTitle")
            }
        }
        return tokens
    }
}
