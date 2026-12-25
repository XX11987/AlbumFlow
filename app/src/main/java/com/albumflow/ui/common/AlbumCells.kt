package com.albumflow.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.albumflow.R
import com.albumflow.ui.components.BookCover
import com.albumflow.ui.components.SectionLabel
import com.albumflow.ui.theme.AppSpacing
import com.albumflow.ui.theme.AppTextStyles
import com.albumflow.ui.theme.CoverTokens

/** 收藏点亮色：全局统一为朱砂（tertiary）。 */
@Composable
fun favoriteTint(): Color = MaterialTheme.colorScheme.tertiary

/**
 * 纸本风书架网格项：
 * - 单层 BookCover（Crop + TopCenter + 暖阴影），仅在已收藏时于右上角显示 16dp 朱砂三角书签角。
 * - 书名与元信息移至封面下方，画面干净不遮图。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumGridCard(
    name: String,
    coverUri: String?,
    meta: String?,
    favorite: Boolean?,
    compact: Boolean,
    coverTarget: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onToggleFavorite: () -> Unit = {}
) {
    val corner = if (compact) CoverTokens.CornerSmall else CoverTokens.CornerDefault
    val accent = favoriteTint()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(corner))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            BookCover(
                uri = coverUri,
                target = coverTarget,
                contentDescription = name,
                ratio = CoverTokens.Ratio,
                corner = corner,
                shadowElevation = if (compact) 2.dp else CoverTokens.ShadowElevation,
                modifier = Modifier.fillMaxWidth()
            )
            if (favorite == true) {
                Canvas(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(16.dp)
                        .clip(RoundedCornerShape(topEnd = corner))
                ) {
                    val path = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width, 0f)
                        lineTo(size.width, size.height)
                        close()
                    }
                    drawPath(path = path, color = accent)
                }
            }
        }

        Spacer(Modifier.height(AppSpacing.sm))

        Text(
            text = name,
            style = if (compact) {
                MaterialTheme.typography.labelMedium
            } else {
                MaterialTheme.typography.titleSmall
            },
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        if (!meta.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFeatureSettings = AppTextStyles.TabularNums
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 列表模式下的一行：去卡片化，平铺在纸面上，以左缩进 88dp 的 0.5dp 细线分隔。
 * 封面 56×79 + 书名 + 元信息 + 前 2 个标签 + 行尾星标按钮。
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun AlbumListRow(
    name: String,
    coverUri: String?,
    meta: String?,
    favorite: Boolean?,
    coverTarget: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    tags: List<String> = emptyList(),
    showDivider: Boolean = true
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                )
                .padding(
                    start = AppSpacing.lg,
                    end = AppSpacing.sm,
                    top = AppSpacing.md,
                    bottom = AppSpacing.md
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BookCover(
                uri = coverUri,
                target = coverTarget,
                contentDescription = name,
                ratio = null,
                corner = CoverTokens.CornerSmall,
                shadowElevation = 2.dp,
                modifier = Modifier.size(width = 56.dp, height = 79.dp)
            )
            Spacer(Modifier.width(AppSpacing.lg))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!meta.isNullOrBlank()) {
                    Spacer(Modifier.height(AppSpacing.xs))
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFeatureSettings = AppTextStyles.TabularNums
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (tags.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        tags.take(2).forEach { tagName ->
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer
                            ) {
                                Text(
                                    text = "#$tagName",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
            if (favorite != null) {
                val scale by animateFloatAsState(
                    targetValue = if (favorite) 1.15f else 1f,
                    animationSpec = tween(durationMillis = 200),
                    label = "listFavScale"
                )
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = stringResource(
                            if (favorite) R.string.favorite_remove else R.string.favorite_add
                        ),
                        tint = if (favorite) {
                            favoriteTint()
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                    )
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 88.dp, end = AppSpacing.lg),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}

/**
 * 书架多根目录分组标题：委托给 SectionLabel + 细线。
 */
@Composable
fun BookshelfSectionHeader(
    name: String,
    count: Int,
    modifier: Modifier = Modifier
) {
    SectionLabel(
        text = "$name · $count",
        showLine = true,
        modifier = modifier
    )
}

/**
 * 长按相册弹出的“相册操作”小弹层：
 * - 编辑标签
 * - 收藏到分类… / 取消收藏
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumActionsSheet(
    albumName: String,
    isFavorite: Boolean,
    onEditTags: () -> Unit,
    onFavoriteToCategory: () -> Unit,
    onUnfavorite: () -> Unit,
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
                .padding(bottom = AppSpacing.xxl)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.sm)
            ) {
                Text(
                    text = stringResource(R.string.album_actions_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = albumName,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(AppSpacing.sm))

            // 1. 编辑标签
            AlbumActionRow(
                iconRes = R.drawable.ic_tag,
                title = stringResource(R.string.album_action_edit_tags),
                tint = MaterialTheme.colorScheme.onSurface,
                onClick = {
                    onDismiss()
                    onEditTags()
                }
            )
            // 2. 收藏到分类…
            AlbumActionRow(
                iconRes = if (isFavorite) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
                title = stringResource(R.string.album_action_favorite),
                tint = if (isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                onClick = {
                    onDismiss()
                    onFavoriteToCategory()
                }
            )
            // 3. 如已收藏，提供取消收藏
            if (isFavorite) {
                AlbumActionRow(
                    iconRes = R.drawable.ic_bookmark,
                    title = stringResource(R.string.album_action_unfavorite),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = {
                        onDismiss()
                        onUnfavorite()
                    }
                )
            }
        }
    }
}

@Composable
private fun AlbumActionRow(
    iconRes: Int,
    title: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = AppSpacing.xl, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(AppSpacing.lg))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = tint
        )
    }
}
