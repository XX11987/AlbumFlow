package com.albumflow.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import com.albumflow.ui.common.ThumbImage
import com.albumflow.ui.theme.CoverTokens

/**
 * 书本封面组件：单层 ThumbImage（ContentScale.Fit 完整展示不裁图），
 * 暖色微阴影 + 纸本纯色衬底（surfaceContainerHigh），无虚化衬底、无描边。
 */
@Composable
fun BookCover(
    uri: String?,
    target: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    ratio: Float? = CoverTokens.Ratio,
    corner: Dp = CoverTokens.CornerDefault,
    shadowElevation: Dp = CoverTokens.ShadowElevation
) {
    val shape = RoundedCornerShape(corner)
    val baseModifier = if (ratio != null) {
        modifier.aspectRatio(ratio)
    } else {
        modifier
    }

    Box(
        modifier = baseModifier
            .then(
                if (shadowElevation > Dp.Hairline) {
                    Modifier.shadow(
                        elevation = shadowElevation,
                        shape = shape,
                        ambientColor = CoverTokens.WarmShadowColor,
                        spotColor = CoverTokens.WarmShadowColor
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        if (uri != null) {
            ThumbImage(
                uri = uri,
                version = 0L,
                target = target,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                alignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
