package com.idol.ouen.marquee.appwidget

import android.app.Service
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import com.idol.ouen.marquee.R
import com.idol.ouen.marquee.data.ConfigStore
import com.idol.ouen.marquee.data.SlotConfig
import com.idol.ouen.marquee.notify.MarqueeNotifications
import com.idol.ouen.marquee.sync.LauncherIconSync
import com.idol.ouen.widget.MarqueeFrameRenderer

/**
 * 桌面小组件渲染前台服务：
 * - 按配置帧率（15~30，步进 5）驱动所有小组件逐帧更新 Bitmap 到 RemoteViews；
 * - 前台服务 + START_STICKY + stopWithTask=false，App 从最近任务移除后仍可继续播放；
 * - 版本适配：Android 8+ startForegroundService/通知渠道，Android 10+ 前台服务类型，
 *   Android 13+ 通知权限在 Activity 中申请，Android 12+ PendingIntent 不可变标志（见 Provider）。
 */
class MarqueeWidgetService : Service() {

    private lateinit var handlerThread: HandlerThread
    private lateinit var handler: Handler
    private lateinit var store: ConfigStore
    private val states = HashMap<Int, WidgetState>()

    private var specs: List<WidgetRenderer.WidgetSpec> = emptyList()
    private var lastSpecsRefresh = 0L
    private var lastConfigLoad = 0L
    private var ticking = false

    private val ticker = object : Runnable {
        override fun run() {
            val delay = tick()
            if (delay < 0L) {
                ticking = false
                return
            }
            handler.postDelayed(this, delay)
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        store = ConfigStore(this)
        MarqueeNotifications.ensureChannels(this)
        handlerThread = HandlerThread("MarqueeWidgetRender").apply { start() }
        handler = Handler(handlerThread.looper)
        // 无界面任务的后台进程启动时补偿图标同步（有任务时交给 MainActivity 前台对账）
        if (!LauncherIconSync.hasAppTask(this)) LauncherIconSync.syncIfNeeded(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundCompat()
        handler.post {
            reloadSpecs()
            reloadConfigs(forceRedraw = true)
            lastSpecsRefresh = SystemClock.uptimeMillis()
            // 取消挂起的调度并立即渲染一帧，让播放/暂停等配置变更马上生效（单链调度，无重复 tick）
            handler.removeCallbacks(ticker)
            ticking = true
            handler.post(ticker)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isRunning = false
        ticking = false
        handler.removeCallbacksAndMessages(null)
        states.values.forEach { it.recycle() }
        states.clear()
        handlerThread.quitSafely()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    /** App 从最近任务列表移除时不停止服务，保证小组件继续播放 */
    override fun onTaskRemoved(rootIntent: Intent?) {
        // 保持前台服务运行
    }

    private fun startForegroundCompat() {
        val notification = MarqueeNotifications.build(
            this,
            MarqueeNotifications.CHANNEL_WIDGET,
            getString(R.string.notif_widget_title),
            getString(R.string.notif_widget_text)
        )
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, MarqueeNotifications.NOTIF_WIDGET, notification, type)
    }

    private fun reloadConfigs(forceRedraw: Boolean = false) {
        specs.forEach { spec ->
            val state = states[spec.widgetId] ?: return@forEach
            val cfg = store.ensureWidget(spec.widgetId, spec.shape.key)
            val old = state.config
            if (old != cfg) {
                state.config = cfg
                state.forceDraw = true
                if (old == null || old.playing != cfg.playing) {
                    state.lastFrameTime = 0L
                    state.lastDrawAt = 0L
                }
            }
            if (forceRedraw) state.forceDraw = true
        }
        lastConfigLoad = SystemClock.uptimeMillis()
    }

    private fun reloadSpecs() {
        val newSpecs = WidgetRenderer.allWidgetSpecs(this)
        specs = newSpecs
        val aliveIds = newSpecs.map { it.widgetId }.toSet()
        val iterator = states.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.key !in aliveIds) {
                entry.value.recycle()
                iterator.remove()
            }
        }
        newSpecs.forEach { spec ->
            val state = states[spec.widgetId]
            if (state == null) {
                val created = WidgetState(spec, MarqueeFrameRenderer(this))
                created.config = store.ensureWidget(spec.widgetId, spec.shape.key)
                states[spec.widgetId] = created
            } else {
                state.checkSize = true
            }
        }
    }

    /** @return 距下一帧的调度间隔（ms）；返回负数表示停止调度 */
    private fun tick(): Long {
        val now = SystemClock.uptimeMillis()
        if (now - lastSpecsRefresh >= 1500L) {
            reloadSpecs()
            lastSpecsRefresh = now
        }
        if (specs.isEmpty()) {
            stopSelf()
            return -1L
        }
        if (now - lastConfigLoad >= 700L) {
            reloadConfigs()
        }
        val manager = AppWidgetManager.getInstance(this)
        var nextDelay = IDLE_DELAY_MS
        var hasPlaying = false
        for (spec in specs) {
            val state = states[spec.widgetId] ?: continue
            // 每个实例使用各自独立存储的配置与播放状态
            val cfg = state.config ?: continue
            if (state.widthPx == 0 || state.checkSize) {
                val (w, h) = WidgetRenderer.widgetSizePx(this, manager, spec.widgetId, spec.shape)
                state.checkSize = false
                state.updateSize(w, h)
            }
            val metrics = state.metrics ?: continue
            WidgetRenderer.prepareRenderer(this, state.renderer, cfg, metrics)
            if (!cfg.playing) {
                state.lastFrameTime = 0L
                state.lastDrawAt = 0L
                if (state.forceDraw) {
                    val bmp = state.ensureBitmap(metrics)
                    WidgetRenderer.drawFrame(this, state.renderer, metrics, bmp, 0f, advance = false, backgroundColor = cfg.widgetBgColor)
                    manager.updateAppWidget(
                        spec.widgetId,
                        WidgetRenderer.buildRemoteViews(this, spec.widgetId, spec.providerClass, false, bmp)
                    )
                    state.forceDraw = false
                }
                continue
            }
            hasPlaying = true
            val interval = (1000L / cfg.frameRate.coerceIn(15, 30)).coerceAtLeast(16L)
            if (interval < nextDelay) nextDelay = interval
            if (!state.forceDraw && now - state.lastDrawAt < interval) continue
            val dt = if (state.lastFrameTime == 0L) 0f
            else ((now - state.lastFrameTime).coerceAtMost(120L)) / 1000f
            state.lastFrameTime = now
            state.lastDrawAt = now
            val bmp = state.ensureBitmap(metrics)
            WidgetRenderer.drawFrame(this, state.renderer, metrics, bmp, dt, advance = dt > 0f, backgroundColor = cfg.widgetBgColor)
            manager.updateAppWidget(
                spec.widgetId,
                WidgetRenderer.buildRemoteViews(this, spec.widgetId, spec.providerClass, true, bmp)
            )
            state.forceDraw = false
        }
        return if (hasPlaying) nextDelay else IDLE_DELAY_MS
    }

    private class WidgetState(
        spec: WidgetRenderer.WidgetSpec,
        val renderer: MarqueeFrameRenderer
    ) {
        var config: SlotConfig? = null
        var widthPx = 0
        var heightPx = 0
        var metrics: WidgetRenderer.Metrics? = null
        var bitmap: Bitmap? = null
        var lastFrameTime = 0L
        var lastDrawAt = 0L
        var forceDraw = true
        var checkSize = true

        fun updateSize(w: Int, h: Int) {
            if (w != widthPx || h != heightPx) {
                widthPx = w
                heightPx = h
                metrics = WidgetRenderer.metrics(w, h)
                bitmap?.recycle()
                bitmap = null
                renderer.reset()
                forceDraw = true
                lastFrameTime = 0L
                lastDrawAt = 0L
            }
        }

        fun ensureBitmap(m: WidgetRenderer.Metrics): Bitmap {
            val existing = bitmap
            if (existing != null && !existing.isRecycled &&
                existing.width == m.renderW && existing.height == m.renderH
            ) return existing
            existing?.recycle()
            val created = Bitmap.createBitmap(m.renderW, m.renderH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(created)
            canvas.drawColor(android.graphics.Color.TRANSPARENT)
            bitmap = created
            return created
        }

        fun recycle() {
            bitmap?.recycle()
            bitmap = null
        }
    }

    companion object {
        private const val IDLE_DELAY_MS = 250L

        /**
         * 渲染服务是否存活：Provider 据此决定是否补静态首帧。
         * 服务存活时由服务按其渲染器状态接管逐帧渲染（保持滚动位置连续），
         * Provider 若再用新建渲染器补帧会与服务的动画帧交替，造成文字位置快速跳变。
         */
        @Volatile
        var isRunning: Boolean = false
            private set
        /**
         * 请求刷新小组件：没有组件时停止服务；否则以前台服务方式启动/唤醒渲染服务。
         * Android 12+ 后台限制前台服务启动时降级为静态帧渲染，保证界面可见。
         */
        fun requestRefresh(context: android.content.Context) {
            val ctx = context.applicationContext
            if (!WidgetRenderer.hasAnyWidget(ctx)) {
                ctx.stopService(Intent(ctx, MarqueeWidgetService::class.java))
                return
            }
            val intent = Intent(ctx, MarqueeWidgetService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ctx.startForegroundService(intent)
                } else {
                    ctx.startService(intent)
                }
            }.onFailure {
                WidgetRenderer.renderAllStatic(ctx)
            }
        }
    }
}
