package com.albumflow.ui.common

import java.util.Locale

/**
 * 把字节数变成给人看的形式：1024 进制，保留一位小数。
 *
 * 只用于界面提示（"约 1.2 GB"），不参与任何计算，所以不用太精确。
 */
fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var index = 0
    while (value >= 1024.0 && index < units.lastIndex) {
        value /= 1024.0
        index++
    }
    return if (index == 0) {
        "${bytes} B"
    } else {
        String.format(Locale.US, "%.1f %s", value, units[index])
    }
}
