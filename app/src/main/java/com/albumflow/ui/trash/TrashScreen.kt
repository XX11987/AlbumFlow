package com.albumflow.ui.trash

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.albumflow.AppGraph
import com.albumflow.R
import com.albumflow.data.db.TrashEntity
import com.albumflow.ui.common.PhotoImage
import com.albumflow.ui.components.AppDialog
import com.albumflow.ui.components.EmptyState
import com.albumflow.ui.components.SubPageTopBar
import com.albumflow.ui.components.illustration
import com.albumflow.ui.theme.AppSpacing
import com.albumflow.ui.theme.AppTextStyles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class TrashViewModel : ViewModel() {

    private val trash = AppGraph.trash

    val items: StateFlow<List<TrashEntity>> = trash.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val totalSize: StateFlow<Long> = trash.observeTotalSize()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    private val _message = MutableStateFlow<Int?>(null)
    val message: StateFlow<Int?> = _message

    fun clearMessage() {
        _message.value = null
    }

    fun restore(item: TrashEntity) {
        viewModelScope.launch {
            val ok = trash.restore(item)
            if (ok) {
                AppGraph.scanManager.rescan()
                _message.value = R.string.trash_restore_ok
            } else {
                _message.value = R.string.trash_restore_failed
            }
        }
    }

    fun deleteForever(item: TrashEntity) {
        viewModelScope.launch { trash.deleteForever(item) }
    }

    fun empty() {
        viewModelScope.launch {
            trash.empty()
            _message.value = R.string.trash_emptied
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { TrashViewModel() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(onBack: () -> Unit) {
    val viewModel: TrashViewModel = viewModel(factory = TrashViewModel.Factory)
    val items by viewModel.items.collectAsStateWithLifecycle()
    val totalSize by viewModel.totalSize.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }

    var deleteTarget by remember { mutableStateOf<TrashEntity?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        val res = message ?: return@LaunchedEffect
        snackbar.showSnackbar(context.getString(res))
        viewModel.clearMessage()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SubPageTopBar(
                title = stringResource(R.string.trash_title),
                subtitle = if (items.isNotEmpty()) {
                    stringResource(R.string.trash_subtitle, formatSize(totalSize))
                } else {
                    null
                },
                onBack = onBack,
                showDivider = scrolled,
                actions = {
                    if (items.isNotEmpty()) {
                        TextButton(onClick = { confirmEmpty = true }) {
                            Text(
                                text = stringResource(R.string.trash_clear_short),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            if (items.isEmpty()) {
                EmptyState(
                    illustrationPainter = illustration(
                        R.drawable.illus_trash_empty_light,
                        R.drawable.illus_trash_empty_dark
                    ),
                    title = stringResource(R.string.trash_empty)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = AppSpacing.xs)
                ) {
                    itemsIndexed(items, key = { _, it -> it.id }) { index, item ->
                        TrashRow(
                            item = item,
                            showDivider = index + 1 < items.size,
                            onRestore = { viewModel.restore(item) },
                            onDelete = { deleteTarget = item }
                        )
                    }
                }
            }
        }
    }

    val deleting = deleteTarget
    if (deleting != null) {
        AppDialog(
            title = stringResource(R.string.trash_delete_forever),
            onDismiss = { deleteTarget = null },
            confirmText = stringResource(R.string.action_delete),
            onConfirm = {
                viewModel.deleteForever(deleting)
                deleteTarget = null
            },
            destructive = true
        ) {
            Text(
                text = stringResource(R.string.trash_delete_message, deleting.displayName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (confirmEmpty) {
        AppDialog(
            title = stringResource(R.string.trash_empty_action),
            onDismiss = { confirmEmpty = false },
            confirmText = stringResource(R.string.action_delete),
            onConfirm = {
                confirmEmpty = false
                viewModel.empty()
            },
            destructive = true
        ) {
            Text(
                text = stringResource(R.string.trash_empty_message, items.size),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TrashRow(
    item: TrashEntity,
    showDivider: Boolean,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val daysElapsed = TimeUnit.MILLISECONDS.toDays(
        (System.currentTimeMillis() - item.deletedAt).coerceAtLeast(0L)
    ).toInt()
    val daysRemaining = (30 - daysElapsed).coerceAtLeast(1)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = AppSpacing.lg, end = AppSpacing.xs, top = AppSpacing.md, bottom = AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                val file = AppGraph.trash.fileOf(item)
                PhotoImage(
                    uri = Uri.fromFile(file).toString(),
                    contentDescription = item.displayName,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(Modifier.width(AppSpacing.md))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.trash_item_meta,
                        formatDate(item.deletedAt),
                        formatSize(item.size)
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFeatureSettings = AppTextStyles.TabularNums
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.trash_expires_in, daysRemaining),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFeatureSettings = AppTextStyles.TabularNums
                    ),
                    color = if (daysRemaining <= 3) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            IconButton(onClick = onRestore) {
                Icon(
                    painter = painterResource(R.drawable.ic_restore),
                    contentDescription = stringResource(R.string.trash_restore),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.action_more),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.trash_delete_forever),
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 84.dp, end = AppSpacing.lg),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> String.format(Locale.CHINA, "%.2f GB", bytes / 1024.0 / 1024.0 / 1024.0)
    bytes >= 1024L * 1024L -> String.format(Locale.CHINA, "%.1f MB", bytes / 1024.0 / 1024.0)
    bytes >= 1024L -> String.format(Locale.CHINA, "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}

private fun formatDate(millis: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(millis))
