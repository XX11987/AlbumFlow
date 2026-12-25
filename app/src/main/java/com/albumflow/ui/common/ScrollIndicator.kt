package com.albumflow.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 悬浮在列表右侧边缘的快速滚动条：滚动或拖动时淡入，停手 0.9 秒后淡出。
 *
 * 采用 Box 悬浮叠加而不是 Row 占位，让网格左右边距完全对称；
 * 只消费竖向拖动手势，不拦截最右一列卡片的单击/长按。
 * 拖动时如提供了 [labelForIndex]，会在拇指左侧显示当前位置气泡。
 */
@Composable
fun ScrollIndicator(
    state: LazyGridState,
    modifier: Modifier = Modifier,
    labelForIndex: ((Int) -> String)? = null
) {
    val info = state.layoutInfo
    val firstVisible = info.visibleItemsInfo.firstOrNull()

    ScrollIndicatorCore(
        modifier = modifier,
        isScrolling = state.isScrollInProgress,
        total = info.totalItemsCount,
        firstIndex = firstVisible?.index ?: 0,
        firstOffset = firstVisible?.offset?.y ?: 0,
        firstSize = firstVisible?.size?.height ?: 1,
        visibleCount = info.visibleItemsInfo.size,
        liveTotal = { state.layoutInfo.totalItemsCount },
        liveVisibleCount = { state.layoutInfo.visibleItemsInfo.size },
        liveFirstIndex = { state.firstVisibleItemIndex },
        scrollToIndex = { index -> state.scrollToItem(index) },
        labelForIndex = labelForIndex
    )
}

/** 单列列表版本，逻辑与网格版完全一致。 */
@Composable
fun ScrollIndicator(
    state: LazyListState,
    modifier: Modifier = Modifier,
    labelForIndex: ((Int) -> String)? = null
) {
    val info = state.layoutInfo
    val firstVisible = info.visibleItemsInfo.firstOrNull()

    ScrollIndicatorCore(
        modifier = modifier,
        isScrolling = state.isScrollInProgress,
        total = info.totalItemsCount,
        firstIndex = firstVisible?.index ?: 0,
        firstOffset = firstVisible?.offset ?: 0,
        firstSize = firstVisible?.size ?: 1,
        visibleCount = info.visibleItemsInfo.size,
        liveTotal = { state.layoutInfo.totalItemsCount },
        liveVisibleCount = { state.layoutInfo.visibleItemsInfo.size },
        liveFirstIndex = { state.firstVisibleItemIndex },
        scrollToIndex = { index -> state.scrollToItem(index) },
        labelForIndex = labelForIndex
    )
}

@Composable
private fun ScrollIndicatorCore(
    modifier: Modifier,
    isScrolling: Boolean,
    total: Int,
    firstIndex: Int,
    firstOffset: Int,
    firstSize: Int,
    visibleCount: Int,
    liveTotal: () -> Int,
    liveVisibleCount: () -> Int,
    liveFirstIndex: () -> Int,
    scrollToIndex: suspend (Int) -> Unit,
    labelForIndex: ((Int) -> String)?
) {
    var scrolling by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var dragTargetIndex by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    var seekJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(isScrolling) {
        if (isScrolling) {
            scrolling = true
        } else {
            delay(900)
            scrolling = false
        }
    }

    val visible = total > 1 && (scrolling || dragging)
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "scrollIndicatorAlpha"
    )
    val thumbWidth by animateDpAsState(
        targetValue = if (dragging) ThumbWidthDragging else ThumbWidth,
        animationSpec = tween(durationMillis = 120),
        label = "scrollThumbWidth"
    )

    val itemHeight = firstSize.coerceAtLeast(1)
    val scrolled = (-firstOffset).toFloat() / itemHeight
    val layoutProgress = if (total > 1) {
        ((firstIndex + scrolled) / (total - 1).toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val visibleRatio = if (total > 0) {
        (visibleCount / total.toFloat()).coerceIn(0.04f, 1f)
    } else {
        1f
    }

    val progress = if (dragging) dragFraction else layoutProgress

    BoxWithConstraints(modifier = modifier) {
        val trackHeight = maxHeight
        val thumbHeight = if (trackHeight <= ThumbMin) {
            trackHeight
        } else {
            (trackHeight * visibleRatio).coerceAtLeast(ThumbMin)
        }
        val thumbOffsetY = (trackHeight - thumbHeight) * progress

        // 仅在右边缘 24dp 内响应竖向拖动，避免挡住左侧内容
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(ScrollBarTouchWidth)
                .fillMaxHeight()
                .pointerInput(Unit) {
                    fun thumbPxNow(): Float {
                        val track = size.height.toFloat()
                        val count = liveTotal()
                        val ratio = if (count <= 0) {
                            1f
                        } else {
                            (liveVisibleCount() / count.toFloat()).coerceIn(0.04f, 1f)
                        }
                        val minPx = ThumbMin.toPx()
                        return if (track <= minPx) track else (track * ratio).coerceAtLeast(minPx)
                    }

                    fun fractionFor(y: Float): Float {
                        val track = size.height.toFloat()
                        val movable = (track - thumbPxNow()).coerceAtLeast(1f)
                        return ((y - thumbPxNow() / 2f) / movable).coerceIn(0f, 1f)
                    }

                    fun seekTo(fraction: Float) {
                        val count = liveTotal()
                        if (count <= 1) return
                        val index = (fraction * (count - 1)).roundToInt().coerceIn(0, count - 1)
                        dragTargetIndex = index
                        if (index == liveFirstIndex()) return
                        seekJob?.cancel()
                        seekJob = scope.launch { scrollToIndex(index) }
                    }

                    detectVerticalDragGestures(
                        onDragStart = { position ->
                            if (liveTotal() <= 1) return@detectVerticalDragGestures
                            dragging = true
                            val fraction = fractionFor(position.y)
                            dragFraction = fraction
                            seekTo(fraction)
                        },
                        onVerticalDrag = { change, _ ->
                            if (!dragging) return@detectVerticalDragGestures
                            change.consume()
                            val fraction = fractionFor(change.position.y)
                            dragFraction = fraction
                            seekTo(fraction)
                        },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false }
                    )
                }
        )

        // 底槽：极淡的竖线，贴右边缘 4dp
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = EdgePadding)
                .fillMaxHeight()
                .width(TrackWidth)
                .clip(RoundedCornerShape(TrackWidth / 2))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f * alpha))
        )

        // 悬浮拇指胶囊
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = EdgePadding)
                .offset { IntOffset(0, thumbOffsetY.roundToPx()) }
                .width(thumbWidth)
                .height(thumbHeight)
                .clip(RoundedCornerShape(thumbWidth / 2))
                .background(
                    if (dragging) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.95f * alpha)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.60f * alpha)
                    }
                )
        )

        // 拖动时的位置气泡
        val bubbleLabel = if (dragging && labelForIndex != null) {
            labelForIndex(dragTargetIndex)
        } else {
            null
        }
        AnimatedVisibility(
            visible = !bubbleLabel.isNullOrBlank(),
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = EdgePadding + ThumbWidthDragging + 10.dp)
                .offset { IntOffset(0, thumbOffsetY.roundToPx()) }
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 4.dp
            ) {
                Text(
                    text = bubbleLabel.orEmpty(),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

/** 悬浮滚动条的可拖动热区宽度。 */
private val ScrollBarTouchWidth = 36.dp

/** 滚动条贴右边缘留白。 */
private val EdgePadding = 4.dp

/** 可视底槽宽度。 */
private val TrackWidth = 6.dp

/** 拇指常规宽度 / 拖动时加粗。 */
private val ThumbWidth = 8.dp
private val ThumbWidthDragging = 12.dp

/** 拇指最小高度：一千张的章节按比例只有 2dp，按不住。 */
private val ThumbMin = 48.dp
