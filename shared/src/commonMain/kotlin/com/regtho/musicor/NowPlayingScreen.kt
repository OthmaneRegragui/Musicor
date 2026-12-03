package com.regtho.musicor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Full-screen now-playing view opened from the mini player. Large cover,
 * track info, scrubber, and the same transport controls as the rest of the app.
 */
@Composable
fun NowPlayingScreen(
    player: PlayerControllerHolder,
    controller: LibraryController,
    onClose: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val path = player.currentPath
    val song = remember(path, controller.library) {
        path?.let(controller::findSongByPath)
    }
    val category = remember(path, controller.library) {
        path?.let(controller::categoryForPath)
    }
    var menuOpen by remember { mutableStateOf(false) }

    if (song == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    val pickTrackImage = rememberImagePicker { picked ->
        val currentSong = song
        val owner = category ?: currentSong?.let { controller.categoryForPath(it.path) }
        if (picked != null && currentSong != null && owner != null) {
            controller.setSongArt(owner.id, currentSong.path, picked.bytes)
        }
    }

    val background = MaterialTheme.colorScheme.background
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f),
                        background,
                        background,
                    ),
                ),
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = MusicorIcons.ChevronDown,
                    contentDescription = "Close now playing",
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "PLAYING FROM PLAYLIST",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = category?.name ?: "Your library",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        imageVector = MusicorIcons.More,
                        contentDescription = "Now playing options",
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (category != null) {
                        DropdownMenuItem(
                            text = { Text("Go to playlist") },
                            onClick = {
                                menuOpen = false
                                onOpenPlaylist(category.id)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Change track image") },
                            onClick = {
                                menuOpen = false
                                pickTrackImage()
                            },
                        )
                        if (song.imageRef != null) {
                            DropdownMenuItem(
                                text = { Text("Remove track image") },
                                onClick = {
                                    menuOpen = false
                                    controller.removeSongArt(category.id, song.path)
                                },
                            )
                        }
                    }
                    DropdownMenuItem(
                        text = { Text("Stop playback", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuOpen = false
                            player.stop()
                        },
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                val artSize = minOf(maxWidth * 0.92f, maxHeight * 0.96f, 380.dp)
                Box(modifier = Modifier.size(artSize)) {
                    SongArt(
                        song = song,
                        controller = controller,
                        size = artSize,
                        corner = 16.dp,
                    )
                    // Direct, discoverable way to give this track its own
                    // artwork instead of digging into the edit dialog.
                    Surface(
                        onClick = pickTrackImage,
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .size(36.dp),
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = MusicorIcons.Edit,
                                contentDescription = "Change track image",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = song.displayTitle,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = buildString {
                append(song.displayArtist)
                if (song.releaseDateFound) {
                    append(" · ")
                    append(song.releaseDate)
                }
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(16.dp))
        PlayerSeekBar(player = player)
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LoopButton(player = player)
            IconButton(onClick = { player.previous() }) {
                Icon(
                    imageVector = MusicorIcons.Previous,
                    contentDescription = "Previous track",
                )
            }
            Surface(
                onClick = { player.togglePlayPause() },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (player.isPlaying) MusicorIcons.Pause else MusicorIcons.Play,
                        contentDescription = if (player.isPlaying) "Pause" else "Play",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
            IconButton(onClick = { player.next() }) {
                Icon(
                    imageVector = MusicorIcons.Next,
                    contentDescription = "Next track",
                )
            }
            IconButton(onClick = { player.stop() }) {
                Icon(
                    imageVector = MusicorIcons.Close,
                    contentDescription = "Stop playback",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun LoopButton(player: PlayerControllerHolder) {
    IconButton(onClick = { player.loopEnabled = !player.loopEnabled }) {
        if (player.loopEnabled) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
            ) {
                Icon(
                    imageVector = MusicorIcons.Repeat,
                    contentDescription = "Loop song on",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .padding(6.dp)
                        .size(20.dp),
                )
            }
        } else {
            Icon(
                imageVector = MusicorIcons.Repeat,
                contentDescription = "Loop song off",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
