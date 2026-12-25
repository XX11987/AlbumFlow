package com.albumflow.data.saf

import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * SAF 目录枚举器。
 *
 * 关键点：用 buildChildDocumentsUriUsingTree 一次性 query 出一个目录下的全部子项，
 * 而不是对每个文件单独发请求。这样一台几千张照片的机器也只需要几百次 IPC。
 */
class SafScanner(private val resolver: ContentResolver) {

    data class Entry(
        val documentId: String,
        val name: String,
        val mimeType: String,
        val size: Long,
        val lastModified: Long
    ) {
        val isDirectory: Boolean get() = mimeType == DocumentsContract.Document.MIME_TYPE_DIR
        val isImage: Boolean get() = mimeType.startsWith("image/")
    }

    /** 用户选中的树目录本身对应的 documentId。 */
    fun rootDocumentId(treeUri: Uri): String =
        DocumentsContract.getTreeDocumentId(treeUri)

    /** 列表页面展示用的名字（一般就是文件夹名）。 */
    fun displayName(treeUri: Uri): String {
        val docId = rootDocumentId(treeUri)
        return docId.substringAfterLast('/').substringAfterLast(':').ifBlank { docId }
    }

    @Throws(IOException::class)
    fun queryChildren(treeUri: Uri, parentDocumentId: String): List<Entry> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocumentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        val result = ArrayList<Entry>()
        val cursor = resolver.query(childrenUri, projection, null, null, null)
            ?: throw IOException("无法读取目录：$parentDocumentId")

        cursor.use { c ->
            val idIndex = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIndex = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIndex = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIndex = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
            val modifiedIndex = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (c.moveToNext()) {
                val id = c.getString(idIndex) ?: continue
                val name = c.getString(nameIndex) ?: id
                val mime = c.getString(mimeIndex) ?: ""
                result += Entry(
                    documentId = id,
                    name = name,
                    mimeType = mime,
                    size = if (c.isNull(sizeIndex)) 0L else c.getLong(sizeIndex),
                    lastModified = if (c.isNull(modifiedIndex)) 0L else c.getLong(modifiedIndex)
                )
            }
        }
        return result
    }

    fun childUri(treeUri: Uri, documentId: String): Uri =
        DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)

    /**
     * 只读图片头，拿宽高。失败返回 null。
     * 用于阅读器提前占位（aspectRatio），避免长条滚动时来回跳。
     */
    fun readImageBounds(uri: Uri): Pair<Int, Int>? {
        return try {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }
            val w = options.outWidth
            val h = options.outHeight
            if (w > 0 && h > 0) w to h else null
        } catch (e: SecurityException) {
            null
        } catch (e: IOException) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    /**
     * 删除一个文档（文件或文件夹）。
     *
     * 失败不抛：不同 provider 支持程度不一样，有的不支持删除、有的只允许删空目录。
     * 调用方按"没删掉"处理即可，不要在这里中断整批删除。
     *
     * 这里**自己切到 IO 线程**：每次删除都是一次 binder 往返，几十到几百毫秒。
     * 之前没切，调用方又在主线程的 viewModelScope 里跑，删几百张就被系统当 ANR 杀掉。
     */
    suspend fun deleteDocument(treeUri: Uri, documentId: String): Boolean =
        withContext(Dispatchers.IO) {
            try {
                DocumentsContract.deleteDocument(
                    resolver,
                    DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
                )
            } catch (e: Exception) {
                false
            }
        }
}
