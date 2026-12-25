package com.albumflow.data.scan

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.albumflow.data.MediaLock
import com.albumflow.data.db.AlbumDatabase
import com.albumflow.data.db.AlbumEntity
import com.albumflow.data.db.ChapterEntity
import com.albumflow.data.db.PhotoEntity
import com.albumflow.data.db.RootEntity
import com.albumflow.data.saf.SafScanner
import com.albumflow.debug.Diagnostics
import com.albumflow.domain.NaturalOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

sealed interface ScanState {
    data object Idle : ScanState

    /**
     * 扫描进行中。
     *
     * @param phase 大标题，比如「扫描「DCIM」」
     * @param current 已完成的相册数（不是根目录数）
     * @param total 这棵树的相册总数
     * @param albumName 当前正在处理的相册名，用于第二行
     * @param collectedPhotos 本轮累计收集到的图片数
     */
    data class Running(
        val phase: String,
        val current: Int,
        val total: Int,
        val albumName: String? = null,
        val collectedPhotos: Int = 0,
        val rootTreeUri: String? = null
    ) : ScanState

    data class Done(
        val albumCount: Int,
        val chapterCount: Int,
        val photoCount: Int,
        val issues: List<ScanIssue>
    ) : ScanState

    data class Failed(val message: String) : ScanState
}

/** 扫描发现的目录结构问题。文本在界面层拼，扫描层只给结构化数据。 */
enum class IssueKind {
    /** 根目录下直接放了图片，不属于任何相册。 */
    ROOT_LOOSE,

    /** 相册里既有章节文件夹，又有散放的图片，散图不属于任何章节。 */
    ALBUM_LOOSE,

    /** 根目录下一个子文件夹都没有。 */
    NO_ALBUMS,

    /** 这棵树这次读不到（没插卡、授权失效）。数据保留，不删。 */
    ROOT_UNAVAILABLE
}

data class ScanIssue(
    val kind: IssueKind,
    val albumName: String? = null,
    val rootName: String? = null,
    val count: Int = 0
)

/**
 * 三层目录扫描 + 写库，支持多棵根目录。
 *
 * 根目录 -> 相册（第一层文件夹） -> 章节（第二层文件夹，可为隐式） -> 图片
 *
 * 写库策略（0.8.1 起）：**扫完一个相册就写一个相册**。
 * 早先是把所有相册攒在内存里、最后一次性写一个大事务；几千个相册时那个事务有两万多次操作，
 * 持续几十秒，WAL 膨胀 + 内存峰值都堆在写库那一刻，正是"扫描到三分钟闪退"的嫌疑。
 * 现在单个事务只含一个相册（几十到几百行），几十毫秒完成，内存里同时只有当前相册。
 *
 * 清扫仍是每轮生成 scanId、写完后**按根**删掉 scanId 不等于本轮的旧行。
 * 按根清扫是多根的关键：全局清扫会在扫第二棵树的时候把第一棵树的行全删掉。
 *
 * 读不到的树（SD 卡拔了、授权失效）不参与清扫，也不写任何行 —— 它的相册、进度、收藏原样留着。
 * 某棵树扫到一半抛异常时，已经写进去的相册保留，这棵树**不做清扫**（宁可留旧行，也不误删）。
 */
class ScanManager(
    private val context: Context,
    private val db: AlbumDatabase,
    private val scanner: SafScanner
) {

    private val _state = MutableStateFlow<ScanState>(ScanState.Idle)
    val state: StateFlow<ScanState> = _state.asStateFlow()

    /**
     * 是否正在扫描。
     *
     * 只关心"开/关"这一位，不关心进度数字 —— 供缩略图这种高频订阅者使用：
     * 直接订阅 [state] 的话，每一条进度（每个相册一条）都会让整屏格子重组一次。
     */
    val scanning: Flow<Boolean> = _state
        .map { it is ScanState.Running }
        .distinctUntilChanged()

    /**
     * 重新扫描当前列表里的**所有**根目录（全量扫描）。
     *
     * 逐棵来，一棵失败不影响其他棵：失败的那棵记一条 ROOT_UNAVAILABLE，数据保留。
     */
    suspend fun rescan(): Boolean {
        val roots = db.rootDao().listAll()
        return startScan(roots, incremental = false)
    }

    /**
     * 增量扫描：只检查根目录第一层，跳过已入库的老相册，仅扫描新增相册文件夹。
     *
     * @param treeUri 指定则只增量扫描这一棵根目录；为 null 则增量扫描所有根目录。
     */
    suspend fun scanIncremental(treeUri: String? = null): Boolean {
        val roots = if (treeUri.isNullOrBlank()) {
            db.rootDao().listAll()
        } else {
            listOfNotNull(db.rootDao().get(treeUri))
        }
        return startScan(roots, incremental = true)
    }

    /**
     * 只扫描一棵树，扫完就结束，**不会接着扫下一棵**。
     *
     * 其他树的数据完全不碰：不写、不删、不清扫。
     */
    suspend fun scanOnlyRoot(treeUri: String): Boolean {
        val root = db.rootDao().get(treeUri) ?: return false
        return startScan(listOf(root), incremental = false)
    }

    private suspend fun startScan(roots: List<RootEntity>, incremental: Boolean): Boolean {
        if (_state.value is ScanState.Running) return false
        if (roots.isEmpty()) {
            _state.value = ScanState.Done(0, 0, 0, emptyList())
            return true
        }
        _state.value = ScanState.Running(
            phase = "准备中",
            current = 0,
            total = 0,
            rootTreeUri = if (roots.size == 1) roots.first().treeUri else null
        )
        return try {
            // 与删除 / 恢复互斥：扫描的目录快照里可能还有已被删掉的图片
            val result = withContext(Dispatchers.IO) {
                MediaLock.mutex.withLock { runScan(roots, incremental) }
            }
            _state.value = result
            true
        } catch (e: CancellationException) {
            // 扫描被取消（页面销毁等）不能把状态卡在 Running，否则之后再点刷新会被当成"正在扫描"
            _state.value = ScanState.Idle
            throw e
        } catch (e: SecurityException) {
            _state.value = ScanState.Failed("授权已失效，请重新选择根目录")
            false
        } catch (e: OutOfMemoryError) {
            // 扫超大目录时堆可能被撑爆。宁可停在这里给一句人话，也别让进程直接死掉——
            // 崩掉的话用户只会看到"闪退"，什么线索都没有。
            Diagnostics.trace("OOM during scan: ${e.message}")
            _state.value = ScanState.Failed("内存不足，扫描中断了。可以把这个目录分成几个更小的根目录分别添加，再逐个扫描。")
            false
        } catch (e: Exception) {
            _state.value = ScanState.Failed(e.message ?: e.javaClass.simpleName)
            false
        }
    }

    private suspend fun runScan(roots: List<RootEntity>, incremental: Boolean): ScanState {
        val scanId = System.currentTimeMillis()
        val issues = ArrayList<ScanIssue>()
        Diagnostics.trace("scan start incremental=$incremental roots=${roots.size} scanId=$scanId")

        var albumTotal = 0
        var chapterTotal = 0
        var photoTotal = 0
        var collected = 0
        // 这轮真正读通了的树，只有它们参与清扫
        val scannedRoots = ArrayList<String>()
        val phasePrefix = if (incremental) "增量扫描" else "扫描"

        roots.forEachIndexed { rootIndex, root ->
            val treeUri = Uri.parse(root.treeUri)
            val rootPhase = if (roots.size > 1) {
                "$phasePrefix「${root.displayName}」(${rootIndex + 1}/${roots.size})"
            } else {
                "$phasePrefix「${root.displayName}」"
            }
            _state.value = ScanState.Running(
                phase = rootPhase,
                current = 0,
                total = 0,
                collectedPhotos = collected,
                rootTreeUri = root.treeUri
            )
            Diagnostics.trace("root start「${root.displayName}」incremental=$incremental")

            try {
                val result = scanRoot(
                    treeUri = treeUri,
                    root = root,
                    rootPhase = rootPhase,
                    scanId = scanId,
                    incremental = incremental,
                    issues = issues,
                    onProgress = { albumIndex, albumCount, albumName, collectedSoFar ->
                        collected = collectedSoFar
                        _state.value = ScanState.Running(
                            phase = rootPhase,
                            current = albumIndex,
                            total = albumCount,
                            albumName = albumName,
                            collectedPhotos = collectedSoFar,
                            rootTreeUri = root.treeUri
                        )
                    }
                )
                albumTotal += result.albums
                chapterTotal += result.chapters
                photoTotal += result.photos
                collected = photoTotal
                scannedRoots += root.treeUri
                Diagnostics.trace("root done「${root.displayName}」albums=${result.albums} photos=${result.photos}")
            } catch (e: IOException) {
                issues += ScanIssue(IssueKind.ROOT_UNAVAILABLE, rootName = root.displayName)
                Diagnostics.trace("root unavailable「${root.displayName}」${e.message}")
            } catch (e: SecurityException) {
                issues += ScanIssue(IssueKind.ROOT_UNAVAILABLE, rootName = root.displayName)
                Diagnostics.trace("root denied「${root.displayName}」")
            }
        }

        // 标记清扫：仅全量扫描时清扫这轮读通了的树；增量扫描跳过老相册，不做清扫
        if (!incremental) {
            _state.value = ScanState.Running("整理数据库", 0, 0, collectedPhotos = collected)
            Diagnostics.trace("prune start roots=${scannedRoots.size}")
            db.withTransaction {
                scannedRoots.forEach { rootTreeUri ->
                    db.photoDao().prune(rootTreeUri, scanId)
                    db.chapterDao().prune(rootTreeUri, scanId)
                    db.albumDao().prune(rootTreeUri, scanId)
                }
            }
        }
        Diagnostics.trace("scan done incremental=$incremental albums=$albumTotal photos=$photoTotal")

        return ScanState.Done(
            albumCount = albumTotal,
            chapterCount = chapterTotal,
            photoCount = photoTotal,
            issues = issues
        )
    }

    private data class RootScanResult(
        val albums: Int,
        val chapters: Int,
        val photos: Int
    )

    /** 扫一棵树，边扫边写库（一个相册一个事务）。 */
    private suspend fun scanRoot(
        treeUri: Uri,
        root: RootEntity,
        rootPhase: String,
        scanId: Long,
        incremental: Boolean,
        issues: MutableList<ScanIssue>,
        onProgress: (albumIndex: Int, albumCount: Int, albumName: String, collected: Int) -> Unit
    ): RootScanResult {
        val rootDocId = scanner.rootDocumentId(treeUri)
        val rootChildren = scanner.queryChildren(treeUri, rootDocId)

        val looseAtRoot = rootChildren.count { it.isImage }
        if (!incremental && looseAtRoot > 0) {
            issues += ScanIssue(IssueKind.ROOT_LOOSE, count = looseAtRoot)
        }

        val albumDirs = rootChildren
            .filter { it.isDirectory && !isExcludedDir(it.name) }
            .sortedWith(Comparator { a, b -> NaturalOrder.compare(a.name, b.name) })

        if (albumDirs.isEmpty()) {
            if (!incremental) issues += ScanIssue(IssueKind.NO_ALBUMS)
            return RootScanResult(0, 0, 0)
        }

        val existingIds = if (incremental) {
            db.albumDao().listIdsByRoot(root.treeUri).toSet()
        } else {
            emptySet()
        }
        val targets = if (incremental) {
            albumDirs.withIndex().filter { (_, dir) -> dir.documentId !in existingIds }
        } else {
            albumDirs.withIndex().toList()
        }

        if (targets.isEmpty()) {
            return RootScanResult(0, 0, 0)
        }

        var albumCount = 0
        var chapterCount = 0
        var photoCount = 0

        targets.forEach { (albumIndex, albumDir) ->
            val albumChildren = scanner.queryChildren(treeUri, albumDir.documentId)
            val chapterDirs = albumChildren
                .filter { it.isDirectory && !isExcludedDir(it.name) }
                .sortedWith(Comparator { a, b -> NaturalOrder.compare(a.name, b.name) })
            val looseInAlbum = albumChildren
                .filter { it.isImage }
                .sortedWith(Comparator { a, b -> NaturalOrder.compare(a.name, b.name) })

            // 逐章写库：一章写完就把这一章的列表丢掉，内存峰值只跟"最大的那一章"有关
            val chapterEntities = ArrayList<ChapterEntity>()
            var albumPhotoCount = 0
            var albumCover: String? = null

            if (chapterDirs.isEmpty()) {
                // 隐式章节：相册里直接放图
                if (looseInAlbum.isNotEmpty()) {
                    val write = writeChapter(
                        treeUri = treeUri,
                        rootTreeUri = root.treeUri,
                        albumDocId = albumDir.documentId,
                        chapterDocId = albumDir.documentId,
                        chapterName = albumDir.name,
                        orderIndex = 0,
                        images = looseInAlbum,
                        scanId = scanId
                    )
                    chapterEntities += write.entity
                    albumPhotoCount += write.entity.photoCount
                    albumCover = write.firstUri
                }
            } else {
                if (looseInAlbum.isNotEmpty()) {
                    issues += ScanIssue(
                        kind = IssueKind.ALBUM_LOOSE,
                        albumName = albumDir.name,
                        count = looseInAlbum.size
                    )
                }
                chapterDirs.forEach { chapterDir ->
                    val chapterChildren = scanner.queryChildren(treeUri, chapterDir.documentId)
                    val images = chapterChildren
                        .filter { it.isImage }
                        .sortedWith(Comparator { a, b -> NaturalOrder.compare(a.name, b.name) })
                    if (images.isNotEmpty()) {
                        val write = writeChapter(
                            treeUri = treeUri,
                            rootTreeUri = root.treeUri,
                            albumDocId = albumDir.documentId,
                            chapterDocId = chapterDir.documentId,
                            chapterName = chapterDir.name,
                            orderIndex = chapterEntities.size,
                            images = images,
                            scanId = scanId
                        )
                        chapterEntities += write.entity
                        albumPhotoCount += write.entity.photoCount
                        if (albumCover == null) albumCover = write.firstUri
                    }
                }
            }

            if (chapterEntities.isEmpty()) return@forEach

            val albumEntity = AlbumEntity(
                documentId = albumDir.documentId,
                name = albumDir.name,
                orderIndex = albumIndex,
                chapterCount = chapterEntities.size,
                photoCount = albumPhotoCount,
                coverUri = albumCover,
                scanId = scanId,
                rootTreeUri = root.treeUri
            )
            db.albumDao().upsertAll(listOf(albumEntity))

            albumCount++
            chapterCount += chapterEntities.size
            photoCount += albumPhotoCount
            Diagnostics.trace("album「${albumDir.name}」chapters=${chapterEntities.size} photos=$albumPhotoCount total=$photoCount")
            onProgress(albumCount, targets.size, albumDir.name, photoCount)
        }

        return RootScanResult(albumCount, chapterCount, photoCount)
    }

    private data class ChapterWrite(val entity: ChapterEntity, val firstUri: String?)

    /**
     * 写一章：图片按 [PHOTO_CHUNK] 一批一批入库，写完全局变量只留一个 ChapterEntity。
     *
     * 这里刻意不做"先把整章 photo 列表建好再一次性 insert" —— 一章几千张时，
     * 那批 PhotoEntity（每张都带一条 `content://` 长字符串）本身就吃掉几十 MB。
     */
    private suspend fun writeChapter(
        treeUri: Uri,
        rootTreeUri: String,
        albumDocId: String,
        chapterDocId: String,
        chapterName: String,
        orderIndex: Int,
        images: List<SafScanner.Entry>,
        scanId: Long
    ): ChapterWrite {
        // 宽高只取这一章的，避免把全库尺寸读进内存
        val dims = db.photoDao().dimensionsByChapter(chapterDocId)
            .associate { it.documentId to (it.width to it.height) }
        var firstUri: String? = null
        var written = 0

        images.chunked(PHOTO_CHUNK).forEachIndexed { chunkIndex, chunk ->
            val batch = ArrayList<PhotoEntity>(chunk.size)
            chunk.forEachIndexed { indexInChunk, entry ->
                val uri = scanner.childUri(treeUri, entry.documentId).toString()
                if (firstUri == null) firstUri = uri
                val known = dims[entry.documentId]
                batch += PhotoEntity(
                    documentId = entry.documentId,
                    chapterDocumentId = chapterDocId,
                    albumDocumentId = albumDocId,
                    uri = uri,
                    name = entry.name,
                    size = entry.size,
                    lastModified = entry.lastModified,
                    orderIndex = chunkIndex * PHOTO_CHUNK + indexInChunk,
                    width = known?.first ?: 0,
                    height = known?.second ?: 0,
                    scanId = scanId,
                    rootTreeUri = rootTreeUri
                )
            }
            db.photoDao().upsertAll(batch)
            written += batch.size
        }

        val entity = ChapterEntity(
            documentId = chapterDocId,
            albumDocumentId = albumDocId,
            name = chapterName,
            orderIndex = orderIndex,
            photoCount = written,
            coverUri = firstUri,
            lastReadIndex = 0,
            lastReadOffset = 0,
            finished = false,
            lastReadAt = 0L,
            scanId = scanId,
            rootTreeUri = rootTreeUri
        )
        // 老章节只更新元数据，阅读进度不动（insertIgnore + updateMeta）
        db.chapterDao().insertIgnoreAll(listOf(entity))
        db.chapterDao().updateMeta(
            documentId = chapterDocId,
            name = chapterName,
            orderIndex = orderIndex,
            photoCount = written,
            coverUri = firstUri,
            scanId = scanId
        )
        return ChapterWrite(entity, firstUri)
    }

    fun reset() {
        _state.value = ScanState.Idle
    }

    private companion object {
        /**
         * 明确不当作相册/章节的目录名。
         *
         * 只排除这两个"由系统或拷贝工具自动生成"的目录：
         * - `.thumbnails`：图库生成的缩略图缓存，混进相册会把真图顶掉；
         * - `__MACOSX`：从 macOS 解压 zip 时带出来的资源分支目录，里面全是垃圾文件。
         *
         * 故意**不**排除所有以 `.` 开头的目录 —— 有人就是靠隐藏目录整理私藏，
         * 一刀切会让他们的相册凭空消失。真要排除别的，等以后做成可配置项。
         */
        val EXCLUDED_DIR_NAMES = setOf(".thumbnails", "__macosx")

        fun isExcludedDir(name: String): Boolean = name.lowercase() in EXCLUDED_DIR_NAMES

        /** 入库时一批多少张。定小一点：一批的 PhotoEntity 全在堆上，而这类设备堆只有 256MB。 */
        const val PHOTO_CHUNK = 400
    }
}
