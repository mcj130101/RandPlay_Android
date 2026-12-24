package com.mcj130101.randplayer.ui.explorer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcj130101.randplayer.R
import com.mcj130101.randplayer.data.local.dao.VideoFlags
import com.mcj130101.randplayer.data.smb.LocalHosts
import com.mcj130101.randplayer.data.smb.SourceProblem
import com.mcj130101.randplayer.domain.browser.BrowserFileItem
import com.mcj130101.randplayer.ui.access.SourceAccessSheet
import com.mcj130101.randplayer.ui.components.ActionSheet
import com.mcj130101.randplayer.ui.components.CompactIconButton
import com.mcj130101.randplayer.ui.components.ConfirmDialog
import com.mcj130101.randplayer.ui.components.EmptyState
import com.mcj130101.randplayer.ui.components.LocalSnackbar
import com.mcj130101.randplayer.ui.components.MediaRow
import com.mcj130101.randplayer.ui.components.PillChip
import com.mcj130101.randplayer.ui.components.SearchPill
import com.mcj130101.randplayer.ui.components.SheetAction
import com.mcj130101.randplayer.ui.components.SortSheet
import com.mcj130101.randplayer.ui.components.VideoGridCard
import com.mcj130101.randplayer.ui.components.VideoGridMinCell
import com.mcj130101.randplayer.ui.components.VideoThumbnail
import com.mcj130101.randplayer.ui.components.ViewModeButton
import com.mcj130101.randplayer.util.formatFileSize
import com.mcj130101.randplayer.util.formatShortDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExplorerScreen(
    viewModel: ExplorerViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val grid by viewModel.gridView.collectAsStateWithLifecycle()
    var searching by rememberSaveable { mutableStateOf(false) }
    var showSort by remember { mutableStateOf(false) }
    var showNewFolder by remember { mutableStateOf(false) }
    var showAccess by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<BrowserFileItem?>(null) }
    var fileToRename by remember { mutableStateOf<BrowserFileItem?>(null) }
    var fileToDelete by remember { mutableStateOf<BrowserFileItem?>(null) }

    val snackbar = LocalSnackbar.current
    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(it) } }
    // Ask right away; the page underneath keeps a button for whoever closes the sheet.
    LaunchedEffect(uiState.problem) { if (uiState.problem != null) showAccess = true }

    fun closeSearch() {
        searching = false
        viewModel.setSearchQuery("")
    }
    val goBack = { if (searching) closeSearch() else if (!viewModel.goUp()) onBack() }
    BackHandler(onBack = goBack)

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CompactIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), onClick = goBack)
            if (searching) {
                SearchPill(
                    query = uiState.searchQuery,
                    onQueryChange = viewModel::setSearchQuery,
                    placeholder = "Search this source",
                    autoFocus = uiState.searchQuery.isEmpty(),
                    onClose = ::closeSearch,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
            } else {
                Text(
                    uiState.breadcrumbs.lastOrNull()?.name ?: uiState.source?.name ?: stringResource(R.string.explorer),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                CompactIconButton(Icons.Rounded.Search, "Search", onClick = { searching = true })
                CompactIconButton(
                    Icons.Rounded.CreateNewFolder, "New folder",
                    onClick = { showNewFolder = true },
                    enabled = uiState.problem == null && uiState.error == null
                )
                ViewModeButton(grid = grid, onToggle = viewModel::toggleGridView)
            }
        }

        if (uiState.breadcrumbs.size > 1 && !searching) Breadcrumbs(uiState.breadcrumbs, viewModel::navigateTo)

        if (uiState.problem == null && uiState.error == null) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    summary(uiState),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                PillChip(
                    uiState.sortOrder.label,
                    onClick = { showSort = true },
                    icon = Icons.AutoMirrored.Rounded.Sort,
                    dropdown = true
                )
            }
        }

        // First load of a folder; a refresh of visible files shows the pull indicator instead.
        val busy = uiState.isSearching || (uiState.isLoading && uiState.files.isEmpty())
        Box(Modifier.fillMaxWidth().height(2.dp)) { if (busy) LinearProgressIndicator(Modifier.fillMaxSize()) }

        PullToRefreshBox(
            isRefreshing = uiState.isLoading && uiState.files.isNotEmpty(),
            onRefresh = viewModel::refreshFiles,
            modifier = Modifier.fillMaxSize()
        ) {
            val problem = uiState.problem
            val error = uiState.error
            when {
                problem != null -> AccessNeeded(problem, uiState, onFix = { showAccess = true })
                error != null -> EmptyState(
                    Icons.Rounded.CloudOff, "Couldn't open this folder", error,
                    actionLabel = stringResource(R.string.retry), onAction = viewModel::refreshFiles
                )
                uiState.displayFiles.isEmpty() -> if (!busy) {
                    if (uiState.searchQuery.isNotBlank()) {
                        EmptyState(Icons.Rounded.SearchOff, "No matches", "Nothing in this source is called “${uiState.searchQuery.trim()}”.")
                    } else {
                        EmptyState(Icons.Rounded.FolderOpen, "This folder is empty", "Pull down to check again.")
                    }
                }
                else -> FileList(
                    uiState, grid,
                    onOpen = { if (it.isDirectory) viewModel.navigateTo(it.path) else viewModel.playFile(it) },
                    onMenu = { menuFor = it }
                )
            }
        }
    }

    val source = uiState.source
    val problem = uiState.problem
    if (showAccess && source != null && problem != null) {
        SourceAccessSheet(
            sourceId = source.id,
            problem = problem,
            onResolved = { showAccess = false; viewModel.onAccessRestored() },
            onDismiss = { showAccess = false }
        )
    }

    if (showSort) {
        SortSheet(SortOrder.entries, uiState.sortOrder, { it.label }, viewModel::setSortOrder) { showSort = false }
    }

    menuFor?.let { file ->
        FileActions(
            file, uiState.flags[file.id], isVideo = uiState.isVideo(file),
            onDismiss = { menuFor = null },
            onPlay = { viewModel.playFile(file) },
            onToggleFavorite = { viewModel.toggleFavorite(file) },
            onToggleExclude = { viewModel.toggleExclude(file) },
            onRename = { fileToRename = file },
            onDelete = { fileToDelete = file }
        )
    }

    if (showNewFolder) {
        NameDialog("New folder", confirmLabel = "Create", onDismiss = { showNewFolder = false }) {
            viewModel.createDirectory(it)
            showNewFolder = false
        }
    }

    fileToRename?.let { file ->
        // The ending stays fixed: changing it by accident would make a video unplayable.
        val ext = if (file.isDirectory || '.' !in file.name) "" else "." + file.name.substringAfterLast('.')
        NameDialog("Rename", confirmLabel = "Rename", initial = file.name.removeSuffix(ext), suffix = ext, onDismiss = { fileToRename = null }) {
            viewModel.renameFile(file, it + ext)
            fileToRename = null
        }
    }

    fileToDelete?.let { file ->
        ConfirmDialog(
            title = if (file.isDirectory) "Delete folder?" else "Delete file?",
            text = if (file.isDirectory) "“${file.name}” and everything in it will be deleted for good."
            else "“${file.name}” will be deleted for good.",
            confirmLabel = "Delete",
            onConfirm = { viewModel.deleteFile(file) },
            onDismiss = { fileToDelete = null }
        )
    }
}

private fun summary(state: ExplorerUiState): String {
    if (state.isLoading && state.files.isEmpty()) return "Loading…"
    if (state.searchQuery.isNotBlank()) return count(state.displayFiles.size, "result")
    val folders = state.files.count { it.isDirectory }
    val videos = state.files.count(state::isVideo)
    val other = state.files.size - folders - videos
    return listOfNotNull(
        count(folders, "folder").takeIf { folders > 0 },
        count(videos, "video").takeIf { videos > 0 },
        "$other other".takeIf { other > 0 }
    ).joinToString(" · ")
}

private fun count(n: Int, noun: String) = if (n == 1) "1 $noun" else "$n ${noun}s"

@Composable
private fun Breadcrumbs(crumbs: List<PathStep>, onOpen: (String) -> Unit) {
    val listState = rememberLazyListState()
    // Deep paths: keep the current folder in view.
    LaunchedEffect(crumbs) { listState.scrollToItem(crumbs.lastIndex) }
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
    ) {
        itemsIndexed(crumbs, key = { _, c -> c.id }) { index, crumb ->
            val current = index == crumbs.lastIndex
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    crumb.name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                    color = if (current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !current) { onOpen(crumb.id) }
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                )
                if (!current) {
                    Icon(
                        Icons.Rounded.ChevronRight, null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AccessNeeded(problem: SourceProblem, state: ExplorerUiState, onFix: () -> Unit) {
    val name = state.source?.name.orEmpty()
    when (problem) {
        SourceProblem.SIGN_IN -> EmptyState(
            Icons.Rounded.Lock, "Sign in to open $name",
            "${LocalHosts.hostOf(state.source?.location.orEmpty())} needs a username and password.",
            actionLabel = stringResource(R.string.access_sign_in), onAction = onFix
        )
        SourceProblem.LOCAL_NETWORK -> EmptyState(
            Icons.Rounded.Lan, stringResource(R.string.access_network_title),
            stringResource(R.string.access_network_text, name),
            actionLabel = stringResource(R.string.access_network_allow), onAction = onFix
        )
        SourceProblem.FOLDER -> EmptyState(
            Icons.Rounded.FolderOpen, stringResource(R.string.access_folder_title),
            stringResource(R.string.error_folder_needed),
            actionLabel = stringResource(R.string.access_folder_choose), onAction = onFix
        )
    }
}

@Composable
private fun FileList(
    state: ExplorerUiState,
    grid: Boolean,
    onOpen: (BrowserFileItem) -> Unit,
    onMenu: (BrowserFileItem) -> Unit
) {
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp
    // List rows end in a button with its own margin; grid thumbnails need the full one.
    val padding = PaddingValues(start = 16.dp, end = if (grid) 16.dp else 8.dp, top = 4.dp, bottom = bottom)
    // Remembers the scroll position of every folder, so going back up lands where you left.
    rememberSaveableStateHolder().SaveableStateProvider("${state.currentPath}|$grid|${state.searchQuery.isNotBlank()}") {
        if (grid) {
            val (folders, files) = state.displayFiles.partition { it.isDirectory }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(VideoGridMinCell),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = padding,
                modifier = Modifier.fillMaxSize()
            ) {
                items(folders, key = { it.id }, contentType = { "folder" }, span = { GridItemSpan(maxLineSpan) }) {
                    FileRow(it, state, onOpen, onMenu)
                }
                items(files, key = { it.id }, contentType = { "file" }) { file ->
                    if (state.flags[file.id] != null) {
                        VideoGridCard(
                            videoId = file.id,
                            title = file.name,
                            subtitle = subtitle(file),
                            onClick = { onOpen(file) },
                            onLongClick = { onMenu(file) }
                        ) { FileTrailing(file, state.flags[file.id], onMenu) }
                    } else FileRow(file, state, onOpen, onMenu)
                }
            }
        } else {
            LazyColumn(contentPadding = padding, modifier = Modifier.fillMaxSize()) {
                items(state.displayFiles, key = { it.id }, contentType = { it.isDirectory }) { FileRow(it, state, onOpen, onMenu) }
            }
        }
    }
}

@Composable
private fun FileRow(
    file: BrowserFileItem,
    state: ExplorerUiState,
    onOpen: (BrowserFileItem) -> Unit,
    onMenu: (BrowserFileItem) -> Unit
) {
    val flags = state.flags[file.id]
    MediaRow(
        title = file.name,
        subtitle = subtitle(file),
        titleLines = if (file.isDirectory) 1 else 2,
        onClick = { onOpen(file) },
        onLongClick = { onMenu(file) },
        leading = {
            if (flags != null && !file.isDirectory) {
                VideoThumbnail(file.id, Modifier.size(width = 72.dp, height = 42.dp))
            } else {
                Box(
                    Modifier
                        .size(width = if (file.isDirectory) 40.dp else 72.dp, height = if (file.isDirectory) 36.dp else 42.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(fileIcon(file, state.isVideo(file)), null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }
        },
        trailing = { FileTrailing(file, flags, onMenu) }
    )
}

@Composable
private fun RowScope.FileTrailing(file: BrowserFileItem, flags: VideoFlags?, onMenu: (BrowserFileItem) -> Unit) {
    if (flags?.isExcluded == true) {
        Icon(Icons.Rounded.Block, "Not picked by the dice", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
    }
    if (flags?.isFavorite == true) {
        Icon(Icons.Default.Favorite, "Liked", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp).size(14.dp))
    }
    CompactIconButton(
        Icons.Rounded.MoreVert, "More options for ${file.name}",
        onClick = { onMenu(file) },
        tint = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

private fun subtitle(file: BrowserFileItem): String = listOfNotNull(
    if (file.isDirectory) null else formatFileSize(file.size),
    if (file.lastModified > 0) formatShortDate(file.lastModified) else null,
    file.folder?.takeIf { it.isNotEmpty() }
).joinToString(" · ")

private fun fileIcon(file: BrowserFileItem, isVideo: Boolean): ImageVector = when {
    file.isDirectory -> Icons.Rounded.Folder
    isVideo -> Icons.Rounded.Movie
    else -> when (file.name.substringAfterLast('.', "").lowercase()) {
        "mp3", "wav", "ogg", "flac", "m4a", "aac", "opus" -> Icons.Rounded.Audiotrack
        "jpg", "jpeg", "png", "gif", "webp", "heic", "avif" -> Icons.Rounded.Image
        else -> Icons.AutoMirrored.Rounded.InsertDriveFile
    }
}

@Composable
private fun FileActions(
    file: BrowserFileItem,
    flags: VideoFlags?,
    isVideo: Boolean,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleExclude: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    fun run(action: () -> Unit) = { onDismiss(); action() }
    ActionSheet(file.name, subtitle(file).ifEmpty { null }, onDismiss) {
        if (isVideo) {
            val liked = flags?.isFavorite == true
            val excluded = flags?.isExcluded == true
            SheetAction(Icons.Rounded.PlayArrow, "Play", run(onPlay))
            SheetAction(
                if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                stringResource(if (liked) R.string.unlike else R.string.like), run(onToggleFavorite)
            )
            SheetAction(
                if (excluded) Icons.Rounded.Casino else Icons.Rounded.Block,
                if (excluded) "Let the dice pick it" else "Don't let the dice pick it", run(onToggleExclude)
            )
        }
        SheetAction(Icons.Rounded.Edit, "Rename", run(onRename))
        SheetAction(Icons.Rounded.Delete, "Delete", run(onDelete), tint = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun NameDialog(
    title: String,
    confirmLabel: String,
    initial: String = "",
    suffix: String = "",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    val name = text.trim()
    val invalid = name.any { it in "\\/:*?\"<>|" }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                suffix = if (suffix.isEmpty()) null else ({ Text(suffix) }),
                isError = invalid,
                supportingText = if (invalid) ({ Text("Names can't contain \\ / : * ? \" < > |") }) else null,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotEmpty() && !invalid && name != initial) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        shape = RoundedCornerShape(20.dp)
    )
}
