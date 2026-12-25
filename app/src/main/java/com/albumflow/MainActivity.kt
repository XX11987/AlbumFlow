package com.albumflow

import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.albumflow.data.settings.ThemeMode
import com.albumflow.ui.nav.AppNav
import com.albumflow.ui.reader.VolumeKeyRouter
import com.albumflow.ui.theme.AlbumFlowTheme

class MainActivity : ComponentActivity() {

    /**
     * 阅读器挂载时会注册音量键回调，这里优先把按键交给它。
     * 只在有人接管时消费，其它页面音量键照常。
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val handler = VolumeKeyRouter.handler
        if (handler != null &&
            (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || event.keyCode == KeyEvent.KEYCODE_VOLUME_UP)
        ) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                handler(event.keyCode, event)
            }
            // 按下和抬起都吃掉，否则长按还是会弹出系统音量条
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppGraph.init(applicationContext)
        enableEdgeToEdge()
        setContent {
            val mode by AppGraph.settings.themeMode
                .collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            val darkTheme = when (mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        AndroidColor.TRANSPARENT,
                        AndroidColor.TRANSPARENT
                    ) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(
                        AndroidColor.TRANSPARENT,
                        AndroidColor.TRANSPARENT
                    ) { darkTheme }
                )
                onDispose {}
            }
            AlbumFlowTheme(darkTheme = darkTheme) {
                AppNav()
            }
        }
    }
}
