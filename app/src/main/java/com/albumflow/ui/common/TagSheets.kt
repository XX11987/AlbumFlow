package com.albumflow.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.albumflow.R
import com.albumflow.data.db.AlbumEntity
import com.albumflow.data.db.TagEntity
import com.albumflow.data.settings.TagMatchMode
import com.albumflow.ui.components.AppDialog
import com.albumflow.ui.theme.AppSpacing
import com.albumflow.ui.theme.AppTextStyles

fun matchesAlbumSearchAndTags(
    album: AlbumEntity,
    keyword: String,
    selectedTagIds: Set<Long>,
    matchMode: TagMatchMode,
    albumTagIds: Set<Long>,
    tagNameById: Map<Long, String>
): Boolean {
    if (selectedTagIds.isNotEmpty()) {
        val tagMatched = when (matchMode) {
            TagMatchMode.AND -> selectedTagIds.all { it in albumTagIds }
            TagMatchMode.OR -> selectedTagIds.any { it in albumTagIds }
        }
        if (!tagMatched) return false
    }
    if (keyword.isEmpty()) return true
    if (album.name.contains(keyword, ignoreCase = true)) return true
    return albumTagIds.any { id ->
        tagNameById[id]?.contains(keyword, ignoreCase = true) == true
    }
}

@Composable
fun TagFilterBar(
    tags: List<TagEntity>,
    tagCounts: Map<Long, Int>,
    selectedTagIds: Set<Long>,
    matchMode: TagMatchMode,
    onToggleTag: (Long) -> Unit,
    onToggleMatchMode: () -> Unit,
    onClearTags: () -> Unit,
    onManageTags: () -> Unit
) {
    if (tags.isEmpty()) return

    val sortedTags = remember(tags, tagCounts) {
        tags.sortedWith(
            compareByDescending<TagEntity> { tagCounts[it.id] ?: 0 }
                .thenBy { it.name.lowercase() }
        )
    }

    val tagChipColors = FilterChipDefaults.filterChipColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
    )

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
        contentPadding = PaddingValues(horizontal = AppSpacing.lg),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item(key = "tag-match-mode") {
            FilterChip(
                selected = true,
                onClick = onToggleMatchMode,
                shape = CircleShape,
                border = null,
                label = {
                    Text(
                        text = stringResource(
                            if (matchMode == TagMatchMode.AND) {
                                R.string.tag_match_and
                            } else {
                                R.string.tag_match_or
                            }
                        ),
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }

        if (selectedTagIds.isNotEmpty()) {
            item(key = "tag-clear") {
                Surface(
                    onClick = onClearTags,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Clear,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.tag_filter_clear),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        items(sortedTags, key = { it.id }) { tag ->
            val selected = tag.id in selectedTagIds
            val count = tagCounts[tag.id] ?: 0
            FilterChip(
                selected = selected,
                onClick = { onToggleTag(tag.id) },
                shape = CircleShape,
                border = null,
                colors = tagChipColors,
                label = {
                    Text(
                        text = if (count > 0) "${tag.name} ($count)" else tag.name,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFeatureSettings = AppTextStyles.TabularNums
                        )
                    )
                },
                leadingIcon = if (selected) {
                    {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    null
                }
            )
        }

        item(key = "tag-manage") {
            TextButton(onClick = onManageTags) {
                Text(
                    text = stringResource(R.string.tag_manage_action),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AlbumTagEditSheet(
    albumName: String,
    allTags: List<TagEntity>,
    attachedTagIds: Set<Long>,
    onCreateAndAttach: (String) -> Unit,
    onToggleTag: (Long) -> Unit,
    onManageAllTags: () -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember { mutableStateOf("") }

    fun submitNewTag() {
        val trimmed = input.trim()
        if (trimmed.isNotEmpty()) {
            onCreateAndAttach(trimmed)
            input = ""
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.xl)
                .padding(bottom = AppSpacing.xxl)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.tag_edit_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = albumName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (allTags.isNotEmpty()) {
                    TextButton(onClick = onManageAllTags) {
                        Text(
                            text = stringResource(R.string.tag_manage_action),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(Modifier.height(AppSpacing.md))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = CircleShape,
                    placeholder = { Text(stringResource(R.string.tag_add_hint)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitNewTag() })
                )
                Button(
                    onClick = ::submitNewTag,
                    enabled = input.isNotBlank(),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.tag_add_action))
                }
            }

            Spacer(Modifier.height(AppSpacing.lg))

            if (allTags.isEmpty()) {
                Text(
                    text = stringResource(R.string.tag_empty_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = AppSpacing.sm)
                )
            } else {
                val chipColors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    allTags.forEach { tag ->
                        val attached = tag.id in attachedTagIds
                        FilterChip(
                            selected = attached,
                            onClick = { onToggleTag(tag.id) },
                            shape = CircleShape,
                            border = null,
                            colors = chipColors,
                            label = { Text(tag.name) },
                            leadingIcon = if (attached) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else {
                                null
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagManageSheet(
    tags: List<TagEntity>,
    tagCounts: Map<Long, Int>,
    onRename: (Long, String) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var renameTarget by remember { mutableStateOf<TagEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<TagEntity?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.xl)
                .padding(bottom = AppSpacing.xxl)
        ) {
            Text(
                text = stringResource(R.string.tag_manage_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(AppSpacing.md))
            if (tags.isEmpty()) {
                Text(
                    text = stringResource(R.string.tag_empty_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = AppSpacing.md)
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                    items(tags, key = { it.id }) { tag ->
                        val count = tagCounts[tag.id] ?: 0
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tag.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.albums_count, count),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFeatureSettings = AppTextStyles.TabularNums
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { renameTarget = tag }) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = stringResource(R.string.tag_rename_title),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(onClick = { deleteTarget = tag }) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = stringResource(R.string.tag_delete_title),
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }
            }
        }
    }

    val renaming = renameTarget
    if (renaming != null) {
        var newName by remember(renaming.id) { mutableStateOf(renaming.name) }
        AppDialog(
            title = stringResource(R.string.tag_rename_title),
            onDismiss = { renameTarget = null },
            confirmText = stringResource(R.string.action_ok),
            onConfirm = {
                onRename(renaming.id, newName)
                renameTarget = null
            },
            confirmEnabled = newName.isNotBlank()
        ) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                singleLine = true,
                shape = CircleShape,
                placeholder = { Text(stringResource(R.string.tag_add_hint)) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    val deleting = deleteTarget
    if (deleting != null) {
        AppDialog(
            title = stringResource(R.string.tag_delete_title),
            onDismiss = { deleteTarget = null },
            confirmText = stringResource(R.string.action_delete),
            onConfirm = {
                onDelete(deleting.id)
                deleteTarget = null
            },
            destructive = true
        ) {
            Text(
                text = stringResource(R.string.tag_delete_message, deleting.name),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * 详情页书名下方的轻量化标签行：无描边、surfaceContainer 底 + 末尾「+ 标签」。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlbumDetailTagsRow(
    tags: List<TagEntity>,
    onClickTag: (Long) -> Unit,
    onAddTag: () -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        tags.forEach { tag ->
            Surface(
                onClick = { onClickTag(tag.id) },
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Text(
                    text = "#${tag.name}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        Surface(
            onClick = onAddTag,
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = stringResource(R.string.tag_add_chip),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
