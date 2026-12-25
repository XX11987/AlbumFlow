package com.albumflow.domain

import com.albumflow.data.db.AlbumEntity
import com.albumflow.data.settings.SortMode

/**
 * 相册列表排序。
 *
 * 「时间」用的是相册里最新一张图的文件修改时间（由 SQL 聚合出来），
 * 不是 EXIF 拍摄时间 —— 整目录拷贝时修改时间会趋同，那种情况下按名称排更靠谱。
 *
 * 时间相同的按名称兜底，避免每次刷新顺序乱跳。
 */
object AlbumSorter {

    fun sort(
        albums: List<AlbumEntity>,
        latestAt: Map<String, Long>,
        mode: SortMode
    ): List<AlbumEntity> = when (mode) {
        SortMode.NAME_ASC -> albums.sortedWith(byName(ascending = true))
        SortMode.NAME_DESC -> albums.sortedWith(byName(ascending = false))
        SortMode.TIME_DESC -> albums.sortedWith(byTime(latestAt, newestFirst = true))
        SortMode.TIME_ASC -> albums.sortedWith(byTime(latestAt, newestFirst = false))
    }

    private fun byName(ascending: Boolean): Comparator<AlbumEntity> =
        Comparator { a, b ->
            val result = NaturalOrder.compare(a.name, b.name)
            if (ascending) result else -result
        }

    private fun byTime(latestAt: Map<String, Long>, newestFirst: Boolean): Comparator<AlbumEntity> =
        Comparator { a, b ->
            val left = latestAt[a.documentId] ?: 0L
            val right = latestAt[b.documentId] ?: 0L
            val result = if (newestFirst) right.compareTo(left) else left.compareTo(right)
            if (result != 0) result else NaturalOrder.compare(a.name, b.name)
        }
}
