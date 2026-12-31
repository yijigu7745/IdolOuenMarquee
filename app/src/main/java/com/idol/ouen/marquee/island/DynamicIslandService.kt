package com.idol.ouen.marquee.island

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import androidx.core.app.ServiceCompat
import com.idol.ouen.marquee.R
import com.idol.ouen.marquee.sync.LauncherIconSync
import com.idol.ouen.marquee.data.ConfigStore
import com.idol.ouen.marquee.data.MarqueeSlot
import com.idol.ouen.marquee.data.SlotConfig
import com.idol.ouen.marquee.notify.MarqueeNotifications
import com.idol.ouen.widget.MarqueeView
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 灵动岛悬浮窗服务（前台服务 + TYPE_APPLICATION_OVERLAY，适配 Android 8+ / 10+ 前台服务类型）：
 * - 默认垂直居中；未锁定时可上下拖动，松手后记录偏移；锁定后固定位置并设置 FLAG_NOT_TOUCHABLE
 *   使点击穿透到灵动岛下方区域；重新开启灵动岛时恢复上次保存的位置（偏移量）；
 * - 背景色支持 alpha（可为全透明）；
 * - 通过 MarqueeView 渲染灵动岛跑马灯，配置变化时由 ViewModel 调用 [sync] 刷新。
 */
class DynamicIslandService : Service() {

    private lateinit var windowManager: WindowManager
    private var rootView: View? = null
    private var marqueeView: MarqueeView? = null
    private var grabber: ImageView? = null
    private var params: WindowManager.LayoutParams? = null
    private var locked = false

    private var screenW = 0
    private var screenH = 0
    private var pillW = 0
    private var pillH = 0
    private var centerY = 0
    private var currentOffsetY = 0

    private var dragging = false
    private var downRawY = 0f
    private var dragStartY = 0

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        MarqueeNotifications.ensureChannels(this)
        if (!LauncherIconSync.hasAppTask(this)) LauncherIconSync.syncIfNeeded(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundCompat()
        applyConfig()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        removeOverlay()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (rootView != null) {
            updateDisplayMetrics()
            updateOverlay(ConfigStore(this).load(MarqueeSlot.ISLAND))
        }
        if (!LauncherIconSync.hasAppTask(this)) LauncherIconSync.syncIfNeeded(this, newConfig)
    }

    private fun startForegroundCompat() {
        val notification = MarqueeNotifications.build(
            this,
            MarqueeNotifications.CHANNEL_ISLAND,
            getString(R.string.notif_island_title),
            getString(R.string.notif_island_text)
        )
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, MarqueeNotifications.NOTIF_ISLAND, notification, type)
    }

    private fun applyConfig() {
        val cfg = ConfigStore(this).load(MarqueeSlot.ISLAND)
        if (!cfg.islandEnabled || !Settings.canDrawOverlays(this)) {
            removeOverlay()
            stopSelf()
            return
        }
        if (rootView == null) {
            currentOffsetY = cfg.islandOffsetY
            addOverlay(cfg)
        } else {
            updateOverlay(cfg)
        }
    }

    private fun updateDisplayMetrics() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            screenW = bounds.width()
            screenH = bounds.height()
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(dm)
            screenW = dm.widthPixels
            screenH = dm.heightPixels
        }
        val density = resources.displayMetrics.density
        // 灵动岛宽度固定为屏幕宽度的 3/4
        pillW = (screenW * 3f / 4f).toInt().coerceAtLeast(1)
        pillH = (56f * density).toInt().coerceAtLeast(1)
        centerY = ((screenH - pillH) / 2f).toInt()
    }

    private fun addOverlay(cfg: SlotConfig) {
        updateDisplayMetrics()
        val view = LayoutInflater.from(this).inflate(R.layout.view_dynamic_island, null)
        rootView = view
        marqueeView = view.findViewById(R.id.islandMarquee)
        grabber = view.findViewById(R.id.islandGrabber)
        // 跑马灯文字只在胶囊中间的矩形区域内滚动，左右各让出半个胶囊高度（圆角半径），
        // 避免文字滚动进入两端半圆角区域；View 自身会裁剪超出边界的绘制内容
        marqueeView?.let { mv ->
            val mlp = mv.layoutParams as android.widget.FrameLayout.LayoutParams
            val inset = pillH / 2
            mlp.setMargins(inset, 0, inset, 0)
            mv.layoutParams = mlp
        }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val lp = WindowManager.LayoutParams(
            pillW,
            pillH,
            type,
            windowFlags(cfg.islandLocked),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (screenW - pillW) / 2
            y = clampY(centerY + currentOffsetY)
        }
        params = lp
        lp.y = clampY(centerY + currentOffsetY)
        view.setOnTouchListener { _, event -> handleTouch(event) }
        windowManager.addView(view, lp)
        updateOverlay(cfg)
    }

    private fun windowFlags(isLocked: Boolean): Int {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (isLocked) {
            // 锁定后整个悬浮窗不接收触摸，点击穿透到灵动岛下方区域
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return flags
    }

    private fun updateOverlay(cfg: SlotConfig) {
        val view = rootView ?: return
        val lp = params ?: return
        locked = cfg.islandLocked

        // 背景：支持任意 alpha（全透明时同时隐藏描边，避免残留轮廓）
        val density = resources.displayMetrics.density
        val bgColor = cfg.islandBgColor
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = pillH / 2f
            setColor(bgColor)
            val strokeAlpha = min(90, Color.alpha(bgColor))
            if (strokeAlpha > 0) {
                // 外框厚度固定为 5dp
                setStroke((5f * density).roundToInt().coerceAtLeast(1), Color.argb(strokeAlpha, 255, 255, 255))
            }
        }
        view.background = bg

        // 跑马灯：透明底色，文字大小按胶囊高度适当收窄，避免裁切
        val maxSp = (pillH / resources.displayMetrics.scaledDensity) * 0.58f
        val marqueeCfg = cfg.toMarqueeConfig(transparentBackground = true)
            .copy(textSizeSp = min(cfg.textSizeSp, maxSp))
        marqueeView?.render(marqueeCfg)
        grabber?.visibility = if (locked) View.GONE else View.VISIBLE

        lp.flags = windowFlags(locked)
        lp.width = pillW
        lp.height = pillH
        lp.x = (screenW - pillW) / 2
        if (!dragging) lp.y = clampY(centerY + currentOffsetY)
        if (view.isAttachedToWindow) {
            windowManager.updateViewLayout(view, lp)
        }
    }

    private fun clampY(y: Int): Int = y.coerceIn(0, (screenH - pillH).coerceAtLeast(0))

    private fun handleTouch(event: MotionEvent): Boolean {
        val lp = params ?: return false
        val view = rootView ?: return false
        if (locked) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragging = true
                dragStartY = lp.y
                downRawY = event.rawY
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging) return false
                val dy = (event.rawY - downRawY).toInt()
                val newY = clampY(dragStartY + dy)
                if (newY != lp.y) {
                    lp.y = newY
                    currentOffsetY = newY - centerY
                    windowManager.updateViewLayout(view, lp)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!dragging) return false
                dragging = false
                currentOffsetY = lp.y - centerY
                // 记录当前位置，锁定后固定；重新开启灵动岛时从存储恢复该偏移
                ConfigStore(this).updateIslandOffset(currentOffsetY)
                view.performClick()
                return true
            }
        }
        return false
    }

    private fun removeOverlay() {
        rootView?.let { view -> runCatching { windowManager.removeView(view) } }
        rootView = null
        marqueeView = null
        grabber = null
        params = null
        dragging = false
    }

    companion object {
        const val ACTION_SYNC = "com.idol.ouen.marquee.action.ISLAND_SYNC"

        /** 根据当前持久化配置启动/更新/停止灵动岛悬浮窗 */
        fun sync(context: Context) {
            val ctx = context.applicationContext
            val cfg = ConfigStore(ctx).load(MarqueeSlot.ISLAND)
            val intent = Intent(ctx, DynamicIslandService::class.java).setAction(ACTION_SYNC)
            if (!cfg.islandEnabled || !Settings.canDrawOverlays(ctx)) {
                ctx.stopService(Intent(ctx, DynamicIslandService::class.java))
                return
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ctx.startForegroundService(intent)
                } else {
                    ctx.startService(intent)
                }
            }
        }
    }
}
