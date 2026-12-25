package com.albumflow.data.trash

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.albumflow.data.MediaLock
import com.albumflow.data.db.AlbumDatabase
import com.albumflow.data.db.PhotoEntity
import com.albumflow.data.db.TrashEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * 应用自建回收站。
 *
 * 做法：删图时先把字节**复制**到 `filesDir/trash/`，再调 SAF 删掉原文件，
 * 最后在 `trash_items` 表里留一行记录。恢复时反向复制回原目录。
 *
 * 为什么不用系统 MediaStore 回收站：那条路要求 READ_MEDIA_IMAGES 之类的媒体权限，
 * 而本应用刻意保持"零权限"，只靠 SAF 授权目录。
 */
class TrashStore(
    context: Context,
    private val db: AlbumDatabase,
    private val resolver: ContentResolver
) {

    private val appContext = context.applicationContext

    private val dir: File by lazy {
        File(appContext.filesDir, "trash").apply { if (!exists()) mkdirs() }
    }

    /** 自动清理的保留天数。 */
    val keepDays: Int = DEFAULT_KEEP_DAYS

    private val mutex = Mutex()

    fun observeAll(): Flow<List<TrashEntity>> = db.trashDao().observeAll()

    fun observeTotalSize(): Flow<Long> = db.trashDao().observeTotalSize()

    fun fileOf(item: TrashEntity): File = File(dir, item.fileName)

    /**
     * 当前持久化授权里是否带写权限。删除 / 恢复都要写权限；
     * 从 0.3.0 及更早版本升级上来的用户只有读权限，需要重新授权一次。
     */
    fun hasWriteAccess(treeUri: String): Boolean =
        resolver.persistedUriPermissions.any {
            it.uri.toString() == treeUri && it.isWritePermission
        }

    /**
     * 移入回收站。顺序是**先复制、再落 pending 行、再删原文件、最后转正**。
     *
     * 这个顺序是为了进程随时被杀都不丢图：
     * - 复制后就死：只剩一个无主文件，原图还在，对账时按"超过保留期"清掉；
     * - 落行后、删原文件前死：pending 行 + 副本 + 原图都在，对账发现原图还在，丢掉副本；
     * - 删原文件后、转正前死：pending 行 + 副本，原图没了，对账把副本转正（图能找回）。
     *
     * 旧顺序（复制 → 删 → 插行）在最后一步被杀会变成"原图没了、回收站也没记录"，所以改了。
     */
    suspend fun moveToTrash(photo: PhotoEntity, treeUri: Uri): Boolean = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val extension = extensionOf(photo.name)
        val fileName = "$id.$extension"
        val target = File(dir, fileName)

        val copied = try {
            resolver.openInputStream(Uri.parse(photo.uri))?.use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            } != null
        } catch (e: Exception) {
            false
        }

        if (!copied) {
            target.delete()
            return@withContext false
        }

        db.trashDao().insert(
            TrashEntity(
                id = id,
                fileName = fileName,
                displayName = photo.name,
                mimeType = mimeTypeOf(extension),
                size = target.length(),
                deletedAt = System.currentTimeMillis(),
                treeUri = treeUri.toString(),
                parentDocumentId = photo.chapterDocumentId,
                albumDocumentId = photo.albumDocumentId,
                chapterDocumentId = photo.chapterDocumentId,
                documentId = photo.documentId,
                pending = true
            )
        )

        val documentUri = DocumentsContract.buildDocumentUriUsingTree(
            treeUri,
            photo.documentId
        )
        val deleted = try {
            DocumentsContract.deleteDocument(resolver, documentUri)
        } catch (e: Exception) {
            false
        }

        if (!deleted) {
            // 原文件删不掉（只读授权 / 供应商不支持）：回滚副本和记录
            target.delete()
            db.trashDao().delete(id)
            return@withContext false
        }

        db.trashDao().markReady(id, target.length())
        true
    }

    /**
     * 恢复到原目录。原目录如果已经被删/改名，会失败并返回 false。
     */
    suspend fun restore(item: TrashEntity): Boolean = withContext(Dispatchers.IO) {
        // 恢复在往目录里写文件，和扫描互斥（同时跑两边都会看到半成品）
        MediaLock.mutex.withLock { restoreLocked(item) }
    }

    private suspend fun restoreLocked(item: TrashEntity): Boolean {
        val source = fileOf(item)
        if (!source.exists()) {
            db.trashDao().delete(item.id)
            return false
        }

        val parentUri = try {
            DocumentsContract.buildDocumentUriUsingTree(Uri.parse(item.treeUri), item.parentDocumentId)
        } catch (e: Exception) {
            return false
        }

        val created = try {
            DocumentsContract.createDocument(
                resolver,
                parentUri,
                item.mimeType.ifBlank { "image/*" },
                item.displayName
            )
        } catch (e: Exception) {
            null
        } ?: return false

        val written = try {
            resolver.openOutputStream(created)?.use { output ->
                source.inputStream().use { input -> input.copyTo(output) }
            } != null
        } catch (e: Exception) {
            false
        }

        if (!written) {
            try {
                DocumentsContract.deleteDocument(resolver, created)
            } catch (ignored: Exception) {
                // 创建出来的空文件删不掉也没关系，重扫时置灰
            }
            return false
        }

        source.delete()
        db.trashDao().delete(item.id)
        return true
    }

    /** 彻底删除一条。 */
    suspend fun deleteForever(item: TrashEntity) = withContext(Dispatchers.IO) {
        mutex.withLock {
            fileOf(item).delete()
            db.trashDao().delete(item.id)
        }
    }

    /** 清空回收站。 */
    suspend fun empty() = withContext(Dispatchers.IO) {
        mutex.withLock {
            db.trashDao().listAll().forEach { fileOf(it).delete() }
            db.trashDao().clear()
        }
    }

    /**
     * 清理超过 [keepDays] 天的条目。应用启动时调用一次。
     */
    suspend fun purgeExpired(): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            val cutoff = System.currentTimeMillis() - keepDays * DAY_MILLIS
            val expired = db.trashDao().listOlderThan(cutoff)
            expired.forEach { item ->
                fileOf(item).delete()
                db.trashDao().delete(item.id)
            }
            expired.size
        }
    }

    /**
     * 启动对账：把上次被杀留下的中间态收拾干净，顺便清掉超期滞留的无主文件。
     *
     * 判断依据是"原文件还在不在"：
     * - 原文件还在 → 那次删除其实没成功，回收站副本是多余的，删掉（不丢数据）；
     * - 原文件不在了 → 删除成功但"转正"没跑完，副本就是唯一一份，补记大小转正。
     *
     * 查不到原文件（授权失效、provider 报错）时一律按"原文件不在"处理 —— 宁可留着副本。
     */
    suspend fun reconcilePending(): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            var fixed = 0
            db.trashDao().listPending().forEach { item ->
                val file = fileOf(item)
                if (!file.exists()) {
                    db.trashDao().delete(item.id)
                } else if (documentExists(item)) {
                    file.delete()
                    db.trashDao().delete(item.id)
                } else {
                    db.trashDao().markReady(item.id, file.length())
                }
                fixed++
            }
            purgeOrphanFilesLocked()
            fixed
        }
    }

    /**
     * 清掉回收站目录里没有任何记录的文件。
     * 只删超过保留期的 —— 刚产生不久的多半是复制到一半的中间态，等下一轮再说。
     */
    private suspend fun purgeOrphanFilesLocked() {
        val known = db.trashDao().listAll().map { it.fileName }.toHashSet()
        val cutoff = System.currentTimeMillis() - keepDays * DAY_MILLIS
        dir.listFiles()?.forEach { file ->
            if (file.name !in known && file.lastModified() < cutoff) {
                file.delete()
            }
        }
    }

    private fun documentExists(item: TrashEntity): Boolean = try {
        val uri = DocumentsContract.buildDocumentUriUsingTree(
            Uri.parse(item.treeUri),
            item.documentId
        )
        resolver.query(
            uri,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
            null,
            null,
            null
        )?.use { cursor -> cursor.moveToFirst() } ?: false
    } catch (e: Exception) {
        // 查不了（授权失效 / provider 报错）→ 按"原文件不在"处理，把副本留下。
        // 反过来的话可能把唯一一份也删掉，宁可留个重复。
        false
    }

    private fun extensionOf(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        val safe = ext.filter { it.isLetterOrDigit() }
        return if (safe.isEmpty() || safe.length > 8) "img" else safe
    }

    private fun mimeTypeOf(extension: String): String = when (extension) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "bmp" -> "image/bmp"
        "heic", "heif" -> "image/heic"
        "avif" -> "image/avif"
        else -> "image/*"
    }

    private companion object {
        const val DEFAULT_KEEP_DAYS = 30
        const val DAY_MILLIS = 24L * 60 * 60 * 1000
    }
}
