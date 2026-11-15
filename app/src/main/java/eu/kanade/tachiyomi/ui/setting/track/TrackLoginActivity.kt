package eu.kanade.tachiyomi.ui.setting.track

import android.net.Uri
import androidx.lifecycle.lifecycleScope
import tachiyomi.core.common.util.lang.launchIO

class TrackLoginActivity : BaseOAuthLoginActivity() {

    override fun handleResult(data: Uri?) {
        if (data == null || data.scheme != "aniyomi" || !TrackerLoginSession.consume(this, data)) {
            finish()
            return
        }
        when (data.host) {
            "anilist-auth" -> handleAnilist(data)
            "bangumi-auth" -> handleBangumi(data)
            "myanimelist-auth" -> handleMyAnimeList(data)
            "shikimori-auth" -> handleShikimori(data)
            "simkl-auth" -> handleSimkl(data)
        }
    }

    private fun handleAnilist(data: Uri) {
        val token = Uri.parse("https://callback.invalid/?${data.fragment.orEmpty()}").getQueryParameter("access_token")
        if (!token.isNullOrBlank() && !trackerManager.aniList.isLoggedIn) {
            lifecycleScope.launchIO {
                trackerManager.aniList.login(token)
                returnToSettings()
            }
        } else {
            returnToSettings()
        }
    }

    private fun handleBangumi(data: Uri) {
        val code = data.getQueryParameter("code")
        if (!code.isNullOrBlank() && !trackerManager.bangumi.isLoggedIn) {
            lifecycleScope.launchIO {
                trackerManager.bangumi.login(code)
                returnToSettings()
            }
        } else {
            returnToSettings()
        }
    }

    private fun handleMyAnimeList(data: Uri) {
        val code = data.getQueryParameter("code")
        if (!code.isNullOrBlank() && !trackerManager.myAnimeList.isLoggedIn) {
            lifecycleScope.launchIO {
                trackerManager.myAnimeList.login(code)
                returnToSettings()
            }
        } else {
            returnToSettings()
        }
    }

    private fun handleShikimori(data: Uri) {
        val code = data.getQueryParameter("code")
        if (!code.isNullOrBlank() && !trackerManager.shikimori.isLoggedIn) {
            lifecycleScope.launchIO {
                trackerManager.shikimori.login(code)
                returnToSettings()
            }
        } else {
            returnToSettings()
        }
    }

    private fun handleSimkl(data: Uri?) {
        val code = data?.getQueryParameter("code")
        if (!code.isNullOrBlank() && !trackerManager.simkl.isLoggedIn) {
            lifecycleScope.launchIO {
                trackerManager.simkl.login(code)
                returnToSettings()
            }
        } else {
            returnToSettings()
        }
    }
}
