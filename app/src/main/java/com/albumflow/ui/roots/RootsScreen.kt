package com.albumflow.ui.roots

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.albumflow.AppGraph
import com.albumflow.R
import com.albumflow.data.db.RootEntity
import com.albumflow.data.repo.AddRootResult
import com.albumflow.data.repo.AlbumRepository
import com.albumflow.data.scan.ScanState
import com.albumflow.ui.common.rememberRegrantDirectory
import com.albumflow.ui.components.AppDialog
import com.albumflow.ui.components.EmptyState
import com.albumflow.ui.components.SubPageTopBar
import com.albumflow.ui.components.illustration
import com.albumflow.ui.theme.AppSpacing
import com.albumflow.ui.theme.AppTextStyles
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 根目录管理页：加、删、补授权、单棵全量/增量重扫。 */
class RootsViewModel : ViewModel() {

    private val repository: AlbumRepository = AppGraph.repository

    val roots: StateFlow<List<RootEntity>> = repository.observeRoots()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val albumCountByRoot: StateFlow<Map<String, Int>> = repository.observeAlbums()
        .map { list -> list.groupingBy { it.rootTreeUri }.eachCount() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val scanState: StateFlow<ScanState> = AppGraph.scanManager.state

    private val _noWrite = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    val noWrite: StateFlow<Set<String>> = _noWrite

    suspend fun refreshPermissions() {
        _noWrite.value = repository.writeMissing().map { it.treeUri }.toSet()
    }

    fun remove(treeUri: String) {
        if (scanState.value is ScanState.Running) return
        viewModelScope.launch {
            repository.removeRoot(treeUri)
            refreshPermissions()
        }
    }

    fun rescan() {
        AppGraph.appScope.launch { AppGraph.scanManager.rescan() }
    }

    fun scanOnly(treeUri: String) {
        if (scanState.value is ScanState.Running) return
        AppGraph.appScope.launch { AppGraph.scanManager.scanOnlyRoot(treeUri) }
    }

    fun scanIncrementalOnly(treeUri: String) {
        if (scanState.value is ScanState.Running) return
        AppGraph.appScope.launch { AppGraph.scanManager.scanIncremental(treeUri) }
    }

    companion object {
        val Factory = viewModelFactory { initializer { RootsViewModel() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RootsScreen(onBack: () -> Unit) {
    val viewModel: RootsViewModel = viewModel(factory = RootsViewModel.Factory)
    val roots by viewModel.roots.collectAsStateWithLifecycle()
    val albumCountByRoot by viewModel.albumCountByRoot.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val noWrite by viewModel.noWrite.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }

    var removeTarget by remember { mutableStateOf<RootEntity?>(null) }
    var regrantTarget by remember { mutableStateOf<RootEntity?>(null) }

    val messageOverlap = stringResource(R.string.roots_overlap)
    val messageAdded = stringResource(R.string.roots_added)
    val messageAlready = stringResource(R.string.roots_already)

    val addLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (e: SecurityException) {
            // 个别系统不返回持久授权，先存下来，下次提示补
        }
        scope.launch {
            val result = AppGraph.repository.addRoot(uri)
            val message = when (result) {
                AddRootResult.ADDED -> messageAdded
                AddRootResult.ALREADY_ADDED -> messageAlready
                AddRootResult.OVERLAPS -> messageOverlap
            }
            snackbar.showSnackbar(message)
            if (result == AddRootResult.ADDED) {
                viewModel.refreshPermissions()
                viewModel.scanOnly(uri.toString())
            }
        }
    }

    val regrantLauncher = rememberRegrantDirectory {
        scope.launch {
            viewModel.refreshPermissions()
            regrantTarget = null
        }
    }

    LaunchedEffectOnce { viewModel.refreshPermissions() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SubPageTopBar(
                title = stringResource(R.string.roots_title),
                onBack = onBack,
                showDivider = scrolled,
                actions = {
                    TextButton(onClick = { addLauncher.launch(null) }) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.roots_add_short),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            Text(
                text = stringResource(R.string.roots_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md)
            )

            if (roots.isEmpty()) {
                EmptyState(
                    illustrationPainter = illustration(
                        R.drawable.illus_albums_empty_light,
                        R.drawable.illus_albums_empty_dark
                    ),
                    title = stringResource(R.string.roots_empty),
                    actionText = stringResource(R.string.roots_add),
                    onAction = { addLauncher.launch(null) }
                )
            } else {
                val running = scanState as? ScanState.Running
                val anyScanning = running != null
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = AppSpacing.xxl)
                ) {
                    itemsIndexed(items = roots, key = { _, it -> it.treeUri }) { index, root ->
                        val scanningThisRoot = running != null && running.rootTreeUri == root.treeUri
                        val albumCount = albumCountByRoot[root.treeUri] ?: 0
                        RootRow(
                            root = root,
                            albumCount = albumCount,
                            missingWrite = root.treeUri in noWrite,
                            scanning = scanningThisRoot,
                            actionsEnabled = !anyScanning,
                            showDivider = index + 1 < roots.size,
                            progressText = if (scanningThisRoot) {
                                val head = if ((running?.total ?: 0) > 0) {
                                    stringResource(
                                        R.string.scan_progress_albums,
                                        running?.current ?: 0,
                                        running?.total ?: 0
                                    )
                                } else {
                                    running?.phase.orEmpty()
                                }
                                val album = running?.albumName
                                if (album.isNullOrBlank()) head else "$head · 「$album」"
                            } else {
                                null
                            },
                            onRegrant = {
                                regrantTarget = root
                                regrantLauncher.launch(Uri.parse(root.treeUri))
                            },
                            onRemove = { removeTarget = root },
                            onRescan = { viewModel.scanOnly(root.treeUri) },
                            onIncrementalScan = { viewModel.scanIncrementalOnly(root.treeUri) }
                        )
                    }
                }
            }
        }
    }

    val target = removeTarget
    if (target != null) {
        AppDialog(
            title = stringResource(R.string.roots_remove_title, target.displayName),
            onDismiss = { removeTarget = null },
            confirmText = stringResource(R.string.roots_remove),
            onConfirm = {
                viewModel.remove(target.treeUri)
                removeTarget = null
            },
            destructive = true
        ) {
            Text(
                text = stringResource(R.string.roots_remove_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RootRow(
    root: RootEntity,
    albumCount: Int,
    missingWrite: Boolean,
    scanning: Boolean,
    actionsEnabled: Boolean,
    showDivider: Boolean,
    progressText: String?,
    onRegrant: () -> Unit,
    onRemove: () -> Unit,
    onRescan: () -> Unit,
    onIncrementalScan: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .padding(start = AppSpacing.lg, end = AppSpacing.xs, top = AppSpacing.md, bottom = AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_folder),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(AppSpacing.lg))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = root.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                if (scanning) {
                    Text(
                        text = progressText ?: stringResource(R.string.roots_scanning),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFeatureSettings = AppTextStyles.TabularNums
                        ),
                        color = MaterialTheme.colorScheme.tertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = stringResource(R.string.roots_album_count, albumCount),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFeatureSettings = AppTextStyles.TabularNums
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (missingWrite) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.delete_no_permission_title),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (scanning) {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            } else {
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.action_more),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_scan_incremental)) },
                            enabled = actionsEnabled,
                            onClick = {
                                menuExpanded = false
                                onIncrementalScan()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_rescan)) },
                            enabled = actionsEnabled,
                            onClick = {
                                menuExpanded = false
                                onRescan()
                            }
                        )
                        if (missingWrite) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.write_permission_fix)) },
                                onClick = {
                                    menuExpanded = false
                                    onRegrant()
                                }
                            )
                        }
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.roots_remove),
                                    color = MaterialTheme.colorScheme.error
                                )
                            },
                            enabled = actionsEnabled,
                            onClick = {
                                menuExpanded = false
                                onRemove()
                            }
                        )
                    }
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 56.dp, end = AppSpacing.lg),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}

@Composable
private fun LaunchedEffectOnce(block: suspend () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(Unit) { block() }
}
