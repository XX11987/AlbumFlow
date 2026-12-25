package com.albumflow.data.db

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RootDao {

    @Query("SELECT * FROM roots ORDER BY addedAt")
    fun observeAll(): Flow<List<RootEntity>>

    @Query("SELECT * FROM roots ORDER BY addedAt LIMIT 1")
    fun observeFirst(): Flow<RootEntity?>

    @Query("SELECT * FROM roots ORDER BY addedAt LIMIT 1")
    suspend fun first(): RootEntity?

    @Query("SELECT * FROM roots ORDER BY addedAt")
    suspend fun listAll(): List<RootEntity>

    @Query("SELECT * FROM roots WHERE treeUri = :treeUri")
    suspend fun get(treeUri: String): RootEntity?

    @Query("SELECT COUNT(*) FROM roots")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(root: RootEntity)

    /** 只是从列表里去掉，不动 albums/chapters/photos（数据留着，以后加回来还在）。 */
    @Query("DELETE FROM roots WHERE treeUri = :treeUri")
    suspend fun delete(treeUri: String)

    @Query("DELETE FROM roots")
    suspend fun clear()
}

@Dao
interface AlbumDao {

    /**
     * 只返回"根目录还在列表里"的相册。被移除的根目录留下的行不显示，
     * 这样移除一棵树不会在界面上留下无主的相册。
     */
    @Query(
        """
        SELECT a.* FROM albums a
        INNER JOIN roots r ON r.treeUri = a.rootTreeUri
        ORDER BY a.orderIndex
        """
    )
    fun observeAll(): Flow<List<AlbumEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM albums a
        INNER JOIN roots r ON r.treeUri = a.rootTreeUri
        """
    )
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<AlbumEntity>)

    /** 只清扫本棵树里这轮没见到的行，别的根目录不动。 */
    @Query("DELETE FROM albums WHERE rootTreeUri = :rootTreeUri AND scanId != :scanId")
    suspend fun prune(rootTreeUri: String, scanId: Long)

    @Query("SELECT * FROM albums WHERE documentId = :documentId")
    suspend fun get(documentId: String): AlbumEntity?

    @Query("SELECT documentId FROM albums WHERE rootTreeUri = :rootTreeUri")
    suspend fun listIdsByRoot(rootTreeUri: String): List<String>

    @Query("DELETE FROM albums WHERE documentId = :documentId")
    suspend fun delete(documentId: String)

    @Query(
        """
        UPDATE albums
        SET photoCount = :photoCount,
            chapterCount = :chapterCount,
            coverUri = :coverUri
        WHERE documentId = :documentId
        """
    )
    suspend fun updateStats(
        documentId: String,
        photoCount: Int,
        chapterCount: Int,
        coverUri: String?
    )

    @Query("DELETE FROM albums")
    suspend fun clear()
}

@Dao
interface ChapterDao {

    @Query("SELECT * FROM chapters WHERE albumDocumentId = :albumId ORDER BY orderIndex")
    fun observeByAlbum(albumId: String): Flow<List<ChapterEntity>>

    @Query("SELECT * FROM chapters WHERE documentId = :documentId")
    fun observeOne(documentId: String): Flow<ChapterEntity?>

    @Query("SELECT * FROM chapters WHERE documentId = :documentId")
    suspend fun get(documentId: String): ChapterEntity?

    /**
     * 章节元数据是每一轮扫描都会重算的，但阅读进度不能重置，
     * 所以新章节用 IGNORE 插入，老章节只更新元数据字段。
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoreAll(items: List<ChapterEntity>)

    @Query(
        """
        UPDATE chapters
        SET name = :name,
            orderIndex = :orderIndex,
            photoCount = :photoCount,
            coverUri = :coverUri,
            scanId = :scanId
        WHERE documentId = :documentId
        """
    )
    suspend fun updateMeta(
        documentId: String,
        name: String,
        orderIndex: Int,
        photoCount: Int,
        coverUri: String?,
        scanId: Long
    )

    @Query(
        """
        UPDATE chapters
        SET lastReadIndex = :index,
            lastReadOffset = :offset,
            finished = :finished,
            lastReadAt = :lastReadAt
        WHERE documentId = :documentId
        """
    )
    suspend fun saveProgress(
        documentId: String,
        index: Int,
        offset: Int,
        finished: Boolean,
        lastReadAt: Long
    )

    @Query("DELETE FROM chapters WHERE rootTreeUri = :rootTreeUri AND scanId != :scanId")
    suspend fun prune(rootTreeUri: String, scanId: Long)

    @Query("SELECT * FROM chapters WHERE albumDocumentId = :albumId ORDER BY orderIndex")
    suspend fun listByAlbum(albumId: String): List<ChapterEntity>

    /** 删图之后重算章节的张数与封面（不动名字、序号、阅读进度）。 */
    @Query("UPDATE chapters SET photoCount = :photoCount, coverUri = :coverUri WHERE documentId = :documentId")
    suspend fun updateStats(documentId: String, photoCount: Int, coverUri: String?)

    /** 删图后进度可能越界，夹到合法范围内。 */
    @Query(
        """
        UPDATE chapters
        SET lastReadIndex = :index,
            lastReadOffset = CASE WHEN lastReadIndex = :index THEN lastReadOffset ELSE 0 END,
            finished = CASE WHEN finished = 1 AND :index >= :maxIndex THEN 1 ELSE 0 END
        WHERE documentId = :documentId
        """
    )
    suspend fun clampProgress(documentId: String, index: Int, maxIndex: Int)

    @Query("DELETE FROM chapters WHERE albumDocumentId = :albumId")
    suspend fun deleteByAlbum(albumId: String)

    @Query("DELETE FROM chapters")
    suspend fun clear()
}

@Dao
interface PhotoDao {

    @Query("SELECT * FROM photos WHERE chapterDocumentId = :chapterId ORDER BY orderIndex")
    fun pagingSource(chapterId: String): PagingSource<Int, PhotoEntity>

    @Query("SELECT * FROM photos WHERE chapterDocumentId = :chapterId ORDER BY orderIndex")
    fun observeByChapter(chapterId: String): Flow<List<PhotoEntity>>

    @Query("SELECT * FROM photos WHERE chapterDocumentId = :chapterId ORDER BY orderIndex")
    suspend fun listByChapter(chapterId: String): List<PhotoEntity>

    /** width = 0 表示尺寸还没补全。 */
    @Query("SELECT * FROM photos WHERE width = 0 LIMIT :limit")
    suspend fun pendingDimensions(limit: Int): List<PhotoEntity>

    /** 某一章里尺寸还没补全的图，用来"打开章节时才测"。 */
    @Query("SELECT * FROM photos WHERE chapterDocumentId = :chapterId AND width = 0 ORDER BY orderIndex")
    suspend fun pendingDimensionsByChapter(chapterId: String): List<PhotoEntity>

    @Query("SELECT COUNT(*) FROM photos WHERE chapterDocumentId = :chapterId")
    suspend fun countByChapter(chapterId: String): Int

    /** 某一章已经测好的宽高。重扫时逐章取，避免把全库的宽高一次性读进内存。 */
    @Query("SELECT documentId, width, height FROM photos WHERE chapterDocumentId = :chapterId AND width > 0")
    suspend fun dimensionsByChapter(chapterId: String): List<PhotoDim>

    /** 每个相册里最新一张图的修改时间，用于"按时间排序"。 */
    @Query("SELECT albumDocumentId, MAX(lastModified) AS latestAt FROM photos GROUP BY albumDocumentId")
    fun observeAlbumLatest(): Flow<List<AlbumLatest>>

    /** 整个相册的全部图片，按章、再按章内顺序排好，供"删除相册"逐张处理。 */
    @Query("SELECT * FROM photos WHERE albumDocumentId = :albumId ORDER BY chapterDocumentId, orderIndex")
    suspend fun listByAlbum(albumId: String): List<PhotoEntity>

    /** 删除相册前的量级提示：多少张、占多少字节。 */
    @Query("SELECT COUNT(*) AS photoCount, COALESCE(SUM(size), 0) AS totalBytes FROM photos WHERE albumDocumentId = :albumId")
    suspend fun totalsByAlbum(albumId: String): AlbumTotals

    @Query("UPDATE photos SET width = :width, height = :height WHERE documentId = :documentId")
    suspend fun updateDimensions(documentId: String, width: Int, height: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PhotoEntity>)

    @Query("DELETE FROM photos WHERE rootTreeUri = :rootTreeUri AND scanId != :scanId")
    suspend fun prune(rootTreeUri: String, scanId: Long)

    @Query("DELETE FROM photos WHERE albumDocumentId = :albumId")
    suspend fun deleteByAlbum(albumId: String)

    @Query("SELECT * FROM photos WHERE documentId IN (:ids)")
    suspend fun byIds(ids: List<String>): List<PhotoEntity>

    @Query("DELETE FROM photos WHERE documentId IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    /** 删除中间的图之后，后面的位置序号要往前挪。 */
    @Query("UPDATE photos SET orderIndex = :orderIndex WHERE documentId = :documentId")
    suspend fun updateOrderIndex(documentId: String, orderIndex: Int)

    @Query("DELETE FROM photos")
    suspend fun clear()
}

/**
 * 回收站。和收藏表一样，不参与扫描。
 */
@Dao
interface TrashDao {

    @Query("SELECT * FROM trash_items WHERE pending = 0 ORDER BY deletedAt DESC")
    fun observeAll(): Flow<List<TrashEntity>>

    @Query("SELECT * FROM trash_items ORDER BY deletedAt DESC")
    suspend fun listAll(): List<TrashEntity>

    @Query("SELECT * FROM trash_items WHERE id = :id")
    suspend fun get(id: String): TrashEntity?

    @Query("SELECT * FROM trash_items WHERE deletedAt < :cutoff")
    suspend fun listOlderThan(cutoff: Long): List<TrashEntity>

    @Query("SELECT * FROM trash_items WHERE pending = 1")
    suspend fun listPending(): List<TrashEntity>

    @Query("UPDATE trash_items SET pending = 0, size = :size WHERE id = :id")
    suspend fun markReady(id: String, size: Long)

    @Query("SELECT COALESCE(SUM(size), 0) FROM trash_items WHERE pending = 0")
    fun observeTotalSize(): Flow<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: TrashEntity)

    @Query("DELETE FROM trash_items WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM trash_items")
    suspend fun clear()
}

/**
 * 收藏标记。整张表与扫描完全隔离，扫描不读也不写。
 */
@Dao
interface AlbumMarkDao {

    @Query("SELECT * FROM album_marks")
    fun observeAll(): Flow<List<AlbumMarkEntity>>

    @Query("SELECT albumDocumentId FROM album_marks")
    fun observeIds(): Flow<List<String>>

    @Query("SELECT * FROM album_marks WHERE albumDocumentId = :albumId")
    suspend fun get(albumId: String): AlbumMarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(mark: AlbumMarkEntity)

    @Query("DELETE FROM album_marks WHERE albumDocumentId = :albumId")
    suspend fun delete(albumId: String)

    @Query("UPDATE album_marks SET categoryId = :categoryId WHERE albumDocumentId = :albumId")
    suspend fun setCategory(albumId: String, categoryId: Long?)

    /** 删除分类时连带把该分类下的收藏一起取消。 */
    @Query("DELETE FROM album_marks WHERE categoryId = :categoryId")
    suspend fun deleteByCategory(categoryId: Long)

    @Query("DELETE FROM album_marks")
    suspend fun clear()
}

@Dao
interface FavoriteCategoryDao {

    @Query("SELECT * FROM favorite_categories ORDER BY orderIndex, id")
    fun observeAll(): Flow<List<FavoriteCategoryEntity>>

    @Query("SELECT * FROM favorite_categories ORDER BY orderIndex, id")
    suspend fun listAll(): List<FavoriteCategoryEntity>

    @Query("SELECT * FROM favorite_categories WHERE id = :id")
    suspend fun get(id: Long): FavoriteCategoryEntity?

    @Query("SELECT COUNT(*) FROM favorite_categories")
    suspend fun count(): Int

    @Query("SELECT COALESCE(MAX(orderIndex), -1) FROM favorite_categories")
    suspend fun maxOrderIndex(): Int

    @Insert
    suspend fun insert(category: FavoriteCategoryEntity): Long

    @Query("UPDATE favorite_categories SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM favorite_categories WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM favorite_categories")
    suspend fun clear()
}

/**
 * 标签及相册-标签关联。与扫描完全隔离。
 */
@Dao
interface TagDao {

    @Query("SELECT * FROM tags ORDER BY createdAt DESC, id DESC")
    fun observeAllTags(): Flow<List<TagEntity>>

    @Query("SELECT * FROM album_tags")
    fun observeAllAlbumTags(): Flow<List<AlbumTagEntity>>

    @Query("SELECT tagId FROM album_tags WHERE albumDocumentId = :albumId")
    fun observeTagIdsByAlbum(albumId: String): Flow<List<Long>>

    @Query("SELECT * FROM tags WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun findByName(name: String): TagEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: TagEntity): Long

    @Query("UPDATE tags SET name = :name WHERE id = :id")
    suspend fun renameTag(id: Long, name: String)

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun deleteTag(id: Long)

    @Query("SELECT COUNT(*) FROM album_tags WHERE albumDocumentId = :albumId AND tagId = :tagId")
    suspend fun hasAlbumTag(albumId: String, tagId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlbumTag(item: AlbumTagEntity)

    @Query("DELETE FROM album_tags WHERE albumDocumentId = :albumId AND tagId = :tagId")
    suspend fun deleteAlbumTag(albumId: String, tagId: Long)

    @Query("DELETE FROM album_tags WHERE tagId = :tagId")
    suspend fun deleteAlbumTagsByTag(tagId: Long)

    @Query("DELETE FROM album_tags WHERE albumDocumentId = :albumId")
    suspend fun deleteAlbumTagsByAlbum(albumId: String)
}
