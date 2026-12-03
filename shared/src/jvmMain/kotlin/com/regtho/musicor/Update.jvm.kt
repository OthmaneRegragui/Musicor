package com.regtho.musicor

import java.awt.Desktop
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val DOWNLOAD_CHUNK = 64 * 1024

actual suspend fun fetchText(url: String): String? = withContext(Dispatchers.IO) {
    runCatching {
        HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build()
            .send(
                HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(30)).GET().build(),
                HttpResponse.BodyHandlers.ofString(),
            )
            .body()
    }.getOrNull()
}

actual suspend fun downloadToFile(
    url: String,
    fileName: String,
    onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
): UpdateDownloadResult = withContext(Dispatchers.IO) {
    try {
        val client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build()
        val response = client.send(
            HttpRequest.newBuilder(URI(url)).timeout(Duration.ofMinutes(30)).GET().build(),
            HttpResponse.BodyHandlers.ofInputStream(),
        )
        if (response.statusCode() !in 200..299) {
            return@withContext UpdateDownloadResult.Failed("the server answered HTTP ${response.statusCode()}")
        }

        val downloads = File(System.getProperty("user.home"), "Downloads")
        val dir = if (downloads.isDirectory || downloads.mkdirs()) {
            downloads
        } else {
            File(System.getProperty("java.io.tmpdir"))
        }
        val target = File(dir, fileName)
        val total = runCatching { response.headers().firstValueAsLong("Content-Length") }
            .getOrNull()
            ?.orElse(-1L)
            ?.takeIf { it > 0 }
        var totalRead = 0L
        response.body().use { input ->
            FileOutputStream(target).use { output ->
                val buffer = ByteArray(DOWNLOAD_CHUNK)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    totalRead += read
                    onProgress(totalRead, total)
                }
            }
        }
        if (total != null && totalRead != total) {
            target.delete()
            return@withContext UpdateDownloadResult.Failed("the download stopped early ($totalRead of $total bytes)")
        }
        UpdateDownloadResult.Ready(target.absolutePath)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        UpdateDownloadResult.Failed(e.message ?: "unknown network error")
    }
}

actual fun installDownloadedUpdate(filePath: String): UpdateInstallResult {
    val file = File(filePath)
    if (!file.isFile) return UpdateInstallResult.Failed
    return try {
        openInFileManager(file)
        UpdateInstallResult.Launched
    } catch (_: Exception) {
        UpdateInstallResult.Failed
    }
}

// Desktop builds are not sandboxed, so there is nothing to grant first.
actual fun openInstallPermissionSettings(): Boolean = false

// Keep in sync with packageVersion in desktopApp/build.gradle.kts.
actual fun currentAppVersion(): String = "1.1.1"

actual fun updateAssetExtensions(): List<String> {
    val os = System.getProperty("os.name").lowercase()
    return when {
        os.contains("linux") -> listOf("AppImage", "tar.gz", "deb")
        os.contains("win") -> listOf("exe")
        os.contains("mac") -> listOf("dmg")
        else -> emptyList()
    }
}

/** Reveals the download in the system file manager / default opener. */
private fun openInFileManager(file: File) {
    val desktop = if (Desktop.isDesktopSupported()) Desktop.getDesktop() else null
    if (desktop != null && desktop.isSupported(Desktop.Action.OPEN)) {
        desktop.open(file)
    } else {
        ProcessBuilder("xdg-open", file.absolutePath).start()
    }
}
