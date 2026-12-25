package com.albumflow.ui.preview

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.paging.LoadState
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import com.albumflow.AppGraph
import com.albumflow.R
import com.albumflow.data.db.ChapterEntity
import com.albumflow.data.db.PhotoEntity
import com.albumflow.data.repo.AlbumRepository
import com.albumflow.data.scan.ScanState
import com.albumflow.ui.common.ScrollIndicator
import com.albumflow.ui.common.ThumbImage
import com.albumflow.ui.components.AppDialog
import com.albumflow.ui.components.EmptyState
import com.albumflow.ui.components.SubPageTopBar
import com.albumflow.ui.components.illustration
import com.albumflow.ui.theme.AppSpacing
import com.albumflow.ui.theme.AppTextStyles
import com.albumflow.ui.theme.CoverTokens
import com.albumflow.ui.theme.PreviewOverlayColors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class PreviewViewModel(
    chapterId: String,
    private val repository: AlbumRepository
) : ViewModel() {

    val chapter: StateFlow<ChapterEntity?> = repository.observeChapter(chapterId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val photos: Flow<PagingData<PhotoEntity>> = Pager(
        config = PagingConfig(
            pageSize = 60,
            prefetchDistance = 30,
            enablePlaceholders = false
        ),
        pagingSourceFactory = { repository.pagedPhotos(chapterId) }
    ).flow.cachedIn(viewModelScope)

    private val _deleting = MutableStateFlow<Pair<Int, Int>?>(null)
    val deleting: StateFlow<Pair<Int, Int>?> = _deleting

    private val _deleted = MutableStateFlow<Int?>(null)
    val deleted: StateFlow<Int?> = _deleted

    fun deletePhotos(ids: List<String>) {
        if (ids.isEmpty() || _deleting.value != null) return
        viewModelScope.launch {
            if (AppGraph.scanManager.state.value is ScanState.Running) {
                _scanBusy.value = true
                return@launch
            }
            if (!repository.canWriteForPhotos(ids)) {
                _noPermission.value = true
                return@launch
            }
            _deleting.value = 0 to ids.size
            val removed = repository.movePhotosToTrash(ids) { done, total ->
                _deleting.value = done to total
            }
            _deleting.value = null
            _deleted.value = removed
        }
    }

    private val _noPermission = MutableStateFlow(false)
    val noPermission: StateFlow<Boolean> = _noPermission

    fun consumeNoPermission() {
        _noPermission.value = false
    }

    private val _scanBusy = MutableStateFlow(false)
    val scanBusy: StateFlow<Boolean> = _scanBusy

    fun consumeScanBusy() {
        _scanBusy.value = false
    }

    fun consumeDeleted() {
        _deleted.value = null
    }

    companion object {
        fun factory(chapterId: String) = viewModelFactory {
            initializer { PreviewViewModel(chapterId, AppGraph.repository) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PreviewScreen(
    chapterId: String,
    onBack: () -> Unit,
    onOpenReader: (Int) -> Unit
) {
    val viewModel: PreviewViewModel = viewModel(factory = PreviewViewModel.factory(chapterId))
    val chapter by viewModel.chapter.collectAsStateWithLifecycle()
    val photos = viewModel.photos.collectAsLazyPagingItems()
    val deleting by viewModel.deleting.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    val noPermission by viewModel.noPermission.collectAsStateWithLifecycle()
    val scanBusy by viewModel.scanBusy.collectAsStateWithLifecycle()

    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val density = LocalDensity.current.density
    val haptic = LocalHapticFeedback.current

    val scrolled by remember {
        derivedStateOf {
            gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0
        }
    }

    // 进入页面时若上次读到的位置不在首屏，自动滚动到该行
    var scrolledToLastRead by remember { mutableStateOf(false) }
    val lastReadIndex = remember(chapter) {
        val ch = chapter
        if (ch != null && !ch.finished && ch.lastReadIndex > 0) ch.lastReadIndex else -1
    }
    LaunchedEffect(lastReadIndex, photos.itemCount) {
        if (!scrolledToLastRead && lastReadIndex >= 9 && photos.itemCount > lastReadIndex) {
            scrolledToLastRead = true
            gridState.scrollToItem(lastReadIndex)
        }
    }

    // 拖选状态（手势逻辑保持原样）
    var dragAnchor by remember { mutableStateOf(-1) }
    var dragBase by remember { mutableStateOf(emptySet<String>()) }
    var dragAdd by remember { mutableStateOf(true) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    var dragging by remember { mutableStateOf(false) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(deleted) {
        if (deleted != null) {
            photos.refresh()
            selected = emptySet()
            selecting = false
            viewModel.consumeDeleted()
        }
    }

    fun exitSelection() {
        selecting = false
        selected = emptySet()
    }

    BackHandler(enabled = selecting) {
        exitSelection()
    }

    fun toggle(photo: PhotoEntity) {
        selecting = true
        selected = if (photo.documentId in selected) {
            selected - photo.documentId
        } else {
            selected + photo.documentId
        }
        if (selected.isEmpty()) selecting = false
    }

    fun indexAtPos(pos: Offset): Int? {
        for (item in gridState.layoutInfo.visibleItemsInfo) {
            val left = item.offset.x.toFloat()
            val top = item.offset.y.toFloat()
            if (pos.x >= left && pos.x < left + item.size.width &&
                pos.y >= top && pos.y < top + item.size.height
            ) {
                return item.index
            }
        }
        return null
    }

    fun applyDragRange(pos: Offset) {
        if (dragAnchor < 0) return
        val current = indexAtPos(pos) ?: return
        val lo = minOf(dragAnchor, current)
        val hi = maxOf(dragAnchor, current)
        val snapshot = photos.itemSnapshotList.items
        val ids = HashSet<String>(hi - lo + 1)
        for (i in lo..hi) {
            snapshot.getOrNull(i)?.let { ids.add(it.documentId) }
        }
        selected = if (dragAdd) dragBase + ids else dragBase - ids
    }

    fun endDrag() {
        dragging = false
        dragAnchor = -1
        dragBase = emptySet()
        if (selected.isEmpty()) selecting = false
    }

    LaunchedEffect(dragging) {
        if (!dragging) return@LaunchedEffect
        while (dragging) {
            val height = viewportSize.height.toFloat()
            val edge = 96f * density
            val dir = when {
                height <= 0f -> 0f
                dragPos.y < edge -> -1f
                dragPos.y > height - edge -> 1f
                else -> 0f
            }
            if (dir != 0f) {
                gridState.scrollBy(dir * 22f * density)
                applyDragRange(dragPos)
            }
            withFrameNanos { }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            val totalCount = chapter?.photoCount ?: photos.itemCount
            SubPageTopBar(
                title = if (selecting) {
                    stringResource(R.string.preview_selected, selected.size)
                } else {
                    chapter?.name ?: stringResource(R.string.preview_title)
                },
                subtitle = if (!selecting && totalCount > 0) {
                    stringResource(R.string.chapter_count, totalCount)
                } else {
                    null
                },
                onBack = { if (selecting) exitSelection() else onBack() },
                showDivider = scrolled && !selecting,
                containerColor = if (selecting) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    MaterialTheme.colorScheme.background
                },
                contentColor = if (selecting) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onBackground
                },
                navigationIcon = if (selecting) {
                    {
                        IconButton(onClick = { exitSelection() }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_cancel),
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                } else {
                    null
                },
                actions = {
                    if (!selecting) {
                        Surface(
                            onClick = { onOpenReader(-1) },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .padding(end = AppSpacing.sm)
                                .height(36.dp)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = AppSpacing.md),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.preview_continue),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val loading = photos.loadState.refresh is LoadState.Loading

        when {
            loading && photos.itemCount == 0 -> {
                Box(
                    modifier = Modifier
                        .padding(innerPadding)
                        .fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            photos.itemCount == 0 -> {
                EmptyState(
                    illustrationPainter = illustration(
                        R.drawable.illus_chapter_empty_light,
                        R.drawable.illus_chapter_empty_dark
                    ),
                    illustrationSize = 140.dp,
                    title = stringResource(R.string.preview_empty),
                    modifier = Modifier.padding(innerPadding)
                )
            }

            else -> {
                Box(
                    modifier = Modifier
                        .padding(innerPadding)
                        .fillMaxSize()
                ) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(3),
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { viewportSize = it }
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(
                                        requireUnconsumed = false,
                                        pass = PointerEventPass.Initial
                                    )
                                    val cancelled = withTimeoutOrNull(
                                        LONG_PRESS_SELECT_TIMEOUT_MS
                                    ) {
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                            val change = event.changes.firstOrNull { it.id == down.id }
                                                ?: return@withTimeoutOrNull
                                            if (!change.pressed) return@withTimeoutOrNull
                                            if ((change.position - down.position)
                                                    .getDistance() > viewConfiguration.touchSlop
                                            ) {
                                                return@withTimeoutOrNull
                                            }
                                        }
                                    }
                                    if (cancelled != null) return@awaitEachGesture

                                    val anchor = indexAtPos(down.position)
                                        ?: return@awaitEachGesture
                                    val anchorId = photos.itemSnapshotList.items
                                        .getOrNull(anchor)?.documentId
                                        ?: return@awaitEachGesture

                                    dragBase = selected
                                    dragAdd = anchorId !in selected
                                    dragAnchor = anchor
                                    dragPos = down.position
                                    dragging = true
                                    selecting = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    selected = if (dragAdd) {
                                        selected + anchorId
                                    } else {
                                        selected - anchorId
                                    }

                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val change = event.changes
                                            .firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            change.consume()
                                            break
                                        }
                                        dragPos = change.position
                                        applyDragRange(change.position)
                                        change.consume()
                                    }
                                    endDrag()
                                }
                            },
                        contentPadding = PaddingValues(
                            start = 2.dp,
                            end = 2.dp,
                            top = 2.dp,
                            bottom = if (selecting) 96.dp else 16.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(count = photos.itemCount) { index ->
                            val photo = photos[index]
                            if (photo != null) {
                                PhotoCell(
                                    photo = photo,
                                    page = index + 1,
                                    isLastRead = lastReadIndex == index,
                                    selecting = selecting,
                                    selected = photo.documentId in selected,
                                    onClick = {
                                        if (selecting) toggle(photo) else onOpenReader(index)
                                    }
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(0.75f)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                )
                            }
                        }
                    }

                    ScrollIndicator(
                        state = gridState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 6.dp),
                        labelForIndex = { idx -> "P.${idx + 1}" }
                    )

                    // 多选底部悬浮操作条
                    AnimatedVisibility(
                        visible = selecting,
                        enter = slideInVertically(tween(220)) { it } + fadeIn(tween(150)),
                        exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(150)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.lg)
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(
                                    elevation = 8.dp,
                                    shape = RoundedCornerShape(28.dp),
                                    ambientColor = CoverTokens.WarmShadowColor,
                                    spotColor = CoverTokens.WarmShadowColor
                                ),
                            shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TextButton(onClick = {
                                    val all = photos.itemSnapshotList.items
                                        .mapNotNull { it?.documentId }
                                        .toSet()
                                    selected = all
                                }) {
                                    Text(
                                        text = stringResource(R.string.preview_select_all),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Button(
                                    onClick = { confirmDelete = true },
                                    enabled = selected.isNotEmpty(),
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    )
                                ) {
                                    Text(
                                        text = "${stringResource(R.string.preview_delete)} (${selected.size})",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFeatureSettings = AppTextStyles.TabularNums
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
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
                text = stringResource(R.string.delete_scan_running),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (noPermission) {
        AppDialog(
            title = stringResource(R.string.delete_no_permission_title),
            onDismiss = { viewModel.consumeNoPermission() },
            confirmText = stringResource(R.string.action_ok),
            onConfirm = { viewModel.consumeNoPermission() },
            dismissText = null
        ) {
            Text(
                text = stringResource(R.string.delete_no_permission),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (confirmDelete) {
        AppDialog(
            title = stringResource(R.string.delete_confirm_title),
            onDismiss = { confirmDelete = false },
            confirmText = stringResource(R.string.action_delete),
            onConfirm = {
                confirmDelete = false
                viewModel.deletePhotos(selected.toList())
            },
            destructive = true
        ) {
            Text(
                text = stringResource(R.string.delete_confirm_message, selected.size),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    val progress = deleting
    if (progress != null) {
        val done = progress.first
        val total = progress.second.coerceAtLeast(1)
        AlertDialog(
            onDismissRequest = { },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = stringResource(R.string.delete_running_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column {
                    LinearProgressIndicator(
                        progress = { done.toFloat() / total },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.tertiary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    Spacer(Modifier.height(AppSpacing.md))
                    Text(
                        text = stringResource(R.string.delete_running, done, progress.second),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFeatureSettings = AppTextStyles.TabularNums
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = { }
        )
    }
}

@Composable
private fun PhotoCell(
    photo: PhotoEntity,
    page: Int,
    isLastRead: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit
) {
    val inset by animateDpAsState(
        targetValue = if (selected) 6.dp else 0.dp,
        animationSpec = tween(durationMillis = 150),
        label = "photoSelectInset"
    )
    val corner by animateDpAsState(
        targetValue = if (selected) 8.dp else 0.dp,
        animationSpec = tween(durationMillis = 150),
        label = "photoSelectCorner"
    )
    val innerShape = RoundedCornerShape(corner)

    Box(
        modifier = Modifier
            .aspectRatio(0.75f)
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
            )
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(inset)
                .clip(innerShape)
                .then(
                    if (selected) {
                        Modifier.border(2.dp, MaterialTheme.colorScheme.tertiary, innerShape)
                    } else {
                        Modifier
                    }
                )
        ) {
            ThumbImage(
                uri = photo.uri,
                version = photo.lastModified,
                target = 320,
                contentDescription = photo.name,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 左下角固定位置页码角标（tnum，选中态不跳位）
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(4.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(PreviewOverlayColors.BadgeScrim)
                .padding(horizontal = 5.dp, vertical = 1.dp)
        ) {
            Text(
                text = page.toString(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = AppTextStyles.TabularNums
                ),
                color = PreviewOverlayColors.BadgeText
            )
        }

        // 右上角：多选态显示勾选圆圈，非多选态且为上次读到位置时显示朱砂书签
        if (selecting) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            PreviewOverlayColors.BadgeScrim
                        }
                    )
                    .border(
                        width = 1.5.dp,
                        color = PreviewOverlayColors.BadgeText.copy(alpha = if (selected) 0f else 0.78f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        } else if (isLastRead) {
            Icon(
                painter = painterResource(R.drawable.ic_bookmark_filled),
                contentDescription = stringResource(R.string.preview_last_read),
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(16.dp)
            )
        }
    }
}

/** 预览页长按进入多选的触发时长（1 秒，避免轻微按压误触发）。 */
private const val LONG_PRESS_SELECT_TIMEOUT_MS = 1000L
