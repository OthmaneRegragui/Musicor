@file:OptIn(ExperimentalComposeUiApi::class)

package com.regtho.musicor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private enum class AppTab(val label: String, val icon: ImageVector) {
    Home("Home", MusicorIcons.Home),
    Search("Search", MusicorIcons.Search),
    Library("Library", MusicorIcons.Library),
}

@Composable
fun App(
    player: PlayerControllerHolder? = null,
    openTrackRequest: Pair<String, Long>? = null,
) {
    AppTheme {
        val controller = remember { LibraryController() }
        val player = remember(player) { player ?: PlayerControllerHolder() }
        val scope = rememberCoroutineScope()
        // Reading the library here keeps the whole navigation shell in sync
        // when a playlist is renamed, rescanned, added, or deleted.
        val library = controller.library
        var selectedTab by remember { mutableStateOf(AppTab.Home) }
        var selectedCategoryId by remember { mutableStateOf<String?>(null) }
        var nowPlayingOpen by remember { mutableStateOf(false) }
        // Deep-linked song to scroll to once its playlist is on screen:
        // (track path, nonce). The nonce makes repeat clicks re-scroll.
        var scrollToSong by remember { mutableStateOf<Pair<String, Long>?>(null) }
        var pendingFolder by remember { mutableStateOf<PickedFolder?>(null) }
        val pickFolder = rememberFolderPicker { picked ->
            if (picked != null) pendingFolder = picked
        }

        // Tap on the playback notification: open the playlist that contains
        // the current track and scroll to it.
        LaunchedEffect(openTrackRequest) {
            val request = openTrackRequest ?: return@LaunchedEffect
            val category = controller.categoryForPath(request.first)
            if (category != null) {
                selectedTab = AppTab.Library
                selectedCategoryId = category.id
                scrollToSong = request
                nowPlayingOpen = false
            }
        }

        // If the open playlist disappears (deleted from elsewhere), fall back
        // to the tab instead of leaving the back handler armed.
        LaunchedEffect(selectedCategoryId, library) {
            val id = selectedCategoryId ?: return@LaunchedEffect
            if (library.categories.none { it.id == id }) selectedCategoryId = null
        }

        // System back (Android gesture/hardware back, iOS back swipe) closes
        // the now-playing sheet first, then returns from a playlist to the
        // tab it was opened from; on a tab it falls through to the platform.
        BackHandler(enabled = nowPlayingOpen) {
            nowPlayingOpen = false
        }
        BackHandler(enabled = !nowPlayingOpen && selectedCategoryId != null) {
            selectedCategoryId = null
        }

        // Check once at startup whether a newer release exists; the dialog
        // offers to download and open it. Silent when offline or up to date.
        var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
        var updateState by remember { mutableStateOf<UpdateDownloadState>(UpdateDownloadState.Idle) }
        // Set while the user is away in the system install-permission screen,
        // so the update is picked back up on the way back.
        var awaitingInstallPermission by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            updateInfo = runCatching { UpdateChecker().check(currentAppVersion()) }.getOrNull()
        }

        // Reload the last session without auto-playing; pressing play resumes
        // from where the previous track left off.
        LaunchedEffect(Unit) {
            player.restoreLastSession { controller.findSongByPath(it) }
        }

        // Keep the last session refreshed: immediately on track changes and
        // every few seconds while a track is loaded, plus one final write
        // when the app shuts down.
        DisposableEffect(Unit) {
            onDispose { player.savePlaybackState() }
        }
        LaunchedEffect(player.currentPath) {
            while (player.currentPath != null) {
                player.savePlaybackState()
                delay(3_000)
            }
        }

        PlayerKeyboardShortcuts(player = player) {
            // Provide the theme's content color to everything outside the
            // Scaffold too (notably the full-screen Now Playing overlay), so
            // icons and titles default to light text instead of black.
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
            ) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.background)
                                .windowInsetsPadding(
                                    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom),
                                ),
                        ) {
                            if (player.currentPath != null) {
                                MiniPlayer(
                                    player = player,
                                    controller = controller,
                                    onExpand = { nowPlayingOpen = true },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                            MusicorBottomBar(
                                selected = selectedTab,
                                onSelect = { tab ->
                                    selectedTab = tab
                                    selectedCategoryId = null
                                },
                            )
                        }
                    },
                ) { innerPadding ->
                    val pageModifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)

                    val openCategory = selectedCategoryId?.let { id ->
                        library.categories.firstOrNull { it.id == id }
                    }
                    if (openCategory != null) {
                        CategoryScreen(
                            category = openCategory,
                            controller = controller,
                            player = player,
                            scope = scope,
                            onBack = { selectedCategoryId = null },
                            scrollToSong = scrollToSong,
                            modifier = pageModifier,
                        )
                    } else {
                        val openPlaylist: (String) -> Unit = { id ->
                            selectedCategoryId = id
                        }
                        when (selectedTab) {
                            AppTab.Home -> HomeScreen(
                                controller = controller,
                                player = player,
                                onOpenCategory = openPlaylist,
                                onAddLibrary = pickFolder,
                                modifier = pageModifier,
                            )

                            AppTab.Search -> SearchScreen(
                                controller = controller,
                                player = player,
                                onOpenCategory = openPlaylist,
                                modifier = pageModifier,
                            )

                            AppTab.Library -> LibraryScreen(
                                controller = controller,
                                player = player,
                                onOpenCategory = openPlaylist,
                                onAddLibrary = pickFolder,
                                modifier = pageModifier,
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = nowPlayingOpen && player.currentPath != null,
                    modifier = Modifier.fillMaxSize(),
                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                ) {
                    NowPlayingScreen(
                        player = player,
                        controller = controller,
                        onClose = { nowPlayingOpen = false },
                        onOpenPlaylist = { id ->
                            nowPlayingOpen = false
                            selectedTab = AppTab.Library
                            selectedCategoryId = id
                        },
                    )
                }
            }
        }

        pendingFolder?.let { folder ->
            CategoryNameDialog(
                title = "New playlist",
                confirmLabel = "Add playlist",
                hint = "Folder selected. Pick a name for this playlist, or keep the suggested one.",
                initialName = folder.displayName ?: "",
                onConfirm = { name ->
                    val id = controller.addCategory(folder, name)
                    if (id != null) {
                        selectedTab = AppTab.Library
                        selectedCategoryId = id
                        scope.launch { controller.scanCategory(id) }
                    }
                    pendingFolder = null
                },
                onDismiss = { pendingFolder = null },
            )
        }

        val info = updateInfo
        // Hands the downloaded package to the installer, reporting back
        // whether the installer is on screen, still blocked on a permission,
        // or simply not available.
        fun installUpdate(filePath: String) {
            updateState = when (installDownloadedUpdate(filePath)) {
                UpdateInstallResult.Launched -> UpdateDownloadState.Installing(filePath)
                UpdateInstallResult.NeedsInstallPermission ->
                    UpdateDownloadState.NeedsInstallPermission(filePath)
                UpdateInstallResult.Failed ->
                    UpdateDownloadState.Failed("the package installer could not be opened.")
            }
        }
        if (info != null) {
            UpdateDialog(
                update = info,
                state = updateState,
                onDismiss = {
                    updateInfo = null
                    updateState = UpdateDownloadState.Idle
                },
                onDownload = {
                    val asset = info.asset ?: return@UpdateDialog
                    scope.launch {
                        updateState = UpdateDownloadState.Downloading(0, asset.sizeBytes)
                        // Download and install are separate steps, so a package
                        // that is already on disk is never downloaded twice.
                        when (val result = downloadToFile(asset.url, asset.fileName) { downloaded, total ->
                            updateState = UpdateDownloadState.Downloading(downloaded, total)
                        }) {
                            is UpdateDownloadResult.Ready -> installUpdate(result.filePath)
                            is UpdateDownloadResult.NeedsInstallPermission ->
                                updateState = UpdateDownloadState.NeedsInstallPermission(result.filePath)
                            is UpdateDownloadResult.Failed -> updateState = UpdateDownloadState.Failed(result.message)
                        }
                    }
                },
                onAllowInstall = {
                    if (openInstallPermissionSettings()) {
                        // Coming back from the system screen means the user has
                        // decided; the resume effect below retries the install.
                        awaitingInstallPermission = true
                    } else {
                        updateState = UpdateDownloadState.Failed(
                            "this device would not open the install permission screen.",
                        )
                    }
                },
                onInstall = {
                    // The installer can be dismissed or killed; the package is
                    // still on disk, so offer to hand it over again.
                    (updateState as? UpdateDownloadState.Installing)?.let { installUpdate(it.filePath) }
                },
            )
        }

        // After the visit to the system "install unknown apps" screen, pick the
        // update back up instead of leaving the user on a dead dialog.
        LifecycleResumeEffect(Unit) {
            if (awaitingInstallPermission) {
                awaitingInstallPermission = false
                val pending = updateState as? UpdateDownloadState.NeedsInstallPermission
                if (pending != null) installUpdate(pending.filePath)
            }
            onPauseOrDispose { }
        }
    }
}

@Composable
private fun MusicorBottomBar(
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        AppTab.entries.forEach { tab ->
            NavigationBarItem(
                selected = selected == tab,
                onClick = { onSelect(tab) },
                icon = {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                    )
                },
                label = { Text(tab.label) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onSurface,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    indicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

/**
 * Global player hotkeys: Space toggles play/pause, N goes to the next track,
 * P goes back to the previous one, and the left/right arrows seek by 10
 * seconds (hold the key to keep scrubbing). Held modifier keys and repeated
 * key events are ignored; the root is focusable and click-capturing so the
 * hotkeys keep working after the window or any control loses focus. Modal
 * dialogs run in their own window and keep their own keyboard input.
 */
@Composable
private fun PlayerKeyboardShortcuts(
    player: PlayerControllerHolder,
    content: @Composable () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    Box(
        modifier = Modifier
            .focusRequester(focusRequester)
            .focusable()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {}
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) {
                    return@onPreviewKeyEvent false
                }
                val action: (() -> Unit)? = when (event.key) {
                    Key.Spacebar -> { { player.togglePlayPause() } }
                    Key.N -> { { player.next() } }
                    Key.P -> { { player.previous() } }
                    Key.DirectionLeft -> { { player.seekBy(-10_000L) } }
                    Key.DirectionRight -> { { player.seekBy(10_000L) } }
                    else -> null
                }
                if (action == null) return@onPreviewKeyEvent false
                // Arrows scrub like a YouTube bar: a low throttle means holding
                // the key sweeps through the track smoothly (OS auto-repeat
                // retriggers each ~70ms instead of being dropped). Other
                // commands use a slightly longer debounce.
                val isScrub = event.key == Key.DirectionLeft || event.key == Key.DirectionRight
                val throttleMs = if (isScrub) 70L else 220L
                val heldFor = lastShortcutHandled[event.key]?.elapsedNow()?.inWholeMilliseconds ?: Long.MAX_VALUE
                if (heldFor in 0L until throttleMs) return@onPreviewKeyEvent true
                lastShortcutHandled[event.key] = TimeSource.Monotonic.markNow()
                action()
                true
            },
    ) {
        content()
    }
}

private val lastShortcutHandled = mutableMapOf<Key, TimeMark>()
