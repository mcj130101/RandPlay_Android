package com.mcj130101.randplayer.ui.sources

import com.mcj130101.randplayer.util.SourceLocation
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.mcj130101.randplayer.data.smb.SourceProblem
import com.mcj130101.randplayer.ui.components.CompactIconButton
import com.mcj130101.randplayer.ui.components.EmptyState
import com.mcj130101.randplayer.ui.components.ScreenHeader
import com.mcj130101.randplayer.ui.components.StatusPill
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcj130101.randplayer.data.local.entity.SourceType
import com.mcj130101.randplayer.data.local.entity.SyncStatus
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import com.mcj130101.randplayer.ui.logs.LogsScreen
import com.mcj130101.randplayer.ui.logs.LogsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourcesScreen(
    viewModel: SourcesViewModel,
    onBrowse: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showFabMenu by remember { mutableStateOf(false) }

    var selectedSourceForDetail by remember { mutableStateOf<VideoSourceEntity?>(null) }
    var selectedSourceForLogs by remember { mutableStateOf<VideoSourceEntity?>(null) }
    
    var showAddSourceType by remember { mutableStateOf<SourceType?>(null) }
    var editSourceId by remember { mutableStateOf<String?>(null) }
    
    val detailSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val logsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val addEditSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            floatingActionButton = {
                SpeedDialFab(
                    expanded = showFabMenu,
                    onExpandedChange = { showFabMenu = it },
                    onLocalFolderClick = {
                        showAddSourceType = SourceType.LOCAL
                    },
                    onSmbShareClick = {
                        showAddSourceType = SourceType.SMB
                    }
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp),
            ) {
                ScreenHeader(
                    "Sources",
                    if (uiState.sources.isEmpty()) null else "Tap to browse"
                )

                if (uiState.sources.isEmpty()) {
                    if (!uiState.isLoading) {
                        EmptyState(Icons.Default.FolderOpen, "No sources yet", "Add a phone folder or a network share with the + button.")
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(uiState.sources, key = { it.id }) { source ->
                            SourceItem(
                                source = source,
                                onToggleEnabled = { enabled -> viewModel.toggleSourceEnabled(source.id, enabled) },
                                onDetail = { selectedSourceForDetail = source },
                                onBrowse = { onBrowse(source.id) }
                            )
                        }
                        item {
                            Spacer(modifier = Modifier.height(80.dp))
                        }
                    }
                }
            }
            // Above the list and below the menu: a tap anywhere outside closes the menu.
            if (showFabMenu) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { showFabMenu = false }
                )
            }
        }
    }
    
    if (selectedSourceForDetail != null) {
        ModalBottomSheet(
            onDismissRequest = { selectedSourceForDetail = null },
            sheetState = detailSheetState
        ) {
            val detailViewModel: SourceDetailViewModel = hiltViewModel(key = selectedSourceForDetail!!.id)
            androidx.compose.runtime.LaunchedEffect(selectedSourceForDetail!!.id) {
                detailViewModel.initialize(selectedSourceForDetail!!.id)
            }
            SourceDetailScreen(
                viewModel = detailViewModel,
                onNavigateBack = { selectedSourceForDetail = null },
                onEditSource = { id -> 
                    selectedSourceForDetail = null
                    editSourceId = id
                },
                onViewLogs = { id -> 
                    val src = uiState.sources.find { it.id == id }
                    if (src != null) {
                        selectedSourceForDetail = null
                        selectedSourceForLogs = src
                    }
                },
                onBrowse = { id -> 
                    selectedSourceForDetail = null
                    onBrowse(id) 
                }
            )
        }
    }
    
    if (selectedSourceForLogs != null) {
        ModalBottomSheet(
            onDismissRequest = { selectedSourceForLogs = null },
            sheetState = logsSheetState
        ) {
            val logsViewModel: LogsViewModel = hiltViewModel(key = selectedSourceForLogs!!.id)
            androidx.compose.runtime.LaunchedEffect(selectedSourceForLogs!!.id) {
                logsViewModel.selectSource(selectedSourceForLogs!!.id)
            }
            LogsScreen(
                viewModel = logsViewModel
            )
        }
    }
    
    if (showAddSourceType != null || editSourceId != null) {
        ModalBottomSheet(
            onDismissRequest = { 
                showAddSourceType = null
                editSourceId = null
            },
            sheetState = addEditSheetState
        ) {
            val addEditViewModel: SourceEditorViewModel = hiltViewModel(key = editSourceId ?: "new")
            androidx.compose.runtime.LaunchedEffect(editSourceId, showAddSourceType) {
                if (editSourceId != null) {
                    addEditViewModel.loadSource(editSourceId!!)
                } else if (showAddSourceType != null) {
                    addEditViewModel.setType(showAddSourceType!!)
                }
            }
            AddSourceScreen(
                viewModel = addEditViewModel,
                onNavigateBack = { 
                    showAddSourceType = null
                    editSourceId = null
                }
            )
        }
    }
}

@Composable
private fun SpeedDialFab(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onLocalFolderClick: () -> Unit,
    onSmbShareClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
    ) {
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }) + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }) + scaleOut(targetScale = 0.8f)
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Option 1: Local Folder
                SpeedDialItem(
                    icon = Icons.Outlined.FolderOpen,
                    label = "Phone folder",
                    onClick = {
                        onExpandedChange(false)
                        onLocalFolderClick()
                    }
                )

                // Option 2: SMB Share
                SpeedDialItem(
                    icon = Icons.Outlined.Cloud,
                    label = "Network share (SMB)",
                    onClick = {
                        onExpandedChange(false)
                        onSmbShareClick()
                    }
                )
            }
        }

        // Main FAB Button
        Surface(
            onClick = { onExpandedChange(!expanded) },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shadowElevation = 6.dp,
            modifier = Modifier.size(52.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                val rotation by animateFloatAsState(
                    targetValue = if (expanded) 135f else 0f,
                    animationSpec = spring(stiffness = Spring.StiffnessLow),
                    label = "fab_rotation"
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.Close else Icons.Default.Add,
                    contentDescription = if (expanded) "Close menu" else "Add source menu",
                    modifier = Modifier
                        .size(24.dp)
                        .graphicsLayer {
                            rotationZ = if (expanded) 0f else rotation
                        }
                )
            }
        }
    }
}

@Composable
private fun SpeedDialItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
        modifier = Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(8.dp),
            shadowElevation = 4.dp,
            modifier = Modifier.padding(end = 12.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 6.dp,
            modifier = Modifier
                .padding(end = 6.dp)
                .size(46.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

/** Where the source is and whether it works; also used by the detail sheet. */
@Composable
fun SourceStatus(source: VideoSourceEntity) {
    val colors = MaterialTheme.colorScheme
    val problem = SourceProblem.fromCode(source.lastSyncError)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        StatusPill(if (source.type == SourceType.LOCAL) "Phone" else "Network", colors.secondaryContainer, colors.onSecondaryContainer)
        when {
            !source.enabled -> StatusPill("Off", colors.surfaceContainerHighest, colors.onSurfaceVariant)
            problem != null -> StatusPill(problem.code, colors.errorContainer, colors.onErrorContainer)
            source.lastSyncStatus == SyncStatus.SYNCING -> StatusPill("Syncing…", colors.tertiaryContainer, colors.onTertiaryContainer)
            source.lastSyncStatus == SyncStatus.OFFLINE -> StatusPill("Offline", colors.errorContainer, colors.onErrorContainer)
            source.lastSyncStatus == SyncStatus.ERROR -> StatusPill("Sync failed", colors.errorContainer, colors.onErrorContainer)
            else -> StatusPill("Ready", colors.primaryContainer, colors.onPrimaryContainer)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SourceItem(
    source: VideoSourceEntity,
    onToggleEnabled: (Boolean) -> Unit,
    onDetail: () -> Unit,
    onBrowse: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
            .combinedClickable(onClick = onBrowse, onLongClick = onDetail, onLongClickLabel = "Source details")
            .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (source.type == SourceType.LOCAL) Icons.Default.FolderOpen else Icons.Default.SettingsEthernet,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = source.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = SourceLocation.readable(source.location),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            SourceStatus(source)
        }
        Switch(
            checked = source.enabled,
            onCheckedChange = onToggleEnabled,
            modifier = Modifier.scale(0.8f).semantics { contentDescription = "Use ${source.name}" }
        )
        CompactIconButton(Icons.Default.MoreVert, "Details of ${source.name}", onClick = onDetail, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
