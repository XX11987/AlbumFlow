package com.albumflow.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 用户授权的一个 SAF 树目录。首版只允许存在一个。
 */
@Entity(tableName = "roots")
data class RootEntity(
    @PrimaryKey val treeUri: String,
    val displayName: String,
    val addedAt: Long
)

/**
 * 相册 = 根目录下的第一层子文件夹。
 *
 * rootTreeUri 标明它属于哪棵树：多根目录之后，扫描只清扫本棵树的旧行，
 * 移除一棵根目录时也只把它从 roots 表里去掉，这里的行原样留着（以后加回来还在）。
 */
@Entity(tableName = "albums", indices = [Index("scanId"), Index("rootTreeUri")])
data class AlbumEntity(
    @PrimaryKey val documentId: String,
    val name: String,
    val orderIndex: Int,
    val chapterCount: Int,
    val photoCount: Int,
    val coverUri: String?,
    val scanId: Long,
    @ColumnInfo(defaultValue = "") val rootTreeUri: String = ""
)

/**
 * 章节 = 相册下的子文件夹（如果相册里直接放图，则用相册自身作隐式章节）。
 *
 * lastReadIndex / lastReadOffset 记录续读位置；finished 表示是否已读到末尾。
 */
@Entity(
    tableName = "chapters",
    indices = [Index("albumDocumentId"), Index("scanId"), Index("rootTreeUri")]
)
data class ChapterEntity(
    @PrimaryKey val documentId: String,
    val albumDocumentId: String,
    val name: String,
    val orderIndex: Int,
    val photoCount: Int,
    val coverUri: String?,
    val lastReadIndex: Int,
    val lastReadOffset: Int,
    val finished: Boolean,
    val lastReadAt: Long,
    val scanId: Long,
    @ColumnInfo(defaultValue = "") val rootTreeUri: String = ""
)

/**
 * 图片。orderIndex 是自然排序后的位置，阅读顺序以它为准。
 * width/height 由扫描后的尺寸补全流程填写，用于阅读器预先占位，避免滚动跳动。
 */
/**
 * 只读宽高的轻量投影：扫描前先把已有尺寸捞出来，
 * 这样 REPLACE 重新入库时不会把之前测好的宽高清零。
 */
data class PhotoDim(
    val documentId: String,
    val width: Int,
    val height: Int
)

@Entity(
    tableName = "photos",
    indices = [
        Index("chapterDocumentId"),
        Index("albumDocumentId"),
        Index("scanId"),
        Index("rootTreeUri")
    ]
)
data class PhotoEntity(
    @PrimaryKey val documentId: String,
    val chapterDocumentId: String,
    val albumDocumentId: String,
    val uri: String,
    val name: String,
    val size: Long,
    val lastModified: Long,
    val orderIndex: Int,
    val width: Int,
    val height: Int,
    val scanId: Long,
    @ColumnInfo(defaultValue = "") val rootTreeUri: String = ""
)

/**
 * 收藏分类。用户自己建的，可以改名。
 *
 * 注意：这张表**不参与扫描**，扫描只碰 albums/chapters/photos，
 * 所以分类和收藏不会被 prune 清掉。
 */
@Entity(tableName = "favorite_categories")
data class FavoriteCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val orderIndex: Int,
    val createdAt: Long
)

/**
 * 相册收藏标记（相册级，不是章节级）。
 *
 * 单独一张表的原因：albums 表每轮扫描都会 REPLACE + prune，
 * 收藏写在里面会被重置。这里只用 albumDocumentId 关联，扫描完全不碰。
 *
 * 行存在 = 已收藏；取消收藏直接删行（同时分类归属也就没了）。
 * categoryId 为 null 表示"未分类"。
 */
@Entity(tableName = "album_marks", indices = [Index("categoryId"), Index("rootTreeUri")])
data class AlbumMarkEntity(
    @PrimaryKey val albumDocumentId: String,
    val categoryId: Long?,
    val markedAt: Long,
    @ColumnInfo(defaultValue = "") val rootTreeUri: String = ""
)

/**
 * 「按时间排序」用的投影：一个相册里最新那张图的修改时间。
 * 只读投影，不是表。
 *
 * 注意这是文件修改时间，不是 EXIF 拍摄时间 —— 整目录拷贝过来的图时间会趋同。
 */
data class AlbumLatest(
    val albumDocumentId: String,
    val latestAt: Long
)

/** 删除相册前的量级统计：多少张图、共多少字节。 */
data class AlbumTotals(
    val photoCount: Int,
    val totalBytes: Long
)

/**
 * 回收站条目。
 *
 * 删除图片不是直接抹掉：先把文件字节复制到应用私有目录（filesDir/trash/），
 * 再从原目录删掉文件，最后在这里留一行记录用于恢复。
 * 30 天后由 TrashStore.purgeExpired 自动清理，也可以手动清空。
 *
 * 和收藏表一样，这张表**不参与扫描**。
 * parentDocumentId 是原文件所在目录（章节/相册）的 documentId，恢复时用它重建文件。
 *
 * pending = true 表示"复制完了但原文件还没确认删掉"（删到一半进程被杀）。
 * 启动时 TrashStore.reconcilePending 会逐条判断：原文件还在 → 这次删除没成功，
 * 丢掉回收站副本即可（不丢数据）；原文件已不在 → 补记 size 并转正。
 */
@Entity(tableName = "trash_items", indices = [Index("deletedAt")])
data class TrashEntity(
    @PrimaryKey val id: String,
    val fileName: String,
    val displayName: String,
    val mimeType: String,
    val size: Long,
    val deletedAt: Long,
    val treeUri: String,
    val parentDocumentId: String,
    val albumDocumentId: String,
    val chapterDocumentId: String,
    val documentId: String,
    /**
     * SQLite 里必须是 `INTEGER NOT NULL DEFAULT 0`（加列时 NOT NULL 必须带默认值），
     * 所以这里显式声明 defaultValue，让 Room 的建表语句和 MIGRATION_3_4 完全一致，
     * 否则升级后打开数据库会因为 schema 不匹配抛 IllegalStateException。
     */
    @ColumnInfo(defaultValue = "0") val pending: Boolean = false
)

/**
 * 用户自定义标签。与收藏表一样，完全独立于扫描流程，重扫不会丢标签。
 */
@Entity(tableName = "tags", indices = [Index(value = ["name"], unique = true)])
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long
)

/**
 * 相册与标签的多对多关联表。
 */
@Entity(
    tableName = "album_tags",
    primaryKeys = ["albumDocumentId", "tagId"],
    indices = [Index("tagId")]
)
data class AlbumTagEntity(
    val albumDocumentId: String,
    val tagId: Long,
    val createdAt: Long
)
