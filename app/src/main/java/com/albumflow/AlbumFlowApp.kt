package com.albumflow

import android.app.Application
import com.albumflow.debug.Diagnostics

class AlbumFlowApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // 先装崩溃与轨迹记录，再初始化别的东西：初始化过程本身崩了也要留下证据
        Diagnostics.install(this)
        AppGraph.init(this)
    }
}
