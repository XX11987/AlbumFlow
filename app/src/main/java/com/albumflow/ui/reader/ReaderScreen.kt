package com.albumflow.ui.reader

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.albumflow.AppGraph
import com.albumflow.R
import com.albumflow.data.db.ChapterEntity
import com.albumflow.data.db.PhotoEntity
import com.albumflow.data.repo.AlbumRepository
import com.albumflow.data.settings.ReadMode
import com.albumflow.data.settings.SettingsStore
import com.albumflow.ui.common.PhotoImage
import com.albumflow.ui.common.ThumbImage
import com.albumflow.ui.theme.AppSpacing
import com.albumflow.ui.theme.AppTextStyles
import com.albumflow.ui.theme.ReaderColors
import com.albumflow.ui.theme.ReaderDarkScheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

class ReaderViewModel(
    chapterId: String,
    repository: AlbumRepository,
    private val settings: SettingsStore
) : ViewModel() {

    private val chapterIdValue = chapterId
    private val repositoryValue = repository

    val photos: StateFlow<List<PhotoEntity>> = repository.observePhotos(chapterId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val chapter: StateFlow<ChapterEntity?> = repository.observeChapter(chapterId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 阅读版式：长条连续滚动 / 单张竖向翻页。全局记住，不分章节。 */
    val readMode: StateFlow<ReadMode> = settings.readMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReadMode.STRIP)

    /**
     * 同一相册里的相邻章节（上一章 / 下一章）；没有就是 null。
     * 章节顺序用库里的 orderIndex，扫描时按自然序排过，和目录里看到的一致。
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val adjacentChapters: StateFlow<Pair<ChapterEntity?, ChapterEntity?>> = chapter
        .flatMapLatest { current ->
            if (current == null) {
                flowOf(null to null)
            } else {
                repository.observeChapters(current.albumDocumentId).map { list ->
                    val index = list.indexOfFirst { it.documentId == current.documentId }
                    val prev = if (index > 0) list[index - 1] else null
                    val next = if (index >= 0 && index + 1 < list.size) list[index + 1] else null
                    prev to next
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null to null)

    val prevChapter: StateFlow<ChapterEntity?> = adjacentChapters
        .map { it.first }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val nextChapter: StateFlow<ChapterEntity?> = adjacentChapters
        .map { it.second }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * 正在补这一章的图片尺寸；null 表示不在测（已经测完 / 这一章早就测过）。
     * total = -1 表示总量还没数出来。
     */
    private val _measuring = MutableStateFlow<MeasureProgress?>(null)
    val measuring: StateFlow<MeasureProgress?> = _measuring

    init {
        // 尺寸只在这一章第一次被打开时测一遍，测完存库，之后进同一章是 0 代价。
        viewModelScope.launch {
            _measuring.value = MeasureProgress(done = 0, total = -1)
            repositoryValue.measureChapter(chapterIdValue) { done, total ->
                _measuring.value = MeasureProgress(done = done, total = total)
            }
            _measuring.value = null
        }
    }

    fun setReadMode(mode: ReadMode) {
        viewModelScope.launch { settings.setReadMode(mode) }
    }

    fun saveProgress(index: Int, offset: Int) {
        val count = photos.value.size
        if (count == 0) return
        viewModelScope.launch {
            repositoryValue.saveProgress(
                chapterDocumentId = chapterIdValue,
                index = index,
                offset = offset,
                finished = index >= count - 1
            )
        }
    }

    companion object {
        fun factory(chapterId: String) = viewModelFactory {
            initializer { ReaderViewModel(chapterId, AppGraph.repository, AppGraph.settings) }
        }
    }
}

/**
 * 补图片尺寸的进度。total = -1 表示还没数出总数。
 */
data class MeasureProgress(val done: Int, val total: Int)

/**
 * 屏幕方向的三个状态。只作用于阅读器，退出阅读器立刻恢复"跟随系统"。
 */
private enum class ReaderOrientation {
    FOLLOW,
    PORTRAIT,
    LANDSCAPE;

    fun next(): ReaderOrientation = when (this) {
        FOLLOW -> PORTRAIT
        PORTRAIT -> LANDSCAPE
        LANDSCAPE -> FOLLOW
    }

    val labelRes: Int
        get() = when (this) {
            FOLLOW -> R.string.reader_orientation_follow
            PORTRAIT -> R.string.reader_orientation_portrait
            LANDSCAPE -> R.string.reader_orientation_landscape
        }

    val activityOrientation: Int
        get() = when (this) {
            FOLLOW -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
}

/**
 * 阅读器。两种版式共用同一套进度：长条记"第几张 + 页内偏移"，单张只记"第几张"。
 *
 * 切换版式时按当前位置接上，不会跳回开头 —— 偏移在单张模式里没有意义，切换时归零。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    chapterId: String,
    startIndex: Int,
    onBack: () -> Unit,
    onOpenNextChapter: (chapterId: String) -> Unit = {}
) {
    val viewModel: ReaderViewModel = viewModel(factory = ReaderViewModel.factory(chapterId))
    val photos by viewModel.photos.collectAsStateWithLifecycle()
    val chapter by viewModel.chapter.collectAsStateWithLifecycle()
    val measuring by viewModel.measuring.collectAsStateWithLifecycle()
    val prevChapter by viewModel.prevChapter.collectAsStateWithLifecycle()
    val nextChapter by viewModel.nextChapter.collectAsStateWithLifecycle()
    val readMode by viewModel.readMode.collectAsStateWithLifecycle()

    val listState = rememberLazyListState()
    val pagerState = rememberPagerState(pageCount = { photos.size })

    var overlayVisible by remember { mutableStateOf(true) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showPageBadge by remember { mutableStateOf(true) }
    var darkGrayBg by remember { mutableStateOf(false) }
    // -1 表示还没定下从哪一张开始
    var startAt by remember { mutableIntStateOf(-1) }
    var orientation by remember { mutableStateOf(ReaderOrientation.FOLLOW) }
    // 进度条拖动中的目标页；-1 表示没在拖。松手才真正跳转。
    var seekPreview by remember { mutableFloatStateOf(-1f) }

    val scope = rememberCoroutineScope()
    val activity = LocalContext.current.findActivity()

    // Manifest 里声明了 configChanges 含 orientation|screenSize，
    // 所以切换方向不会重建 Activity，阅读位置天然保留。
    LaunchedEffect(orientation) {
        activity?.requestedOrientation = orientation.activityOrientation
    }

    // 离开阅读器时把方向交还系统，免得在别的页面还锁着横屏
    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // 沉浸式：进阅读器隐藏状态栏和导航栏，离开时恢复。
    // 系统栏隐藏后 statusBarsPadding()/navigationBarsPadding() 会变成 0，
    // 叠加层自然贴到屏幕边缘；因为整个阅读过程中都不切换显示状态，不会出现跳位。
    val readerView = LocalView.current
    DisposableEffect(Unit) {
        val controller = activity?.window?.let { window ->
            WindowCompat.getInsetsController(window, readerView)
        }
        readerView.keepScreenOn = true
        controller?.apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            readerView.keepScreenOn = false
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // 等尺寸测完再定位：否则先按默认比例排版、测完高度一变，恢复到的位置就偏了
    LaunchedEffect(chapter, photos.size, measuring, startAt) {
        if (startAt >= 0 || photos.isEmpty() || measuring != null) return@LaunchedEffect
        val chapterValue = chapter ?: return@LaunchedEffect
        val target = if (startIndex >= 0) startIndex else chapterValue.lastReadIndex
        startAt = target.coerceIn(0, photos.lastIndex)
    }

    val lastIndex = (photos.size - 1).coerceAtLeast(0)

    // 音量键翻页：下键往后翻一张，上键往前翻一张。两种版式都要管。
    val volumeTurn = rememberUpdatedState<(Int) -> Unit> { delta ->
        scope.launch {
            if (readMode == ReadMode.STRIP) {
                val from = listState.firstVisibleItemIndex
                listState.animateScrollToItem((from + delta).coerceIn(0, lastIndex))
            } else {
                val from = pagerState.currentPage
                pagerState.animateScrollToPage((from + delta).coerceIn(0, lastIndex))
            }
        }
    }
    DisposableEffect(Unit) {
        VolumeKeyRouter.handler = { keyCode, _ ->
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    volumeTurn.value(1)
                    true
                }
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    volumeTurn.value(-1)
                    true
                }
                else -> false
            }
        }
        onDispose { VolumeKeyRouter.handler = null }
    }

    // 滚动/翻页停下 350ms 才写库，避免途中反复写
    LaunchedEffect(listState, pagerState, readMode, photos.size) {
        if (photos.isEmpty()) return@LaunchedEffect
        val positions: Flow<Pair<Int, Int>> = if (readMode == ReadMode.STRIP) {
            snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
        } else {
            snapshotFlow { pagerState.currentPage to 0 }
        }
        positions.collectLatest { (index, offset) ->
            delay(350)
            viewModel.saveProgress(index, offset)
        }
    }

    // 离开页面时补记一次：防抖窗口内直接按返回键的话，滚动监听还没来得及写。
    // 用应用级作用域写，页面销毁不会取消这次写入。
    val currentPosition = rememberUpdatedState<() -> Pair<Int, Int>> {
        if (readMode == ReadMode.STRIP) {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        } else {
            pagerState.currentPage to 0
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            val (index, offset) = currentPosition.value()
            val count = photos.size
            if (count > 0) {
                AppGraph.appScope.launch {
                    AppGraph.repository.saveProgress(
                        chapterDocumentId = chapterId,
                        index = index,
                        offset = offset,
                        finished = index >= count - 1
                    )
                }
            }
        }
    }

    val readerBgColor = if (darkGrayBg) ReaderColors.BgGray else ReaderColors.BgBlack
    val currentPageIndex = if (readMode == ReadMode.STRIP) {
        listState.firstVisibleItemIndex
    } else {
        pagerState.currentPage
    }
    val shownPageIndex = if (seekPreview >= 0f && photos.isNotEmpty()) {
        seekPreview.roundToInt().coerceIn(0, photos.lastIndex)
    } else {
        currentPageIndex.coerceIn(0, lastIndex)
    }

    fun toggleReadMode() {
        val index = if (readMode == ReadMode.STRIP) {
            listState.firstVisibleItemIndex
        } else {
            pagerState.currentPage
        }
        startAt = index.coerceIn(0, lastIndex)
        viewModel.setReadMode(
            if (readMode == ReadMode.STRIP) ReadMode.SINGLE else ReadMode.STRIP
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(readerBgColor)
            .pointerInput(Unit) {
                detectTapGestures { overlayVisible = !overlayVisible }
            }
    ) {
        if (readMode == ReadMode.STRIP) {
            StripReader(
                photos = photos,
                listState = listState,
                startIndex = startAt,
                ready = measuring == null,
                bgColor = readerBgColor,
                nextChapter = nextChapter,
                onOpenNext = { nextChapter?.let { onOpenNextChapter(it.documentId) } }
            )
        } else {
            SingleReader(
                photos = photos,
                pagerState = pagerState,
                startIndex = startAt,
                ready = measuring == null,
                nextChapter = nextChapter,
                onOpenNext = { nextChapter?.let { onOpenNextChapter(it.documentId) } }
            )
        }

        // 顶部渐变浮层（黑 60% → 透明）：返回 + 章节名/页码 + 设置按钮
        AnimatedVisibility(
            visible = overlayVisible,
            enter = slideInVertically(tween(220)) { -it } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(180)) { -it } + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ReaderColors.TopScrim,
                                Color.Transparent
                            )
                        )
                    )
                    .statusBarsPadding()
                    .padding(start = 4.dp, end = 6.dp, top = 4.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.reader_back),
                        tint = ReaderColors.Text
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = chapter?.name.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        color = ReaderColors.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (photos.isNotEmpty() && measuring == null) {
                        Text(
                            text = "${(shownPageIndex + 1).coerceAtMost(photos.size)} / ${photos.size}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFeatureSettings = AppTextStyles.TabularNums
                            ),
                            color = ReaderColors.TextDim
                        )
                    }
                }
                IconButton(onClick = { showSettingsSheet = true }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tune),
                        contentDescription = stringResource(R.string.reader_settings_title),
                        tint = ReaderColors.Text,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // 拖动进度条时的居中悬浮预览卡片（96×134 缩略图 + titleLarge tnum 页码）
        val previewPhoto = if (seekPreview >= 0f) photos.getOrNull(shownPageIndex) else null
        AnimatedVisibility(
            visible = overlayVisible && seekPreview >= 0f && photos.isNotEmpty(),
            enter = fadeIn(tween(110)) + scaleIn(tween(130), initialScale = 0.92f),
            exit = fadeOut(tween(140)) + scaleOut(tween(120), targetScale = 0.94f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 164.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ReaderColors.Chrome,
                border = BorderStroke(0.5.dp, ReaderColors.ChromeLine),
                shadowElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (previewPhoto != null) {
                        Box(
                            modifier = Modifier
                                .size(width = 96.dp, height = 134.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(ReaderColors.BgGray)
                        ) {
                            ThumbImage(
                                uri = previewPhoto.uri,
                                version = previewPhoto.lastModified,
                                target = 240,
                                contentDescription = previewPhoto.name,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Text(
                        text = "${(shownPageIndex + 1).coerceAtMost(photos.size)} / ${photos.size}",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFeatureSettings = AppTextStyles.TabularNums
                        ),
                        color = ReaderColors.Text
                    )
                }
            }
        }

        // 底部一体化暗色面板（第1行进度条 + 上/下一章，细线分隔，第2行图标+文字快捷操作）
        AnimatedVisibility(
            visible = overlayVisible,
            enter = slideInVertically(tween(220)) { it } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.md)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = ReaderColors.Chrome,
                border = BorderStroke(0.5.dp, ReaderColors.ChromeLine),
                shadowElevation = 8.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (photos.isNotEmpty() && measuring == null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { prevChapter?.let { onOpenNextChapter(it.documentId) } },
                                enabled = prevChapter != null,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = stringResource(R.string.reader_prev_chapter),
                                    tint = if (prevChapter != null) ReaderColors.Text else ReaderColors.TextDim.copy(alpha = 0.3f)
                                )
                            }
                            Text(
                                text = "${(shownPageIndex + 1).coerceAtMost(photos.size)}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFeatureSettings = AppTextStyles.TabularNums
                                ),
                                color = ReaderColors.Text,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                ReaderSeekBar(
                                    current = currentPageIndex,
                                    total = photos.size,
                                    onDrag = { seekPreview = it },
                                    onCommit = { index ->
                                        seekPreview = -1f
                                        scope.launch {
                                            if (readMode == ReadMode.STRIP) {
                                                listState.scrollToItem(index)
                                            } else {
                                                pagerState.scrollToPage(index)
                                            }
                                        }
                                    }
                                )
                            }
                            Text(
                                text = "${photos.size}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFeatureSettings = AppTextStyles.TabularNums
                                ),
                                color = ReaderColors.TextDim,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                            IconButton(
                                onClick = { nextChapter?.let { onOpenNextChapter(it.documentId) } },
                                enabled = nextChapter != null,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.reader_next_chapter_short),
                                    tint = if (nextChapter != null) ReaderColors.Text else ReaderColors.TextDim.copy(alpha = 0.3f)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.5.dp)
                                .background(ReaderColors.ChromeLine)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReaderQuickAction(
                            iconRes = if (readMode == ReadMode.STRIP) {
                                R.drawable.ic_reader_strip
                            } else {
                                R.drawable.ic_reader_single
                            },
                            label = stringResource(
                                if (readMode == ReadMode.STRIP) {
                                    R.string.reader_mode_strip
                                } else {
                                    R.string.reader_mode_single
                                }
                            ),
                            onClick = ::toggleReadMode
                        )
                        ReaderQuickAction(
                            iconRes = R.drawable.ic_rotate,
                            label = stringResource(orientation.labelRes),
                            onClick = { orientation = orientation.next() }
                        )
                        ReaderQuickAction(
                            iconRes = R.drawable.ic_tune,
                            label = stringResource(R.string.reader_settings_title),
                            onClick = { showSettingsSheet = true }
                        )
                    }
                }
            }
        }

        // 隐藏浮层时的底部居中极简常驻页码胶囊
        AnimatedVisibility(
            visible = !overlayVisible && showPageBadge && photos.isNotEmpty() && measuring == null,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = AppSpacing.md)
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(ReaderColors.BadgeScrim)
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "${(currentPageIndex + 1).coerceAtMost(photos.size)} / ${photos.size}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = AppTextStyles.TabularNums
                    ),
                    color = ReaderColors.TextDim
                )
            }
        }

        // 单张模式下到最后一页且未呼出浮层时，显示章节末尾卡片
        AnimatedVisibility(
            visible = !overlayVisible &&
                readMode == ReadMode.SINGLE &&
                photos.isNotEmpty() &&
                pagerState.currentPage == photos.lastIndex,
            enter = slideInVertically(tween(220)) { it } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.lg, vertical = 44.dp)
        ) {
            SingleFooterBar(
                nextChapter = nextChapter,
                onOpenNext = { nextChapter?.let { onOpenNextChapter(it.documentId) } }
            )
        }

        // 补尺寸的进度胶囊
        val progress = measuring
        if (progress != null) {
            Surface(
                shape = CircleShape,
                color = ReaderColors.Chrome,
                border = BorderStroke(0.5.dp, ReaderColors.ChromeLine),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = ReaderColors.Accent
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (progress.total > 0) {
                            stringResource(
                                R.string.measuring_dimensions,
                                progress.done,
                                progress.total
                            )
                        } else {
                            stringResource(R.string.measuring_dimensions_unknown)
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFeatureSettings = AppTextStyles.TabularNums
                        ),
                        color = ReaderColors.Text
                    )
                }
            }
        }
    }

    if (showSettingsSheet) {
        ReaderSettingsSheet(
            readMode = readMode,
            orientation = orientation,
            darkGrayBg = darkGrayBg,
            showPageBadge = showPageBadge,
            onSelectMode = { target ->
                if (target != readMode) toggleReadMode()
            },
            onSelectOrientation = { orientation = it },
            onSelectBg = { darkGrayBg = it },
            onTogglePageBadge = { showPageBadge = it },
            onDismiss = { showSettingsSheet = false }
        )
    }
}

@Composable
private fun ReaderQuickAction(
    iconRes: Int,
    label: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = ReaderColors.Text,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            color = ReaderColors.TextDim,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderSettingsSheet(
    readMode: ReadMode,
    orientation: ReaderOrientation,
    darkGrayBg: Boolean,
    showPageBadge: Boolean,
    onSelectMode: (ReadMode) -> Unit,
    onSelectOrientation: (ReaderOrientation) -> Unit,
    onSelectBg: (Boolean) -> Unit,
    onTogglePageBadge: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    MaterialTheme(colorScheme = ReaderDarkScheme) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            containerColor = ReaderColors.ChromeSheet,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = AppSpacing.xl)
                    .padding(bottom = AppSpacing.xxl),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.lg)
            ) {
                Text(
                    text = stringResource(R.string.reader_settings_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = ReaderColors.Text
                )

                ReaderSegmentedGroup(
                    label = stringResource(R.string.reader_settings_mode),
                    options = listOf(
                        stringResource(R.string.reader_mode_strip) to (readMode == ReadMode.STRIP),
                        stringResource(R.string.reader_mode_single) to (readMode == ReadMode.SINGLE)
                    ),
                    onSelect = { index ->
                        onSelectMode(if (index == 0) ReadMode.STRIP else ReadMode.SINGLE)
                    }
                )

                ReaderSegmentedGroup(
                    label = stringResource(R.string.reader_settings_orientation),
                    options = ReaderOrientation.entries.map { item ->
                        stringResource(item.labelRes) to (orientation == item)
                    },
                    onSelect = { index ->
                        onSelectOrientation(ReaderOrientation.entries[index])
                    }
                )

                ReaderSegmentedGroup(
                    label = stringResource(R.string.reader_settings_bg),
                    options = listOf(
                        stringResource(R.string.reader_bg_black) to !darkGrayBg,
                        stringResource(R.string.reader_bg_dark_gray) to darkGrayBg
                    ),
                    onSelect = { index -> onSelectBg(index == 1) }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.reader_settings_page_badge),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ReaderColors.Text
                    )
                    Switch(
                        checked = showPageBadge,
                        onCheckedChange = onTogglePageBadge
                    )
                }
            }
        }
    }
}

@Composable
private fun ReaderSegmentedGroup(
    label: String,
    options: List<Pair<String, Boolean>>,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Text(
            text = label,
            style = AppTextStyles.sectionLabel,
            color = ReaderColors.TextDim
        )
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
                options.forEachIndexed { index, (text, selected) ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(
                                if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color.Transparent
                                }
                            )
                            .clickable { onSelect(index) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = text,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                ReaderColors.TextDim
                            },
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * 长条模式。
 *
 * 缩放和平移都放在绘制层（graphicsLayer），布局宽度始终是屏幕宽：
 * 手指一动，下一帧画面就是对的，不需要重新测量、也不需要补滚动位置，
 * 所以不会出现"先以左上角放大、松手再跳正"。
 *
 * 以绘制层为前提之后，"跟随触点"只是几行代数：屏幕坐标与内容坐标的映射是
 * screen = center + pan + zoom * (p - center)，要让手指下那一点不动，
 * 就得把 pan 按 (指尖 - 中心) * (1 - 缩放比) 反向挪过去。
 *
 * 单指仍是列表竖滚；只有判定为"横向拖"或"已经拖到列表尽头"时才转成平移，
 * 这样既不丢滚动的惯性，也能在放大后自由打量。
 */
@Composable
private fun StripReader(
    photos: List<PhotoEntity>,
    listState: LazyListState,
    startIndex: Int,
    ready: Boolean,
    bgColor: Color,
    nextChapter: ChapterEntity?,
    onOpenNext: () -> Unit
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var restored by remember { mutableStateOf(false) }

    LaunchedEffect(startIndex, photos.size, ready) {
        if (restored || !ready || photos.isEmpty() || startIndex < 0) return@LaunchedEffect
        listState.scrollToItem(startIndex.coerceIn(0, photos.lastIndex))
        restored = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // 手势挂在没有缩放的外层上：这里的坐标就是屏幕像素，拖动量和视觉一致。
            // 用 Initial 阶段先于内层列表拿到事件，才决定这一下是"翻页"还是"平移"。
            .pointerInput(Unit) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    // 本次手势已经定性成什么：什么都没定 / 平移 / 交给列表滚动
                    var panning = false
                    var scrolling = false
                    var travel = Offset.Zero
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressed = event.changes.count { it.pressed }
                        if (pressed >= 2) {
                            // 双指：缩放 + 触点锚定，全部在同一帧里完成
                            val centroid = event.calculateCentroid(useCurrent = true)
                            val previous = zoom
                            val next = (previous * event.calculateZoom())
                                .coerceIn(MIN_ZOOM, MAX_ZOOM)
                            if (abs(next - previous) > 0.0005f) {
                                val k = next / previous
                                val center = Offset(size.width / 2f, size.height / 2f)
                                zoom = next
                                pan = clampPan(
                                    pan * k + (centroid - center) * (1f - k),
                                    next,
                                    size
                                )
                            }
                            event.changes.forEach { change ->
                                if (change.positionChanged()) change.consume()
                            }
                            // 双指之后剩下的那根手指不再参与定性，避免突然乱跳
                            panning = false
                            scrolling = true
                        } else if (pressed == 1) {
                            val change = event.changes.firstOrNull { it.pressed } ?: break
                            val delta = change.positionChange()
                            if (zoom <= 1f + 0.001f) {
                                // 没放大：一个像素都不碰，全部交给列表
                            } else if (panning) {
                                change.consume()
                                pan = clampPan(pan + delta, zoom, size)
                            } else if (!scrolling) {
                                travel += delta
                                if (travel.getDistance() > slop) {
                                    // 横向为主，或者已经拖到列表尽头 —— 这一下当平移
                                    val atEdge = if (travel.y > 0f) {
                                        !listState.canScrollBackward
                                    } else {
                                        !listState.canScrollForward
                                    }
                                    panning = abs(travel.x) >= abs(travel.y) || atEdge
                                    scrolling = !panning
                                    if (panning) {
                                        change.consume()
                                        pan = clampPan(pan + travel, zoom, size)
                                    }
                                }
                            }
                        } else {
                            break
                        }
                    }
                    if (zoom <= 1f + 0.001f) {
                        zoom = 1f
                        pan = Offset.Zero
                    }
                }
            }
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                    translationX = pan.x
                    translationY = pan.y
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                }
        ) {
            items(photos, key = { it.documentId }) { photo ->
                StripPage(photo = photo)
            }
            item(key = "chapter-footer") {
                ChapterFooter(
                    nextChapter = nextChapter,
                    bgColor = bgColor,
                    onOpenNext = onOpenNext
                )
            }
        }
    }
}

/**
 * 平移范围：放大 s 倍后，画面最多能挪 (尺寸 / 2) * (s - 1)。
 * 这条边界保证可视区始终落在列表已经测量过的区域内，放大平移不会露白。
 */
private fun clampPan(candidate: Offset, scale: Float, viewport: IntSize): Offset {
    if (scale <= 1f + 0.001f) return Offset.Zero
    val w = viewport.width.toFloat()
    val h = viewport.height.toFloat()
    if (w <= 0f || h <= 0f) return Offset.Zero
    val maxX = w / 2f * (scale - 1f)
    val maxY = h / 2f * (scale - 1f)
    return Offset(
        candidate.x.coerceIn(-maxX, maxX),
        candidate.y.coerceIn(-maxY, maxY)
    )
}

@Composable
private fun StripPage(photo: PhotoEntity) {
    // 阅读器是唯一允许动图真正动起来的地方
    PhotoImage(
        uri = photo.uri,
        contentDescription = photo.name,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(photo.displayRatio()),
        contentScale = ContentScale.Fit,
        animate = true
    )
}

/**
 * 单张模式：上下划一页一张，放大后单指拖动打量画面。
 */
@Composable
private fun SingleReader(
    photos: List<PhotoEntity>,
    pagerState: PagerState,
    startIndex: Int,
    ready: Boolean,
    nextChapter: ChapterEntity?,
    onOpenNext: () -> Unit
) {
    var restored by remember { mutableStateOf(false) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    // 双指缩放的基准：每次双指落下重新记一次，之后都用它反解，避免逐帧累积误差
    var pinchBaseScale by remember { mutableFloatStateOf(1f) }
    var pinchBasePan by remember { mutableStateOf(Offset.Zero) }
    var pinchAnchor by remember { mutableStateOf(Offset.Zero) }
    var pinchAccumulated by remember { mutableFloatStateOf(1f) }
    var pinching by remember { mutableStateOf(false) }

    LaunchedEffect(startIndex, photos.size, ready) {
        if (restored || !ready || photos.isEmpty() || startIndex < 0) return@LaunchedEffect
        pagerState.scrollToPage(startIndex.coerceIn(0, photos.lastIndex))
        restored = true
    }

    // 翻页后复位，否则新的一页还是放大状态，会让人以为图被裁掉了
    LaunchedEffect(pagerState.currentPage) {
        zoom = 1f
        pan = Offset.Zero
        pinching = false
    }

    val ratio = photos.getOrNull(pagerState.currentPage)?.displayRatio() ?: DEFAULT_RATIO

    fun clampPan(candidate: Offset, scale: Float): Offset {
        val w = viewport.width.toFloat()
        val h = viewport.height.toFloat()
        if (w <= 0f || h <= 0f) return Offset.Zero
        if (scale <= 1f + 0.001f) return Offset.Zero
        // 图片按 Fit 放进屏幕后实际占的尺寸，缩放边界以它为准，
        // 这样不会把图拖出黑边，也就不会出现"整片黑"
        val contentW: Float
        val contentH: Float
        if (w / h > ratio) {
            contentH = h
            contentW = h * ratio
        } else {
            contentW = w
            contentH = w / ratio
        }
        val maxX = ((scale * contentW - w) / 2f).coerceAtLeast(0f)
        val maxY = ((scale * contentH - h) / 2f).coerceAtLeast(0f)
        return Offset(
            candidate.x.coerceIn(-maxX, maxX),
            candidate.y.coerceIn(-maxY, maxY)
        )
    }

    VerticalPager(
        state = pagerState,
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { viewport = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pinching = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed >= 2) {
                            val centroid = event.calculateCentroid(useCurrent = true)
                            if (!pinching) {
                                pinching = true
                                pinchBaseScale = zoom
                                pinchBasePan = pan
                                pinchAnchor = centroid
                                pinchAccumulated = 1f
                            }
                            pinchAccumulated *= event.calculateZoom()
                            val target = (pinchBaseScale * pinchAccumulated).coerceIn(MIN_ZOOM, MAX_ZOOM)
                            val factor = target / pinchBaseScale
                            val center = Offset(viewport.width / 2f, viewport.height / 2f)
                            // 让"双指刚落下时手指下面那个点"始终停在当前手指中心下面
                            val nextPan = centroid - center - (pinchAnchor - center - pinchBasePan) * factor
                            zoom = target
                            pan = clampPan(nextPan, target)
                            event.changes.forEach { change ->
                                if (change.positionChanged()) change.consume()
                            }
                        } else if (pressed == 1 && zoom > 1f + 0.001f) {
                            // 放大后单指斜着拖：一次手势同时吃 x 和 y
                            val change = event.changes.firstOrNull { it.pressed }
                            if (change != null && change.positionChanged()) {
                                // 先取位移再 consume：positionChange() 在已消费时返回 Zero，
                                // 顺序反了就会永远拖不动
                                val delta = change.positionChange()
                                change.consume()
                                pan = clampPan(pan + delta, zoom)
                            }
                        } else if (pressed == 0) {
                            if (zoom <= 1f + 0.001f) {
                                zoom = 1f
                                pan = Offset.Zero
                            }
                            pinching = false
                            break
                        }
                    }
                }
            },
        // 放大时把翻页手势让给上面的缩放/平移，否则上下拖会同时翻页和拖图
        userScrollEnabled = zoom <= 1f + 0.001f,
        beyondViewportPageCount = 1
    ) { page ->
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val photo = photos.getOrNull(page)
            if (photo != null) {
                val current = page == pagerState.currentPage
                PhotoImage(
                    uri = photo.uri,
                    contentDescription = photo.name,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = if (current) zoom else 1f
                            scaleY = if (current) zoom else 1f
                            translationX = if (current) pan.x else 0f
                            translationY = if (current) pan.y else 0f
                        },
                    contentScale = ContentScale.Fit,
                    animate = true
                )
            }
        }
    }
}

/** 统一章节末尾卡片（长条模式与单张模式共用）。 */
@Composable
private fun ReaderEndCard(
    nextChapter: ChapterEntity?,
    onOpenNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = ReaderColors.Chrome,
        border = BorderStroke(0.5.dp, ReaderColors.ChromeLine)
    ) {
        if (nextChapter != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.reader_chapter_end),
                    style = AppTextStyles.sectionLabel,
                    color = ReaderColors.TextDim
                )
                Spacer(Modifier.height(AppSpacing.sm))
                Text(
                    text = stringResource(R.string.reader_next_chapter, nextChapter.name),
                    style = MaterialTheme.typography.titleMedium,
                    color = ReaderColors.Text,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(AppSpacing.lg))
                Button(
                    onClick = onOpenNext,
                    shape = CircleShape,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = ReaderColors.Accent,
                        contentColor = ReaderColors.OnAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Text(
                        text = stringResource(R.string.reader_next_chapter_open),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(R.drawable.illus_reader_end),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(120.dp)
                )
                Spacer(Modifier.height(AppSpacing.sm))
                Text(
                    text = stringResource(R.string.reader_all_finished),
                    style = MaterialTheme.typography.titleMedium,
                    color = ReaderColors.Text
                )
            }
        }
    }
}

/** 单张模式最后一页的"下一章"悬浮卡片。 */
@Composable
private fun SingleFooterBar(
    nextChapter: ChapterEntity?,
    onOpenNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    ReaderEndCard(
        nextChapter = nextChapter,
        onOpenNext = onOpenNext,
        modifier = modifier
    )
}

/** 章节末尾的页脚（长条模式）。 */
@Composable
private fun ChapterFooter(
    nextChapter: ChapterEntity?,
    bgColor: Color,
    onOpenNext: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .navigationBarsPadding()
            .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xxxl),
        contentAlignment = Alignment.Center
    ) {
        ReaderEndCard(
            nextChapter = nextChapter,
            onOpenNext = onOpenNext
        )
    }
}

/**
 * 底部进度条：只在呼出叠加层（也就是能看见页码）的时候出现。
 * 拖动过程中只更新预览数字，松手才真正跳页——避免一路拖过去疯狂触发布局。
 */
@Composable
private fun ReaderSeekBar(
    current: Int,
    total: Int,
    onDrag: (Float) -> Unit,
    onCommit: (Int) -> Unit
) {
    if (total <= 1) return
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(current.toFloat()) }

    // 不拖的时候跟着阅读位置走
    LaunchedEffect(current, dragging) {
        if (!dragging) dragValue = current.toFloat()
    }

    val value = if (dragging) dragValue else current.toFloat()

    Slider(
        value = value.coerceIn(0f, (total - 1).toFloat()),
        onValueChange = { v ->
            dragging = true
            dragValue = v
            onDrag(v)
        },
        onValueChangeFinished = {
            dragging = false
            onCommit(dragValue.roundToInt().coerceIn(0, total - 1))
        },
        valueRange = 0f..(total - 1).toFloat(),
        colors = SliderDefaults.colors(
            thumbColor = ReaderColors.Text,
            activeTrackColor = ReaderColors.Accent,
            inactiveTrackColor = ReaderColors.TrackColor
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
    )
}

/** 从 Compose 的 Context 往上找到宿主 Activity，用来设置屏幕方向。 */
private fun Context.findActivity(): Activity? {
    var context: Context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

/** 未知宽高时按这个比例占位，补完尺寸会自动重排。 */
private fun PhotoEntity.displayRatio(): Float {
    val value = if (width > 0 && height > 0) width.toFloat() / height.toFloat() else DEFAULT_RATIO
    return value.coerceIn(0.08f, 6f)
}

private const val DEFAULT_RATIO = 0.72f

/** 缩放范围：1 倍到 4 倍，再多就只剩马赛克了。 */
private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 4f
