package eu.kanade.tachiyomi.ui.more

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.more.settings.screen.account.ProfileTransferScreen
import eu.kanade.presentation.theme.CinematicTokens as Noir
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.profile.LocalProfilePreferences
import eu.kanade.tachiyomi.data.reading.ReadingStore
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.ui.home.HomeScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.tastefusion.model.ExplicitPreferencePolarity
import tachiyomi.domain.tastefusion.service.TasteScope
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

const val GETTING_STARTED_URL = "https://aniyomi.org/docs/guides/getting-started"

internal fun prepareIntroduction(store: PreferenceStore, originalProfile: Boolean) {
    val state = store.getInt(Preference.appStateKey("onboarding_state"), 0)
    val complete = store.getBoolean(Preference.appStateKey("onboarding_complete"), false)
    if (complete.get() || state.get() != 0) return
    val existing = store.getInt(Preference.appStateKey("last_version_code"), 0).get() > 0
    if (!existing) {
        val recording = YtiePreferences(store).enabled()
        if (!recording.isSet()) recording.set(false)
    }
    if (existing || !originalProfile) {
        complete.set(true)
        state.set(3)
        store.getBoolean(Preference.appStateKey("account_invitation_seen"), false).set(true)
    } else {
        state.set(1)
    }
}

private val interests = mapOf(
    "genre.action" to R.string.intro_action,
    "genre.adventure" to R.string.intro_adventure,
    "genre.comedy" to R.string.intro_comedy,
    "genre.fantasy" to R.string.intro_fantasy,
)

internal suspend fun saveInterests(selected: Set<String>, reading: ReadingStore) {
    val existing = reading.choices()[TasteScope.MANGA].orEmpty()
    for (id in selected.intersect(interests.keys) - existing.keys) {
        reading.choose(TasteScope.MANGA, id, ExplicitPreferencePolarity.PREFERRED.name)
    }
}

class YakusokuOnboardingScreen(private val help: Boolean = false) : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val store = remember { Injekt.get<PreferenceStore>() }
        val prefs = remember { YtiePreferences(store) }
        val profilePrefs = remember { runCatching { Injekt.get<LocalProfilePreferences>() }.getOrNull() ?: LocalProfilePreferences(store) }
        val step = remember { store.getInt(Preference.appStateKey("intro_page"), 0) }
        val draft = remember { store.getStringSet(Preference.appStateKey("intro_interests"), emptySet()) }
        val scope = rememberCoroutineScope()
        var page by remember { mutableIntStateOf(if (help) 0 else step.get().coerceIn(0, 3)) }
        var selected by remember { mutableStateOf(draft.get()) }
        var profileNameDraft by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var failed by remember { mutableStateOf(false) }
        var privacy by remember { mutableStateOf(false) }
        fun move(next: Int) {
            page = next
            failed = false
            if (!help) step.set(next)
        }
        fun finish(openImport: Boolean, saveName: Boolean = true) {
            if (busy) return
            busy = true
            scope.launch {
                try {
                    if (selected.isNotEmpty()) saveInterests(selected, Injekt.get())
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    failed = true
                    busy = false
                    return@launch
                }
                if (saveName && profileNameDraft.isNotBlank()) {
                    profilePrefs.setProfileName(profileNameDraft)
                }
                val base = Injekt.get<eu.kanade.domain.base.BasePreferences>()
                base.accountInvitationSeen().set(true)
                base.shownOnboardingFlow().set(true)
                base.onboardingState().set(2)
                draft.delete()
                step.delete()
                if (navigator.canPop) navigator.popUntilRoot() else navigator.replaceAll(HomeScreen)
                if (openImport) navigator.push(ProfileTransferScreen(autoStartImport = true))
            }
        }
        BackHandler(page > 0 || busy) { if (!busy) move(page - 1) }
        val titles = listOf(R.string.intro_welcome, R.string.intro_yours, R.string.intro_privacy, R.string.intro_account)
        val bodies = listOf(R.string.intro_summary, R.string.intro_taste, R.string.intro_activity, R.string.intro_local)
        key(page) {
            Box(Modifier.fillMaxSize().background(Noir.Canvas).safeDrawingPadding(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(stringResource(R.string.intro_progress, page + 1), color = Noir.AccentGoldText, style = Noir.BodySmallStyle)
                    Text(stringResource(titles[page]), Modifier.semantics { heading() }, color = Noir.TextPrimary, style = Noir.ScreenHeadingStyle)
                    Text(stringResource(bodies[page]), color = Noir.TextSecondary, style = Noir.BodyLargeStyle)
                    if (!help && page == 1) {
                        interests.forEach { (id, label) ->
                            Choice(label, id in selected) {
                                selected = if (it) selected + id else selected - id
                                draft.set(selected)
                            }
                        }
                    }
                    if (page == 2) {
                        if (!help) {
                            val anime = remember { prefs.enabled() }
                            val manga = remember { prefs.reading() }
                            val watching by remember { anime.changes() }.collectAsState(anime.get())
                            val reading by remember { manga.changes() }.collectAsState(manga.get())
                            Choice(R.string.intro_watch, watching, anime::set)
                            Choice(R.string.intro_read, reading) { Injekt.get<ReadingStore>().setRecording(it) }
                        }
                        TextButton(onClick = { privacy = true }) { Text(stringResource(R.string.intro_more)) }
                    }
                    if (!help && page == 3) {
                        OutlinedTextField(
                            value = profileNameDraft,
                            onValueChange = {
                                if (it.length <= LocalProfilePreferences.MAX_PROFILE_NAME_LENGTH) {
                                    profileNameDraft = it
                                }
                            },
                            singleLine = true,
                            label = { Text(stringResource(R.string.intro_profile_name_label)) },
                            placeholder = { Text(LocalProfilePreferences.DEFAULT_PROFILE_NAME) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (failed) Text(stringResource(R.string.intro_failed), color = Noir.TextPrimary)
                    if (page < 3 || help) {
                        Button(onClick = { if (page == 3) navigator.pop() else move(page + 1) }) {
                            Text(stringResource(when (page) {
                                0 -> R.string.intro_start
                                3 -> R.string.intro_close
                                else -> R.string.intro_next
                            }))
                        }
                        if (!help && page == 1) TextButton(onClick = {
                            selected = emptySet()
                            draft.delete()
                            move(2)
                        }) { Text(stringResource(R.string.intro_skip)) }
                    } else {
                        Button(onClick = { finish(openImport = false, saveName = true) }, enabled = !busy) {
                            Text(stringResource(R.string.intro_guest))
                        }
                        OutlinedButton(onClick = { finish(openImport = true, saveName = false) }, enabled = !busy) {
                            Text(stringResource(R.string.intro_login))
                        }
                        TextButton(onClick = { finish(openImport = false, saveName = false) }, enabled = !busy) {
                            Text(stringResource(R.string.intro_profile_skip))
                        }
                        if (busy) LinearProgressIndicator()
                    }
                    if (page > 0) TextButton(onClick = { move(page - 1) }, enabled = !busy) { Text(stringResource(R.string.intro_back)) }
                }
            }
        }
        if (privacy) PrivacySummary { privacy = false }
    }
}

@Composable
private fun Choice(label: Int, checked: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Checkbox, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = null)
        Text(stringResource(label), Modifier.padding(start = 12.dp), color = Noir.TextPrimary, style = Noir.BodyLargeStyle)
    }
}

@Composable
fun PrivacySummary(close: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.intro_more)) },
        text = { Text(stringResource(R.string.intro_data), Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.intro_close)) } },
    )
}
