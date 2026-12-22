package eu.kanade.tachiyomi.data.updater

import android.content.Context
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.util.system.isPreviewBuildType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.release.interactor.GetApplicationRelease
import tachiyomi.domain.release.model.Release
import uy.kohesive.injekt.injectLazy

class AppUpdateChecker {

    private val getApplicationRelease: GetApplicationRelease by injectLazy()

    suspend fun checkForUpdate(
        context: Context,
        forceCheck: Boolean = false,
        notify: Boolean = true,
    ): GetApplicationRelease.Result {
        return withIOContext {
            val result = getApplicationRelease.await(
                GetApplicationRelease.Arguments(
                    isPreviewBuildType,
                    BuildConfig.COMMIT_COUNT.toIntOrNull() ?: 0,
                    BuildConfig.VERSION_NAME,
                    GITHUB_REPO,
                    forceCheck,
                ),
            )

            when (result) {
                is GetApplicationRelease.Result.NewUpdate -> {
                    val skipped = !forceCheck && getApplicationRelease.isSkipped(result.release.version)
                    if (!skipped) {
                        _availableUpdate.value = result.release
                        if (notify) {
                            AppUpdateNotifier(context).promptUpdate(result.release)
                        }
                    }
                }
                is GetApplicationRelease.Result.NoReleases -> {
                    _availableUpdate.value = null
                }
                is GetApplicationRelease.Result.NoNewUpdate -> {
                    if (forceCheck) {
                        _availableUpdate.value = null
                    }
                }
                else -> {}
            }

            result
        }
    }

    fun skipVersion(version: String) {
        getApplicationRelease.skipVersion(version)
        if (_availableUpdate.value?.version == version) {
            _availableUpdate.value = null
        }
    }

    companion object {
        private val _availableUpdate = MutableStateFlow<Release?>(null)
        val availableUpdate: StateFlow<Release?> = _availableUpdate.asStateFlow()

        internal fun setAvailableUpdateForTest(release: Release?) {
            _availableUpdate.value = release
        }

        fun clearAvailableUpdate() {
            _availableUpdate.value = null
        }
    }
}

const val GITHUB_REPO = "bhaswatpritamk/yakusoku"
const val GITHUB_URL = "https://github.com/$GITHUB_REPO"
const val RELEASES_URL = "$GITHUB_URL/releases"

val RELEASE_TAG: String by lazy {
    if (isPreviewBuildType) {
        "r${BuildConfig.COMMIT_COUNT}"
    } else {
        "v${BuildConfig.VERSION_NAME}"
    }
}

val RELEASE_URL = "$RELEASES_URL/tag/$RELEASE_TAG"
