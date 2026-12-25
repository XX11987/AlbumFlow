package com.albumflow.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.albumflow.R
import com.albumflow.data.settings.AlbumLayout
import com.albumflow.data.settings.SortMode
import com.albumflow.ui.theme.AppSpacing
import com.albumflow.ui.theme.AppTextStyles

/**
 * 分组小标题：sectionLabel 样式 + onSurfaceVariant，可选右侧附加文字或细线。
 */
@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    showLine: Boolean = false
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = AppSpacing.md, bottom = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = AppTextStyles.sectionLabel.copy(fontFeatureSettings = AppTextStyles.TabularNums),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (showLine) {
            Spacer(Modifier.width(AppSpacing.md))
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (!trailing.isNullOrBlank()) {
            Spacer(Modifier.width(AppSpacing.sm))
            Text(
                text = trailing,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFeatureSettings = AppTextStyles.TabularNums
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

/**
 * 排序轻胶囊：文字 + ▾，surfaceContainer 底，无描边。
 */
@Composable
fun SortChip(
    sortMode: SortMode,
    onSelect: (SortMode) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Row(
                modifier = Modifier
                    .height(32.dp)
                    .padding(start = AppSpacing.md, end = AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(sortModeLabelRes(sortMode)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = stringResource(R.string.action_sort),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            SortMode.entries.forEach { mode ->
                val label = stringResource(sortModeLabelRes(mode))
                val selected = mode == sortMode
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (selected) "✓  $label" else label,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        onSelect(mode)
                        expanded = false
                    }
                )
            }
        }
    }
}

/**
 * 三图标视图分段控件（两列 / 三列 / 列表），32dp 高，无描边。
 */
@Composable
fun ViewModeToggle(
    layout: AlbumLayout,
    onSelect: (AlbumLayout) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.height(32.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ViewModeSegment(
                iconRes = R.drawable.ic_grid_two,
                contentDescription = stringResource(R.string.layout_two_columns),
                selected = layout == AlbumLayout.LARGE,
                onClick = { onSelect(AlbumLayout.LARGE) }
            )
            ViewModeSegment(
                iconRes = R.drawable.ic_grid_three,
                contentDescription = stringResource(R.string.layout_three_columns),
                selected = layout == AlbumLayout.SMALL,
                onClick = { onSelect(AlbumLayout.SMALL) }
            )
            ViewModeSegment(
                iconRes = R.drawable.ic_view_list,
                contentDescription = stringResource(R.string.layout_list),
                selected = layout == AlbumLayout.LIST,
                onClick = { onSelect(AlbumLayout.LIST) }
            )
        }
    }
}

@Composable
private fun ViewModeSegment(
    iconRes: Int,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.surfaceContainerLowest else Color.Transparent,
        animationSpec = tween(150),
        label = "viewModeBg"
    )
    val tint by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(150),
        label = "viewModeTint"
    )

    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
    }
}

fun sortModeLabelRes(mode: SortMode): Int = when (mode) {
    SortMode.NAME_ASC -> R.string.sort_name_asc
    SortMode.NAME_DESC -> R.string.sort_name_desc
    SortMode.TIME_DESC -> R.string.sort_time_desc
    SortMode.TIME_ASC -> R.string.sort_time_asc
}
