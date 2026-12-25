package com.albumflow.debug

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 诊断用的两样东西：崩溃堆栈、扫描轨迹。
 *
 * 为什么要扫描轨迹：如果进程是被系统按内存压力直接 kill 的（LowMemoryKiller），
 * 它不会走 UncaughtExceptionHandler，也就没有堆栈——唯一能留下的证据就是
 * "最后一行写到哪"。所以扫描过程中每处理完一个相册就追加一行。
 *
 * 两个文件都在应用私有目录，用户看不到；设置菜单里有"导出诊断文件"把它分享出来。
 */
object Diagnostics {

    private const val TRACE_NAME = "scan-trace.txt"
    private const val CRASH_PREFIX = "crash-"

    /** 轨迹文件上限，超了就砍掉前半段，避免无限增长。 */
    private const val TRACE_MAX_BYTES = 256 * 1024L

    private val timeFormat = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    @Volatile
    private var appContext: Context? = null

    /** 崩溃文件里要带上是哪个版本，否则拿到堆栈也不知道对的是哪一版。 */
    @Volatile
    private var versionLabel: String = "?"

    /** 在 Application.onCreate 里调用一次。 */
    @Suppress("DEPRECATION")
    fun install(context: Context) {
        appContext = context.applicationContext
        versionLabel = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName} (${info.versionCode})"
        }.getOrDefault("?")

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { writeCrash(thread, error) }
            // 交回系统默认处理：该弹的"应用已停止运行"照常弹，别把崩溃吞掉
            previous?.uncaughtException(thread, error)
        }
    }

    /** 追加一行扫描轨迹。可以从任意线程调用。 */
    fun trace(message: String) {
        val context = appContext ?: return
        runCatching {
            val file = File(context.filesDir, TRACE_NAME)
            if (file.exists() && file.length() > TRACE_MAX_BYTES) {
                // 只保留后半段，简单粗暴但够用
                val kept = file.readText().takeLast((TRACE_MAX_BYTES / 2).toInt())
                file.writeText(kept)
            }
            file.appendText("${timeFormat.format(Date())}  $message\n")
        }
    }

    /** 所有可以直接分享出去的诊断文件（崩溃堆栈 + 扫描轨迹）。 */
    fun files(): List<File> {
        val context = appContext ?: return emptyList()
        val dir = context.filesDir ?: return emptyList()
        val crashes = dir.listFiles { f -> f.isFile && f.name.startsWith(CRASH_PREFIX) }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        // 崩溃文件可能很多，只带最近 5 个，避免分享时卡住
        val trace = File(dir, TRACE_NAME).takeIf { it.exists() && it.length() > 0 }
        return (listOfNotNull(trace) + crashes.take(5)).filter { it.exists() }
    }

    private fun writeCrash(thread: Thread, error: Throwable) {
        val context = appContext ?: return

        val stack = StringWriter().also { writer ->
            PrintWriter(writer).use { error.printStackTrace(it) }
        }.toString()

        val runtime = Runtime.getRuntime()
        val heapMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
        val maxMb = runtime.maxMemory() / (1024 * 1024)

        val text = buildString {
            appendLine("time: ${timeFormat.format(Date())}")
            appendLine("app: 卷阅 $versionLabel")
            appendLine("thread: ${thread.name}")
            appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("heap: ${heapMb}MB / ${maxMb}MB")
            appendLine()
            appendLine(stack)
        }

        val name = "$CRASH_PREFIX${System.currentTimeMillis()}.txt"
        File(context.filesDir, name).writeText(text)
    }
}
