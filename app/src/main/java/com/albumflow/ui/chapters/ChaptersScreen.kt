package com.albumflow.ui.chapters

import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.albumflow.AppGraph
import com.albumflow.R
import com.albumflow.data.db.AlbumEntity
import com.albumflow.data.db.AlbumTotals
import com.albumflow.data.db.ChapterEntity
import com.albumflow.data.db.FavoriteCategoryEntity
import com.albumflow.data.db.TagEntity
import com.albumflow.data.repo.AlbumRepository
import com.albumflow.data.repo.DeleteAlbumResult
import com.albumflow.data.scan.ScanState
import com.albumflow.ui.common.AlbumDetailTagsRow
import com.albumflow.ui.common.AlbumTagEditSheet
import com.albumflow.ui.common.CategoryPickDialog
import com.albumflow.ui.common.TagManageSheet
import com.albumflow.ui.common.ThumbImage
import com.albumflow.ui.common.favoriteTint
import com.albumflow.ui.common.formatBytes
import com.albumflow.ui.common.rememberRegrantDirectory
import com.albumflow.ui.components.AppDialog
import com.albumflow.ui.components.BookCover
import com.albumflow.ui.components.MagnitudeRow
import com.albumflow.ui.components.ProgressGlyph
import com.albumflow.ui.components.SectionLabel
import com.albumflow.ui.components.SubPageTopBar
import com.albumflow.ui.theme.AppSpacing
import com.albumflow.ui.theme.AppTextStyles
import com.albumflow.ui.theme.CoverTokens
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ChaptersViewModel(
    private val albumId: String,
    private val repository: AlbumRepository
) : ViewModel() {

    val chapters: StateFlow<List<ChapterEntity>> = repository.observeChapters(albumId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _album = MutableStateFlow<AlbumEntity?>(null)
    val album: StateFlow<AlbumEntity?> = _album.asStateFlow()

    val isFavorite: StateFlow<Boolean> = repository.observeAlbumMarks()
        .map { marks -> marks.any { it.albumDocumentId == albumId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val categories: StateFlow<List<FavoriteCategoryEntity>> = repository.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allTags: StateFlow<List<TagEntity>> = repository.observeTags()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val albumTagIds: StateFlow<Set<Long>> = repository.observeAlbumTagIds(albumId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val tagCounts: StateFlow<Map<Long, Int>> = repository.observeAlbumTags()
        .map { list -> list.groupingBy { it.tagId }.eachCount() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    init {
        viewModelScope.launch { _album.value = repository.album(albumId) }
    }

    fun toggleFavorite() {
        viewModelScope.launch { repository.toggleFavorite(albumId) }
    }

    fun setCategory(categoryId: Long?) {
        viewModelScope.launch { repository.setFavoriteCategory(albumId, categoryId) }
    }

    fun createTagAndAttach(name: String) {
        viewModelScope.launch { repository.createTagAndAttach(albumId, name) }
    }

    fun toggleTag(tagId: Long) {
        viewModelScope.launch { repository.toggleAlbumTag(albumId, tagId) }
    }

    fun renameTag(tagId: Long, name: String) {
        viewModelScope.launch { repository.renameTag(tagId, name) }
    }

    fun deleteTag(tagId: Long) {
        viewModelScope.launch { repository.deleteTag(tagId) }
    }

    private val _totals = MutableStateFlow<AlbumTotals?>(null)
    val totals: StateFlow<AlbumTotals?> = _totals.asStateFlow()

    private val _deleting = MutableStateFlow<Pair<Int, Int>?>(null)
    val deleting: StateFlow<Pair<Int, Int>?> = _deleting.asStateFlow()

    private val _noPermission = MutableStateFlow(false)
    val noPermission: StateFlow<Boolean> = _noPermission.asStateFlow()

    private val _scanBusy = MutableStateFlow(false)
    val scanBusy: StateFlow<Boolean> = _scanBusy.asStateFlow()

    private val _result = MutableStateFlow<DeleteAlbumResult?>(null)
    val result: StateFlow<DeleteAlbumResult?> = _result.asStateFlow()

    private var deleteJob: Job? = null

    fun loadTotals() {
        viewModelScope.launch { _totals.value = repository.albumTotals(albumId) }
    }

    fun requestDelete(toTrash: Boolean) {
        if (deleteJob?.isActive == true) return
        viewModelScope.launch {
            if (AppGraph.scanManager.state.value is ScanState.Running) {
                _scanBusy.value = true
                return@launch
            }
            val album = repository.album(albumId)
            val rootTreeUri = album?.rootTreeUri.orEmpty()
            if (rootTreeUri.isBlank() || !repository.canWrite(rootTreeUri)) {
                _noPermission.value = true
                return@launch
            }
            startDelete(toTrash)
        }
    }

    private fun startDelete(toTrash: Boolean) {
        deleteJob = viewModelScope.launch {
            _deleting.value = 0 to (totals.value?.photoCount ?: 0)
            try {
                val outcome = repository.deleteAlbum(albumId, toTrash) { done, total ->
                    _deleting.value = done to total
                }
                _result.value = outcome
            } finally {
                _deleting.value = null
            }
        }
    }

    fun cancelDelete() {
        deleteJob?.cancel()
    }

    fun consumeNoPermission() {
        _noPermission.value = false
    }

    fun consumeScanBusy() {
        _scanBusy.value = false
    }

    fun consumeResult() {
        _result.value = null
    }

    companion object {
        fun factory(albumId: String) = viewModelFactory {
            initializer { ChaptersViewModel(albumId, AppGraph.repository) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChaptersScreen(
    albumId: String,
    albumName: String,
    onBack: () -> Unit,
    onOpenPreview: (String) -> Unit,
    onOpenReader: (String, Int) -> Unit,
    onFilterByTag: (Long) -> Unit = {}
) {
    val viewModel: ChaptersViewModel = viewModel(factory = ChaptersViewModel.factory(albumId))
    val chapters by viewModel.chapters.collectAsStateWithLifecycle()
    val album by viewModel.album.collectAsStateWithLifecycle()
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val allTags by viewModel.allTags.collectAsStateWithLifecycle()
    val albumTagIds by viewModel.albumTagIds.collectAsStateWithLifecycle()
    val tagCounts by viewModel.tagCounts.collectAsStateWithLifecycle()
    val totals by viewModel.totals.collectAsStateWithLifecycle()
    val deleting by viewModel.deleting.collectAsStateWithLifecycle()
    val noPermission by viewModel.noPermission.collectAsStateWithLifecycle()
    val scanBusy by viewModel.scanBusy.collectAsStateWithLifecycle()
    val result by viewModel.result.collectAsStateWithLifecycle()

    var moreMenuExpanded by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showDirectConfirm by remember { mutableStateOf(false) }
    var showCategorySheet by remember { mutableStateOf(false) }
    var showTagSheet by remember { mutableStateOf(false) }
    var showManageTags by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val topBarSolid by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 220
        }
    }

    val attachedTags = remember(allTags, albumTagIds) {
        allTags.filter { it.id in albumTagIds }
    }

    val rootUri by produceState<Uri?>(initialValue = null) {
        value = AppGraph.repository.firstRoot()?.let { Uri.parse(it.treeUri) }
    }

    val regrantLauncher = rememberRegrantDirectory {
        viewModel.requestDelete(toTrash = false)
    }

    LaunchedEffect(showDelete) {
        if (showDelete) viewModel.loadTotals()
    }

    val resumeChapter = remember(chapters) {
        chapters.firstOrNull { !it.finished && it.lastReadIndex > 0 }
            ?: chapters.firstOrNull { !it.finished }
            ?: chapters.firstOrNull()
    }
    val hasStarted = remember(chapters) {
        chapters.any { it.finished || it.lastReadIndex > 0 }
    }
    val finishedCount = remember(chapters) { chapters.count { it.finished } }
    val displayTitle = album?.name?.ifBlank { albumName }
        ?.ifBlank { stringResource(R.string.chapters_title) }
        ?: albumName.ifBlank { stringResource(R.string.chapters_title) }
    val coverUri = album?.coverUri ?: chapters.firstOrNull()?.coverUri
    val totalPhotos = album?.photoCount ?: chapters.sumOf { it.photoCount }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            item(key = "album-header") {
                AlbumDetailHeader(
                    title = displayTitle,
                    coverUri = coverUri,
                    chapterCount = chapters.size,
                    photoCount = totalPhotos,
                    tags = attachedTags,
                    isFavorite = isFavorite,
                    hasStarted = hasStarted,
                    resumeChapter = resumeChapter,
                    onClickTag = onFilterByTag,
                    onAddTag = { showTagSheet = true },
                    onToggleFavorite = {
                        if (isFavorite) {
                            viewModel.toggleFavorite()
                        } else {
                            showCategorySheet = true
                        }
                    },
                    onStartOrResume = {
                        resumeChapter?.let { onOpenReader(it.documentId, -1) }
                    }
                )
            }

            if (chapters.isNotEmpty()) {
                item(key = "chapters-section") {
                    SectionLabel(
                        text = "${stringResource(R.string.chapters_title)} · ${chapters.size}",
                        trailing = stringResource(R.string.chapters_read_summary, finishedCount, chapters.size),
                        modifier = Modifier.padding(horizontal = AppSpacing.lg)
                    )
                }
            }

            itemsIndexed(chapters, key = { _, ch -> ch.documentId }) { index, chapter ->
                ChapterRow(
                    chapter = chapter,
                    showDivider = index + 1 < chapters.size,
                    onClick = { onOpenPreview(chapter.documentId) },
                    onRead = { onOpenReader(chapter.documentId, -1) }
                )
            }
        }

        // 叠在头图上的透明顶栏，滚动超过头图后变实色并显示书名
        SubPageTopBar(
            title = if (topBarSolid) displayTitle else "",
            onBack = onBack,
            transparent = !topBarSolid,
            showDivider = topBarSolid,
            actions = {
                Box {
                    IconButton(
                        onClick = { moreMenuExpanded = true },
                        enabled = deleting == null
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.action_more),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    DropdownMenu(
                        expanded = moreMenuExpanded,
                        onDismissRequest = { moreMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.album_action_edit_tags)) },
                            onClick = {
                                moreMenuExpanded = false
                                showTagSheet = true
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.delete_album),
                                    color = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                moreMenuExpanded = false
                                showDelete = true
                            }
                        )
                    }
                }
            }
        )
    }

    if (showTagSheet) {
        AlbumTagEditSheet(
            albumName = displayTitle,
            allTags = allTags,
            attachedTagIds = albumTagIds,
            onCreateAndAttach = { viewModel.createTagAndAttach(it) },
            onToggleTag = { viewModel.toggleTag(it) },
            onManageAllTags = {
                showTagSheet = false
                showManageTags = true
            },
            onDismiss = { showTagSheet = false }
        )
    }

    if (showManageTags) {
        TagManageSheet(
            tags = allTags,
            tagCounts = tagCounts,
            onRename = { id, name -> viewModel.renameTag(id, name) },
            onDelete = { id -> viewModel.deleteTag(id) },
            onDismiss = { showManageTags = false }
        )
    }

    if (showCategorySheet) {
        CategoryPickDialog(
            albumName = displayTitle,
            categories = categories,
            currentCategoryId = null,
            isFavorited = false,
            onDismiss = { showCategorySheet = false },
            onPick = { categoryId ->
                viewModel.setCategory(categoryId)
                showCategorySheet = false
            }
        )
    }

    if (showDelete) {
        DeleteAlbumDialog(
            albumName = displayTitle,
            chapterCount = chapters.size,
            totals = totals,
            onDismiss = { showDelete = false },
            onToTrash = {
                showDelete = false
                viewModel.requestDelete(toTrash = true)
            },
            onDirectDelete = {
                showDelete = false
                showDirectConfirm = true
            }
        )
    }

    if (showDirectConfirm) {
        AppDialog(
            title = stringResource(R.string.delete_album_direct),
            onDismiss = { showDirectConfirm = false },
            confirmText = stringResource(R.string.delete_album_direct),
            onConfirm = {
                showDirectConfirm = false
                viewModel.requestDelete(toTrash = false)
            },
            destructive = true
        ) {
            Text(
                text = stringResource(R.string.delete_album_direct_warning),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    val progress = deleting
    if (progress != null) {
        AlertDialog(
            onDismissRequest = { },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false
            ),
            title = {
                Text(
                    text = stringResource(R.string.delete_album),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column {
                    val fraction = if (progress.second > 0) {
                        progress.first.toFloat() / progress.second
                    } else {
                        0f
                    }
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.tertiary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    Spacer(Modifier.height(AppSpacing.sm))
                    Text(
                        text = stringResource(
                            R.string.delete_album_running,
                            progress.first,
                            progress.second
                        ),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFeatureSettings = AppTextStyles.TabularNums
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.cancelDelete() }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (noPermission) {
        AppDialog(
            title = stringResource(R.string.delete_no_permission_title),
            onDismiss = { viewModel.consumeNoPermission() },
            confirmText = stringResource(R.string.write_permission_fix),
            onConfirm = {
                viewModel.consumeNoPermission()
                regrantLauncher.launch(rootUri)
            }
        ) {
            Text(
                text = stringResource(R.string.delete_album_no_permission),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (scanBusy) {
        AppDialog(
            title = stringResource(R.string.delete_scan_running_title),
            onDismiss = { viewModel.consumeScanBusy() },
            confirmText = stringResource(R.string.action_ok),
            onConfirm = { viewModel.consumeScanBusy() },
            dismissText = null
        ) {
            Text(
                text = stringResource(R.string.delete_album_scan_busy),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    val outcome = result
    if (outcome != null) {
        AppDialog(
            title = stringResource(R.string.delete_album),
            onDismiss = {
                viewModel.consumeResult()
                onBack()
            },
            confirmText = stringResource(R.string.action_ok),
            onConfirm = {
                viewModel.consumeResult()
                onBack()
            },
            dismissText = null
        ) {
            Text(
                text = if (outcome.cancelled) {
                    stringResource(R.string.delete_album_stopped, outcome.deletedPhotos)
                } else if (outcome.deletedPhotos == 0) {
                    stringResource(R.string.delete_album_failed)
                } else {
                    stringResource(
                        R.string.delete_album_done,
                        outcome.deletedPhotos,
                        outcome.totalPhotos - outcome.deletedPhotos
                    )
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DeleteAlbumDialog(
    albumName: String,
    chapterCount: Int,
    totals: AlbumTotals?,
    onDismiss: () -> Unit,
    onToTrash: () -> Unit,
    onDirectDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = stringResource(R.string.delete_album_title, albumName),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (totals == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        Spacer(Modifier.width(AppSpacing.sm))
                        Text(
                            text = stringResource(R.string.loading),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    MagnitudeRow(
                        items = listOf(
                            chapterCount.toString() to stringResource(R.string.magnitude_chapters),
                            totals.photoCount.toString() to stringResource(R.string.magnitude_photos),
                            formatBytes(totals.totalBytes) to stringResource(R.string.magnitude_size)
                        )
                    )
                    Spacer(Modifier.height(AppSpacing.md))
                    Text(
                        text = stringResource(R.string.delete_album_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(AppSpacing.lg))
                Button(
                    onClick = onToTrash,
                    enabled = totals != null,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Text(stringResource(R.string.delete_album_to_trash))
                }
                Spacer(Modifier.height(AppSpacing.xs))
                TextButton(
                    onClick = onDirectDelete,
                    enabled = totals != null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.delete_album_direct),
                        color = MaterialTheme.colorScheme.error
                    )
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = { }
    )
}

@Composable
private fun AlbumDetailHeader(
    title: String,
    coverUri: String?,
    chapterCount: Int,
    photoCount: Int,
    tags: List<TagEntity>,
    isFavorite: Boolean,
    hasStarted: Boolean,
    resumeChapter: ChapterEntity?,
    onClickTag: (Long) -> Unit,
    onAddTag: () -> Unit,
    onToggleFavorite: () -> Unit,
    onStartOrResume: () -> Unit
) {
    val bgColor = MaterialTheme.colorScheme.background
    val topFallbackColor = MaterialTheme.colorScheme.surfaceContainer

    Box(modifier = Modifier.fillMaxWidth()) {
        if (coverUri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ThumbImage(
                uri = coverUri,
                version = 0L,
                target = 320,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .blur(26.dp)
                    .alpha(0.28f)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to bgColor.copy(alpha = 0.25f),
                            0.65f to bgColor.copy(alpha = 0.85f),
                            1.0f to bgColor
                        )
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to topFallbackColor,
                            1.0f to bgColor
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 60.dp, start = AppSpacing.lg, end = AppSpacing.lg, bottom = AppSpacing.lg)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                BookCover(
                    uri = coverUri,
                    target = 480,
                    contentDescription = title,
                    ratio = null,
                    corner = CoverTokens.CornerDefault,
                    shadowElevation = CoverTokens.DetailShadowElevation,
                    modifier = Modifier.size(width = 112.dp, height = 158.dp)
                )

                Spacer(Modifier.width(AppSpacing.lg))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.album_meta, chapterCount, photoCount),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFeatureSettings = AppTextStyles.TabularNums
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AlbumDetailTagsRow(
                        tags = tags,
                        onClickTag = onClickTag,
                        onAddTag = onAddTag
                    )
                }
            }

            Spacer(Modifier.height(AppSpacing.xl))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val primaryLabel = if (hasStarted && resumeChapter != null) {
                    stringResource(
                        R.string.chapter_continue_reading_detail,
                        resumeChapter.name,
                        resumeChapter.lastReadIndex + 1
                    )
                } else {
                    stringResource(R.string.chapter_start_reading)
                }

                Button(
                    onClick = onStartOrResume,
                    enabled = resumeChapter != null,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = AppSpacing.xl),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = primaryLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFeatureSettings = AppTextStyles.TabularNums
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    onClick = onToggleFavorite,
                    shape = CircleShape,
                    color = if (isFavorite) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = stringResource(
                                if (isFavorite) R.string.favorite_remove else R.string.favorite_add
                            ),
                            tint = if (isFavorite) {
                                favoriteTint()
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChapterRow(
    chapter: ChapterEntity,
    showDivider: Boolean,
    onClick: () -> Unit,
    onRead: () -> Unit
) {
    val isUnread = !chapter.finished && chapter.lastReadIndex <= 0
    val isFinished = chapter.finished
    val progress = when {
        isFinished -> 1f
        chapter.photoCount > 0 && chapter.lastReadIndex > 0 ->
            ((chapter.lastReadIndex + 1).toFloat() / chapter.photoCount).coerceIn(0f, 1f)
        else -> 0f
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp)
                .clickable(onClick = onClick)
                .padding(start = AppSpacing.lg, end = AppSpacing.sm, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BookCover(
                uri = chapter.coverUri,
                target = 240,
                contentDescription = chapter.name,
                ratio = null,
                corner = CoverTokens.CornerSmall,
                shadowElevation = 1.dp,
                modifier = Modifier
                    .size(width = 44.dp, height = 62.dp)
                    .alpha(if (isFinished) 0.6f else 1f)
            )
            Spacer(Modifier.width(AppSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = chapter.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isFinished) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.chapter_count, chapter.photoCount),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFeatureSettings = AppTextStyles.TabularNums
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = " · ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val progressText = when {
                        isFinished -> stringResource(R.string.chapter_progress_finished)
                        chapter.lastReadIndex > 0 -> stringResource(
                            R.string.chapter_progress_read,
                            chapter.lastReadIndex + 1
                        )
                        else -> stringResource(R.string.chapter_progress_new)
                    }
                    Text(
                        text = progressText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFeatureSettings = AppTextStyles.TabularNums
                        ),
                        color = if (!isUnread && !isFinished) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
            Spacer(Modifier.width(AppSpacing.xs))
            ProgressGlyph(
                isUnread = isUnread,
                isFinished = isFinished,
                progress = progress,
                contentDescription = stringResource(R.string.chapter_read),
                onClick = onRead
            )
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 72.dp, end = AppSpacing.lg),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}
