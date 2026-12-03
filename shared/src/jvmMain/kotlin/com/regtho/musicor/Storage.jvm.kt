package com.regtho.musicor

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import java.io.File

class JvmStorage(
    private val root: File = File(System.getProperty("user.home"), ".musicor"),
) : AppStorage {

    private val artDir: File = File(root, "art").apply { mkdirs() }

    override fun readText(fileName: String): String? {
        val file = File(root, fileName)
        if (!file.isFile) return null
        return runCatching { file.readText() }.getOrNull()
    }

    override fun writeText(fileName: String, content: String) {
        runCatching {
            root.mkdirs()
            File(root, fileName).writeText(content)
        }
    }

    override fun saveArt(categoryId: String, songPath: String, bytes: ByteArray): String {
        val ref = artFileRef(categoryId, songPath)
        runCatching {
            artDir.mkdirs()
            File(artDir, ref).writeBytes(bytes)
        }
        return ref
    }

    override fun readArt(artRef: String): ByteArray? {
        val file = File(artDir, artRef)
        if (!file.isFile) return null
        return runCatching { file.readBytes() }.getOrNull()
    }

    override fun deleteArt(artRef: String) {
        runCatching { File(artDir, artRef).delete() }
    }
}

actual fun createAppStorage(): AppStorage = JvmStorage()

private const val MAX_ART_DIMENSION = 512

actual fun decodeImage(bytes: ByteArray): ImageBitmap? = runCatching {
    val source = Image.makeFromEncoded(bytes)
    val longestSide = maxOf(source.width, source.height)
    if (longestSide <= MAX_ART_DIMENSION) {
        return@runCatching source.toComposeImageBitmap()
    }

    // Large embedded covers (often 1000-3000px) would otherwise sit in RAM at
    // full size. Downscale once while decoding; every view reuses this bitmap.
    val scale = MAX_ART_DIMENSION.toFloat() / longestSide
    val width = (source.width * scale).toInt().coerceAtLeast(1)
    val height = (source.height * scale).toInt().coerceAtLeast(1)
    val bitmap = Bitmap()
    bitmap.allocN32Pixels(width, height)
    val canvas = Canvas(bitmap)
    val paint = Paint().apply { isAntiAlias = true }
    try {
        canvas.drawImageRect(
            source,
            Rect.makeWH(source.width.toFloat(), source.height.toFloat()),
            Rect.makeWH(width.toFloat(), height.toFloat()),
            paint,
        )
    } finally {
        paint.close()
        canvas.close()
        source.close()
    }
    val resized = Image.makeFromBitmap(bitmap)
    bitmap.close()
    resized.toComposeImageBitmap()
}.getOrNull()