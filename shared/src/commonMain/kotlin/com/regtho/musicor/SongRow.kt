package com.regtho.musicor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * One track row shared by playlists and search results.
 *
 * The "is this the current song" checks live in per-row [derivedStateOf]
 * instances, so a track change only recomposes the row that actually changed
 * instead of every visible row.
 */
@Composable
fun SongRow(
    song: Song,
    controller: LibraryController,
    player: PlayerControllerHolder,
    onPlay: () -> Unit,
    onEdit: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val isCurrent by remember(song.path) {
        derivedStateOf { player.currentPath == song.path }
    }
    val isPlaying by remember(song.path) {
        derivedStateOf { player.currentPath == song.path && player.isPlaying }
    }
    val container = if (isCurrent) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        Color.Transparent
    }
    // Tapping the active row (or its button) toggles playback; any other row
    // starts the track in its playlist. Otherwise a visible pause icon would
    // restart the song instead of pausing it.
    val onRowClick: () -> Unit = {
        if (isCurrent) player.togglePlayPause() else onPlay()
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(container)
            .clickable(onClick = onRowClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SongArt(song = song, controller = controller, size = 48.dp, corner = 6.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.displayTitle,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.displayArtist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(4.dp))
        IconButton(onClick = onRowClick) {
            Icon(
                imageVector = if (isPlaying) MusicorIcons.Pause else MusicorIcons.Play,
                contentDescription = if (isPlaying) "Pause" else "Play ${song.displayTitle}",
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        if (onEdit != null) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable(onClick = onEdit),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MusicorIcons.Edit,
                    contentDescription = "Edit track info",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}
