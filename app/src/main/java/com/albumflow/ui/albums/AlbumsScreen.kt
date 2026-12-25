package com.albumflow.ui.albums

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
import com.albumflow.data.db.AlbumEntity
import com.albumflow.data.db.AlbumMarkEntity
import com.albumflow.data.db.AlbumTagEntity
import com.albumflow.data.db.FavoriteCategoryEntity
import com.albumflow.data.db.RootEntity
import com.albumflow.data.db.TagEntity
import com.albumflow.data.repo.AlbumRepository
import com.albumflow.data.scan.IssueKind
import com.albumflow.data.scan.ScanIssue
import com.albumflow.data.scan.ScanManager
import com.albumflow.data.scan.ScanState
import com.albumflow.data.settings.AlbumLayout
import com.albumflow.data.settings.SettingsStore
import com.albumflow.data.settings.SortMode
import com.albumflow.data.settings.TagMatchMode
import com.albumflow.data.settings.ThemeMode
import com.albumflow.domain.AlbumSorter
import com.albumflow.ui.common.AlbumActionsSheet
import com.albumflow.ui.common.AlbumGridCard
import com.albumflow.ui.common.AlbumListRow
import com.albumflow.ui.common.AlbumTagEditSheet
import com.albumflow.ui.common.BookshelfSectionHeader
import com.albumflow.ui.common.CategoryPickDialog
import com.albumflow.ui.common.ScrollIndicator
import com.albumflow.ui.common.ShelfControlBar
import com.albumflow.ui.common.TagFilterBar
import com.albumflow.ui.common.TagManageSheet
import com.albumflow.ui.common.exportDiagnostics
import com.albumflow.ui.common.matchesAlbumSearchAndTags
import com.albumflow.ui.common.rememberRegrantDirectory
import com.albumflow.ui.components.EmptyState
import com.albumflow.ui.components.HomeHeader
import com.albumflow.ui.components.InfoBanner
import com.albumflow.ui.components.SectionLabel
import com.albumflow.ui.components.illustration
import com.albumflow.ui.theme.AppSpacing
import com.albumflow.ui.theme.InkDarkColors
import com.albumflow.ui.theme.PaperLightColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AlbumsViewModel(
    private val repository: AlbumRepository,
    private val scanManager: ScanManager,
    private val settings: SettingsStore
) : ViewModel() {

    private val albums: StateFlow<List<AlbumEntity>> = repository.observeAlbums()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val roots: StateFlow<List<RootEntity>> = repository.observeRoots()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val marks: StateFlow<List<AlbumMarkEntity>> = repository.observeAlbumMarks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val categories: StateFlow<List<FavoriteCategoryEntity>> = repository.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val tags: StateFlow<List<TagEntity>> = repository.observeTags()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val albumTags: StateFlow<List<AlbumTagEntity>> = repository.observeAlbumTags()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val tagMatchMode: StateFlow<TagMatchMode> = settings.tagMatchMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TagMatchMode.AND)

    val sortMode: StateFlow<SortMode> = settings.sortMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SortMode.NAME_ASC)

    val layout: StateFlow<AlbumLayout> = settings.albumLayout
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlbumLayout.LARGE)

    private val latestAt: StateFlow<Map<String, Long>> = repository.observeAlbumLatest()
        .map { list -> list.associate { it.albumDocumentId to it.latestAt } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val sortedAlbums: StateFlow<List<AlbumEntity>> =
        combine(albums, latestAt, sortMode) { list, latest, mode ->
            AlbumSorter.sort(list, latest, mode)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val scanState: StateFlow<ScanState> = scanManager.state

    private var askedOnce = false

    fun scanIfNeeded() {
        if (askedOnce) return
        askedOnce = true
        viewModelScope.launch {
            if (repository.albumCount() == 0) scanNow()
        }
    }

    fun scanNow() {
        AppGraph.appScope.launch { scanManager.rescan() }
    }

    fun scanIncremental(treeUri: String? = null) {
        AppGraph.appScope.launch { scanManager.scanIncremental(treeUri) }
    }

    fun removeRoot(treeUri: String) {
        if (scanState.value is ScanState.Running) return
        viewModelScope.launch {
            repository.removeRoot(treeUri)
            scanManager.reset()
        }
    }

    fun toggleFavorite(albumDocumentId: String) {
        viewModelScope.launch { repository.toggleFavorite(albumDocumentId) }
    }

    fun setCategory(albumDocumentId: String, categoryId: Long?) {
        viewModelScope.launch { repository.setFavoriteCategory(albumDocumentId, categoryId) }
    }

    fun setSortMode(mode: SortMode) {
        viewModelScope.launch { settings.setSortMode(mode) }
    }

    fun setLayout(value: AlbumLayout) {
        viewModelScope.launch { settings.setAlbumLayout(value) }
    }

    fun toggleTagMatchMode() {
        val next = if (tagMatchMode.value == TagMatchMode.AND) TagMatchMode.OR else TagMatchMode.AND
        viewModelScope.launch { settings.setTagMatchMode(next) }
    }

    fun createTagAndAttach(albumDocumentId: String, name: String) {
        viewModelScope.launch { repository.createTagAndAttach(albumDocumentId, name) }
    }

    fun toggleAlbumTag(albumDocumentId: String, tagId: Long) {
        viewModelScope.launch { repository.toggleAlbumTag(albumDocumentId, tagId) }
    }

    fun renameTag(tagId: Long, name: String) {
        viewModelScope.launch { repository.renameTag(tagId, name) }
    }

    fun deleteTag(tagId: Long) {
        viewModelScope.launch { repository.deleteTag(tagId) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                AlbumsViewModel(AppGraph.repository, AppGraph.scanManager, AppGraph.settings)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AlbumsScreen(
    pendingFilterTagId: Long? = null,
    onConsumeFilterTag: () -> Unit = {},
    onOpenAlbum: (String) -> Unit,
    onOpenTrash: () -> Unit = {},
    onOpenRoots: () -> Unit = {},
    onDockVisibleChange: (Boolean) -> Unit = {},
    bottomBar: @Composable () -> Unit = {}
) {
    val viewModel: AlbumsViewModel = viewModel(factory = AlbumsViewModel.Factory)
    val albums by viewModel.sortedAlbums.collectAsStateWithLifecycle()
    val roots by viewModel.roots.collectAsStateWithLifecycle()
    val marks by viewModel.marks.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    val albumTags by viewModel.albumTags.collectAsStateWithLifecycle()
    val tagMatchMode by viewModel.tagMatchMode.collectAsStateWithLifecycle()
    val sortMode by viewModel.sortMode.collectAsStateWithLifecycle()
    val layout by viewModel.layout.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()

    val favoriteIds = remember(marks) { marks.map { it.albumDocumentId }.toSet() }
    val tagIdsByAlbum = remember(albumTags) {
        albumTags.groupBy({ it.albumDocumentId }, { it.tagId })
            .mapValues { (_, ids) -> ids.toSet() }
    }
    val tagNameById = remember(tags) { tags.associate { it.id to it.name } }
    val tagCounts = remember(albumTags) { albumTags.groupingBy { it.tagId }.eachCount() }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    var selectedRoot by rememberSaveable { mutableStateOf("") }
    var rootMenuExpanded by remember { mutableStateOf(false) }
    var actionTarget by remember { mutableStateOf<AlbumEntity?>(null) }
    var categoryTarget by remember { mutableStateOf<AlbumEntity?>(null) }
    var tagEditTarget by remember { mutableStateOf<AlbumEntity?>(null) }
    var showManageTags by remember { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedTagIds by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    val selectedTagSet = remember(selectedTagIds) { selectedTagIds.toSet() }

    var controlsVisible by remember { mutableStateOf(true) }
    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -8f) {
                    if (controlsVisible) {
                        controlsVisible = false
                        onDockVisibleChange(false)
                    }
                } else if (available.y > 8f) {
                    if (!controlsVisible) {
                        controlsVisible = true
                        onDockVisibleChange(true)
                    }
                }
                return Offset.Zero
            }
        }
    }

    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()

    LaunchedEffect(pendingFilterTagId) {
        if (pendingFilterTagId != null) {
            searchOpen = true
            query = ""
            selectedTagIds = listOf(pendingFilterTagId)
            controlsVisible = true
            onDockVisibleChange(true)
            onConsumeFilterTag()
        }
    }

    LaunchedEffect(tags) {
        val validIds = tags.map { it.id }.toSet()
        val cleaned = selectedTagIds.filter { it in validIds }
        if (cleaned.size != selectedTagIds.size) selectedTagIds = cleaned
    }

    var pendingIndex by remember { mutableIntStateOf(-1) }
    fun switchLayout(target: AlbumLayout) {
        pendingIndex = if (layout == AlbumLayout.LIST) {
            listState.firstVisibleItemIndex
        } else {
            gridState.firstVisibleItemIndex
        }
        viewModel.setLayout(target)
    }

    var issuesDismissed by rememberSaveable { mutableStateOf(false) }
    var showAllIssues by remember { mutableStateOf(false) }
    LaunchedEffect(scanState) {
        if (scanState is ScanState.Running) issuesDismissed = false
    }
    val themeMode by produceState(initialValue = ThemeMode.SYSTEM) {
        AppGraph.settings.themeMode.collect { value = it }
    }

    var missingWrite by remember { mutableStateOf<List<RootEntity>>(emptyList()) }
    LaunchedEffect(roots) {
        missingWrite = AppGraph.repository.writeMissing()
    }
    val regrantUri = remember(missingWrite) {
        missingWrite.firstOrNull()?.let { Uri.parse(it.treeUri) }
    }

    val regrantLauncher = rememberRegrantDirectory {
        scope.launch {
            missingWrite = AppGraph.repository.writeMissing()
            viewModel.scanNow()
        }
    }

    val visibleAlbums = remember(albums, selectedRoot) {
        if (selectedRoot.isEmpty()) albums else albums.filter { it.rootTreeUri == selectedRoot }
    }

    val keyword = query.trim()
    val filtered = remember(visibleAlbums, keyword, selectedTagSet, tagMatchMode, tagIdsByAlbum, tagNameById) {
        if (keyword.isEmpty() && selectedTagSet.isEmpty()) {
            visibleAlbums
        } else {
            visibleAlbums.filter { album ->
                matchesAlbumSearchAndTags(
                    album = album,
                    keyword = keyword,
                    selectedTagIds = selectedTagSet,
                    matchMode = tagMatchMode,
                    albumTagIds = tagIdsByAlbum[album.documentId].orEmpty(),
                    tagNameById = tagNameById
                )
            }
        }
    }

    val grouped = selectedRoot.isEmpty() && roots.size > 1 && keyword.isEmpty() && selectedTagSet.isEmpty()
    val rows: List<AlbumRowData> = remember(filtered, grouped, roots) {
        if (!grouped) {
            filtered.map { AlbumRowData.Item(it) }
        } else {
            val byRoot = filtered.groupBy { it.rootTreeUri }
            roots.flatMap { root ->
                val items = byRoot[root.treeUri].orEmpty()
                if (items.isEmpty()) {
                    emptyList()
                } else {
                    listOf<AlbumRowData>(AlbumRowData.Header(root.displayName, items.size)) +
                        items.map { AlbumRowData.Item(it) }
                }
            }
        }
    }

    LaunchedEffect(layout, filtered.size) {
        if (pendingIndex < 0 || filtered.isEmpty()) return@LaunchedEffect
        if (layout == AlbumLayout.LIST) {
            listState.scrollToItem(pendingIndex)
        } else {
            gridState.scrollToItem(pendingIndex)
        }
        pendingIndex = -1
    }

    val rootLabel = if (selectedRoot.isEmpty()) {
        stringResource(R.string.roots_all)
    } else {
        roots.firstOrNull { it.treeUri == selectedRoot }?.displayName
            ?: stringResource(R.string.roots_all)
    }
    val rootNameByUri = remember(roots) { roots.associate { it.treeUri to it.displayName } }

    LaunchedEffect(Unit) { viewModel.scanIfNeeded() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            HomeHeader(
                title = rootLabel,
                subtitle = stringResource(R.string.albums_count, filtered.size),
                onTitleClick = { rootMenuExpanded = true },
                titleDropdownContent = {
                    DropdownMenu(
                        expanded = rootMenuExpanded,
                        onDismissRequest = { rootMenuExpanded = false }
                    ) {
                        SortMenuItem(R.string.roots_all, selectedRoot.isEmpty()) {
                            selectedRoot = ""
                            rootMenuExpanded = false
                        }
                        roots.forEach { root ->
                            SortMenuItemText(root.displayName, selectedRoot == root.treeUri) {
                                selectedRoot = root.treeUri
                                rootMenuExpanded = false
                            }
                        }
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.roots_manage)) },
                            onClick = {
                                rootMenuExpanded = false
                                onOpenRoots()
                            }
                        )
                    }
                },
                searchOpen = searchOpen,
                searchActive = searchOpen || keyword.isNotEmpty() || selectedTagSet.isNotEmpty(),
                searchQuery = query,
                onSearchQueryChange = { query = it },
                onOpenSearch = {
                    searchOpen = true
                    controlsVisible = true
                    onDockVisibleChange(true)
                },
                onCloseSearch = {
                    searchOpen = false
                    query = ""
                    selectedTagIds = emptyList()
                },
                onMoreClick = { menuExpanded = true },
                showSecondRow = controlsVisible,
                secondRowContent = {
                    if (searchOpen) {
                        TagFilterBar(
                            tags = tags,
                            tagCounts = tagCounts,
                            selectedTagIds = selectedTagSet,
                            matchMode = tagMatchMode,
                            onToggleTag = { tagId ->
                                selectedTagIds = if (tagId in selectedTagSet) {
                                    selectedTagIds - tagId
                                } else {
                                    selectedTagIds + tagId
                                }
                            },
                            onToggleMatchMode = { viewModel.toggleTagMatchMode() },
                            onClearTags = { selectedTagIds = emptyList() },
                            onManageTags = { showManageTags = true }
                        )
                    } else {
                        ShelfControlBar(
                            sortMode = sortMode,
                            layout = layout,
                            onSelectSort = { viewModel.setSortMode(it) },
                            onSelectLayout = { switchLayout(it) }
                        )
                    }
                }
            )
        },
        bottomBar = bottomBar
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .nestedScroll(nestedScrollConnection)
        ) {
            ScanBanner(
                state = scanState,
                rootNameByUri = rootNameByUri,
                onRetry = { viewModel.scanNow() }
            )

            val doneState = scanState as? ScanState.Done
            if (doneState != null && doneState.issues.isNotEmpty() && !issuesDismissed) {
                ScanIssueBanner(
                    issues = doneState.issues,
                    onDismiss = { issuesDismissed = true },
                    onShowAll = { showAllIssues = true }
                )
            }

            if (missingWrite.isNotEmpty()) {
                InfoBanner(
                    title = stringResource(R.string.delete_no_permission_title),
                    lines = listOf(stringResource(R.string.write_permission_missing)),
                    actionText = stringResource(R.string.write_permission_fix),
                    onAction = { regrantLauncher.launch(regrantUri) },
                    modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
                )
            }

            when {
                roots.isEmpty() -> EmptyState(
                    illustrationPainter = illustration(
                        R.drawable.illus_albums_empty_light,
                        R.drawable.illus_albums_empty_dark
                    ),
                    title = stringResource(R.string.roots_empty),
                    message = stringResource(R.string.roots_empty_hint),
                    actionText = stringResource(R.string.roots_manage),
                    onAction = onOpenRoots
                )

                albums.isEmpty() -> EmptyState(
                    illustrationPainter = illustration(
                        R.drawable.illus_albums_empty_light,
                        R.drawable.illus_albums_empty_dark
                    ),
                    title = stringResource(R.string.albums_title),
                    message = stringResource(R.string.albums_empty),
                    actionText = stringResource(R.string.action_rescan),
                    onAction = { viewModel.scanNow() }
                )

                filtered.isEmpty() -> EmptyState(
                    illustrationPainter = illustration(
                        R.drawable.illus_search_empty_light,
                        R.drawable.illus_search_empty_dark
                    ),
                    illustrationSize = 140.dp,
                    title = stringResource(R.string.search_empty)
                )

                else -> Box(modifier = Modifier.fillMaxSize()) {
                    when (layout) {
                        AlbumLayout.LARGE, AlbumLayout.SMALL -> {
                            val compact = layout == AlbumLayout.SMALL
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(if (compact) 3 else 2),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = if (compact) AppSpacing.md else AppSpacing.lg,
                                    end = if (compact) AppSpacing.md else AppSpacing.lg,
                                    top = AppSpacing.sm,
                                    bottom = 96.dp
                                ),
                                horizontalArrangement = Arrangement.spacedBy(
                                    if (compact) 10.dp else AppSpacing.md
                                ),
                                verticalArrangement = Arrangement.spacedBy(
                                    if (compact) AppSpacing.lg else AppSpacing.xl
                                )
                            ) {
                                items(
                                    count = rows.size,
                                    key = { index -> rows[index].key },
                                    span = { index ->
                                        if (rows[index] is AlbumRowData.Header) {
                                            GridItemSpan(maxLineSpan)
                                        } else {
                                            GridItemSpan(1)
                                        }
                                    }
                                ) { index ->
                                    when (val row = rows[index]) {
                                        is AlbumRowData.Header -> BookshelfSectionHeader(
                                            name = row.name,
                                            count = row.count
                                        )
                                        is AlbumRowData.Item -> AlbumGridCard(
                                            name = row.album.name,
                                            coverUri = row.album.coverUri,
                                            meta = if (compact) {
                                                if (row.album.chapterCount > 1) {
                                                    stringResource(
                                                        R.string.album_meta_chapters_only,
                                                        row.album.chapterCount
                                                    )
                                                } else {
                                                    stringResource(
                                                        R.string.chapter_count,
                                                        row.album.photoCount
                                                    )
                                                }
                                            } else {
                                                stringResource(
                                                    R.string.album_meta,
                                                    row.album.chapterCount,
                                                    row.album.photoCount
                                                )
                                            },
                                            favorite = row.album.documentId in favoriteIds,
                                            compact = compact,
                                            coverTarget = if (compact) 320 else 480,
                                            onClick = { onOpenAlbum(row.album.documentId) },
                                            onLongClick = { actionTarget = row.album }
                                        )
                                    }
                                }
                            }

                            ScrollIndicator(
                                state = gridState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(vertical = 6.dp),
                                labelForIndex = { idx -> "${idx + 1} / ${rows.size}" }
                            )
                        }

                        AlbumLayout.LIST -> {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(top = AppSpacing.xs, bottom = 96.dp)
                            ) {
                                items(
                                    count = rows.size,
                                    key = { index -> rows[index].key }
                                ) { index ->
                                    when (val row = rows[index]) {
                                        is AlbumRowData.Header -> BookshelfSectionHeader(
                                            name = row.name,
                                            count = row.count,
                                            modifier = Modifier.padding(horizontal = AppSpacing.lg)
                                        )
                                        is AlbumRowData.Item -> {
                                            val albumTagsList = tagIdsByAlbum[row.album.documentId]
                                                .orEmpty()
                                                .mapNotNull { tagNameById[it] }
                                            val nextIsItem = index + 1 < rows.size && rows[index + 1] is AlbumRowData.Item
                                            AlbumListRow(
                                                name = row.album.name,
                                                coverUri = row.album.coverUri,
                                                meta = stringResource(
                                                    R.string.album_meta,
                                                    row.album.chapterCount,
                                                    row.album.photoCount
                                                ),
                                                favorite = row.album.documentId in favoriteIds,
                                                coverTarget = 320,
                                                onClick = { onOpenAlbum(row.album.documentId) },
                                                onLongClick = { actionTarget = row.album },
                                                onToggleFavorite = {
                                                    if (row.album.documentId in favoriteIds) {
                                                        viewModel.toggleFavorite(row.album.documentId)
                                                    } else {
                                                        categoryTarget = row.album
                                                    }
                                                },
                                                tags = albumTagsList,
                                                showDivider = nextIsItem
                                            )
                                        }
                                    }
                                }
                            }

                            ScrollIndicator(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(vertical = 6.dp),
                                labelForIndex = { idx -> "${idx + 1} / ${rows.size}" }
                            )
                        }
                    }
                }
            }
        }
    }

    if (menuExpanded) {
        AlbumsSettingsSheet(
            themeMode = themeMode,
            scanning = scanState is ScanState.Running,
            onSelectTheme = { mode ->
                scope.launch { AppGraph.settings.setThemeMode(mode) }
            },
            onScanIncremental = {
                menuExpanded = false
                viewModel.scanIncremental(selectedRoot.ifBlank { null })
            },
            onRescan = {
                menuExpanded = false
                viewModel.scanNow()
            },
            onOpenRoots = {
                menuExpanded = false
                onOpenRoots()
            },
            onOpenTrash = {
                menuExpanded = false
                onOpenTrash()
            },
            onExportDiagnostics = {
                menuExpanded = false
                exportDiagnostics(context)
            },
            onDismiss = { menuExpanded = false }
        )
    }

    val sheetIssues = (scanState as? ScanState.Done)?.issues.orEmpty()
    if (showAllIssues && sheetIssues.isNotEmpty()) {
        ScanIssueSheet(issues = sheetIssues, onDismiss = { showAllIssues = false })
    }

    val actionsAlbum = actionTarget
    if (actionsAlbum != null) {
        AlbumActionsSheet(
            albumName = actionsAlbum.name,
            isFavorite = actionsAlbum.documentId in favoriteIds,
            onEditTags = { tagEditTarget = actionsAlbum },
            onFavoriteToCategory = { categoryTarget = actionsAlbum },
            onUnfavorite = { viewModel.toggleFavorite(actionsAlbum.documentId) },
            onDismiss = { actionTarget = null }
        )
    }

    val tagTarget = tagEditTarget
    if (tagTarget != null) {
        AlbumTagEditSheet(
            albumName = tagTarget.name,
            allTags = tags,
            attachedTagIds = tagIdsByAlbum[tagTarget.documentId].orEmpty(),
            onCreateAndAttach = { name -> viewModel.createTagAndAttach(tagTarget.documentId, name) },
            onToggleTag = { tagId -> viewModel.toggleAlbumTag(tagTarget.documentId, tagId) },
            onManageAllTags = {
                tagEditTarget = null
                showManageTags = true
            },
            onDismiss = { tagEditTarget = null }
        )
    }

    if (showManageTags) {
        TagManageSheet(
            tags = tags,
            tagCounts = tagCounts,
            onRename = { id, name -> viewModel.renameTag(id, name) },
            onDelete = { id -> viewModel.deleteTag(id) },
            onDismiss = { showManageTags = false }
        )
    }

    val target = categoryTarget
    if (target != null) {
        val currentMark = marks.firstOrNull { it.albumDocumentId == target.documentId }
        CategoryPickDialog(
            albumName = target.name,
            categories = categories,
            currentCategoryId = currentMark?.categoryId,
            isFavorited = currentMark != null,
            onDismiss = { categoryTarget = null },
            onPick = { categoryId ->
                viewModel.setCategory(target.documentId, categoryId)
                categoryTarget = null
            },
            onRemoveFavorite = {
                viewModel.toggleFavorite(target.documentId)
                categoryTarget = null
            }
        )
    }
}

private sealed interface AlbumRowData {
    val key: String

    data class Header(val name: String, val count: Int) : AlbumRowData {
        override val key: String get() = "header:$name"
    }

    data class Item(val album: AlbumEntity) : AlbumRowData {
        override val key: String get() = album.documentId
    }
}

@Composable
private fun SortMenuItemText(label: String, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(if (selected) "✓  $label" else label) },
        onClick = onClick
    )
}

@Composable
private fun SortMenuItem(labelRes: Int, selected: Boolean, onClick: () -> Unit) {
    val label = stringResource(labelRes)
    DropdownMenuItem(
        text = { Text(if (selected) "✓  $label" else label) },
        onClick = onClick
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlbumsSettingsSheet(
    themeMode: ThemeMode,
    scanning: Boolean,
    onSelectTheme: (ThemeMode) -> Unit,
    onScanIncremental: () -> Unit,
    onRescan: () -> Unit,
    onOpenRoots: () -> Unit,
    onOpenTrash: () -> Unit,
    onExportDiagnostics: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.xl)
                .padding(bottom = AppSpacing.xxl)
        ) {
            SectionLabel(text = stringResource(R.string.settings_theme_short))
            ThemeModeSegmentedControl(
                themeMode = themeMode,
                onSelect = onSelectTheme
            )

            Spacer(Modifier.height(AppSpacing.md))
            SectionLabel(text = stringResource(R.string.settings_scan_section))
            SettingsActionRow(
                icon = Icons.Filled.Refresh,
                title = stringResource(R.string.action_scan_incremental),
                subtitle = if (scanning) {
                    stringResource(R.string.scan_running)
                } else {
                    stringResource(R.string.action_scan_incremental_desc)
                },
                enabled = !scanning,
                onClick = onScanIncremental
            )
            SettingsActionRow(
                icon = Icons.Filled.Refresh,
                title = stringResource(R.string.action_rescan),
                subtitle = if (scanning) {
                    stringResource(R.string.scan_running)
                } else {
                    stringResource(R.string.action_rescan_desc)
                },
                enabled = !scanning,
                onClick = onRescan
            )

            Spacer(Modifier.height(AppSpacing.sm))
            SectionLabel(text = stringResource(R.string.settings_manage_section))
            SettingsPainterRow(
                iconRes = R.drawable.ic_folder,
                title = stringResource(R.string.roots_manage),
                onClick = onOpenRoots
            )
            SettingsActionRow(
                icon = Icons.Filled.Delete,
                title = stringResource(R.string.trash_title),
                onClick = onOpenTrash
            )
            SettingsActionRow(
                icon = Icons.Filled.Share,
                title = stringResource(R.string.action_export_diagnostics),
                onClick = onExportDiagnostics
            )
        }
    }
}

@Composable
private fun ThemeModeSegmentedControl(
    themeMode: ThemeMode,
    onSelect: (ThemeMode) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ThemeModeSegment(
                label = stringResource(R.string.theme_system),
                selected = themeMode == ThemeMode.SYSTEM,
                swatchMode = ThemeMode.SYSTEM,
                onClick = { onSelect(ThemeMode.SYSTEM) },
                modifier = Modifier.weight(1f)
            )
            ThemeModeSegment(
                label = stringResource(R.string.theme_light),
                selected = themeMode == ThemeMode.LIGHT,
                swatchMode = ThemeMode.LIGHT,
                onClick = { onSelect(ThemeMode.LIGHT) },
                modifier = Modifier.weight(1f)
            )
            ThemeModeSegment(
                label = stringResource(R.string.theme_dark),
                selected = themeMode == ThemeMode.DARK,
                swatchMode = ThemeMode.DARK,
                onClick = { onSelect(ThemeMode.DARK) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ThemeModeSegment(
    label: String,
    selected: Boolean,
    swatchMode: ThemeMode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.surfaceContainerLowest else Color.Transparent,
        animationSpec = tween(150),
        label = "themeSegBg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(150),
        label = "themeSegText"
    )
    val borderColor = MaterialTheme.colorScheme.outlineVariant

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Canvas(modifier = Modifier.size(14.dp).clip(CircleShape)) {
            when (swatchMode) {
                ThemeMode.LIGHT -> drawRect(color = PaperLightColors.background)
                ThemeMode.DARK -> drawRect(color = InkDarkColors.background)
                ThemeMode.SYSTEM -> {
                    drawRect(
                        color = PaperLightColors.background,
                        topLeft = Offset.Zero,
                        size = Size(size.width / 2f, size.height)
                    )
                    drawRect(
                        color = InkDarkColors.background,
                        topLeft = Offset(size.width / 2f, 0f),
                        size = Size(size.width / 2f, size.height)
                    )
                }
            }
            drawCircle(
                color = borderColor,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = textColor,
            maxLines = 1
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val alpha = if (enabled) 1f else 0.45f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(AppSpacing.lg))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha)
                )
            }
        }
    }
}

@Composable
private fun SettingsPainterRow(
    iconRes: Int,
    title: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val alpha = if (enabled) 1f else 0.45f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(AppSpacing.lg))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha)
                )
            }
        }
    }
}

@Composable
private fun ScanBanner(
    state: ScanState,
    rootNameByUri: Map<String, String>,
    onRetry: () -> Unit
) {
    when (state) {
        ScanState.Idle, is ScanState.Done -> Unit

        is ScanState.Running -> {
            val rootName = state.rootTreeUri?.let { rootNameByUri[it] }
            val title = when {
                state.total > 0 && !rootName.isNullOrBlank() ->
                    stringResource(R.string.scan_running_root, rootName, state.current, state.total)
                state.total > 0 ->
                    "${state.phase} · " + stringResource(R.string.scan_progress_albums, state.current, state.total)
                else -> state.phase
            }
            val detailParts = buildList {
                state.albumName?.takeIf { it.isNotBlank() }?.let { add("「$it」") }
                if (state.collectedPhotos > 0) {
                    add(stringResource(R.string.scan_progress_collected, state.collectedPhotos))
                }
            }
            InfoBanner(
                title = title,
                lines = if (detailParts.isNotEmpty()) listOf(detailParts.joinToString(" · ")) else emptyList(),
                progress = if (state.total > 0) {
                    (state.current.toFloat() / state.total).coerceIn(0f, 1f)
                } else {
                    null
                },
                indeterminateProgress = state.total <= 0,
                modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
            )
        }

        is ScanState.Failed -> {
            InfoBanner(
                title = stringResource(R.string.scan_failed, state.message),
                leadingIllustration = illustration(
                    R.drawable.illus_scan_error_light,
                    R.drawable.illus_scan_error_dark
                ),
                actionText = stringResource(R.string.scan_retry),
                onAction = onRetry,
                modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
            )
        }
    }
}

@Composable
private fun ScanIssueBanner(
    issues: List<ScanIssue>,
    onDismiss: () -> Unit,
    onShowAll: () -> Unit
) {
    if (issues.isEmpty()) return

    val noAlbums = issues.any { it.kind == IssueKind.NO_ALBUMS }
    val rootLoose = issues.filter { it.kind == IssueKind.ROOT_LOOSE }.sumOf { it.count }
    val albumLoose = issues.filter { it.kind == IssueKind.ALBUM_LOOSE }
    val unavailable = issues.filter { it.kind == IssueKind.ROOT_UNAVAILABLE }

    val lines = ArrayList<String>(4)
    unavailable.forEach { issue ->
        lines += stringResource(R.string.scan_issue_root_unavailable, issue.rootName.orEmpty())
    }
    if (noAlbums) lines += stringResource(R.string.scan_issue_no_albums)
    if (rootLoose > 0) lines += stringResource(R.string.scan_issue_root_loose, rootLoose)
    if (albumLoose.isNotEmpty()) {
        lines += stringResource(
            R.string.scan_issue_album_loose,
            albumLoose.size,
            albumLoose.sumOf { it.count }
        )
    }

    InfoBanner(
        title = lines.firstOrNull().orEmpty(),
        lines = lines.drop(1).take(1),
        leadingIllustration = illustration(
            R.drawable.illus_scan_error_light,
            R.drawable.illus_scan_error_dark
        ),
        actionText = if (lines.size > 2) stringResource(R.string.scan_issue_all) else null,
        onAction = if (lines.size > 2) onShowAll else null,
        onDismiss = onDismiss,
        modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScanIssueSheet(issues: List<ScanIssue>, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.xl)
                .padding(bottom = AppSpacing.xxl)
        ) {
            Text(
                text = stringResource(R.string.scan_issue_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(AppSpacing.md))
            LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                items(count = issues.size) { index ->
                    val issue = issues[index]
                    Text(
                        text = when (issue.kind) {
                            IssueKind.NO_ALBUMS -> stringResource(R.string.scan_issue_no_albums)
                            IssueKind.ROOT_UNAVAILABLE -> stringResource(
                                R.string.scan_issue_root_unavailable,
                                issue.rootName.orEmpty()
                            )
                            IssueKind.ROOT_LOOSE ->
                                stringResource(R.string.scan_issue_root_loose, issue.count)
                            IssueKind.ALBUM_LOOSE -> stringResource(
                                R.string.scan_issue_album_loose_one,
                                issue.albumName.orEmpty(),
                                issue.count
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
            }
        }
    }
}
