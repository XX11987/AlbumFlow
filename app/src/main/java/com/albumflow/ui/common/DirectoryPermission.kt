package com.albumflow.ui.common

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.albumflow.AppGraph
import kotlinx.coroutines.launch

/**
 * 重新走一次目录授权，用来给旧版本升级上来的用户补"写权限"。
 *
 * 0.3.0 及更早的版本只申请了读权限，删除 / 恢复这类写操作会失败。
 * 这里让用户重新选一次目录：
 * - 选的是已有目录：只补权限位，不动数据（不会清库、不会丢阅读进度）；
 * - 选的是新目录：当作"再添加一个根目录"，同样不动已有数据。
 *
 * 调用方式：拿到返回的 launcher，用目标根目录 uri 作为入参 launch(uri)，
 * 系统选择器会直接停在那层目录上，用户点"使用此文件夹"即可。
 */
@Composable
fun rememberRegrantDirectory(onGranted: () -> Unit): ManagedActivityResultLauncher<Uri?, Uri?> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult

        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (e: SecurityException) {
            // 个别系统不返回持久授权，本次进程内的临时授权仍然可用
        }

        scope.launch {
            val existing = AppGraph.repository.roots().any { it.treeUri == uri.toString() }
            if (!existing) {
                // 不是已经认识的树（用户换了个目录）：按"再加一个根目录"处理
                AppGraph.repository.addRoot(uri)
            }
            onGranted()
        }
    }
}
