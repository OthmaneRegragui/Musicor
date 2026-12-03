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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Spotify-style "Your Library" tab: a create row followed by playlist rows. */
@Composable
fun LibraryScreen(
    controller: LibraryController,
    player: PlayerControllerHolder,
    onOpenCategory: (String) -> Unit,
    onAddLibrary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var renameTarget by remember { mutableStateOf<Category?>(null) }
    var deleteTarget by remember { mutableStateOf<Category?>(null) }
    var coverTargetId by remember { mutableStateOf<String?>(null) }
    val categories = controller.categories

    val pickCover = rememberImagePicker { picked ->
        val id = coverTargetId
        if (picked != null && id != null) controller.setCategoryImage(id, picked.bytes)
        coverTargetId = null
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Your Library",
            subtitle = if (categories.isEmpty()) {
                "Add a music folder to get started"
            } else {
                "${categories.size} playlist${if (categories.size == 1) "" else "s"} · " +
                    songCountLabel(categories.sumOf { it.songs.size })
            },
            showProgress = controller.isScanning,
            trailing = {
                AddActionButton(onClick = onAddLibrary, contentDescription = "Add music folder")
            },
        )

        if (categories.isEmpty()) {
            EmptyLibrary(onAddLibrary = onAddLibrary, modifier = Modifier.weight(1f))
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                item(key = "create") {
                    CreateLibraryRow(onClick = onAddLibrary)
                }
                items(categories, key = { it.id }, contentType = { "playlist" }) { category ->
                    LibraryRow(
                        category = category,
                        controller = controller,
                        player = player,
                        onOpen = { onOpenCategory(category.id) },
                        onChangeCover = {
                            coverTargetId = category.id
                            pickCover()
                        },
                        onRename = { renameTarget = category },
                        onDelete = { deleteTarget = category },
                    )
                }
            }
        }
    }

    renameTarget?.let { category ->
        CategoryNameDialog(
            title = "Rename playlist",
            confirmLabel = "Rename",
            hint = "Give this playlist a new name.",
            initialName = category.name,
            onConfirm = { name ->
                controller.updateCategoryName(category.id, name)
                renameTarget = null
            },
            onDismiss = { renameTarget = null },
        )
    }

    deleteTarget?.let { category ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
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
                        deleteTarget = null
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun CreateLibraryRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MusicorIcons.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("Add music folder", style = MaterialTheme.typography.bodyLarge)
            Text(
                "Scan MP3s or WAVs into a new playlist",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LibraryRow(
    category: Category,
    controller: LibraryController,
    player: PlayerControllerHolder,
    onOpen: () -> Unit,
    onChangeCover: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember(category.id) { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryArt(
            category = category,
            controller = controller,
            modifier = Modifier.size(52.dp),
            corner = 6.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = category.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Playlist · ${songCountLabel(category.songs.size)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(4.dp))
        IconButton(
            onClick = {
                category.songs.firstOrNull()?.let { first ->
                    player.play(first, category.songs)
                }
            },
        ) {
            Icon(
                imageVector = MusicorIcons.Play,
                contentDescription = "Play ${category.name}",
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(
                    imageVector = MusicorIcons.More,
                    contentDescription = "More options for ${category.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("Change playlist image") },
                    onClick = {
                        menuOpen = false
                        onChangeCover()
                    },
                )
                if (category.imageRef != null) {
                    DropdownMenuItem(
                        text = { Text("Reset playlist image") },
                        onClick = {
                            menuOpen = false
                            controller.removeCategoryImage(category.id)
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Rename playlist") },
                    onClick = {
                        menuOpen = false
                        onRename()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Delete playlist", color = MaterialTheme.colorScheme.error) },
                    onClick = {
                        menuOpen = false
                        onDelete()
                    },
                )
            }
        }
    }
}

@Composable
private fun EmptyLibrary(onAddLibrary: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Icon(
            imageVector = MusicorIcons.Folder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(72.dp),
        )
        Spacer(Modifier.size(16.dp))
        Text("Your library is empty", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.size(8.dp))
        Text(
            "Add a music folder. Each folder becomes a playlist that you can " +
                "name, rename, scan and play.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.size(20.dp))
        Button(onClick = onAddLibrary) {
            Icon(
                imageVector = MusicorIcons.Add,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("Add music folder")
        }
        Spacer(Modifier.weight(1f))
    }
}
