package com.idol.ouen.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlin.math.max

/**
 * 跑马灯离屏帧渲染器：与 [MarqueeView] 共用同一套字体 / 风格 / 滚动算法，
 * 但不依赖 View 挂载与 Choreographer，供桌面小组件服务按指定帧率逐帧生成 Bitmap。
 *
 * 坐标系使用“渲染像素”（可被缩放以控制 Bitmap 体积），[pixelScale] 用于把
 * dp/s 的滚动速度和 dp 尺寸按同一比例换算。
 */
class MarqueeFrameRenderer(context: Context) {

    private val appContext = context.applicationContext
    private val density = appContext.resources.displayMetrics.density

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var config = MarqueeConfig()
    private var direction = ScrollDirection.LEFT
    private var textSizePx = 0f
    private var pixelScale = 1f
    private var displayText = ""
    private var textWidth = 0f
    private var textHeight = 0f
    private var offsetPx = 0f
    private var bounceSign = 1f
    private var lastDirection: ScrollDirection? = null
    private var paintDirty = true

    fun update(
        newConfig: MarqueeConfig,
        newDirection: ScrollDirection,
        newTextSizePx: Float,
        newPixelScale: Float
    ) {
        val old = config
        config = newConfig
        direction = newDirection
        pixelScale = newPixelScale
        val sizeChanged = textSizePx != newTextSizePx
        if (old.text != newConfig.text || old.textColor != newConfig.textColor ||
            old.styles != newConfig.styles || old.font != newConfig.font ||
            sizeChanged || paintDirty
        ) {
            if (old.font != newConfig.font || sizeChanged) {
                offsetPx = 0f
                bounceSign = 1f
            }
            if (old.text != newConfig.text) {
                offsetPx = 0f
                bounceSign = 1f
            }
            textSizePx = newTextSizePx
            paintDirty = true
        }
        if (lastDirection != newDirection) {
            if (lastDirection != null) {
                offsetPx = 0f
                bounceSign = 1f
            }
            lastDirection = newDirection
        }
        if (paintDirty) rebuildPaint()
    }

    /** 帧推进：[contentWidth]/[contentHeight] 为可用内容区（渲染像素） */
    fun advance(dtSec: Float, contentWidth: Float, contentHeight: Float) {
        val v = BASE_SPEED_DP * density * pixelScale * config.speed * dtSec
        when (direction) {
            ScrollDirection.LEFT, ScrollDirection.RIGHT -> {
                val period = textWidth + contentWidth
                if (period > 0f) offsetPx = (offsetPx + v) % period
            }
            ScrollDirection.VERTICAL -> {
                val period = textWidth + contentHeight
                if (period > 0f) offsetPx = (offsetPx + v) % period
            }
            ScrollDirection.BOUNCE -> {
                val halfRange = max(0f, textWidth - contentWidth) / 2f
                if (halfRange <= 0f) return
                offsetPx += v * bounceSign
                if (offsetPx >= halfRange) {
                    offsetPx = halfRange
                    bounceSign = -1f
                } else if (offsetPx <= 0f) {
                    offsetPx = 0f
                    bounceSign = 1f
                }
            }
        }
    }

    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        padding: Float,
        cornerRadius: Float,
        backgroundColor: Int
    ) {
        if (Color.alpha(backgroundColor) > 0) {
            bgPaint.color = backgroundColor
            canvas.drawRoundRect(0f, 0f, width, height, cornerRadius, cornerRadius, bgPaint)
        }
        if (config.text.isEmpty() || textSizePx <= 0f) return

        val cw = (width - 2f * padding).coerceAtLeast(1f)
        val ch = (height - 2f * padding).coerceAtLeast(1f)
        canvas.save()
        canvas.clipRect(padding, padding, width - padding, height - padding)
        canvas.translate(padding, padding)
        val fm = textPaint.fontMetrics
        if (direction == ScrollDirection.VERTICAL) {
            canvas.save()
            canvas.rotate(90f, cw / 2f, ch / 2f)
            val period = textWidth + ch
            val rx = if (period <= 0f) (cw - textWidth) / 2f
            else (cw + ch) / 2f - ((offsetPx + (ch + textWidth) / 2f) % period)
            val ry = ch / 2f + textHeight / 2f - fm.descent
            drawTextAt(canvas, displayText, rx, ry)
            canvas.restore()
        } else {
            val period = textWidth + cw
            val x = when (direction) {
                ScrollDirection.RIGHT ->
                    if (period <= 0f) (cw - textWidth) / 2f
                    else floorMod(offsetPx - (cw + textWidth) / 2f, period) - textWidth
                ScrollDirection.BOUNCE -> (cw - textWidth) / 2f + offsetPx * bounceSign
                else ->
                    if (period <= 0f) (cw - textWidth) / 2f
                    else cw - ((offsetPx + (cw + textWidth) / 2f) % period)
            }
            val y = ch / 2f + textHeight / 2f - fm.descent
            drawTextAt(canvas, displayText, x, y)
        }
        canvas.restore()
    }

    fun reset() {
        offsetPx = 0f
        bounceSign = 1f
        lastDirection = null
        paintDirty = true
    }

    private fun rebuildPaint() {
        paintDirty = false
        val sizePx = textSizePx.coerceAtLeast(1f)
        val bold = TextStyle.BOLD in config.styles
        val italic = TextStyle.ITALIC in config.styles
        val typeface = config.font.createTypeface(appContext, bold, italic)
        textPaint.apply {
            reset()
            isAntiAlias = true
            textSize = sizePx
            this.typeface = typeface
            color = config.textColor
            style = Paint.Style.FILL
            if (TextStyle.SHADOW in config.styles) {
                setShadowLayer(sizePx * 0.08f, sizePx * 0.04f, sizePx * 0.06f, Color.argb(180, 0, 0, 0))
            }
            if (TextStyle.NEON in config.styles) {
                setShadowLayer(sizePx * 0.45f, 0f, 0f, withAlpha(config.textColor, 120))
            }
        }
        strokePaint.apply {
            textSize = sizePx
            this.typeface = typeface
            strokeWidth = max(2f, sizePx * 0.045f)
            color = contrastOf(config.textColor)
            clearShadowLayer()
        }
        displayText = SealTextAdapter.adapt(appContext, config.font, config.text)
        val text = displayText.ifEmpty { " " }
        textWidth = textPaint.measureText(text)
        val fm = textPaint.fontMetrics
        textHeight = fm.descent - fm.ascent
    }

    private fun drawTextAt(canvas: Canvas, text: String, x: Float, y: Float) {
        if (TextStyle.NEON in config.styles) {
            val inner = Paint(textPaint)
            inner.setShadowLayer(textPaint.textSize * 0.18f, 0f, 0f, withAlpha(config.textColor, 220))
            canvas.drawText(text, x, y, inner)
        }
        if (TextStyle.STROKE in config.styles) {
            canvas.drawText(text, x, y, strokePaint)
        }
        canvas.drawText(text, x, y, textPaint)
    }

    private fun floorMod(a: Float, m: Float): Float {
        val r = a % m
        return if (r < 0f) r + m else r
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

    private fun contrastOf(color: Int): Int {
        val luminance = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)
        return if (luminance > 140) Color.argb(255, 20, 20, 20) else Color.WHITE
    }

    companion object {
        const val BASE_SPEED_DP = 120f
    }
}
