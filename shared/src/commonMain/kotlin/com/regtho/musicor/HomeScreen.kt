package com.regtho.musicor

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Spotify-style home: a greeting header and a two-column grid of the user's
 * playlists. Tapping a cover opens the playlist; the round button starts it.
 */
@Composable
fun HomeScreen(
    controller: LibraryController,
    player: PlayerControllerHolder,
    onOpenCategory: (String) -> Unit,
    onAddLibrary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val categories = controller.categories

    LazyVerticalGrid(
        columns = GridCells.Adaptive(140.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "header") {
            HomeHeader(
                isScanning = controller.isScanning,
                onAddLibrary = onAddLibrary,
            )
        }

        if (categories.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                EmptyHome(onAddLibrary = onAddLibrary)
            }
        } else {
            item(span = { GridItemSpan(maxLineSpan) }, key = "section") {
                Column(modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)) {
                    Text("Your playlists", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "${categories.size} playlist${if (categories.size == 1) "" else "s"} · " +
                            songCountLabel(categories.sumOf { it.songs.size }),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(
                items = categories,
                key = { it.id },
                contentType = { "playlist" },
            ) { category ->
                PlaylistCard(
                    category = category,
                    controller = controller,
                    player = player,
                    onOpen = { onOpenCategory(category.id) },
                )
            }
        }
    }
}

@Composable
private fun HomeHeader(
    isScanning: Boolean,
    onAddLibrary: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = MusicorIcons.Logo,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text("Musicor", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.weight(1f))
            if (isScanning) {
                CircularProgressIndicatorCompat()
                Spacer(Modifier.width(10.dp))
            }
            AddActionButton(onClick = onAddLibrary, contentDescription = "Add music folder")
        }
        Spacer(Modifier.height(18.dp))
        Text("Welcome back", style = MaterialTheme.typography.headlineMedium)
        Text(
            text = "Your music, right where you left it.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyHome(onAddLibrary: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = MusicorIcons.Folder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(72.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text("Your library is empty", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Add a folder of MP3s or WAVs. Each folder becomes a playlist " +
                "you can name, rescan, and play.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onAddLibrary) {
            Icon(
                imageVector = MusicorIcons.Add,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("Add music folder")
        }
    }
}
