package com.albumflow

import android.content.Context
import com.albumflow.data.db.AlbumDatabase
import com.albumflow.data.repo.AlbumRepository
import com.albumflow.data.saf.SafScanner
import com.albumflow.data.scan.ScanManager
import com.albumflow.data.settings.SettingsStore
import com.albumflow.data.thumb.ThumbCache
import com.albumflow.data.trash.TrashStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 手写的最小依赖图。首版不引入 Hilt，减少构建负担。
 */
object AppGraph {

    /** 应用级协程作用域：离开页面也要写完的数据（比如最后阅读位置）用它。 */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var db: AlbumDatabase
        private set

    lateinit var repository: AlbumRepository
        private set

    lateinit var settings: SettingsStore
        private set

    lateinit var scanManager: ScanManager
        private set

    lateinit var trash: TrashStore
        private set

    lateinit var thumbs: ThumbCache
        private set

    fun init(context: Context) {
        if (::db.isInitialized) return
        val appContext = context.applicationContext
        val database = AlbumDatabase.build(appContext)
        val scanner = SafScanner(appContext.contentResolver)
        val trashStore = TrashStore(appContext, database, appContext.contentResolver)

        db = database
        trash = trashStore
        repository = AlbumRepository(database, scanner, trashStore)
        settings = SettingsStore(appContext)
        scanManager = ScanManager(appContext, database, scanner)
        thumbs = ThumbCache(appContext, appContext.contentResolver)

        // 回收站维护（借冷启动这一次顺带做，没有引 WorkManager）：
        // 先把上次被杀留下的中间态对账干净，再按 30 天清过期项。
        appScope.launch {
            trashStore.reconcilePending()
            trashStore.purgeExpired()
            // 缩略图缓存超配额时顺手削一次
            thumbs.trim()
        }
    }
}
