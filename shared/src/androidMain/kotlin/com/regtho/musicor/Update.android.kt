package com.regtho.musicor

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val DOWNLOAD_CHUNK = 64 * 1024
private const val PROVIDER_AUTHORITY = "com.regtho.musicor.fileprovider"
private const val APK_MIME = "application/vnd.android.package-archive"
private const val CONNECT_TIMEOUT = 15_000
private const val READ_TIMEOUT = 30_000
private const val MAX_REDIRECTS = 5
private const val USER_AGENT = "Musicor (in-app updater)"

actual suspend fun fetchText(url: String): String? = withContext(Dispatchers.IO) {
    openConnection(url)?.let { connection ->
        connection.inputStream.bufferedReader().use { it.readText() }
    }
}

actual suspend fun downloadToFile(
    url: String,
    fileName: String,
    onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
): UpdateDownloadResult = withContext(Dispatchers.IO) {
    val context = runCatching { AndroidAppContext.appContext }.getOrNull()
        ?: return@withContext UpdateDownloadResult.Failed("the app is not ready yet")
    onProgress(0, null)
    try {
        val connection = openConnection(url)
            ?: return@withContext UpdateDownloadResult.Failed("could not reach the download server")

        val dir = File(context.cacheDir, "updates")
        if (!dir.isDirectory && !dir.mkdirs()) {
            return@withContext UpdateDownloadResult.Failed("could not create the download folder")
        }
        val target = File(dir, fileName)
        val total = connection.contentLength.takeIf { it > 0 }?.toLong()
        var totalRead = 0L
        try {
            connection.inputStream.use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(DOWNLOAD_CHUNK)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        totalRead += read
                        onProgress(totalRead, total)
                    }
                    output.flush()
                }
            }
        } catch (e: Exception) {
            // A half-written APK is worse than none: the installer would
            // report a confusing parse error instead of a failed download.
            target.delete()
            throw e
        }

        // A connection that dies mid-transfer can still have returned a 200,
        // so use the advertised length to catch a truncated body.
        if (total != null && totalRead != total) {
            target.delete()
            return@withContext UpdateDownloadResult.Failed(
                "the download stopped early ($totalRead of $total bytes)",
            )
        }

        // Catch "this cannot replace what you have installed" here, where a
        // sentence can be shown, instead of in the installer.
        val problem = validateApk(context, target)
        if (problem != null) {
            target.delete()
            return@withContext UpdateDownloadResult.Failed(problem)
        }

        UpdateDownloadResult.Ready(target.absolutePath)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        UpdateDownloadResult.Failed(e.message ?: "unknown network error")
    }
}

actual fun installDownloadedUpdate(filePath: String): UpdateInstallResult {
    val context = runCatching { AndroidAppContext.appContext }.getOrNull()
        ?: return UpdateInstallResult.Failed
    val file = File(filePath)
    if (!file.isFile || file.length() == 0L) return UpdateInstallResult.Failed

    // Android 8.0+ refuses to install anything until the user has allowed this
    // app to install packages; asking first avoids a screen that just closes.
    if (needsInstallPermission(context)) return UpdateInstallResult.NeedsInstallPermission

    return try {
        val uri = FileProvider.getUriForFile(context, PROVIDER_AUTHORITY, file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME)
            // The read grant only reaches the installer reliably when the
            // intent carries the uri as clip data too.
            clipData = ClipData.newRawUri("Musicor update", uri)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (intent.resolveActivity(context.packageManager) == null) {
            UpdateInstallResult.Failed
        } else {
            context.startActivity(intent)
            UpdateInstallResult.Launched
        }
    } catch (_: Exception) {
        UpdateInstallResult.Failed
    }
}

actual fun openInstallPermissionSettings(): Boolean {
    val context = runCatching { AndroidAppContext.appContext }.getOrNull() ?: return false
    if (!needsInstallPermission(context)) return true
    return try {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(context.packageManager) == null) {
            false
        } else {
            context.startActivity(intent)
            true
        }
    } catch (_: Exception) {
        false
    }
}

/** True while the platform still needs the user to allow package installs. */
private fun needsInstallPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        !context.packageManager.canRequestPackageInstalls()

/**
 * Opens a connection, following GitHub's redirect to the asset CDN by hand:
 * the file is served from a different host than the release, and a redirect
 * left unfollowed shows up as a puzzling "unexpected end of stream".
 */
private fun openConnection(url: String): HttpURLConnection? {
    var target = url
    repeat(MAX_REDIRECTS) {
        val connection = try {
            (URL(target).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT
                readTimeout = READ_TIMEOUT
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
            }
        } catch (_: Exception) {
            return null
        }
        val code = try {
            connection.responseCode
        } catch (_: Exception) {
            connection.disconnect()
            return null
        }
        if (code in 300..399) {
            val location = connection.getHeaderField("Location")
            connection.disconnect()
            if (location.isNullOrBlank()) return null
            target = URL(URL(target), location).toString()
            return@repeat
        }
        if (code !in 200..299) {
            connection.disconnect()
            return null
        }
        return connection
    }
    return null
}

/**
 * Returns a user-facing reason why [file] cannot replace the installed app, or
 * null when it can: the package has to parse as an APK, be the same app, be
 * signed by the same key and not be older than what is installed.
 */
private fun validateApk(context: Context, file: File): String? {
    val pm = context.packageManager
    val archive = try {
        pm.getPackageArchiveInfo(file.absolutePath, signingFlags())
    } catch (_: Exception) {
        null
    } ?: return "the downloaded file is not a valid Android package"

    val installed = installedPackageInfo(pm, context.packageName) ?: return null

    if (archive.packageName != installed.packageName) {
        return "the downloaded package is a different app"
    }
    if (archive.versionCode() < installed.versionCode()) {
        return "this update is older than the installed version"
    }
    val installedSigners = installed.signers()
    val archiveSigners = archive.signers()
    if (installedSigners.isNotEmpty() && archiveSigners.isNotEmpty() &&
        installedSigners.none { it in archiveSigners }
    ) {
        return "the update is signed with a different key than the installed app"
    }
    return null
}

private fun installedPackageInfo(pm: PackageManager, packageName: String): PackageInfo? =
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(signingFlags().toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, signingFlags())
        }
    } catch (_: Exception) {
        null
    }

/** The flag that makes [PackageInfo.signingInfo] available on this platform. */
private fun signingFlags(): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        @Suppress("DEPRECATION")
        PackageManager.GET_SIGNATURES
    }

private fun PackageInfo.versionCode(): Long =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        longVersionCode
    } else {
        @Suppress("DEPRECATION")
        versionCode.toLong()
    }

private fun PackageInfo.signers(): Set<Signature> {
    val signingInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) this.signingInfo else null
    return when {
        signingInfo != null && signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners.toSet()
        signingInfo != null -> signingInfo.signingCertificateHistory.toSet()
        else -> {
            @Suppress("DEPRECATION")
            signatures?.toSet() ?: emptySet()
        }
    }
}

actual fun currentAppVersion(): String = runCatching {
    val context = AndroidAppContext.appContext
    installedPackageInfo(context.packageManager, context.packageName)?.versionName
}.getOrNull() ?: ""

actual fun updateAssetExtensions(): List<String> = listOf("apk")
