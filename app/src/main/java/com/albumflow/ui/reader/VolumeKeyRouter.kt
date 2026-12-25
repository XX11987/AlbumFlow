package com.albumflow.ui.reader

import android.view.KeyEvent

/**
 * 音量键路由。
 *
 * 音量键不会先经过 Compose 的键事件（除非某个组件持有焦点），
 * 想稳定拦住它只能在 Activity.dispatchKeyEvent 里做。这里是两者的桥：
 * 阅读器挂在页面上时注册，退出时置空，其它页面不受影响。
 */
object VolumeKeyRouter {

    /**
     * 返回 true 表示这次按键已被消费（不会再去调音量）。
     * 只关心 ACTION_DOWN / ACTION_UP 两种，重复事件也一并吃掉，避免长按触发系统音量条。
     */
    var handler: ((keyCode: Int, event: KeyEvent) -> Boolean)? = null
}
