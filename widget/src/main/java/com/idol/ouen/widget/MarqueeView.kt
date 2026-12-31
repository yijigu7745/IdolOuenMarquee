package com.idol.ouen.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.max
import kotlin.math.min

/**
 * 跑马灯配置（不可变值对象）。View 只负责渲染，不持有业务状态。
 */
data class MarqueeConfig(
    val text: String = "欢迎使用跑马灯",
    val textSizeSp: Float = 48f,
    val textColor: Int = Color.WHITE,
    val styles: Set<TextStyle> = emptySet(),
    val font: MarqueeFont = MarqueeFont.DEFAULT,
    val direction: ScrollDirection = ScrollDirection.LEFT,
    val speed: Float = 1f,
    val playing: Boolean = true,
    val background: Bitmap? = null,
    /** 无背景图时的底色，默认黑色；灵动岛等场景可设为透明 */
    val backgroundColor: Int = Color.BLACK,
    /** 渐变背景起止颜色（均非空时优先于纯色底色绘制线性渐变） */
    val backgroundGradientStart: Int? = null,
    val backgroundGradientEnd: Int? = null,
    /** 渐变方向：0 横向（左→右）/ 90 纵向（上→下）/ 其他按左上→右下对角线 */
    val backgroundGradientAngle: Int = 135,
    /** 液态玻璃背景（iOS 27 流光玻璃质感）：优先级在渐变与纯色之前、背景图之后 */
    val backgroundLiquidGlass: Boolean = false
)

/**
 * 原生自定义跑马灯 View：
 * - XML 属性可配置，isInEditMode 下渲染静态预览（支持 Android Studio 布局预览）；
 * - 横向左/右/往返滚动，竖屏模式文字顺时针旋转 90° 自下而上滚动；
 * - 速度 0.3x ~ 8x；
 * - 粗体/斜体/描边/投影/霓虹发光五种风格可叠加；
 * - 字体可切换（[MarqueeFont]，优先加载 assets 字体文件，缺失时回退系统字族）；
 * - 文字初始位置（offsetPx == 0）始终位于控件中心，随后按方向滚动；
 * - 背景图 centerCrop 铺满，未设置时底色为黑。
 */
class MarqueeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var config = MarqueeConfig()

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val bgPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val gradientPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bgMatrix = Matrix()

    private var textWidth = 0f
    private var textHeight = 0f
    /** 实际绘制文本：小篆会把缺字映射为繁体篆形，其余字体与 config.text 一致 */
    private var displayText = ""
    private var offsetPx = 0f
    private var bounceSign = 1f
    private var lastFrameTime = 0L
    /** 文字内容区左右内缩（px）：仅约束横向滚动循环范围，超出边界的部分不裁剪 */
    private var contentInsetHorizontal = 0

    /** 液态玻璃背景图层缓存（尺寸或深浅色变化时重建） */
    private var liquidLayers: List<LiquidLayer>? = null

    private val baseSpeedDp = 120f // 1x 时每秒滚动的 dp 数

    init {
        if (attrs != null) {
            val a = context.obtainStyledAttributes(attrs, R.styleable.MarqueeView, defStyleAttr, 0)
            val styleMask = a.getInt(R.styleable.MarqueeView_marqueeTextStyle, 0)
            val styles = TextStyle.entries.filter { styleMask and (1 shl it.ordinal) != 0 }.toSet()
            val density = resources.displayMetrics.scaledDensity
            contentInsetHorizontal = a.getDimensionPixelSize(
                R.styleable.MarqueeView_marqueeContentInsetHorizontal, 0
            )
            config = MarqueeConfig(
                text = a.getString(R.styleable.MarqueeView_marqueeText) ?: config.text,
                textSizeSp = a.getDimension(R.styleable.MarqueeView_marqueeTextSize, 48f * density) / density,
                textColor = a.getColor(R.styleable.MarqueeView_marqueeTextColor, Color.WHITE),
                styles = styles,
                font = MarqueeFont.entries.getOrElse(
                    a.getInt(R.styleable.MarqueeView_marqueeFont, 0)
                ) { MarqueeFont.DEFAULT },
                direction = ScrollDirection.entries.getOrElse(
                    a.getInt(R.styleable.MarqueeView_marqueeDirection, 0)
                ) { ScrollDirection.LEFT },
                speed = a.getFloat(R.styleable.MarqueeView_marqueeSpeed, 1f).coerceIn(0.3f, 8f),
                playing = a.getBoolean(R.styleable.MarqueeView_marqueePlaying, true)
            )
            a.recycle()
        }
        rebuildPaint()
        // offsetPx == 0 表示文字位于控件中心（含 XML 预览静态首帧）
        offsetPx = 0f
    }

    /** 渲染入口：由 MVI 的 State 驱动 */
    fun render(newConfig: MarqueeConfig) {
        val old = config
        config = newConfig
        if (old.text != newConfig.text || old.textSizeSp != newConfig.textSizeSp ||
            old.textColor != newConfig.textColor || old.styles != newConfig.styles ||
            old.font != newConfig.font
        ) {
            rebuildPaint()
            if (old.text != newConfig.text || old.textSizeSp != newConfig.textSizeSp ||
                old.font != newConfig.font
            ) {
                offsetPx = 0f
            }
        }
        if (old.direction != newConfig.direction) {
            offsetPx = 0f
            bounceSign = 1f
            // 竖屏方向的文字大小受内容区宽度约束（全屏左右边界），方向切换需重算
            rebuildPaint()
        }
        if (newConfig.playing && !isInEditMode) {
            lastFrameTime = 0L
            postInvalidateOnAnimation()
        } else {
            invalidate()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        liquidLayers = null
        if (w != oldw) rebuildPaint()
    }

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        liquidLayers = null
    }

    private fun rebuildPaint() {
        val bold = TextStyle.BOLD in config.styles
        val italic = TextStyle.ITALIC in config.styles
        val typeface = config.font.createTypeface(context, bold, italic)
        val sizePx = cappedTextSizePx(config.textSizeSp * resources.displayMetrics.scaledDensity, typeface)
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
                // 外层大半径淡光晕（内层亮光在绘制时叠加）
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
        measureText()
    }

    /**
     * 竖屏方向且有左右内缩时（全屏 16dp 边界）限制文字大小：
     * 竖排文字旋转 90° 后字高横向占位，超出内容区宽度时按比例缩小，
     * 保证左右保留边界；霓虹光晕等超出部分自然绘制、不裁剪。
     */
    private fun cappedTextSizePx(rawPx: Float, typeface: android.graphics.Typeface): Float {
        if (contentInsetHorizontal <= 0 || config.direction != ScrollDirection.VERTICAL) return rawPx
        val strip = contentAreaWidth().toFloat()
        if (strip <= 0f || rawPx <= 0f) return rawPx
        val probe = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = rawPx
        }
        val glyphHeight = -probe.fontMetrics.ascent
        if (glyphHeight <= strip) return rawPx
        return rawPx * strip / glyphHeight
    }

    private fun measureText() {
        displayText = SealTextAdapter.adapt(context, config.font, config.text)
        val text = displayText.ifEmpty { " " }
        textWidth = textPaint.measureText(text)
        val fm = textPaint.fontMetrics
        textHeight = fm.descent - fm.ascent
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        drawBackground(canvas)
        if (config.text.isEmpty()) return

        // 帧推进（预览模式静止）
        if (!isInEditMode && config.playing && width > 0 && height > 0) {
            val now = SystemClock.uptimeMillis()
            if (lastFrameTime != 0L) {
                val dt = min(50L, now - lastFrameTime) / 1000f
                advance(dt)
            }
            lastFrameTime = now
            postInvalidateOnAnimation()
        }

        drawStyledText(canvas)
    }

    private fun advance(dt: Float) {
        val v = baseSpeedDp * resources.displayMetrics.density * config.speed * dt
        val contentWidth = textWidth
        when (config.direction) {
            ScrollDirection.LEFT, ScrollDirection.RIGHT -> {
                // 横向滚动循环周期按内容区宽度计算（左右内缩后无缝循环）
                val period = contentWidth + contentAreaWidth()
                if (period > 0) offsetPx = (offsetPx + v) % period
            }
            ScrollDirection.BOUNCE -> {
                // 以内容区居中位置为起点，在左右各半个溢出距离之间往返
                val halfRange = max(0f, contentWidth - contentAreaWidth()) / 2f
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
            ScrollDirection.VERTICAL -> {
                val period = contentWidth + height
                if (period > 0) offsetPx = (offsetPx + v) % period
            }
        }
    }

    private fun drawBackground(canvas: Canvas) {
        val bmp = config.background
        if (bmp != null) {
            val scale = max(width.toFloat() / bmp.width, height.toFloat() / bmp.height)
            bgMatrix.setScale(scale, scale)
            bgMatrix.postTranslate(
                (width - bmp.width * scale) / 2f,
                (height - bmp.height * scale) / 2f
            )
            canvas.drawBitmap(bmp, bgMatrix, bgPaint)
            return
        }
        if (config.backgroundLiquidGlass && width > 0 && height > 0) {
            drawLiquidGlass(canvas)
            return
        }
        val gs = config.backgroundGradientStart
        val ge = config.backgroundGradientEnd
        if (gs != null && ge != null && width > 0 && height > 0) {
            val (x0, y0, x1, y1) = when (config.backgroundGradientAngle) {
                0 -> floatArrayOf(0f, height / 2f, width.toFloat(), height / 2f)
                90 -> floatArrayOf(width / 2f, 0f, width / 2f, height.toFloat())
                else -> floatArrayOf(0f, 0f, width.toFloat(), height.toFloat())
            }
            gradientPaint.shader = LinearGradient(x0, y0, x1, y1, gs, ge, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), gradientPaint)
            return
        }
        canvas.drawColor(config.backgroundColor)
    }

    // ---------------- iOS 27 液态玻璃背景 ----------------

    private class LiquidLayer(val paint: Paint, val rect: RectF, val oval: Boolean)

    private fun drawLiquidGlass(canvas: Canvas) {
        val layers = liquidLayers ?: buildLiquidLayers().also { liquidLayers = it }
        for (layer in layers) {
            if (layer.oval) canvas.drawOval(layer.rect, layer.paint)
            else canvas.drawRect(layer.rect, layer.paint)
        }
    }

    /** 流光渐变底 + 玻璃光斑；明暗两套色板与 App 主题背景（bg_ios27_background）一致 */
    private fun buildLiquidLayers(): List<LiquidLayer> {
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val w = width.toFloat()
        val h = height.toFloat()
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(
                    if (night) 0xFF0B0709.toInt() else 0xFFFFFFFF.toInt(),
                    if (night) 0xFF150A0E.toInt() else 0xFFEFF8F3.toInt(),
                    if (night) 0xFF1F0D11.toInt() else 0xFFE2F2E8.toInt()
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        fun blob(cx: Float, cy: Float, radius: Float, color: Int): LiquidLayer {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(cx, cy, radius, color, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            }
            return LiquidLayer(paint, RectF(cx - radius, cy - radius, cx + radius, cy + radius), true)
        }
        val radius = max(w, h) * 0.55f
        return listOf(
            LiquidLayer(basePaint, RectF(0f, 0f, w, h), false),
            blob(w * 1.05f, -h * 0.15f, radius, if (night) 0x66FF4F8B.toInt() else 0x804FE0A8.toInt()),
            blob(-w * 0.05f, h * 1.1f, radius, if (night) 0x4DFFC24B.toInt() else 0x6686E04F.toInt()),
            blob(w * 0.8f, h * 0.75f, radius * 0.6f, if (night) 0x2EFFFFFF.toInt() else 0x40FFFFFF.toInt())
        )
    }

    /** 文字中心基线 Y（View 竖直居中） */
    private fun centerBaselineY() = height / 2f + textHeight / 2f - textPaint.fontMetrics.descent

    /** 文字内容区宽度：左右各内缩 [contentInsetHorizontal] */
    private fun contentAreaWidth() = (width - 2 * contentInsetHorizontal).coerceAtLeast(0)

    /**
     * 横向滚动时的文字左边界 X（坐标系为控件全宽，滚动范围限于左右内缩的内容区）。
     * offsetPx == 0 时文字精确居中于内容区（初始位置），随后按方向连续滚动并无缝循环：
     * - LEFT：居中 -> 向左移出内容区 -> 从内容区右侧重新进入；
     * - RIGHT：居中 -> 向右移出内容区 -> 从内容区左侧重新进入；
     * - BOUNCE：以内容区居中为起点，在左右各半个溢出距离之间往返。
     */
    private fun horizontalX(tw: Float): Float {
        val inset = contentInsetHorizontal.toFloat()
        val cw = contentAreaWidth().toFloat()
        val period = tw + cw
        return when (config.direction) {
            ScrollDirection.RIGHT -> {
                if (period <= 0f) inset + (cw - tw) / 2f
                else inset + floorMod(offsetPx - (cw + tw) / 2f, period) - tw
            }
            ScrollDirection.BOUNCE -> inset + (cw - tw) / 2f + offsetPx * bounceSign
            else -> {
                if (period <= 0f) inset + (cw - tw) / 2f
                else inset + cw - ((offsetPx + (cw + tw) / 2f) % period)
            }
        }
    }

    /**
     * 竖屏滚动时旋转坐标系内的文字左边界 X（局部 X 映射到屏幕 Y，自上而下）。
     * offsetPx == 0 时文字居中于控件，随后沿屏幕滚动并无缝循环。
     */
    private fun verticalX(tw: Float): Float {
        val period = tw + height
        return if (period <= 0f) (width - tw) / 2f
        else (width + height) / 2f - ((offsetPx + (height + tw) / 2f) % period)
    }

    private fun floorMod(a: Float, m: Float): Float {
        val r = a % m
        return if (r < 0f) r + m else r
    }

    private fun drawStyledText(canvas: Canvas) {
        val text = displayText
        // 内容区（左右内缩）只约束滚动循环范围；超大字形、霓虹光晕等超出边界部分自然绘制，不做裁剪
        if (config.direction == ScrollDirection.VERTICAL) {
            // 顺时针旋转 90°：局部 +X 映射到屏幕 +Y（自上而下），局部 +Y 映射到屏幕 -X
            // 旋转后可见局部 X 范围 [(w-h)/2, (w+h)/2]，局部 Y 中心为 height/2
            canvas.save()
            canvas.rotate(90f, width / 2f, height / 2f)
            val rx = verticalX(textWidth)
            val ry = height / 2f + textHeight / 2f - textPaint.fontMetrics.descent
            drawTextAt(canvas, text, rx, ry)
            canvas.restore()
        } else {
            drawTextAt(canvas, text, horizontalX(textWidth), centerBaselineY())
        }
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

    // ---------------- 工具 ----------------

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

    private fun contrastOf(color: Int): Int {
        val luminance = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)
        return if (luminance > 140) Color.argb(255, 20, 20, 20) else Color.WHITE
    }
}