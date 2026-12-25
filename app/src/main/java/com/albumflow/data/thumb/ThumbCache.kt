package com.albumflow.data.thumb

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * 缩略图磁盘缓存。
 *
 * 为什么需要：Coil 的磁盘缓存只服务网络请求，本地 `content://` 图片不会被复制进去，
 * 所以每次重进页面都要重新 openFileDescriptor（一次 binder 往返）+ 解码整张原图（可能 4800 万像素），
 * 一张几十到几百毫秒，滚一屏就卡。
 *
 * 做法：第一次显示时顺手解一张小图存成 WebP，下次直接读几百 KB 的文件，几毫秒。
 * 文件按"uri 哈希 + 版本号 + 目标尺寸"命名，版本号用 lastModified，
 * 图片被替换后 key 变了，自然失效，不用额外维护。
 *
 * 用 LRU 近似淘汰：命中时 touch 文件的修改时间，超配额就按修改时间从旧到新删。
 * 没有精确的访问计数，但对"最近看过的相册不会被挤掉"这个需求足够了。
 */
class ThumbCache(
    context: Context,
    private val resolver: ContentResolver
) {

    private val dir = File(context.applicationContext.filesDir, "thumbs")
    private val semaphore = Semaphore(MAX_CONCURRENT)
    private val generated = AtomicInteger(0)

    /** 正在生成的 key，用来合并同一张图的重复请求。 */
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<File?>>()

    /** 只在文件已经存在时返回，不触发生成。 */
    fun cached(uri: String, target: Int, version: Long): File? {
        val file = fileFor(uri, target, version)
        if (!file.exists() || file.length() == 0L) return null
        // 命中就 touch 一下，淘汰时按这个时间排
        file.setLastModified(System.currentTimeMillis())
        return file
    }

    /**
     * 生成（或返回已有的）缩略图。失败返回 null，调用方显示占位块。
     *
     * 同一个 key 并发请求只会真正解一次：第二个请求直接等第一个的结果。
     * 网格滚动时同一张图很容易被重复请求（快速滑过再滑回来），去重能省掉一半解码。
     */
    suspend fun generate(uri: String, target: Int, version: Long): File? {
        cached(uri, target, version)?.let { return it }

        val key = fileFor(uri, target, version).name
        val mine = CompletableDeferred<File?>()
        val running = inFlight.putIfAbsent(key, mine)
        if (running != null) return running.await()

        try {
            val result = withContext(Dispatchers.IO) {
                semaphore.withPermit {
                    val file = fileFor(uri, target, version)
                    if (file.exists() && file.length() > 0L) return@withPermit file

                    val bitmap = decodeSampled(Uri.parse(uri), target) ?: return@withPermit null
                    try {
                        if (!dir.exists()) dir.mkdirs()
                        val ok = try {
                            file.outputStream().use { out ->
                                bitmap.compress(Bitmap.CompressFormat.WEBP, WEBP_QUALITY, out)
                            }
                        } catch (e: Exception) {
                            false
                        }
                        if (!ok || file.length() == 0L) {
                            file.delete()
                            null
                        } else {
                            file
                        }
                    } finally {
                        bitmap.recycle()
                    }
                }
            }.also { written ->
                if (written != null && generated.incrementAndGet() % TRIM_EVERY == 0) {
                    trim()
                }
            }
            mine.complete(result)
            return result
        } catch (e: Exception) {
            mine.complete(null)
            return null
        } finally {
            inFlight.remove(key, mine)
        }
    }

    /** 超配额就从最久没访问的开始删，删到水位线以下。 */
    suspend fun trim() = withContext(Dispatchers.IO) {
        val files = dir.listFiles() ?: return@withContext
        var total = files.sumOf { it.length() }
        if (total <= MAX_BYTES) return@withContext
        files.sortedBy { it.lastModified() }.forEach { file ->
            if (total <= TRIM_TO_BYTES) return@forEach
            total -= file.length()
            file.delete()
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        dir.listFiles()?.forEach { it.delete() }
    }

    /** 估算占用，设置页/调试用。 */
    fun sizeBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L

    private fun fileFor(uri: String, target: Int, version: Long): File =
        File(dir, "${Integer.toHexString(uri.hashCode())}_${version}_$target.webp")

    /**
     * 两趟读取：先只读头拿尺寸算采样率，再按采样率解一遍。
     * 采样用 2 的幂，BitmapFactory 只支持这个，但已经能把 4800 万像素压到几百 KB 的解码量。
     *
     * 用 openFileDescriptor + decodeFileDescriptor 而不是 openInputStream：
     * 后者是管道式的，必须从头顺序读完整张图；前者可以直接定位，解码器能按需跳读。
     * RGB_565 省一半内存带宽（缩略图不需要 alpha）。
     */
    private fun decodeSampled(uri: Uri, target: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            resolver.openFileDescriptor(uri, "r")?.use {
                BitmapFactory.decodeFileDescriptor(it.fileDescriptor, null, bounds)
            }
        } catch (e: Exception) {
            return null
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (
            bounds.outWidth / (sample * 2) >= target &&
            bounds.outHeight / (sample * 2) >= target
        ) {
            sample *= 2
        }

        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = try {
            resolver.openFileDescriptor(uri, "r")?.use {
                BitmapFactory.decodeFileDescriptor(it.fileDescriptor, null, options)
            }
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        } ?: return null

        val maxSide = maxOf(decoded.width, decoded.height)
        if (maxSide <= target) return decoded

        val ratio = target.toFloat() / maxSide
        val width = (decoded.width * ratio).toInt().coerceAtLeast(1)
        val height = (decoded.height * ratio).toInt().coerceAtLeast(1)
        return try {
            val scaled = Bitmap.createScaledBitmap(decoded, width, height, true)
            if (scaled !== decoded) decoded.recycle()
            scaled
        } catch (e: OutOfMemoryError) {
            decoded
        }
    }

    private companion object {
        const val MAX_CONCURRENT = 3
        const val WEBP_QUALITY = 80
        const val TRIM_EVERY = 80
        const val MAX_BYTES = 120L * 1024 * 1024
        const val TRIM_TO_BYTES = 90L * 1024 * 1024
    }
}
