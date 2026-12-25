package com.albumflow.ui.favorites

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.albumflow.data.db.TagEntity
import com.albumflow.data.repo.AlbumRepository
import com.albumflow.data.settings.AlbumLayout
import com.albumflow.data.settings.SettingsStore
import com.albumflow.data.settings.SortMode
import com.albumflow.data.settings.TagMatchMode
import com.albumflow.domain.AlbumSorter
import com.albumflow.ui.common.AlbumActionsSheet
import com.albumflow.ui.common.AlbumGridCard
import com.albumflow.ui.common.AlbumListRow
import com.albumflow.ui.common.AlbumTagEditSheet
import com.albumflow.ui.common.CategoryPickDialog
import com.albumflow.ui.common.ScrollIndicator
import com.albumflow.ui.common.ShelfControlBar
import com.albumflow.ui.common.TagFilterBar
import com.albumflow.ui.common.TagManageSheet
import com.albumflow.ui.common.matchesAlbumSearchAndTags
import com.albumflow.ui.components.AppDialog
import com.albumflow.ui.components.EmptyState
import com.albumflow.ui.components.HomeHeader
import com.albumflow.ui.components.illustration
import com.albumflow.ui.theme.AppSpacing
import com.albumflow.ui.theme.AppTextStyles
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FavoritesViewModel(
    private val repository: AlbumRepository,
    private val settings: SettingsStore
) : ViewModel() {

    private val rawAlbums: StateFlow<List<AlbumEntity>> = repository.observeAlbums()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sortMode: StateFlow<SortMode> = settings.sortMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SortMode.NAME_ASC)

    val layout: StateFlow<AlbumLayout> = settings.albumLayout
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlbumLayout.LARGE)

    private val latestAt: StateFlow<Map<String, Long>> = repository.observeAlbumLatest()
        .map { list -> list.associate { it.albumDocumentId to it.latestAt } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val albums: StateFlow<List<AlbumEntity>> =
        combine(rawAlbums, latestAt, sortMode) { list, latest, mode ->
            AlbumSorter.sort(list, latest, mode)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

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

    fun setSortMode(mode: SortMode) {
        viewModelScope.launch { settings.setSortMode(mode) }
    }

    fun setLayout(value: AlbumLayout) {
        viewModelScope.launch { settings.setAlbumLayout(value) }
    }

    fun createCategory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch { repository.createCategory(trimmed) }
    }

    fun renameCategory(id: Long, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch { repository.renameCategory(id, trimmed) }
    }

    fun deleteCategory(id: Long) {
        viewModelScope.launch { repository.deleteCategory(id) }
    }

    fun setCategory(albumDocumentId: String, categoryId: Long?) {
        viewModelScope.launch { repository.setFavoriteCategory(albumDocumentId, categoryId) }
    }

    fun removeFavorite(albumDocumentId: String) {
        viewModelScope.launch { repository.toggleFavorite(albumDocumentId) }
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
            initializer { FavoritesViewModel(AppGraph.repository, AppGraph.settings) }
        }
    }
}

private const val FILTER_ALL = "__all__"
private const val FILTER_UNCATEGORIZED = "__none__"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    onOpenAlbum: (String) -> Unit,
    onDockVisibleChange: (Boolean) -> Unit = {},
    bottomBar: @Composable () -> Unit = {}
) {
    val viewModel: FavoritesViewModel = viewModel(factory = FavoritesViewModel.Factory)
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val marks by viewModel.marks.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    val albumTags by viewModel.albumTags.collectAsStateWithLifecycle()
    val tagMatchMode by viewModel.tagMatchMode.collectAsStateWithLifecycle()
    val sortMode by viewModel.sortMode.collectAsStateWithLifecycle()
    val layout by viewModel.layout.collectAsStateWithLifecycle()

    val tagIdsByAlbum = remember(albumTags) {
        albumTags.groupBy({ it.albumDocumentId }, { it.tagId })
            .mapValues { (_, ids) -> ids.toSet() }
    }
    val tagNameById = remember(tags) { tags.associate { it.id to it.name } }
    val tagCounts = remember(albumTags) { albumTags.groupingBy { it.tagId }.eachCount() }

    var filter by rememberSaveable { mutableStateOf(FILTER_ALL) }
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FavoriteCategoryEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<FavoriteCategoryEntity?>(null) }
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

    val selectedCategory = categories.firstOrNull { it.id.toString() == filter }
    var categoriesLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(categories) {
        if (categories.isNotEmpty()) categoriesLoaded = true
    }
    LaunchedEffect(categories, filter, categoriesLoaded) {
        if (!categoriesLoaded) return@LaunchedEffect
        if (filter != FILTER_ALL && filter != FILTER_UNCATEGORIZED && selectedCategory == null) {
            filter = FILTER_ALL
        }
    }

    val markByAlbum = remember(marks) { marks.associateBy { it.albumDocumentId } }
    val allFavAlbums = remember(albums, markByAlbum) {
        albums.filter { it.documentId in markByAlbum }
    }
    val allCount = allFavAlbums.size
    val uncategorizedCount = remember(allFavAlbums, markByAlbum) {
        allFavAlbums.count { markByAlbum[it.documentId]?.categoryId == null }
    }
    val countByCategory = remember(allFavAlbums, markByAlbum) {
        allFavAlbums.groupingBy { markByAlbum[it.documentId]?.categoryId }.eachCount()
    }

    val keyword = query.trim()
    val visible = remember(allFavAlbums, markByAlbum, filter, keyword, selectedTagSet, tagMatchMode, tagIdsByAlbum, tagNameById) {
        allFavAlbums.filter { album ->
            val mark = markByAlbum[album.documentId] ?: return@filter false
            val inCategory = when (filter) {
                FILTER_ALL -> true
                FILTER_UNCATEGORIZED -> mark.categoryId == null
                else -> mark.categoryId?.toString() == filter
            }
            inCategory && matchesAlbumSearchAndTags(
                album = album,
                keyword = keyword,
                selectedTagIds = selectedTagSet,
                matchMode = tagMatchMode,
                albumTagIds = tagIdsByAlbum[album.documentId].orEmpty(),
                tagNameById = tagNameById
            )
        }
    }

    LaunchedEffect(layout, visible.size) {
        if (pendingIndex < 0 || visible.isEmpty()) return@LaunchedEffect
        if (layout == AlbumLayout.LIST) {
            listState.scrollToItem(pendingIndex)
        } else {
            gridState.scrollToItem(pendingIndex)
        }
        pendingIndex = -1
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            HomeHeader(
                title = stringResource(R.string.favorites_title),
                subtitle = stringResource(R.string.favorites_count, visible.size),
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
                onMoreClick = null,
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
                },
                extraBottomContent = {
                    // 文字 Tab 分类行 + 右侧 ⋯ 分类管理菜单
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LazyRow(
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = AppSpacing.lg),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xl),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                item(key = FILTER_ALL) {
                                    CategoryTextTab(
                                        label = stringResource(R.string.favorites_all),
                                        count = allCount,
                                        selected = filter == FILTER_ALL,
                                        onClick = { filter = FILTER_ALL }
                                    )
                                }
                                item(key = FILTER_UNCATEGORIZED) {
                                    CategoryTextTab(
                                        label = stringResource(R.string.favorites_uncategorized),
                                        count = uncategorizedCount,
                                        selected = filter == FILTER_UNCATEGORIZED,
                                        onClick = { filter = FILTER_UNCATEGORIZED }
                                    )
                                }
                                items(categories, key = { it.id }) { category ->
                                    CategoryTextTab(
                                        label = category.name,
                                        count = countByCategory[category.id] ?: 0,
                                        selected = filter == category.id.toString(),
                                        onClick = { filter = category.id.toString() }
                                    )
                                }
                            }

                            Box(modifier = Modifier.padding(end = AppSpacing.xs)) {
                                IconButton(
                                    onClick = { categoryMenuExpanded = true },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MoreVert,
                                        contentDescription = stringResource(R.string.action_more),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = categoryMenuExpanded,
                                    onDismissRequest = { categoryMenuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.category_new)) },
                                        onClick = {
                                            categoryMenuExpanded = false
                                            showCreateDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.category_rename)) },
                                        enabled = selectedCategory != null,
                                        onClick = {
                                            categoryMenuExpanded = false
                                            renameTarget = selectedCategory
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(R.string.category_delete),
                                                color = if (selectedCategory != null) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                                }
                                            )
                                        },
                                        enabled = selectedCategory != null,
                                        onClick = {
                                            categoryMenuExpanded = false
                                            deleteTarget = selectedCategory
                                        }
                                    )
                                }
                            }
                        }
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }
            )
        },
        bottomBar = bottomBar
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .nestedScroll(nestedScrollConnection)
        ) {
            when {
                marks.isEmpty() -> EmptyState(
                    illustrationPainter = illustration(
                        R.drawable.illus_favorites_empty_light,
                        R.drawable.illus_favorites_empty_dark
                    ),
                    title = stringResource(R.string.favorites_title),
                    message = stringResource(R.string.favorites_empty)
                )

                visible.isEmpty() -> {
                    val isSearching = keyword.isNotEmpty() || selectedTagSet.isNotEmpty()
                    EmptyState(
                        illustrationPainter = illustration(
                            if (isSearching) R.drawable.illus_search_empty_light else R.drawable.illus_favorites_empty_light,
                            if (isSearching) R.drawable.illus_search_empty_dark else R.drawable.illus_favorites_empty_dark
                        ),
                        illustrationSize = if (isSearching) 140.dp else 160.dp,
                        title = stringResource(
                            if (isSearching) R.string.search_empty else R.string.favorites_empty_filter
                        )
                    )
                }

                else -> when (layout) {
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
                                count = visible.size,
                                key = { index -> visible[index].documentId }
                            ) { index ->
                                val album = visible[index]
                                AlbumGridCard(
                                    name = album.name,
                                    coverUri = album.coverUri,
                                    meta = if (compact) {
                                        if (album.chapterCount > 1) {
                                            stringResource(R.string.album_meta_chapters_only, album.chapterCount)
                                        } else {
                                            stringResource(R.string.chapter_count, album.photoCount)
                                        }
                                    } else {
                                        stringResource(
                                            R.string.album_meta,
                                            album.chapterCount,
                                            album.photoCount
                                        )
                                    },
                                    favorite = true,
                                    compact = compact,
                                    coverTarget = if (compact) 320 else 480,
                                    onClick = { onOpenAlbum(album.documentId) },
                                    onLongClick = { actionTarget = album }
                                )
                            }
                        }

                        ScrollIndicator(
                            state = gridState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = 6.dp),
                            labelForIndex = { idx -> "${idx + 1} / ${visible.size}" }
                        )
                    }

                    AlbumLayout.LIST -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = AppSpacing.xs, bottom = 96.dp)
                        ) {
                            items(
                                count = visible.size,
                                key = { index -> visible[index].documentId }
                            ) { index ->
                                val album = visible[index]
                                val albumTagsList = tagIdsByAlbum[album.documentId]
                                    .orEmpty()
                                    .mapNotNull { tagNameById[it] }
                                AlbumListRow(
                                    name = album.name,
                                    coverUri = album.coverUri,
                                    meta = stringResource(
                                        R.string.album_meta,
                                        album.chapterCount,
                                        album.photoCount
                                    ),
                                    favorite = true,
                                    coverTarget = 320,
                                    onClick = { onOpenAlbum(album.documentId) },
                                    onLongClick = { actionTarget = album },
                                    onToggleFavorite = { categoryTarget = album },
                                    tags = albumTagsList,
                                    showDivider = index + 1 < visible.size
                                )
                            }
                        }

                        ScrollIndicator(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = 6.dp),
                            labelForIndex = { idx -> "${idx + 1} / ${visible.size}" }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CategoryNameDialog(
            title = stringResource(R.string.category_new_title),
            initialName = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                viewModel.createCategory(name)
                showCreateDialog = false
            }
        )
    }

    val renaming = renameTarget
    if (renaming != null) {
        CategoryNameDialog(
            title = stringResource(R.string.category_rename_title),
            initialName = renaming.name,
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                viewModel.renameCategory(renaming.id, name)
                renameTarget = null
            }
        )
    }

    val deleting = deleteTarget
    if (deleting != null) {
        AppDialog(
            title = stringResource(R.string.category_delete),
            onDismiss = { deleteTarget = null },
            confirmText = stringResource(R.string.action_delete),
            onConfirm = {
                viewModel.deleteCategory(deleting.id)
                deleteTarget = null
                if (filter == deleting.id.toString()) filter = FILTER_ALL
            },
            destructive = true
        ) {
            Text(
                text = stringResource(R.string.category_delete_message, deleting.name),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    val actionsAlbum = actionTarget
    if (actionsAlbum != null) {
        AlbumActionsSheet(
            albumName = actionsAlbum.name,
            isFavorite = true,
            onEditTags = { tagEditTarget = actionsAlbum },
            onFavoriteToCategory = { categoryTarget = actionsAlbum },
            onUnfavorite = { viewModel.removeFavorite(actionsAlbum.documentId) },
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

    val categorizing = categoryTarget
    if (categorizing != null) {
        val currentCategoryId = marks
            .firstOrNull { it.albumDocumentId == categorizing.documentId }
            ?.categoryId
        CategoryPickDialog(
            albumName = categorizing.name,
            categories = categories,
            currentCategoryId = currentCategoryId,
            isFavorited = true,
            onDismiss = { categoryTarget = null },
            onPick = { categoryId ->
                viewModel.setCategory(categorizing.documentId, categoryId)
                categoryTarget = null
            },
            onRemoveFavorite = {
                viewModel.removeFavorite(categorizing.documentId)
                categoryTarget = null
            }
        )
    }
}

@Composable
private fun CategoryTextTab(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (selected) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = AppTextStyles.TabularNums
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .width(16.dp)
                .height(2.dp)
                .clip(CircleShape)
                .background(
                    if (selected) MaterialTheme.colorScheme.tertiary else androidx.compose.ui.graphics.Color.Transparent
                )
        )
    }
}

@Composable
private fun CategoryNameDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }

    AppDialog(
        title = title,
        onDismiss = onDismiss,
        confirmText = stringResource(R.string.action_ok),
        onConfirm = { onConfirm(name) },
        confirmEnabled = name.isNotBlank()
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            singleLine = true,
            shape = CircleShape,
            label = { Text(stringResource(R.string.category_name_label)) },
            modifier = Modifier.fillMaxWidth()
        )
    }
}
