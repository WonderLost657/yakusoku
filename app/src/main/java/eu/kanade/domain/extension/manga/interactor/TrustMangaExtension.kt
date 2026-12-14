package eu.kanade.domain.extension.manga.interactor

import eu.kanade.domain.source.service.SourcePreferences

class TrustMangaExtension(private val preferences: SourcePreferences) {
    fun isTrusted(identity: String) = preferences.mangaApproval().get() == identity

    fun trust(identity: String) = preferences.mangaApproval().set(identity)

    fun revokeAll() = preferences.mangaApproval().delete()
}
