package eu.kanade.tachiyomi.ui.base.activity

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import eu.kanade.tachiyomi.ui.base.delegate.SecureActivityDelegate
import eu.kanade.tachiyomi.ui.base.delegate.SecureActivityDelegateImpl
import eu.kanade.tachiyomi.ui.base.delegate.ThemingDelegate
import eu.kanade.tachiyomi.ui.base.delegate.ThemingDelegateImpl
import eu.kanade.tachiyomi.util.system.prepareTabletUiContext
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

open class BaseActivity :
    AppCompatActivity(),
    SecureActivityDelegate by SecureActivityDelegateImpl(),
    ThemingDelegate by ThemingDelegateImpl() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.prepareTabletUiContext())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applyAppTheme(this)
        super.onCreate(savedInstanceState)
    }

    protected fun redirectIfProfileLocked(): Boolean {
        val store = Injekt.get<eu.kanade.tachiyomi.data.profile.LocalProfileStore>()
        val state = Injekt.get<eu.kanade.domain.auth.service.AuthManager>().state.value
        val preferences = Injekt.get<eu.kanade.domain.auth.service.AuthPreferences>()
        if (eu.kanade.tachiyomi.data.profile.canShowLocalProfile(store, state, preferences)) return false
        startActivity(Intent(this, eu.kanade.tachiyomi.ui.main.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
        return true
    }
}
