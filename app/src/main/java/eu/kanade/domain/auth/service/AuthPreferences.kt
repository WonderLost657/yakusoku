package eu.kanade.domain.auth.service

import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.tachiyomi.BuildConfig
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

class AuthPreferences(
    private val preferenceStore: PreferenceStore,
) {
    fun isLoggedIn(): Preference<Boolean> = preferenceStore.getBoolean("auth_is_logged_in", false)

    fun isGuestMode(): Preference<Boolean> = preferenceStore.getBoolean("auth_is_guest_mode", false)

    fun userId(): Preference<String> = preferenceStore.getString("auth_user_id", "")

    fun username(): Preference<String> = preferenceStore.getString("auth_username", "")

    fun userEmail(): Preference<String> = preferenceStore.getString("auth_user_email", "")

    fun userAvatarUrl(): Preference<String> = preferenceStore.getString("auth_user_avatar_url", "")

    fun displayName() = preferenceStore.getString("auth_display_name", "")
    fun passwordAuth() = preferenceStore.getBoolean("auth_password_provider", false)

    fun userCreatedAt(): Preference<Long> = preferenceStore.getLong("auth_user_created_at", 0L)

    fun authApiHost(): Preference<String> = preferenceStore.getString("auth_api_host", DEFAULT_AUTH_HOST)

    fun currentUser(): AuthUser? {
        if (!isLoggedIn().get()) return null
        val id = userId().get()
        if (id.isBlank()) return null
        return AuthUser(
            id = id,
            username = username().get(),
            email = userEmail().get(),
            avatarUrl = userAvatarUrl().get().ifBlank { null },
            createdAt = userCreatedAt().get(),
            displayName = displayName().get().ifBlank { null },
            passwordAuth = passwordAuth().get(),
        )
    }

    fun saveUser(user: AuthUser) {
        displayName().set(user.displayName.orEmpty())
        passwordAuth().set(user.passwordAuth)
        userId().set(user.id)
        username().set(user.username)
        userEmail().set(user.email)
        userAvatarUrl().set(user.avatarUrl.orEmpty())
        userCreatedAt().set(user.createdAt)
        isLoggedIn().set(true)
    }

    fun clearUser() {
        displayName().delete()
        passwordAuth().delete()
        userId().delete()
        username().delete()
        userEmail().delete()
        userAvatarUrl().delete()
        userCreatedAt().delete()
        isLoggedIn().set(false)
        isGuestMode().set(false)
    }

    fun resetAuthApiHost() {
        authApiHost().delete()
    }

    companion object {
        const val DEFAULT_DEV_HOST = "http://192.168.29.165:8000"
        const val DEFAULT_PROD_HOST = "https://api.yakusoku.app"
        val DEFAULT_AUTH_HOST = if (BuildConfig.DEBUG) DEFAULT_DEV_HOST else DEFAULT_PROD_HOST
    }
}
