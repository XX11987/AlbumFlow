package com.albumflow.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.albumflow.data.settings.AlbumLayout
import com.albumflow.data.settings.SortMode
import com.albumflow.ui.components.SortChip
import com.albumflow.ui.components.ViewModeToggle
import com.albumflow.ui.theme.AppSpacing

/**
 * 书架第二行工具控制条（44dp）：左侧轻胶囊排序 SortChip，右侧三图标分段视图切换 ViewModeToggle。
 */
@Composable
fun ShelfControlBar(
    sortMode: SortMode,
    layout: AlbumLayout,
    onSelectSort: (SortMode) -> Unit,
    onSelectLayout: (AlbumLayout) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .padding(horizontal = AppSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        SortChip(sortMode = sortMode, onSelect = onSelectSort)
        ViewModeToggle(layout = layout, onSelect = onSelectLayout)
    }
}
