package com.regtho.musicor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Fetches a URL and returns the response body, or null on any failure. */
expect suspend fun fetchText(url: String): String?

/** Outcome of downloading an update package. */
sealed interface UpdateDownloadResult {
    /** The package is on disk at [filePath] and ready to be installed/opened. */
    data class Ready(val filePath: String) : UpdateDownloadResult

    /**
     * The package is on disk, but the platform will not install it until the
     * user grants this app permission to install packages. Sending the user to
     * the system screen is [openInstallPermissionSettings]'s job; installing
     * then succeeds without downloading anything again.
     */
    data class NeedsInstallPermission(val filePath: String) : UpdateDownloadResult

    /** Download failed; [message] is user-facing and worth showing. */
    data class Failed(val message: String) : UpdateDownloadResult
}

/**
 * Downloads [url] as [fileName] into a platform-appropriate location,
 * reporting progress as (downloaded bytes, total bytes when known).
 *
 * Downloading is deliberately separate from installing: a download that
 * succeeds must not be reported as a failure just because the install prompt
 * could not be shown yet, and the installed file is what [installDownloadedUpdate]
 * consumes.
 */
expect suspend fun downloadToFile(
    url: String,
    fileName: String,
    onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
): UpdateDownloadResult

/** Outcome of handing a downloaded update to the platform installer. */
enum class UpdateInstallResult {
    /** The installer is on screen; it now owns the update. */
    Launched,

    /** Blocked until the user allows this app to install packages. */
    NeedsInstallPermission,

    /** The package could not be handed over (no installer, unreadable file). */
    Failed,
}

/**
 * Opens the installer (Android) or file manager (desktop) for a package
 * produced by [downloadToFile].
 */
expect fun installDownloadedUpdate(filePath: String): UpdateInstallResult

/**
 * Opens the system screen where the user allows this app to install packages.
 * Returns false on platforms that have no such concept.
 */
expect fun openInstallPermissionSettings(): Boolean

/** The version of the running app, e.g. "1.0.0". Blank when unknown. */
expect fun currentAppVersion(): String

/**
 * Asset file-name suffixes this platform can consume, most preferred first
 * (e.g. Android -> ["apk"], Linux -> ["AppImage", "tar.gz", "deb"]).
 * Empty on platforms that cannot self-update.
 */
expect fun updateAssetExtensions(): List<String>

/** Details of a newer release, as reported by the GitHub releases API. */
data class UpdateInfo(
    val version: String,
    val releaseUrl: String,
    val notes: String?,
    val asset: Asset?,
) {
    data class Asset(
        val fileName: String,
        val url: String,
        val sizeBytes: Long?,
    )
}

@Serializable
internal data class GithubRelease(
    @SerialName("tag_name") val tagName: String,
    @SerialName("html_url") val htmlUrl: String? = null,
    val body: String? = null,
    val assets: List<GithubAsset> = emptyList(),
)

@Serializable
internal data class GithubAsset(
    val name: String,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
    val size: Long? = null,
)

private val githubJson = Json { ignoreUnknownKeys = true }

/**
 * Checks the GitHub repo's latest release against [currentVersion] and
 * returns an [UpdateInfo] when a newer version exists, otherwise null
 * (also null when the request fails or the response is not a release).
 */
class UpdateChecker(
    private val repo: String = "OthmaneRegragui/Musicor",
    private val fetch: suspend (String) -> String? = ::fetchText,
) {
    suspend fun check(
        currentVersion: String,
        extensions: List<String> = updateAssetExtensions(),
    ): UpdateInfo? {
        if (currentVersion.isBlank()) return null
        val body = fetch("https://api.github.com/repos/$repo/releases/latest") ?: return null
        val release = runCatching { githubJson.decodeFromString<GithubRelease>(body) }.getOrNull()
            ?: return null

        val latest = release.tagName.trim().removePrefix("v").ifBlank { return null }
        if (compareVersions(currentVersion, latest) >= 0) return null

        val asset = pickAsset(release, extensions)?.let {
            UpdateInfo.Asset(
                fileName = it.name,
                url = it.browserDownloadUrl,
                sizeBytes = it.size,
            )
        }
        return UpdateInfo(
            version = latest,
            releaseUrl = release.htmlUrl ?: "https://github.com/$repo/releases",
            notes = release.body,
            asset = asset,
        )
    }
}

/** Returns <0 when [a] is older than [b], 0 when equal, >0 when newer. */
internal fun compareVersions(a: String, b: String): Int {
    val pa = parseVersion(a)
    val pb = parseVersion(b)
    for (i in 0 until maxOf(pa.size, pb.size)) {
        val x = pa.getOrElse(i) { 0 }
        val y = pb.getOrElse(i) { 0 }
        if (x != y) return x.compareTo(y)
    }
    return 0
}

/** "v1.2.3" -> [1, 2, 3]; drops pre-release/build suffixes. */
internal fun parseVersion(v: String): List<Int> =
    v.trim()
        .removePrefix("v")
        .removePrefix("V")
        .split('.', '-', '+')
        .mapNotNull { it.toIntOrNull() }

/** First asset whose name ends with one of [extensions], in priority order. */
internal fun pickAsset(release: GithubRelease, extensions: List<String>): GithubAsset? {
    for (ext in extensions) {
        val match = release.assets.firstOrNull { it.name.endsWith(ext, ignoreCase = true) }
        if (match != null) return match
    }
    return null
}