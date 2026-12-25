package com.albumflow.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.decode.BitmapFactoryDecoder
import coil3.request.ImageRequest

/**
 * 统一入口：所有图片都经过这里。
 *
 * 不手动指定 size，交给 Coil 用布局约束决定解码尺寸 —— 容器多大就解多大，
 * 这是整套内存策略里最要紧的一层（相册里可能有 4800 万像素的原图）。
 *
 * animate = false（默认）时强制用 BitmapFactoryDecoder 解码：
 * GIF / 动图 WebP 只会解出第一帧，是静态的。
 * 列表、网格、封面全走这条路径 —— 几十张小图同时播动画会直接卡死。
 *
 * animate = true 时才让 coil-gif 注册的动画解码器接手，目前只有阅读器会这么请求。
 * 阅读器是 LazyColumn，屏幕外的页不会被组合，所以实际同时播放的数量就是
 * "当前页 + 相邻一点点"，正好是需要的范围，不用额外做可见性判断。
 */
@Composable
fun PhotoImage(
    uri: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    animate: Boolean = false
) {
    val context = LocalContext.current
    val request = remember(uri, animate) {
        ImageRequest.Builder(context)
            .data(uri)
            .apply {
                if (!animate) {
                    decoderFactory(BitmapFactoryDecoder.Factory())
                }
            }
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale
    )
}
