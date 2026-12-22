package tachiyomi.data.release

import android.os.Build
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.parseAs
import kotlinx.serialization.json.Json
import tachiyomi.domain.release.interactor.GetApplicationRelease
import tachiyomi.domain.release.model.Release
import tachiyomi.domain.release.service.ReleaseService

class ReleaseServiceImpl(
    private val networkService: NetworkHelper,
    private val json: Json,
) : ReleaseService {

    override suspend fun latest(arguments: GetApplicationRelease.Arguments): Release? {
        val response = try {
            networkService.client
                .newCall(GET("https://api.github.com/repos/${arguments.repository}/releases/latest"))
                .awaitSuccess()
        } catch (e: HttpException) {
            if (e.code == 404) {
                return null
            }
            throw e
        }

        val release = with(json) {
            response.parseAs<GithubRelease>()
        }

        val primaryAbi = Build.SUPPORTED_ABIS?.firstOrNull()
        val downloadLink = selectApkDownloadLink(release.assets, primaryAbi).orEmpty()

        return Release(
            version = release.version,
            info = release.info.orEmpty().replace(gitHubUsernameMentionRegex) { mention ->
                "[${mention.value}](https://github.com/${mention.value.substring(1)})"
            },
            releaseLink = release.releaseLink,
            downloadLink = downloadLink,
            publishedAt = release.publishedAt,
        )
    }

    companion object {
        private val BUILD_TYPES = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

        fun selectApkDownloadLink(assets: List<GitHubAsset>, primaryAbi: String?): String? {
            val apkAssets = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
            if (apkAssets.isEmpty()) return null

            if (!primaryAbi.isNullOrBlank()) {
                apkAssets.firstOrNull {
                    "-$primaryAbi" in it.name || "_$primaryAbi" in it.name || primaryAbi in it.name
                }
                    ?.let { return it.downloadLink }
            }

            apkAssets.firstOrNull { "universal" in it.name.lowercase() }
                ?.let { return it.downloadLink }

            val untaggedApk = apkAssets.firstOrNull { asset ->
                BUILD_TYPES.none { abi -> abi in asset.name }
            }
            if (untaggedApk != null) return untaggedApk.downloadLink

            return apkAssets.singleOrNull()?.downloadLink
        }

        /**
         * Regular expression that matches a mention to a valid GitHub username, like it's
         * done in GitHub Flavored Markdown. It follows these constraints:
         *
         * - Alphanumeric with single hyphens (no consecutive hyphens)
         * - Cannot begin or end with a hyphen
         * - Max length of 39 characters
         *
         * Reference: https://stackoverflow.com/a/30281147
         */
        private val gitHubUsernameMentionRegex = """\B@([a-z0-9](?:-(?=[a-z0-9])|[a-z0-9]){0,38}(?<=[a-z0-9]))"""
            .toRegex(RegexOption.IGNORE_CASE)
    }
}
