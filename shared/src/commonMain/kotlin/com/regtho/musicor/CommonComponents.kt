package com.regtho.musicor

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Cover art thumbnail with a gray "Not found" placeholder when there is none. */
@Composable
fun SongArt(
    song: Song,
    controller: LibraryController,
    size: Dp,
    corner: Dp = 8.dp,
    modifier: Modifier = Modifier,
) {
    ArtImage(
        imageRef = song.imageRef,
        controller = controller,
        fallback = MusicorIcons.MusicNote,
        modifier = modifier.size(size),
        corner = corner,
    )
}

/**
 * Cover art for a playlist. Uses the first track that has embedded art, and
 * falls back to a folder glyph when the playlist has no artwork at all.
 * The caller controls the size through [modifier].
 */
@Composable
fun CategoryArt(
    category: Category,
    controller: LibraryController,
    modifier: Modifier = Modifier,
    corner: Dp = 8.dp,
) {
    val artRef = remember(category.id, category.imageRef, category.songs) {
        category.imageRef ?: category.songs.firstOrNull { it.imageRef != null }?.imageRef
    }
    ArtImage(
        imageRef = artRef,
        controller = controller,
        fallback = MusicorIcons.Folder,
        modifier = modifier,
        corner = corner,
    )
}

/**
 * Wide header art for a playlist page. Uses the playlist's banner image, or
 * its cover image as a fallback. Draws nothing when neither is set, letting
 * the caller keep its plain gradient.
 */
@Composable
fun CategoryBanner(
    category: Category,
    controller: LibraryController,
    modifier: Modifier = Modifier,
) {
    val artRef = remember(category.bannerRef, category.imageRef) {
        category.bannerRef ?: category.imageRef
    }
    val bitmap = rememberArtBitmap(artRef, controller)
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    }
}

/**
 * Decodes an art ref off the main thread the first time it is shown and
 * reuses the bounded [ArtCache] afterwards. Decoding during composition used
 * to stall list scrolling; now rows paint instantly with a placeholder and
 * swap in the bitmap when it is ready.
 */
@Composable
internal fun rememberArtBitmap(
    imageRef: String?,
    controller: LibraryController,
): ImageBitmap? {
    val cached = remember(imageRef) { imageRef?.let(ArtCache::get) }
    val bitmap by produceState(initialValue = cached, imageRef, controller) {
        val ref = imageRef
        if (ref == null) return@produceState
        if (value != null) return@produceState
        val decoded = withContext(Dispatchers.Default) {
            controller.readArt(ref)?.let { decodeImage(it) }
        }
        if (decoded != null) {
            ArtCache.put(ref, decoded)
            value = decoded
        }
    }
    return bitmap
}

@Composable
private fun ArtImage(
    imageRef: String?,
    controller: LibraryController,
    fallback: ImageVector,
    modifier: Modifier,
    corner: Dp,
) {
    val bitmap = rememberArtBitmap(imageRef, controller)
    val shape = RoundedCornerShape(corner)
    val art = bitmap
    if (art != null) {
        Image(
            bitmap = art,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape),
        )
    } else {
        BoxWithConstraints(
            modifier = modifier
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            val iconSize = minOf(maxWidth, maxHeight) * 0.4f
            Icon(
                imageVector = fallback,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/** Square playlist tile used by Home and Browse: cover, name, and a play button. */
@Composable
fun PlaylistCard(
    category: Category,
    controller: LibraryController,
    player: PlayerControllerHolder,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
            Surface(
                onClick = onOpen,
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxSize(),
            ) {
                CategoryArt(
                    category = category,
                    controller = controller,
                    modifier = Modifier.fillMaxSize(),
                    corner = 12.dp,
                )
            }
            if (category.songs.isNotEmpty()) {
                Surface(
                    onClick = {
                        category.songs.firstOrNull()?.let { player.play(it, category.songs) }
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(40.dp),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = MusicorIcons.Play,
                            contentDescription = "Play ${category.name}",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = category.name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = songCountLabel(category.songs.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

internal fun songCountLabel(count: Int): String =
    "$count track${if (count == 1) "" else "s"}"

/** Page header with an optional progress indicator and trailing action slot. */
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String,
    showProgress: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (showProgress) {
            Spacer(Modifier.width(12.dp))
            CircularProgressIndicatorCompat()
        }
        Spacer(Modifier.width(4.dp))
        trailing()
    }
}

@Composable
internal fun CircularProgressIndicatorCompat() {
    CircularProgressIndicator(
        modifier = Modifier.size(22.dp),
        strokeWidth = 2.dp,
    )
}

/** Small round "add" action matching the app's filled tonal button style. */
@Composable
fun AddActionButton(onClick: () -> Unit, contentDescription: String) {
    FilledTonalIconButton(onClick = onClick) {
        Icon(imageVector = MusicorIcons.Add, contentDescription = contentDescription)
    }
}

/** Centered hint shown for empty lists / missing audio. */
@Composable
fun EmptyHint(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = MusicorIcons.MusicNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Now-playing scrubber: elapsed time, a YouTube-style draggable bar, and the
 * track duration. Only this subtree reads the fast-moving playback position,
 * so the rest of the screens stay quiet between 500 ms state ticks.
 */
@Composable
fun PlayerSeekBar(
    player: PlayerControllerHolder,
    modifier: Modifier = Modifier,
) {
    val duration = player.durationMillis
    if (duration <= 0L) return

    var scrub by remember { mutableStateOf(-1f) }
    val position = player.positionMillis
    val shownFraction = if (scrub >= 0f) scrub
        else (position.toFloat() / duration).coerceIn(0f, 1f)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = formatTime((shownFraction * duration).toLong()),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        YoutubeSeekBar(
            fraction = shownFraction,
            modifier = Modifier.weight(1f),
            onScrub = { scrub = it },
            onCompleted = {
                val target = (scrub.coerceAtLeast(0f) * duration).toLong()
                scrub = -1f
                player.seekTo(target)
            },
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = formatTime(duration),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * A thin, rounded YouTube-style progress bar. The track is a subtle line that
 * fills with the primary color up to [fraction]; hovering it thickens the
 * line and reveals a draggable thumb, and dragging/tapping scrubs to a new
 * position. While scrubbing, [onScrub] reports the preview fraction and
 * [onCompleted] fires once with the chosen position when the gesture ends.
 */
@Composable
fun YoutubeSeekBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    onScrub: (Float) -> Unit = {},
    onCompleted: () -> Unit = {},
) {
    val primary = MaterialTheme.colorScheme.primary
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    var barWidth by remember { mutableStateOf(0) }

    // A thin 4dp line grows to 8dp on hover, and the thumb fades in.
    val trackHeight = if (hovered) 8.dp else 4.dp
    val thumbVisible = hovered

    Box(
        modifier = modifier
            .height(20.dp)
            .hoverable(interactionSource)
            .onSizeChanged { barWidth = it.width }
            .pointerInput(Unit) {
                detectTapGestures { pos -> onScrub(fractionAt(pos.x, barWidth)); onCompleted() }
            }
            .pointerInput(barWidth) {
                detectDragGestures(
                    onDragStart = { pos -> onScrub(fractionAt(pos.x, barWidth)) },
                    onDrag = { change, _ ->
                        change.consume()
                        onScrub(fractionAt(change.position.x, barWidth))
                    },
                    onDragEnd = { onCompleted() },
                    onDragCancel = { onCompleted() },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        // Track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(RoundedCornerShape(50))
                .background(onSurfaceVariant.copy(alpha = 0.25f)),
        )
        // Filled portion
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(trackHeight)
                .clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(listOf(primary, primary.copy(alpha = 0.65f)))),
        )
        // Thumb appears on hover/drag (dragging keeps the pointer over the bar).
        if (thumbVisible) {
            val thumbX = (fraction.coerceIn(0f, 1f) * barWidth)
            Box(
                Modifier
                    .offset { IntOffset((thumbX - 6).roundToInt(), 0) }
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(primary),
            )
        }
    }
}

private fun fractionAt(x: Float, width: Int): Float =
    if (width > 0) (x / width).coerceIn(0f, 1f) else 0f

internal fun formatTime(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val paddedSeconds = seconds.toString().padStart(2, '0')
    return "$minutes:$paddedSeconds"
}

/** Dialog used when adding a new category or renaming an existing one. */
@Composable
fun CategoryNameDialog(
    title: String,
    confirmLabel: String,
    hint: String,
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Category name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank(),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
