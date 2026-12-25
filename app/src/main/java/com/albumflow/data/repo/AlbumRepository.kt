package com.albumflow.data.repo

import android.net.Uri
import androidx.paging.PagingSource
import androidx.room.withTransaction
import com.albumflow.data.MediaLock
import com.albumflow.data.db.AlbumDatabase
import com.albumflow.data.db.AlbumEntity
import com.albumflow.data.db.AlbumLatest
import com.albumflow.data.db.AlbumMarkEntity
import com.albumflow.data.db.AlbumTagEntity
import com.albumflow.data.db.AlbumTotals
import com.albumflow.data.db.ChapterEntity
import com.albumflow.data.db.FavoriteCategoryEntity
import com.albumflow.data.db.PhotoEntity
import com.albumflow.data.db.RootEntity
import com.albumflow.data.db.TagEntity
import com.albumflow.data.saf.SafScanner
import com.albumflow.data.trash.TrashStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class AlbumRepository(
    private val db: AlbumDatabase,
    private val scanner: SafScanner,
    private val trash: TrashStore
) {

    // ---------- 根目录 ----------

    fun observeRoots(): Flow<List<RootEntity>> = db.rootDao().observeAll()

    fun observeRoot(): Flow<RootEntity?> = db.rootDao().observeFirst()

    suspend fun firstRoot(): RootEntity? = db.rootDao().first()

    suspend fun roots(): List<RootEntity> = db.rootDao().listAll()

    suspend fun root(treeUri: String): RootEntity? = db.rootDao().get(treeUri)

    /** 某个根目录的授权是否带写权限（删除到回收站 / 恢复都需要）。 */
    suspend fun canWrite(treeUri: String): Boolean = trash.hasWriteAccess(treeUri)

    /** 有没有哪棵树缺写权限（用于在相册页提示"补授权"）。 */
    suspend fun writeMissing(): List<RootEntity> =
        db.rootDao().listAll().filter { !trash.hasWriteAccess(it.treeUri) }

    /** 这一批图片所在的每棵树都有写权限吗（多根下不能只看第一棵）。 */
    suspend fun canWriteForPhotos(photoIds: List<String>): Boolean {
        val roots = db.photoDao().byIds(photoIds).map { it.rootTreeUri }.distinct()
        if (roots.isEmpty()) return false
        return roots.all { trash.hasWriteAccess(it) }
    }

    /**
     * 添加一棵根目录。
     *
     * 拒绝两棵树互相包含（比如同时加 `Pictures` 和 `Pictures/漫画`）：
     * 重叠的话同一张图会被扫两遍，documentId 相同 → chapters/photos 主键撞车，
     * 缩略图也会算两份。这里用 tree 的 documentId 做路径前缀判断。
     */
    suspend fun addRoot(treeUri: Uri): AddRootResult {
        val uriString = treeUri.toString()
        val docId = scanner.rootDocumentId(treeUri).trimEnd('/')
        val existing = db.rootDao().listAll()
        if (existing.any { it.treeUri == uriString }) return AddRootResult.ALREADY_ADDED

        val conflict = existing.firstOrNull {
            val other = scanner.rootDocumentId(Uri.parse(it.treeUri)).trimEnd('/')
            other == docId ||
                other.startsWith("$docId/") ||
                docId.startsWith("$other/")
        }
        if (conflict != null) return AddRootResult.OVERLAPS

        db.rootDao().insert(
            RootEntity(
                treeUri = uriString,
                displayName = scanner.displayName(treeUri),
                addedAt = System.currentTimeMillis()
            )
        )
        return AddRootResult.ADDED
    }

    /**
     * 把一棵树从列表里移除。
     *
     * 只删 roots 那一行：相册、章节、图片、阅读进度、收藏全都留着。
     * 以后再把同一个目录加回来，重扫会认领这些行，进度和收藏都还在。
     * 界面上因为 observeAlbums 是 INNER JOIN roots，这些行暂时不显示。
     */
    suspend fun removeRoot(treeUri: String) {
        db.rootDao().delete(treeUri)
    }

    /** 清空所有根目录（不留数据），只在用户明确选"全部清除"时用。 */
    suspend fun clearAllRoots() {
        db.withTransaction {
            db.photoDao().clear()
            db.chapterDao().clear()
            db.albumDao().clear()
            db.albumMarkDao().clear()
            db.rootDao().clear()
        }
    }

    // ---------- 相册 / 章节 / 图片 ----------

    fun observeAlbums(): Flow<List<AlbumEntity>> = db.albumDao().observeAll()

    suspend fun albumCount(): Int = db.albumDao().count()

    suspend fun album(albumDocumentId: String): AlbumEntity? = db.albumDao().get(albumDocumentId)

    fun observeChapters(albumDocumentId: String): Flow<List<ChapterEntity>> =
        db.chapterDao().observeByAlbum(albumDocumentId)

    /** 每个相册里最新一张图的修改时间，用于"按时间排序"。 */
    fun observeAlbumLatest(): Flow<List<AlbumLatest>> = db.photoDao().observeAlbumLatest()

    fun observeChapter(chapterDocumentId: String): Flow<ChapterEntity?> =
        db.chapterDao().observeOne(chapterDocumentId)

    fun observePhotos(chapterDocumentId: String): Flow<List<PhotoEntity>> =
        db.photoDao().observeByChapter(chapterDocumentId)

    fun pagedPhotos(chapterDocumentId: String): PagingSource<Int, PhotoEntity> =
        db.photoDao().pagingSource(chapterDocumentId)

    suspend fun saveProgress(
        chapterDocumentId: String,
        index: Int,
        offset: Int,
        finished: Boolean
    ) {
        db.chapterDao().saveProgress(
            documentId = chapterDocumentId,
            index = index,
            offset = offset,
            finished = finished,
            lastReadAt = System.currentTimeMillis()
        )
    }

    // ---------- 收藏 / 收藏分类 ----------

    fun observeAlbumMarks(): Flow<List<AlbumMarkEntity>> = db.albumMarkDao().observeAll()

    /** 只关心"哪些相册被收藏了"时用这个，比拿整张表轻。 */
    fun observeFavoriteIds(): Flow<Set<String>> =
        db.albumMarkDao().observeIds().map { it.toSet() }

    fun observeCategories(): Flow<List<FavoriteCategoryEntity>> =
        db.favoriteCategoryDao().observeAll()

    suspend fun isFavorite(albumDocumentId: String): Boolean =
        db.albumMarkDao().get(albumDocumentId) != null

    /** 收藏 / 取消收藏。返回操作之后的状态：true = 已收藏。 */
    suspend fun toggleFavorite(albumDocumentId: String): Boolean {
        val existing = db.albumMarkDao().get(albumDocumentId)
        return if (existing == null) {
            db.albumMarkDao().upsert(
                AlbumMarkEntity(
                    albumDocumentId = albumDocumentId,
                    categoryId = null,
                    markedAt = System.currentTimeMillis()
                )
            )
            true
        } else {
            // 取消收藏时整行删掉，分类归属一并消失
            db.albumMarkDao().delete(albumDocumentId)
            false
        }
    }

    /**
     * 把相册归到某个分类。如果它还没被收藏，顺手收藏。
     * categoryId 传 null 表示移到"未分类"。
     */
    suspend fun setFavoriteCategory(albumDocumentId: String, categoryId: Long?) {
        db.withTransaction {
            val existing = db.albumMarkDao().get(albumDocumentId)
            if (existing == null) {
                db.albumMarkDao().upsert(
                    AlbumMarkEntity(
                        albumDocumentId = albumDocumentId,
                        categoryId = categoryId,
                        markedAt = System.currentTimeMillis()
                    )
                )
            } else {
                db.albumMarkDao().setCategory(albumDocumentId, categoryId)
            }
        }
    }

    suspend fun createCategory(name: String): Long = db.withTransaction {
        val nextOrder = db.favoriteCategoryDao().maxOrderIndex() + 1
        db.favoriteCategoryDao().insert(
            FavoriteCategoryEntity(
                name = name.trim(),
                orderIndex = nextOrder,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun renameCategory(id: Long, name: String) {
        db.favoriteCategoryDao().rename(id, name.trim())
    }

    /** 删除分类：该分类下的相册连收藏一起取消（用户明确要的行为）。 */
    suspend fun deleteCategory(id: Long) {
        db.withTransaction {
            db.albumMarkDao().deleteByCategory(id)
            db.favoriteCategoryDao().delete(id)
        }
    }

    // ---------- 标签（Tag） ----------

    fun observeTags(): Flow<List<TagEntity>> = db.tagDao().observeAllTags()

    fun observeAlbumTags(): Flow<List<AlbumTagEntity>> = db.tagDao().observeAllAlbumTags()

    fun observeAlbumTagIds(albumDocumentId: String): Flow<Set<Long>> =
        db.tagDao().observeTagIdsByAlbum(albumDocumentId).map { it.toSet() }

    /** 新建（或复用已有同名）标签并绑定到指定相册。 */
    suspend fun createTagAndAttach(albumDocumentId: String, rawName: String) {
        val name = rawName.trim()
        if (name.isEmpty()) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            val existing = db.tagDao().findByName(name)
            val tagId = if (existing != null) {
                existing.id
            } else {
                val inserted = db.tagDao().insertTag(TagEntity(name = name, createdAt = now))
                if (inserted > 0L) inserted else db.tagDao().findByName(name)?.id ?: return@withTransaction
            }
            db.tagDao().insertAlbumTag(
                AlbumTagEntity(
                    albumDocumentId = albumDocumentId,
                    tagId = tagId,
                    createdAt = now
                )
            )
        }
    }

    /** 切换相册上的某个标签（已绑定则移除，未绑定则添加）。 */
    suspend fun toggleAlbumTag(albumDocumentId: String, tagId: Long) {
        db.withTransaction {
            if (db.tagDao().hasAlbumTag(albumDocumentId, tagId) > 0) {
                db.tagDao().deleteAlbumTag(albumDocumentId, tagId)
            } else {
                db.tagDao().insertAlbumTag(
                    AlbumTagEntity(
                        albumDocumentId = albumDocumentId,
                        tagId = tagId,
                        createdAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    suspend fun renameTag(tagId: Long, rawName: String) {
        val name = rawName.trim()
        if (name.isEmpty()) return
        val conflict = db.tagDao().findByName(name)
        if (conflict != null && conflict.id != tagId) return
        db.tagDao().renameTag(tagId, name)
    }

    suspend fun deleteTag(tagId: Long) {
        db.withTransaction {
            db.tagDao().deleteAlbumTagsByTag(tagId)
            db.tagDao().deleteTag(tagId)
        }
    }

    // ---------- 图片尺寸 ----------

    /**
     * 只测**某一章**里还没测过的图片尺寸，测完一次性写库。
     *
     * 为什么按章测：读尺寸要真的打开每张图（SAF openFileDescriptor + 解码头），
     * 一张几十毫秒，几千张就要好几分钟。而尺寸只影响阅读器里的占位高度，
     * 所以完全没必要在扫描时全量测，等用户真打开这一章再测就行。
     *
     * 并发 6 路，一章几十张通常几百毫秒；测过就存库，下次进同一章是 0 代价。
     * 读失败写 -1，避免下次又被当成"待测"反复重试。
     *
     * @return 实际测量的张数；0 表示这一章早就测过了。
     */
    suspend fun measureChapter(
        chapterDocumentId: String,
        concurrency: Int = 6,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): Int {
        val pending = db.photoDao().pendingDimensionsByChapter(chapterDocumentId)
        if (pending.isEmpty()) return 0

        val total = pending.size
        val done = AtomicInteger(0)
        val semaphore = Semaphore(concurrency)
        val measured = ConcurrentHashMap<String, Pair<Int, Int>>()

        withContext(Dispatchers.IO) {
            coroutineScope {
                pending.forEach { photo ->
                    launch {
                        semaphore.withPermit {
                            val bounds = scanner.readImageBounds(Uri.parse(photo.uri))
                            measured[photo.documentId] = bounds ?: (-1 to -1)
                            onProgress(done.incrementAndGet(), total)
                        }
                    }
                }
            }
        }

        // 攒齐再一次事务写完，避免几十次单独写库把 Flow 抖成一片
        db.withTransaction {
            measured.forEach { (documentId, wh) ->
                db.photoDao().updateDimensions(documentId, wh.first, wh.second)
            }
        }
        return total
    }

    // ---------- 删除（移入回收站） ----------

    /**
     * 批量把图片移进回收站。
     *
     * 一张一张来：复制字节 → 删原文件 → 记一行回收站记录。并发 4 路，
     * 因为每次删除都是一次 binder 往返（几十到一百多毫秒），串行删 300 张要半分钟。
     *
     * 返回真正移走的张数。授权失效、供应商不支持删除的时候，计数会少于入参。
     */
    suspend fun movePhotosToTrash(
        photoIds: List<String>,
        concurrency: Int = 4,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): Int {
        if (photoIds.isEmpty()) return 0
        val photos = db.photoDao().byIds(photoIds)
        if (photos.isEmpty()) return 0

        val total = photos.size
        val done = AtomicInteger(0)
        val semaphore = Semaphore(concurrency)
        val removed = Collections.synchronizedList(mutableListOf<String>())
        val throttle = ProgressThrottle(total, onProgress)

        // 和扫描互斥：扫描的目录快照里可能还有这些图片，交错跑会把它们写回来。
        // 从界面进来时已经检查过"正在扫描就别删"，这里再兜一层（防 TOCTOU）。
        // 整个循环放 IO：每次删除/复制都是几十到几百毫秒的 binder 调用。
        withContext(Dispatchers.IO) {
            MediaLock.mutex.withLock {
                coroutineScope {
                    photos.forEach { photo ->
                        launch {
                            semaphore.withPermit {
                                // 多根之后每张图要知道自己在哪棵树上（删除要用对的 tree）
                                val treeUri = Uri.parse(photo.rootTreeUri)
                                if (trash.moveToTrash(photo, treeUri)) {
                                    removed.add(photo.documentId)
                                }
                                done.incrementAndGet()
                                throttle.step()
                            }
                        }
                    }
                }

                if (removed.isNotEmpty()) {
                    reconcileDeleted(removed.toList())
                }
            }
        }

        return removed.size
    }

    /**
     * 删完之后把数据库掰回一致：
     * 图片行删掉、章节重新编号并重算张数/封面、阅读进度夹回合法范围、相册张数重算。
     * 空章节和空相册都保留行——磁盘上的文件夹还在，删了行反而会让用户以为数据丢了。
     */
    private suspend fun reconcileDeleted(photoDocumentIds: List<String>) {
        val photos = db.photoDao().byIds(photoDocumentIds)
        if (photos.isEmpty()) return
        val chapterIds = photos.map { it.chapterDocumentId }.distinct()
        val albumIds = photos.map { it.albumDocumentId }.distinct()

        db.withTransaction {
            db.photoDao().deleteByIds(photoDocumentIds)

            chapterIds.forEach { chapterId ->
                val remaining = db.photoDao().listByChapter(chapterId)
                remaining.forEachIndexed { index, photo ->
                    if (photo.orderIndex != index) {
                        db.photoDao().updateOrderIndex(photo.documentId, index)
                    }
                }
                db.chapterDao().updateStats(
                    documentId = chapterId,
                    photoCount = remaining.size,
                    coverUri = remaining.firstOrNull()?.uri
                )
                val chapter = db.chapterDao().get(chapterId)
                if (chapter != null) {
                    val maxIndex = (remaining.size - 1).coerceAtLeast(0)
                    db.chapterDao().clampProgress(
                        documentId = chapterId,
                        index = chapter.lastReadIndex.coerceIn(0, maxIndex),
                        maxIndex = maxIndex
                    )
                }
            }

            albumIds.forEach { albumId ->
                val chapters = db.chapterDao().listByAlbum(albumId)
                db.albumDao().updateStats(
                    documentId = albumId,
                    photoCount = chapters.sumOf { it.photoCount },
                    chapterCount = chapters.size,
                    coverUri = chapters.firstOrNull { it.coverUri != null }?.coverUri
                )
            }
        }
    }

    /** 删除相册前的量级统计，用于确认框。 */
    suspend fun albumTotals(albumDocumentId: String): AlbumTotals =
        db.photoDao().totalsByAlbum(albumDocumentId)

    /**
     * 删除整个相册。
     *
     * 两种方式：
     * - [toTrash] = true：逐张复制到回收站再删原文件，30 天内可恢复；
     * - [toTrash] = false：直接用 SAF 删文件，不进回收站，省掉"复制一份"的临时占用。
     *
     * 图片删完之后再尝试删文件夹：章节文件夹逐个删，最后删相册文件夹。
     * 这一步失败是正常的（目录里还有扫描没纳入的东西、或 provider 不让删非空目录），
     * 不递归强删，交给用户自己处理。
     *
     * 中途取消时：已经处理掉的那部分照样落库（回滚不现实，文件真的没了），
     * 剩下的留给重扫校正。
     */
    suspend fun deleteAlbum(
        albumDocumentId: String,
        toTrash: Boolean,
        concurrency: Int = 4,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): DeleteAlbumResult {
        val album = db.albumDao().get(albumDocumentId)
        val treeUri = Uri.parse(album?.rootTreeUri.orEmpty())
        if (album == null || album.rootTreeUri.isBlank()) {
            return DeleteAlbumResult(0, 0, false)
        }
        val photos = db.photoDao().listByAlbum(albumDocumentId)
        val chapters = db.chapterDao().listByAlbum(albumDocumentId)
        val total = photos.size

        val done = AtomicInteger(0)
        val removed = Collections.synchronizedList(mutableListOf<String>())
        var cancelled = false
        val throttle = ProgressThrottle(total, onProgress)

        try {
            // 整个删除循环放 IO 线程：每一张都是一次 binder 调用，几十到几百毫秒。
            // 之前这段继承的是 viewModelScope 的 Main，删几百张就被系统当 ANR 杀掉。
            withContext(Dispatchers.IO) {
                MediaLock.mutex.withLock {
                    photos.chunked(concurrency).forEach { chunk ->
                        currentCoroutineContext().ensureActive()
                        coroutineScope {
                            chunk.forEach { photo ->
                                launch {
                                    val ok = if (toTrash) {
                                        trash.moveToTrash(photo, treeUri)
                                    } else {
                                        scanner.deleteDocument(treeUri, photo.documentId)
                                    }
                                    if (ok) removed.add(photo.documentId)
                                    done.incrementAndGet()
                                    throttle.step()
                                }
                            }
                        }
                    }
                    if (removed.isNotEmpty()) reconcileDeleted(removed.toList())
                }
            }
        } catch (e: CancellationException) {
            // 取消之后协程已经不可挂起，落库要放到 NonCancellable 里
            cancelled = true
            withContext(NonCancellable) {
                MediaLock.mutex.withLock {
                    if (removed.isNotEmpty()) reconcileDeleted(removed.toList())
                }
            }
        }

        if (!cancelled) {
            // 先删空章节目录，再删相册目录；任何一步失败都忽略
            withContext(Dispatchers.IO) {
                chapters.forEach { scanner.deleteDocument(treeUri, it.documentId) }
                scanner.deleteDocument(treeUri, albumDocumentId)
            }
            // 全部图片均已删除时，直接把相册/章节/收藏记录从库里清理掉，无需再全量重扫
            if (removed.size >= total) {
                db.withTransaction {
                    db.photoDao().deleteByAlbum(albumDocumentId)
                    db.chapterDao().deleteByAlbum(albumDocumentId)
                    db.albumDao().delete(albumDocumentId)
                    db.albumMarkDao().delete(albumDocumentId)
                    db.tagDao().deleteAlbumTagsByAlbum(albumDocumentId)
                }
            } else {
                db.albumMarkDao().delete(albumDocumentId)
            }
        }

        return DeleteAlbumResult(
            deletedPhotos = removed.size,
            totalPhotos = total,
            cancelled = cancelled
        )
    }
}

/** 删除相册的结果，用于删完之后的提示。 */
data class DeleteAlbumResult(
    val deletedPhotos: Int,
    val totalPhotos: Int,
    val cancelled: Boolean
)

/** 添加根目录的结果。 */
enum class AddRootResult {
    ADDED,
    ALREADY_ADDED,
    OVERLAPS
}

/**
 * 删除进度的节流器。
 *
 * 每删一张就上报一次的话，删 5000 张就是 5000 次 StateFlow 更新 + 5000 次重组，
 * UI 线程光是在刷新进度条上就忙不过来（而且看不出区别）。
 * 改成每 16 张或每 120ms 上报一次，性能和"看起来还在动"两者都够。
 *
 * 由多个协程并发调用，所以计数都用原子量；lastReported 用 CAS 保证同一时刻只有一个线程上报。
 */
private class ProgressThrottle(
    private val total: Int,
    private val report: (Int, Int) -> Unit
) {
    private val done = AtomicInteger(0)
    private val lastReported = AtomicInteger(0)
    private val lastTimeMs = AtomicLong(0L)

    fun step() {
        val current = done.incrementAndGet()
        val previous = lastReported.get()
        val now = System.nanoTime() / 1_000_000
        val shouldReport = current >= total ||
            current - previous >= STEP ||
            now - lastTimeMs.get() >= INTERVAL_MS
        if (shouldReport && lastReported.compareAndSet(previous, current)) {
            lastTimeMs.set(now)
            report(current, total)
        }
    }

    private companion object {
        const val STEP = 16
        const val INTERVAL_MS = 120L
    }
}
