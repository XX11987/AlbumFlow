package com.albumflow.ui.common

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.albumflow.R
import com.albumflow.debug.Diagnostics

/**
 * 把崩溃堆栈和扫描轨迹分享出去（微信、邮件、任何能接文件的地方）。
 *
 * 用 FileProvider 而不是 file:// —— 后者在 API 24+ 会直接抛 FileUriExposedException。
 * 授权里的 authority 由 applicationId 拼出来，debug 包带 .debug 后缀也自动对应。
 */
fun exportDiagnostics(context: Context) {
    val files = Diagnostics.files()
    if (files.isEmpty()) {
        Toast.makeText(context, R.string.diagnostics_empty, Toast.LENGTH_SHORT).show()
        return
    }

    val authority = "${context.packageName}.fileprovider"
    val uris = ArrayList<Uri>(files.size)
    files.forEach { file ->
        runCatching { FileProvider.getUriForFile(context, authority, file) }
            .getOrNull()
            ?.let { uris.add(it) }
    }
    if (uris.isEmpty()) {
        Toast.makeText(context, R.string.diagnostics_empty, Toast.LENGTH_SHORT).show()
        return
    }

    val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "text/plain"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(
        Intent.createChooser(intent, context.getString(R.string.diagnostics_share_title))
    )
}
