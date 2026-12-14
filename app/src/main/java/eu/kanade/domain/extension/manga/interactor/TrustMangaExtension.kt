package eu.kanade.domain.extension.manga.interactor

import eu.kanade.domain.source.service.SourcePreferences
import tachiyomi.core.common.preference.getAndSet

// Adapted from Aniyomi. Repository membership alone never authorizes execution.
class TrustMangaExtension(private val preferences: SourcePreferences) {
    fun isTrusted(identity: String) = identity in preferences.mangaApprovals().get()

    fun trust(identity: String) {
        val pkg = identity.substringBefore(':')
        preferences.mangaApprovals().getAndSet { approvals ->
            approvals.filterNot { it.startsWith("$pkg:") }.toSet() + identity
        }
    }

    fun revoke(pkg: String) {
        preferences.mangaApprovals().getAndSet { approvals ->
            approvals.filterNot { it.startsWith("$pkg:") }.toSet()
        }
    }
}
