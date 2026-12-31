package com.idol.ouen.marquee.sync

import android.app.Application
import android.content.res.Configuration
import com.idol.ouen.marquee.theme.AppTheme

/**
 * 应用入口：
 * 1. 启动时应用已保存的深浅色主题模式；
 * 2. 系统深浅色模式切换时，通知桌面刷新应用图标。
 */
class MarqueeApp : Application() {

    override fun onCreate() {
        super.onCreate()
        AppTheme.applySaved(this)
        // 图标别名同步不在 Application 冷启动时进行：桌面点击时任务尚未注册，提前禁用旧别名会让启动被系统取消；
        // 统一由 MainActivity.onResume 在前台对账，或由无界面任务的后台服务在启动/配置变化时同步。
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!LauncherIconSync.hasAppTask(this)) {
            LauncherIconSync.syncIfNeeded(this, newConfig)
        }
    }
}
