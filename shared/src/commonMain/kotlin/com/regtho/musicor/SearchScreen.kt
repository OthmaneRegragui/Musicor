package com.regtho.musicor

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** A song plus the playlist it belongs to, so a result can play the right queue. */
private data class SongHit(val song: Song, val category: Category)

private data class SearchResults(
    val playlists: List<Category>,
    val songs: List<SongHit>,
)

private val NoResults = SearchResults(emptyList(), emptyList())

/**
 * Spotify-style search: a pinned search field, a "Browse all" grid when the
 * field is empty, and a compact playlist/song result list while typing.
 */
@Composable
fun SearchScreen(
    controller: LibraryController,
    player: PlayerControllerHolder,
    onOpenCategory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    val categories = controller.categories
    val results = remember(query, categories) { searchLibrary(query, categories) }

    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = "Search",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            placeholder = { Text("Songs, artists, playlists") },
            leadingIcon = {
                Icon(
                    imageVector = MusicorIcons.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(
                            imageVector = MusicorIcons.Close,
                            contentDescription = "Clear search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
        )

        if (query.isBlank()) {
            BrowseAll(
                categories = categories,
                controller = controller,
                player = player,
                onOpenCategory = onOpenCategory,
                modifier = Modifier.weight(1f),
            )
        } else {
            SearchResultList(
                results = results,
                controller = controller,
                player = player,
                onOpenCategory = onOpenCategory,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BrowseAll(
    categories: List<Category>,
    controller: LibraryController,
    player: PlayerControllerHolder,
    onOpenCategory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(140.dp),
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        gridItems(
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
        if (categories.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                EmptyHint(
                    title = "Nothing to browse yet",
                    message = "Add a music folder to start building your library.",
                )
            }
        }
    }
}

@Composable
private fun SearchResultList(
    results: SearchResults,
    controller: LibraryController,
    player: PlayerControllerHolder,
    onOpenCategory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        if (results.playlists.isNotEmpty()) {
            item(key = "playlists_header") {
                ResultHeader("Playlists")
            }
            listItems(
                items = results.playlists,
                key = { "playlist_${it.id}" },
                contentType = { "playlist" },
            ) { category ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenCategory(category.id) }
                        .padding(horizontal = 20.dp, vertical = 8.dp),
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
                        )
                    }
                }
            }
        }

        if (results.songs.isNotEmpty()) {
            item(key = "songs_header") {
                ResultHeader("Songs")
            }
            listItems(
                items = results.songs,
                key = { "song_${it.song.path}" },
                contentType = { "song" },
            ) { hit ->
                SongRow(
                    song = hit.song,
                    controller = controller,
                    player = player,
                    onPlay = { player.play(hit.song, hit.category.songs) },
                )
            }
        }

        if (results.playlists.isEmpty() && results.songs.isEmpty()) {
            item(key = "no_results") {
                EmptyHint(
                    title = "No results found",
                    message = "Try a different song title, artist, or playlist name.",
                )
            }
        }
    }
}

@Composable
private fun ResultHeader(title: String) {
    Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(2.dp))
    }
}

private fun searchLibrary(query: String, categories: List<Category>): SearchResults {
    val needle = query.trim()
    if (needle.isEmpty()) return NoResults

    val playlists = ArrayList<Category>()
    val songs = ArrayList<SongHit>()
    for (category in categories) {
        if (category.name.contains(needle, ignoreCase = true)) {
            playlists += category
        }
        for (song in category.songs) {
            if (song.displayTitle.contains(needle, ignoreCase = true) ||
                song.displayArtist.contains(needle, ignoreCase = true)
            ) {
                songs += SongHit(song, category)
            }
        }
    }
    return SearchResults(playlists = playlists, songs = songs)
}
