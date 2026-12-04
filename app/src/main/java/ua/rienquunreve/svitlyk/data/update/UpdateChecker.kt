package ua.rienquunreve.svitlyk.data.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import ua.rienquunreve.svitlyk.data.provider.HttpFetcher
import ua.rienquunreve.svitlyk.data.provider.ProviderException
import ua.rienquunreve.svitlyk.data.provider.ProviderJson

/** Semantic version parser and comparator (SemVer 2.0 subset with optional leading 'v'). */
data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: String? = null,
) : Comparable<SemVer> {

    val normalized: String
        get() = buildString {
            append(major).append('.').append(minor).append('.').append(patch)
            if (!preRelease.isNullOrBlank()) {
                append('-').append(preRelease)
            }
        }

    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)

        val a = preRelease?.takeIf { it.isNotBlank() }
        val b = other.preRelease?.takeIf { it.isNotBlank() }
        return when {
            a == null && b == null -> 0
            a == null -> 1   // stable release > pre-release (e.g. 1.0.0 > 1.0.0-debug)
            b == null -> -1
            else -> comparePreRelease(a, b)
        }
    }

    companion object {
        private val REGEX = Regex("""^[vV]?(\d+)\.(\d+)(?:\.(\d+))?(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?$""")

        fun parse(raw: String): SemVer? {
            val match = REGEX.matchEntire(raw.trim()) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: return null
            val patch = match.groupValues[3].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
            val pre = match.groupValues[4].takeIf { it.isNotEmpty() }
            return SemVer(major, minor, patch, pre)
        }

        private fun comparePreRelease(a: String, b: String): Int {
            val pa = a.split('.')
            val pb = b.split('.')
            val len = minOf(pa.size, pb.size)
            for (i in 0 until len) {
                val na = pa[i].toIntOrNull()
                val nb = pb[i].toIntOrNull()
                val cmp = when {
                    na != null && nb != null -> na.compareTo(nb)
                    na != null -> -1
                    nb != null -> 1
                    else -> pa[i].compareTo(pb[i])
                }
                if (cmp != 0) return cmp
            }
            return pa.size.compareTo(pb.size)
        }
    }
}

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val latestVersion: String,
        val releaseUrl: String,
        val apkDownloadUrl: String?,
        val releaseName: String?,
    ) : UpdateCheckResult

    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data object NoReleaseYet : UpdateCheckResult
    data class NetworkError(val message: String) : UpdateCheckResult
}

@Serializable
internal data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val name: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
internal data class GitHubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val downloadUrl: String = "",
    @SerialName("content_type") val contentType: String = "",
)

/**
 * Checks GitHub Releases for a newer Svitlyk version using the shared polite [HttpFetcher].
 * Gracefully handles 404 (no published release yet) and offline / network failures.
 */
class UpdateChecker(
    private val http: HttpFetcher,
    private val apiUrl: String = DEFAULT_API_URL,
) {
    suspend fun checkLatest(currentVersion: String): UpdateCheckResult {
        val body = try {
            http.get(
                url = apiUrl,
                accept = "application/vnd.github+json",
                maxBytes = 512L * 1024L,
            )
        } catch (e: ProviderException) {
            return if (e.httpCode == 404) {
                UpdateCheckResult.NoReleaseYet
            } else {
                UpdateCheckResult.NetworkError(e.message ?: "Network error")
            }
        } catch (e: Exception) {
            return UpdateCheckResult.NetworkError(e.message ?: e.javaClass.simpleName)
        }

        val dto = try {
            ProviderJson.decodeFromString<GitHubReleaseDto>(body)
        } catch (e: Exception) {
            return UpdateCheckResult.NetworkError("Invalid release response")
        }

        if (dto.tagName.isBlank()) {
            return UpdateCheckResult.NoReleaseYet
        }

        val remote = SemVer.parse(dto.tagName) ?: return UpdateCheckResult.NetworkError("Unparseable version: ${dto.tagName}")
        val local = SemVer.parse(currentVersion)

        val isNewer = if (local != null) remote > local else remote.normalized != currentVersion.trimStart('v', 'V')
        return if (isNewer) {
            val apkAsset = dto.assets.firstOrNull {
                it.name.endsWith(".apk", ignoreCase = true) && it.downloadUrl.startsWith("https://")
            }
            val releaseUrl = dto.htmlUrl.takeIf { it.startsWith("https://") } ?: RELEASES_PAGE_URL
            UpdateCheckResult.UpdateAvailable(
                latestVersion = remote.normalized,
                releaseUrl = releaseUrl,
                apkDownloadUrl = apkAsset?.downloadUrl,
                releaseName = dto.name?.takeIf { it.isNotBlank() },
            )
        } else {
            UpdateCheckResult.UpToDate(local?.normalized ?: currentVersion)
        }
    }

    companion object {
        const val REPO_URL = "https://github.com/ArtemJabko/svitlyk"
        const val RELEASES_PAGE_URL = "$REPO_URL/releases"
        const val DEFAULT_API_URL = "https://api.github.com/repos/ArtemJabko/svitlyk/releases/latest"
    }
}
