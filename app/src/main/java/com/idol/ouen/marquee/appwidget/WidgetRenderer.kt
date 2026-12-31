package com.idol.ouen.marquee.appwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import com.idol.ouen.marquee.R
import com.idol.ouen.marquee.data.ConfigStore
import com.idol.ouen.marquee.data.SlotConfig
import com.idol.ouen.marquee.ui.MainActivity
import com.idol.ouen.widget.MarqueeFrameRenderer
import com.idol.ouen.widget.ScrollDirection
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 小组件渲染公共逻辑：
 * - 尺寸读取（AppWidget options，单位 dp 转 px）；
 * - 文字大小 = 较窄边高度 - 两侧各 5dp，绘制区域距边界 5dp；
 * - Bitmap 像素总量上限，避免 RemoteViews 跨进程传输超过 Binder 限制；
 * - 组装 RemoteViews（跑马灯 ImageView + 播放/暂停按钮 + 点击打开 App）。
 */
object WidgetRenderer {

    /** 单帧 Bitmap 像素上限（ARGB_8888 约 240KB），保证 RemoteViews 传输稳定 */
    private const val MAX_BITMAP_PIXELS = 60_000f
    const val EDGE_PADDING_DP = 5f
    const val CORNER_RADIUS_DP = 18f

    data class Metrics(
        val widthPx: Int,
        val heightPx: Int,
        val scale: Float,
        val renderW: Int,
        val renderH: Int
    )

    data class WidgetSpec(
        val widgetId: Int,
        val shape: WidgetShape,
        val providerClass: Class<*>
    )

    fun allWidgetSpecs(context: Context): List<WidgetSpec> {
        val manager = AppWidgetManager.getInstance(context)
        val result = ArrayList<WidgetSpec>()
        WidgetShape.homeShapes.forEach { shape ->
            addIds(manager, context, shape.providerClass, shape, result)
        }
        return result
    }

    private fun addIds(
        manager: AppWidgetManager,
        context: Context,
        providerClass: Class<*>,
        shape: WidgetShape,
        out: MutableList<WidgetSpec>
    ) {
        val ids = runCatching {
            manager.getAppWidgetIds(ComponentName(context, providerClass))
        }.getOrDefault(IntArray(0))
        ids.forEach { out += WidgetSpec(it, shape, providerClass) }
    }

    fun hasAnyWidget(context: Context): Boolean = allWidgetSpecs(context).isNotEmpty()

    fun widgetSizePx(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        shape: WidgetShape
    ): Pair<Int, Int> {
        val opts = runCatching { manager.getAppWidgetOptions(widgetId) }.getOrNull()
        val wDp = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, shape.minWidthDp)
            ?.takeIf { it > 0 } ?: shape.minWidthDp
        val hDp = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, shape.minHeightDp)
            ?.takeIf { it > 0 } ?: shape.minHeightDp
        val density = context.resources.displayMetrics.density
        val w = max(1, (wDp * density).toInt())
        val h = max(1, (hDp * density).toInt())
        return w to h
    }

    fun metrics(widthPx: Int, heightPx: Int): Metrics {
        val pixels = widthPx.toFloat() * heightPx
        val scale = if (pixels > MAX_BITMAP_PIXELS) sqrt(MAX_BITMAP_PIXELS / pixels) else 1f
        val rw = max(1, (widthPx * scale).toInt())
        val rh = max(1, (heightPx * scale).toInt())
        return Metrics(widthPx, heightPx, scale, rw, rh)
    }

    /** 按组件实际宽高约束方向，并应用 5dp 边距与“较窄边高度”文字大小 */
    fun prepareRenderer(
        context: Context,
        renderer: MarqueeFrameRenderer,
        cfg: SlotConfig,
        metrics: Metrics
    ): ScrollDirection {
        val density = context.resources.displayMetrics.density
        val direction = resolveWidgetDirection(cfg.direction, metrics.widthPx, metrics.heightPx)
        val paddingPx = EDGE_PADDING_DP * density
        val textSizePx = ((min(metrics.widthPx, metrics.heightPx) - 2f * paddingPx) * metrics.scale)
            .coerceAtLeast(4f)
        renderer.update(
            newConfig = cfg.toMarqueeConfig().copy(background = null),
            newDirection = direction,
            newTextSizePx = textSizePx,
            newPixelScale = metrics.scale
        )
        return direction
    }

    fun drawFrame(
        context: Context,
        renderer: MarqueeFrameRenderer,
        metrics: Metrics,
        bitmap: Bitmap,
        dtSec: Float,
        advance: Boolean,
        backgroundColor: Int
    ): Bitmap {
        val density = context.resources.displayMetrics.density
        val padding = EDGE_PADDING_DP * density * metrics.scale
        val corner = min(CORNER_RADIUS_DP * density * metrics.scale, min(metrics.renderW, metrics.renderH) / 2f)
        val contentW = (metrics.renderW - 2f * padding).coerceAtLeast(1f)
        val contentH = (metrics.renderH - 2f * padding).coerceAtLeast(1f)
        if (advance) renderer.advance(dtSec, contentW, contentH)
        bitmap.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(bitmap)
        renderer.draw(
            canvas,
            metrics.renderW.toFloat(),
            metrics.renderH.toFloat(),
            padding,
            corner,
            backgroundColor
        )
        return bitmap
    }

    fun buildRemoteViews(
        context: Context,
        widgetId: Int,
        providerClass: Class<*>,
        playing: Boolean,
        bitmap: Bitmap
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_marquee)
        // 组件背景由位图按配置底色（含透明）绘制，根布局保持透明以支持透明背景
        views.setInt(android.R.id.background, "setBackgroundColor", Color.TRANSPARENT)
        views.setImageViewBitmap(R.id.widgetMarqueeImage, bitmap)
        views.setImageViewResource(
            R.id.widgetPlayPause,
            if (playing) R.drawable.ic_pause else R.drawable.ic_play
        )
        val immutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or immutable

        val toggle = Intent(context, providerClass).apply {
            action = BaseMarqueeWidgetProvider.ACTION_TOGGLE_PLAY
            putExtra(BaseMarqueeWidgetProvider.EXTRA_WIDGET_ID, widgetId)
        }
        views.setOnClickPendingIntent(
            R.id.widgetPlayPause,
            PendingIntent.getBroadcast(context, widgetId * 31 + 1, toggle, flags)
        )
        val open = Intent(context, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            // 携带实例唯一标识，进入 App 后定位并展示该小组件自己的配置
            putExtra(BaseMarqueeWidgetProvider.EXTRA_WIDGET_ID, widgetId)
        }
        views.setOnClickPendingIntent(
            R.id.widgetMarqueeImage,
            PendingIntent.getActivity(context, widgetId * 31 + 2, open, flags)
        )
        return views
    }

    /** 无服务时的首帧渲染（组件刚添加 / 服务被后台限制启动时的兜底） */
    fun updateStatic(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        shape: WidgetShape,
        providerClass: Class<*>
    ) {
        runCatching {
            val cfg = ConfigStore(context).ensureWidget(widgetId, shape.key)
            val (w, h) = widgetSizePx(context, manager, widgetId, shape)
            val metrics = metrics(w, h)
            val renderer = MarqueeFrameRenderer(context)
            prepareRenderer(context, renderer, cfg, metrics)
            val bitmap = Bitmap.createBitmap(metrics.renderW, metrics.renderH, Bitmap.Config.ARGB_8888)
            drawFrame(context, renderer, metrics, bitmap, 0f, advance = false, backgroundColor = cfg.widgetBgColor)
            manager.updateAppWidget(
                widgetId,
                buildRemoteViews(context, widgetId, providerClass, cfg.playing, bitmap)
            )
        }
    }

    fun renderAllStatic(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        allWidgetSpecs(context).forEach { spec ->
            updateStatic(context, manager, spec.widgetId, spec.shape, spec.providerClass)
        }
    }
}
