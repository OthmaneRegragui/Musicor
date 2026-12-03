package com.regtho.musicor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Spotify-style playlist page: a large cover header with a play action,
 * followed by the track list. Rename/delete/rescan live in the header.
 */
@Composable
fun CategoryScreen(
    category: Category,
    controller: LibraryController,
    player: PlayerControllerHolder,
    scope: CoroutineScope,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    scrollToSong: Pair<String, Long>? = null,
) {
    var editingSong by remember { mutableStateOf<Song?>(null) }
    var renameOpen by remember { mutableStateOf(false) }
    var deleteOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val pickCover = rememberImagePicker { picked ->
        if (picked != null) controller.setCategoryImage(category.id, picked.bytes)
    }
    val pickBanner = rememberImagePicker { picked ->
        if (picked != null) controller.setCategoryBanner(category.id, picked.bytes)
    }

    // Deep link from the playback notification: the header occupies item 0,
    // so scroll to the song's index plus one.
    LaunchedEffect(scrollToSong) {
        val request = scrollToSong ?: return@LaunchedEffect
        val index = category.songs.indexOfFirst { it.path == request.first }
        if (index >= 0) listState.animateScrollToItem(index + 1)
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = MusicorIcons.Back,
                    contentDescription = "Back",
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = category.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Playlist",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (controller.isScanning) {
                CircularProgressIndicatorCompat()
                Spacer(Modifier.width(8.dp))
            }
            IconButton(onClick = { scope.launch { controller.scanCategory(category.id) } }) {
                Icon(
                    imageVector = MusicorIcons.Refresh,
                    contentDescription = "Rescan folder",
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        imageVector = MusicorIcons.More,
                        contentDescription = "Playlist options",
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Change playlist image") },
                        onClick = {
                            menuOpen = false
                            pickCover()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Change banner") },
                        onClick = {
                            menuOpen = false
                            pickBanner()
                        },
                    )
                    if (category.imageRef != null || category.bannerRef != null) {
                        DropdownMenuItem(
                            text = { Text("Reset images") },
                            onClick = {
                                menuOpen = false
                                controller.removeCategoryImage(category.id)
                                controller.removeCategoryBanner(category.id)
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Rename playlist") },
                        onClick = {
                            menuOpen = false
                            renameOpen = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete playlist", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuOpen = false
                            deleteOpen = true
                        },
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item(key = "header") {
                PlaylistHeader(
                    category = category,
                    controller = controller,
                    onChangeCover = pickCover,
                    onPlay = {
                        category.songs.firstOrNull()?.let { first ->
                            player.play(first, category.songs)
                        }
                    },
                )
            }

            if (category.songs.isEmpty()) {
                item(key = "empty") {
                    EmptyHint(
                        title = if (controller.isScanning) "Scanning folder..." else "No music found",
                        message = if (controller.isScanning) {
                            "Reading audio files and their tags."
                        } else {
                            "No playable audio files were found in this folder.\n" +
                                "Add music files, then rescan."
                        },
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            } else {
                items(
                    items = category.songs,
                    key = { it.path },
                    contentType = { "song" },
                ) { song ->
                    SongRow(
                        song = song,
                        controller = controller,
                        player = player,
                        onPlay = { player.play(song, category.songs) },
                        onEdit = { editingSong = song },
                    )
                }
            }
        }
    }

    editingSong?.let { song ->
        SongEditDialog(
            song = song,
            categoryId = category.id,
            controller = controller,
            onDismiss = { editingSong = null },
        )
    }

    if (renameOpen) {
        CategoryNameDialog(
            title = "Rename playlist",
            confirmLabel = "Rename",
            hint = "Give this playlist a new name.",
            initialName = category.name,
            onConfirm = { name ->
                controller.updateCategoryName(category.id, name)
                renameOpen = false
            },
            onDismiss = { renameOpen = false },
        )
    }

    if (deleteOpen) {
        AlertDialog(
            onDismissRequest = { deleteOpen = false },
            title = { Text("Delete playlist?") },
            text = {
                Text(
                    "This removes \"${category.name}\" and its ${category.songs.size} " +
                        "tracks from your library. The files on disk are not deleted.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        controller.deleteCategory(category.id)
                        if (!controller.isPathInLibrary(player.currentPath.orEmpty())) {
                            player.stop()
                        }
                        deleteOpen = false
                        onBack()
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteOpen = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun PlaylistHeader(
    category: Category,
    controller: LibraryController,
    onChangeCover: () -> Unit,
    onPlay: () -> Unit,
) {
    val hasArt = category.bannerRef != null || category.imageRef != null
    Box(modifier = Modifier.fillMaxWidth()) {
        if (hasArt) {
            CategoryBanner(
                category = category,
                controller = controller,
                modifier = Modifier.matchParentSize(),
            )
            // Darken the banner so the title and controls stay readable on
            // bright artwork.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.35f),
                                Color.Black.copy(alpha = 0.55f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                                MaterialTheme.colorScheme.background,
                            ),
                        ),
                    ),
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                MaterialTheme.colorScheme.background,
                            ),
                        ),
                    ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box {
                CategoryArt(
                    category = category,
                    controller = controller,
                    modifier = Modifier
                        .size(180.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onChangeCover),
                    corner = 10.dp,
                )
                Surface(
                    onClick = onChangeCover,
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(32.dp),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = MusicorIcons.Edit,
                            contentDescription = "Change playlist image",
                            tint = Color.White,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = category.name,
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Playlist · ${songCountLabel(category.songs.size)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (category.songs.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Surface(
                    onClick = onPlay,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(56.dp),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = MusicorIcons.Play,
                            contentDescription = "Play ${category.name}",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
