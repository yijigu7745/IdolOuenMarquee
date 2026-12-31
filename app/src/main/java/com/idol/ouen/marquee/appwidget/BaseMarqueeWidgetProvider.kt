package com.idol.ouen.marquee.appwidget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.idol.ouen.marquee.data.ConfigStore

/**
 * 跑马灯小组件 Provider 基类：
 * - onUpdate：按实例 ID 初始化/读取独立配置，渲染服务存活时由服务接管逐帧渲染，
 *   服务不可用时先补一张静态首帧再唤起服务，避免两个渲染源交替导致文字位置跳变；
 * - 播放/暂停按钮：通过 PendingIntent 广播切换该实例配置里的 playing 并唤醒服务刷新，
 *   暂停/恢复都在当前滚动位置继续，互不影响其他实例；
 * - 删除组件后清理该实例的配置存储；没有组件时自动停止服务。
 */
abstract class BaseMarqueeWidgetProvider : AppWidgetProvider() {

    abstract val shape: WidgetShape

    /**
     * 刷新指定实例：渲染服务存活时不补静态帧（服务会带滚动位置连续地重绘）；
     * 服务不可用时先用新建渲染器画静态首帧保证立刻可见，再唤起服务接管。
     */
    private fun refresh(context: Context, manager: AppWidgetManager?, appWidgetIds: IntArray) {
        if (!MarqueeWidgetService.isRunning) {
            val m = manager ?: AppWidgetManager.getInstance(context)
            appWidgetIds.forEach { id ->
                WidgetRenderer.updateStatic(context, m, id, shape, javaClass)
            }
        }
        MarqueeWidgetService.requestRefresh(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val store = ConfigStore(context)
        appWidgetIds.forEach { id -> store.ensureWidget(id, shape.key) }
        refresh(context, appWidgetManager, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        refresh(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            // 兼容旧版小米小部件刷新广播（当前走原生 AppWidget 通路，清单不再声明 miuiWidget）
            ACTION_MIUI_UPDATE -> {
                val ids = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)
                    ?: intArrayOf()
                refresh(context, null, ids)
            }
            ACTION_TOGGLE_PLAY -> {
                val id = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    val store = ConfigStore(context)
                    val current = store.ensureWidget(id, shape.key)
                    store.saveWidget(id, current.copy(playing = !current.playing))
                    refresh(context, null, intArrayOf(id))
                }
            }
            else -> super.onReceive(context, intent)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val store = ConfigStore(context)
        val selected = store.loadSelectedWidgetId()
        appWidgetIds.forEach { id ->
            store.deleteWidget(id)
            if (selected == id) store.saveSelectedWidgetId(null)
        }
        MarqueeWidgetService.requestRefresh(context)
    }

    override fun onDisabled(context: Context) {
        MarqueeWidgetService.requestRefresh(context)
    }

    companion object {
        const val ACTION_TOGGLE_PLAY = "com.idol.ouen.marquee.action.TOGGLE_WIDGET_PLAY"
        const val EXTRA_WIDGET_ID = "widget_id"

        /** 小米小部件刷新 action（兼容保留，清单已不再声明） */
        const val ACTION_MIUI_UPDATE = "miui.appwidget.action.APPWIDGET_UPDATE"
    }
}

class HomeWidget4x2Provider : BaseMarqueeWidgetProvider() {
    override val shape: WidgetShape = WidgetShape.W4x2
}

class HomeWidget4x1Provider : BaseMarqueeWidgetProvider() {
    override val shape: WidgetShape = WidgetShape.W4x1
}

class HomeWidget1x4Provider : BaseMarqueeWidgetProvider() {
    override val shape: WidgetShape = WidgetShape.W1x4
}

class HomeWidget2x4Provider : BaseMarqueeWidgetProvider() {
    override val shape: WidgetShape = WidgetShape.W2x4
}

class HomeWidget5x3Provider : BaseMarqueeWidgetProvider() {
    override val shape: WidgetShape = WidgetShape.W5x3
}

class HomeWidget3x5Provider : BaseMarqueeWidgetProvider() {
    override val shape: WidgetShape = WidgetShape.W3x5
}

class HomeWidget1x5Provider : BaseMarqueeWidgetProvider() {
    override val shape: WidgetShape = WidgetShape.W1x5
}

class HomeWidget5x1Provider : BaseMarqueeWidgetProvider() {
    override val shape: WidgetShape = WidgetShape.W5x1
}

class HomeWidget4x4Provider : BaseMarqueeWidgetProvider() {
    override val shape: WidgetShape = WidgetShape.W4x4
}
