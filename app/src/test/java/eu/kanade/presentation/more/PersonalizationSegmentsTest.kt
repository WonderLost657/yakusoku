package eu.kanade.presentation.more

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import eu.kanade.domain.feedback.FeedbackRecord
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.feedback.Reaction
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.presentation.more.stats.components.StatsMediaSwitcher
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.ui.player.PreferredAudioLanguage
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.contentsense.model.TaxonomyFeature
import tachiyomi.domain.tastefusion.model.ExplicitPreferencePolarity
import tachiyomi.domain.tastefusion.model.ExplicitTastePreferences
import tachiyomi.domain.tastefusion.model.PreferenceStatus
import tachiyomi.domain.tastefusion.model.TasteFusionProfile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class PersonalizationSegmentsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun interestLabelsFollowExistingProfileStatuses() {
        assertEquals("Mild interest", statusLabel(PreferenceStatus.WEAK_POSITIVE))
        assertEquals("Strong interest", statusLabel(PreferenceStatus.STRONG_POSITIVE))
        assertEquals("Conflicted", statusLabel(PreferenceStatus.CONFLICTED))
    }

    @Test fun selectedChoiceIsAccessibleAndCanBeChanged() {
        var selected by mutableStateOf("Sub")
        compose.setContent {
            MaterialTheme {
                SegmentedChoice(listOf("Sub" to "Sub", "Dub" to "Dub"), selected) { selected = it }
            }
        }
        compose.onNodeWithText("Sub").assertIsSelected().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Dub").assertIsNotSelected().performClick().assertIsSelected()
        compose.onNodeWithText("Sub").assertIsNotSelected()
    }

    @Test fun explicitPolarityChipsMeetMinimumTargetsAndCanBeCleared() {
        val feature = TaxonomyFeature(
            id = "fantasy",
            displayName = "Fantasy",
            dimension = TaxonomyDimension.GENRE,
        )
        var polarity by mutableStateOf<ExplicitPreferencePolarity?>(null)
        compose.setContent {
            MaterialTheme {
                FeaturePreferenceRow(
                    feature = feature,
                    polarity = polarity,
                    onPolarity = { polarity = it },
                )
            }
        }
        compose.onNodeWithText("♥ Like").assertIsNotSelected().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(ExplicitPreferencePolarity.PREFERRED, polarity)
        compose.onNodeWithText("♥ Like ✓").assertIsSelected().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Clear explicit preference").assertHeightIsAtLeast(48.dp).performClick()
        assertNull(polarity)
    }

    @Test fun inferredEmptyStateUsesNeutralInsufficientEvidenceMessage() {
        compose.setContent {
            MaterialTheme {
                InferredEmptyState(onReset = {})
            }
        }
        compose.onNodeWithText("Not enough evidence yet").assertIsDisplayed()
        compose.onNodeWithText("There is not enough recorded activity", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Watch a few episodes", substring = true).assertDoesNotExist()
    }

    @Test fun mediaSwitcherSwitchesBetweenAnimeAndMangaWithMinimumTargets() {
        var selectedIsManga by mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                StatsMediaSwitcher(
                    selectedIsManga = selectedIsManga,
                    onSelect = { selectedIsManga = it },
                )
            }
        }
        compose.onNodeWithText("Anime").assertIsSelected().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Manga").assertIsNotSelected().assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(selectedIsManga)
        compose.onNodeWithText("Manga").assertIsSelected()
        compose.onNodeWithText("Anime").assertIsNotSelected()
    }

    @Test fun tasteOverviewCardShowsStatusBadgeCountsAndCapsTopGenresAtFive() {
        compose.setContent {
            MaterialTheme {
                TasteOverviewCard(
                    state = TasteOverviewState(
                        title = "Anime Taste",
                        isActive = true,
                        likedCount = 12,
                        dislikedCount = 3,
                        topGenres = persistentListOf("Action", "Drama", "Mystery", "Fantasy", "Sci-Fi", "Horror"),
                    ),
                )
            }
        }
        compose.onNodeWithText("Anime Taste").assertIsDisplayed()
        compose.onNodeWithText("Active").assertIsDisplayed()
        compose.onNodeWithText("12").assertIsDisplayed()
        compose.onNodeWithText("Liked").assertIsDisplayed()
        compose.onNodeWithText("3").assertIsDisplayed()
        compose.onNodeWithText("Disliked").assertIsDisplayed()
        compose.onNodeWithText("Action").assertIsDisplayed()
        compose.onNodeWithText("Sci-Fi").assertIsDisplayed()
        compose.onNodeWithText("Horror").assertDoesNotExist()
    }

    @Test fun tasteOverviewCardShowsCalmHintWhenEmptyAndOffBadgeWhenDisabled() {
        compose.setContent {
            MaterialTheme {
                TasteOverviewCard(
                    state = TasteOverviewState(
                        title = "Manga Taste",
                        isActive = false,
                    ),
                )
            }
        }
        compose.onNodeWithText("Manga Taste").assertIsDisplayed()
        compose.onNodeWithText("Off").assertIsDisplayed()
        compose.onNodeWithText(
            "Like or dislike titles as you browse to shape your recommendations.",
        ).assertIsDisplayed()
    }

    @Test fun diagnosticsCardStartsCollapsedAndExpandsOnClick() {
        var expanded by mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                DiagnosticsExpandableCard(
                    expanded = expanded,
                    onToggle = { expanded = !expanded },
                ) {
                    Text("Diagnostic payload")
                }
            }
        }
        compose.onNodeWithText("Details & Diagnostics").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Diagnostic payload").assertDoesNotExist()
        compose.onNodeWithText("Details & Diagnostics").performClick()
        assertTrue(expanded)
        compose.onNodeWithText("Diagnostic payload").assertIsDisplayed()
    }

    @Test fun controlsGroupCardShowsPrivacyNoteAndDisabledSwitch() {
        compose.setContent {
            MaterialTheme {
                ControlsGroupCard(privacyNote = "Stored on this device only") {
                    CardSwitchRow(
                        title = "Use anime taste for manga",
                        subtitle = "Turn on reading history to use your anime taste for manga.",
                        checked = false,
                        enabled = false,
                        onCheckedChange = {},
                    )
                }
            }
        }
        compose.onNodeWithText("Use anime taste for manga").assertIsNotEnabled().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Stored on this device only").assertIsDisplayed()
    }

    @Test fun deriveAnimeTasteSummaryScopesToAnimeTitlesAndAccountSyncState() {
        val animeLike = FeedbackTarget(animeKey = "anilist:1", anilistId = 1)
        val animeDislike = FeedbackTarget(animeKey = "anilist:2", anilistId = 2)
        val mangaLike = FeedbackTarget(animeKey = "manga:anilist:3", anilistId = 3)
        val episodeLike = FeedbackTarget(
            animeKey = "anilist:4",
            episodeKey = "provider:10:abc",
            anilistId = 4,
            providerId = 10L,
            catalogEntry = "/a/4",
            episodeEntry = "/a/4/e/1",
        )
        val records = listOf(
            FeedbackRecord(animeLike.key, animeLike, Reaction.LIKE, 1L, "d"),
            FeedbackRecord(animeDislike.key, animeDislike, Reaction.DISLIKE, 2L, "d"),
            FeedbackRecord(mangaLike.key, mangaLike, Reaction.LIKE, 3L, "d"),
            FeedbackRecord(episodeLike.key, episodeLike, Reaction.LIKE, 4L, "d"),
        )
        val profile = TasteFusionProfile(
            explicitPreferences = ExplicitTastePreferences(
                preferredFeatureIds = setOf("genre.action", "genre.drama"),
            ),
        )
        val guest = deriveAnimeTasteSummary(profile, records, feedbackAccount = "guest")
        assertEquals(1, guest.likedAnimeCount)
        assertEquals(1, guest.dislikedAnimeCount)
        assertFalse(guest.isSignedIn)
        assertTrue(guest.topFeatures.contains("Action"))

        val signedIn = deriveAnimeTasteSummary(profile, records, feedbackAccount = "user_123")
        assertTrue(signedIn.isSignedIn)
    }

    @Test fun animePersonalizationTabShowsSyncNoteCollapsedDiagnosticsAndScopedResetDialog() {
        val prefStore = InMemoryPreferenceStore()
        val ytiePrefs = YtiePreferences(prefStore)
        val recPrefs = RecommendationPreferences(prefStore)
        val feedbackRepo = FeedbackRepository(prefStore)
        feedbackRepo.selectAccount("user_42")

        compose.setContent {
            MaterialTheme {
                AnimePersonalizationTab(
                    onNavigate = {},
                    pipeline = null,
                    recommendationPreferences = recPrefs,
                    ytiePreferences = ytiePrefs,
                    feedbackRepository = feedbackRepo,
                )
            }
        }
        compose.onNodeWithText("Anime Taste").assertIsDisplayed()
        compose.onNodeWithText("Active").assertIsDisplayed()
        compose.onNodeWithText("Viewing observations").assertDoesNotExist()
        compose.onNode(
            hasScrollAction(),
        ).performScrollToNode(hasText("Stored locally on this device · Included in encrypted profile export"))
        compose.onNodeWithText(
            "Stored locally on this device · Included in encrypted profile export",
        ).assertIsDisplayed()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Details & Diagnostics"))
        compose.onNodeWithText("Details & Diagnostics").performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Viewing observations"))
        compose.onNodeWithText("Viewing observations").assertIsDisplayed()

        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Reset anime taste data"))
        compose.onNodeWithText("Reset anime taste data").performClick()
        compose.onNodeWithText("Reset anime taste data?").assertIsDisplayed()
        compose.onNodeWithText("Manga taste data", substring = true).assertIsDisplayed()
    }

    @Test fun preferredAudioLanguagePreferenceDefaultsAndPersists() {
        val store = InMemoryPreferenceStore()
        val prefs = PlayerPreferences(store)
        assertEquals(PreferredAudioLanguage.NO_PREFERENCE, prefs.preferredAudioLanguage().get())
        prefs.preferredAudioLanguage().set(PreferredAudioLanguage.SUB)
        assertEquals(PreferredAudioLanguage.SUB, prefs.preferredAudioLanguage().get())
        prefs.preferredAudioLanguage().set(PreferredAudioLanguage.DUB)
        assertEquals(PreferredAudioLanguage.DUB, prefs.preferredAudioLanguage().get())
        prefs.preferredAudioLanguage().set(PreferredAudioLanguage.NO_PREFERENCE)
        assertEquals(PreferredAudioLanguage.NO_PREFERENCE, prefs.preferredAudioLanguage().get())
    }

    @Test fun preferredAudioLanguageSelectorMeetsTouchTargetsAndSwitchesInAnimeTab() {
        val prefStore = InMemoryPreferenceStore()
        val ytiePrefs = YtiePreferences(prefStore)
        val recPrefs = RecommendationPreferences(prefStore)
        val playerPrefs = PlayerPreferences(prefStore)

        compose.setContent {
            MaterialTheme {
                AnimePersonalizationTab(
                    onNavigate = {},
                    pipeline = null,
                    recommendationPreferences = recPrefs,
                    ytiePreferences = ytiePrefs,
                    feedbackRepository = null,
                    playerPreferences = playerPrefs,
                )
            }
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("No preference"))
        compose.onNodeWithText("Preferred audio language").assertIsDisplayed()
        compose.onNodeWithText("Prioritizes matching streams when opening an anime episode").assertIsDisplayed()
        compose.onNodeWithText("No preference").assertIsSelected().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Sub").assertIsNotSelected().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(PreferredAudioLanguage.SUB, playerPrefs.preferredAudioLanguage().get())
        compose.onNodeWithText("Sub").assertIsSelected()
        compose.onNodeWithText("Dub").assertIsNotSelected().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(PreferredAudioLanguage.DUB, playerPrefs.preferredAudioLanguage().get())
        compose.onNodeWithText("Dub").assertIsSelected()
    }
}
