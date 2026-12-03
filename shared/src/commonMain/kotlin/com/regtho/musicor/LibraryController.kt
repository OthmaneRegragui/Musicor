package com.regtho.musicor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlin.random.Random

class LibraryController(private val storage: AppStorage = createAppStorage()) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private var libraryState by mutableStateOf(loadLibrary())

    /**
     * The current library snapshot. Every write also refreshes the lookup
     * indexes below, so song/category lookups stay O(1) instead of walking
     * every playlist on each composition (the player bar does this whenever
     * playback state changes).
     */
    var library: Library
        get() = libraryState
        private set(value) {
            if (value == libraryState) return
            libraryState = value
            rebuildIndex(value)
        }

    var isScanning by mutableStateOf(false)
        private set

    private var songsByPath: Map<String, Song> = emptyMap()
    private var categoriesById: Map<String, Category> = emptyMap()
    private var categoriesBySongPath: Map<String, Category> = emptyMap()

    init {
        rebuildIndex(libraryState)
    }

    private fun loadLibrary(): Library {
        val raw = storage.readText(LIBRARY_FILE) ?: return Library()
        return runCatching { json.decodeFromString(Library.serializer(), raw) }
            .getOrElse { Library() }
    }

    private fun persist() {
        storage.writeText(LIBRARY_FILE, json.encodeToString(Library.serializer(), library))
    }

    private fun rebuildIndex(source: Library) {
        val songs = HashMap<String, Song>(source.categories.sumOf { it.songs.size })
        val categories = HashMap<String, Category>(source.categories.size)
        val owners = HashMap<String, Category>(source.categories.size * 4)
        for (category in source.categories) {
            categories[category.id] = category
            for (song in category.songs) {
                // First occurrence wins, matching the old linear-scan behavior
                // when the same file appears in more than one folder.
                songs.putIfAbsent(song.path, song)
                owners.putIfAbsent(song.path, category)
            }
        }
        songsByPath = songs
        categoriesById = categories
        categoriesBySongPath = owners
    }

    val categories: List<Category>
        get() = libraryState.categories

    fun categoryById(id: String): Category? = categoriesById[id]

    fun isPathInLibrary(path: String): Boolean = categoriesBySongPath.containsKey(path)

    fun findSongByPath(path: String): Song? = songsByPath[path]

    /** Returns the category (playlist) that owns the given song path, if any. */
    fun categoryForPath(path: String): Category? = categoriesBySongPath[path]

    /** Adds a new category (or renames an existing one for the same folder) and returns its id. */
    fun addCategory(picked: PickedFolder, customName: String?): String? {
        val existing = library.categories.firstOrNull { it.folderUri == picked.uri }
        val name = customName?.takeIf { it.isNotBlank() }
            ?: picked.displayName?.takeIf { it.isNotBlank() }
            ?: "Music ${library.categories.size + 1}"
        val id = existing?.id ?: "cat_${kotlin.random.Random.nextLong().toString(16)}"
        val category = Category(id = id, name = name, folderUri = picked.uri)
        library = library.copy(
            categories = if (existing != null) {
                library.categories.map { if (it.id == id) it.copy(name = name) else it }
            } else {
                library.categories + category
            },
        )
        persist()
        return id
    }

    fun updateCategoryName(id: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        library = library.copy(
            categories = library.categories.map {
                if (it.id == id) it.copy(name = trimmed) else it
            },
        )
        persist()
    }

    fun deleteCategory(id: String) {
        val category = categoryById(id) ?: return
        category.songs.forEach { song -> song.imageRef?.let { storage.deleteArt(it) } }
        category.imageRef?.let { storage.deleteArt(it) }
        category.bannerRef?.let { storage.deleteArt(it) }
        library = library.copy(categories = library.categories.filterNot { it.id == id })
        persist()
    }

    /** Rescans a category folder and rebuilds its song list (tags re-extracted from files).
     * Scans are serialized so adding several folders in a row never silently drops one. */
    suspend fun scanCategory(id: String) {
        scanMutex.withLock {
            val category = categoryById(id) ?: return@withLock
            isScanning = true
            try {
                val scanned = scanFolderForSongs(category.folderUri)
                // Writing embedded covers and mapping a large folder is file
                // heavy; keep it off the main thread so the list stays fluid
                // while a scan runs.
                val songs = withContext(Dispatchers.Default) {
                    scanned.distinctBy { it.path }.map { scannedSong ->
                        val artRef = scannedSong.metadata?.artBytes?.let { bytes ->
                            if (bytes.isNotEmpty()) storage.saveArt(category.id, scannedSong.path, bytes) else null
                        }
                        Song(
                            path = scannedSong.path,
                            fileName = scannedSong.displayName,
                            title = scannedSong.metadata?.title?.takeIf { it.isNotBlank() },
                            artist = scannedSong.metadata?.artist?.takeIf { it.isNotBlank() },
                            releaseDate = scannedSong.metadata?.releaseDate?.takeIf { it.isNotBlank() },
                            imageRef = artRef,
                            artSource = if (artRef != null) ArtSource.EMBEDDED else ArtSource.NONE,
                        )
                    }
                }
                library = library.copy(
                    categories = library.categories.map {
                        if (it.id == id) it.copy(songs = songs) else it
                    },
                )
                persist()
            } finally {
                isScanning = false
            }
        }
    }

    fun updateSongInfo(
        categoryId: String,
        songPath: String,
        name: String,
        artist: String,
        releaseDate: String,
    ) {
        library = library.copy(
            categories = library.categories.map { category ->
                if (category.id != categoryId) category
                else category.copy(
                    songs = category.songs.map { song ->
                        if (song.path != songPath) song
                        else song.copy(
                            title = name.trim().ifEmpty { null },
                            artist = artist.trim().ifEmpty { null },
                            releaseDate = releaseDate.trim().ifEmpty { null },
                        )
                    },
                )
            },
        )
        persist()
    }

    fun setSongArt(categoryId: String, songPath: String, bytes: ByteArray) {
        val previous = categoryById(categoryId)?.songs
            ?.firstOrNull { it.path == songPath }
            ?.imageRef
        // Unique ref per save: reusing the old ref would keep serving the
        // stale bitmap from [ArtCache], making "Change image" look broken.
        val key = songPath + "#" + Random.nextLong().toULong().toString(16)
        val ref = storage.saveArt(categoryId, key, bytes)
        if (previous != null && previous != ref) storage.deleteArt(previous)
        library = library.copy(
            categories = library.categories.map { category ->
                if (category.id != categoryId) category
                else category.copy(
                    songs = category.songs.map { song ->
                        if (song.path != songPath) song
                        else song.copy(imageRef = ref, artSource = ArtSource.CUSTOM)
                    },
                )
            },
        )
        persist()
    }

    fun removeSongArt(categoryId: String, songPath: String) {
        val song = categoryById(categoryId)?.songs?.firstOrNull { it.path == songPath } ?: return
        song.imageRef?.let { storage.deleteArt(it) }
        library = library.copy(
            categories = library.categories.map { category ->
                if (category.id != categoryId) category
                else category.copy(
                    songs = category.songs.map { s ->
                        if (s.path != songPath) s
                        else s.copy(imageRef = null, artSource = ArtSource.NONE)
                    },
                )
            },
        )
        persist()
    }

    fun readArt(ref: String): ByteArray? = storage.readArt(ref)

    /**
     * Replaces the playlist cover. A fresh art ref is generated on every save
     * so cached bitmaps keyed by the old ref are never shown again.
     */
    fun setCategoryImage(categoryId: String, bytes: ByteArray) {
        replaceCategoryArt(categoryId, isBanner = false, bytes = bytes)
    }

    fun removeCategoryImage(categoryId: String) {
        val category = categoryById(categoryId) ?: return
        category.imageRef?.let { storage.deleteArt(it) }
        updateCategory(categoryId) { it.copy(imageRef = null) }
    }

    /** Sets the wide header image shown behind the playlist page. */
    fun setCategoryBanner(categoryId: String, bytes: ByteArray) {
        replaceCategoryArt(categoryId, isBanner = true, bytes = bytes)
    }

    fun removeCategoryBanner(categoryId: String) {
        val category = categoryById(categoryId) ?: return
        category.bannerRef?.let { storage.deleteArt(it) }
        updateCategory(categoryId) { it.copy(bannerRef = null) }
    }

    private fun replaceCategoryArt(categoryId: String, isBanner: Boolean, bytes: ByteArray) {
        val category = categoryById(categoryId) ?: return
        val key = (if (isBanner) CATEGORY_BANNER_KEY else CATEGORY_COVER_KEY) +
            "_" + Random.nextLong().toULong().toString(16)
        val ref = storage.saveArt(categoryId, key, bytes)
        val previous = if (isBanner) category.bannerRef else category.imageRef
        if (previous != null && previous != ref) storage.deleteArt(previous)
        updateCategory(categoryId) {
            if (isBanner) it.copy(bannerRef = ref) else it.copy(imageRef = ref)
        }
    }

    private fun updateCategory(categoryId: String, transform: (Category) -> Category) {
        library = library.copy(
            categories = library.categories.map {
                if (it.id == categoryId) transform(it) else it
            },
        )
        persist()
    }

    private val scanMutex = Mutex()

    private companion object {
        const val LIBRARY_FILE = "library.json"
        const val CATEGORY_COVER_KEY = "category_cover"
        const val CATEGORY_BANNER_KEY = "category_banner"
    }
}