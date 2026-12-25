package com.albumflow.ui.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.albumflow.AppGraph
import com.albumflow.data.scan.ScanState
import kotlinx.coroutines.delay
import java.io.File

/**
 * 格子/封面用的缩略图。
 *
 * 只有一条规则：**永远不解码原图**。
 * 有磁盘缓存就读小文件，没有就显示骨架微光占位，同时后台生成一份 320px/480px 的 WebP，
 * 生成完再淡入换成缩略图。第一次浏览会看到一小段占位，这是"绝不用原图填格子"的代价，
 * 换来的是滚动不再被几十毫秒一张的原图解码拖住。
 *
 * 延迟 [START_DELAY_MS] 再开始生成：快速滑过的一屏，格子还没生成就已经划走了，
 * 让"停留下来看得见"的格子先排进队列，比让它按滚动顺序排队更划算。
 *
 * 扫描期间**暂停生成**：扫描本身在读目录 + 写库，再叠上缩略图解码，两者抢 IO 又抢内存，
 * 正是"扫描到一半闪退"的那种叠加压力。此时已有的缓存照常显示，没有的就保持占位；
 * 扫描结束后 [scanning] 翻转，格子会自己把缩略图补上。
 */
@Composable
fun ThumbImage(
    uri: String,
    version: Long,
    target: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    alignment: Alignment = Alignment.Center
) {
    val scanning by AppGraph.scanManager.scanning.collectAsStateWithLifecycle(
        initialValue = AppGraph.scanManager.state.value is ScanState.Running
    )

    val file by produceState<File?>(initialValue = null, uri, version, target, scanning) {
        // 缓存命中是读一个小文件，很便宜，扫描期间也照常显示
        val hit = AppGraph.thumbs.cached(uri, target, version)
        if (hit != null) {
            value = hit
            return@produceState
        }
        if (scanning) {
            value = null
            return@produceState
        }
        delay(START_DELAY_MS)
        value = AppGraph.thumbs.generate(uri, target, version)
    }

    val cached = file
    if (cached != null) {
        val context = LocalContext.current
        val request = remember(cached, context) {
            ImageRequest.Builder(context)
                .data(cached)
                .crossfade(CROSSFADE_MS)
                .build()
        }
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale,
            alignment = alignment
        )
    } else {
        ThumbShimmerPlaceholder(modifier = modifier)
    }
}

@Composable
private fun ThumbShimmerPlaceholder(modifier: Modifier = Modifier) {
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlight = MaterialTheme.colorScheme.surfaceContainerHighest
    val transition = rememberInfiniteTransition(label = "thumbShimmer")
    val shift by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "thumbShimmerShift"
    )
    val brush = Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(shift, shift * 0.4f),
        end = Offset(shift + 320f, shift * 0.4f + 220f)
    )
    Box(modifier = modifier.background(brush))
}

/** 占位块出现后多久开始生成缩略图。 */
private const val START_DELAY_MS = 120L

/** 缩略图淡入时长。 */
private const val CROSSFADE_MS = 220
