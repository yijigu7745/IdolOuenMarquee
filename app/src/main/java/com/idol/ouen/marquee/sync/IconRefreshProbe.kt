package com.idol.ouen.marquee.sync

import android.content.BroadcastReceiver

/**
 * 仅用于触发 PACKAGE_CHANGED 广播的占位组件：
 * 切换其启用状态会让 Launcher 重新从 PackageManager 读取当前深/浅色模式下的应用图标，
 * 从而解决部分桌面（如 MIUI 桌面）在切换系统深浅色后仍缓存旧图标的问题。
 * 清单中默认 android:enabled="false"，不会被实际拉起。
 */
class IconRefreshProbe : BroadcastReceiver() {
    override fun onReceive(context: android.content.Context, intent: android.content.Intent) = Unit
}
