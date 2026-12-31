package com.idol.ouen.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.max
import kotlin.math.min

/**
 * 边框灯带样式：
 * - STROBE：整体正弦脉动频闪；
 * - LED：沿边框分段发光的 LED 灯条，光点沿边框流动（流动速度由频闪速度档位控制）。
 */
enum class BorderLightStyle(val key: String) {
    STROBE("strobe"),
    LED("led");

    companion object {
        fun fromKey(key: String?): BorderLightStyle =
            entries.firstOrNull { it.key == key } ?: STROBE
    }
}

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
    val backgroundLiquidGlass: Boolean = false,
    /** 边框灯带颜色（含 alpha）：null = 关闭；绘制在背景之上、文字之下，随视图边界自适应（全屏时自动扩展至全屏） */
    val borderLightColor: Int? = null,
    /** 边框灯带频闪速度档位 0~10：0 = 常亮不频闪；LED 样式下为灯点流动速度（0 = 静止） */
    val borderLightStrobeSpeed: Int = 3,
    /** 边框灯带样式：频闪脉动 / LED 灯条流动 */
    val borderLightStyle: BorderLightStyle = BorderLightStyle.STROBE,
    /** LED 灯珠间距档位 1~10：数值越大灯珠间隔越大、灯珠越稀疏 */
    val borderLightSpacing: Int = 4,
    /** LED 灯珠流动方向：false 正向（顺时针）/ true 反向（逆时针） */
    val borderLightFlowReversed: Boolean = false,
    /** 边框灯带宽度（px）：<= 0 时使用默认宽度 4dp；仅全屏场景由业务传入自定义值 */
    val borderLightWidthPx: Float = 0f,
    /** 边框灯带圆角半径（px）：与所在容器圆角一致（如预览卡片 28dp）；全屏铺满时默认 0（直角） */
    val borderLightCornerRadiusPx: Float = 0f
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
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val bgMatrix = Matrix()

    private var textWidth = 0f
    private var textHeight = 0f
    /** 实际绘制文本：小篆会把缺字映射为繁体篆形，其余字体与 config.text 一致 */
    private var displayText = ""
    private var offsetPx = 0f
    private var bounceSign = 1f
    private var lastFrameTime = 0L
    /** 灯带动画是否需要持续重绘（drawBorderLight 每帧更新，onDraw 统一调度） */
    private var borderLightAnimating = false
    /** 滚动边界内缩（px）：横排方向约束上下、竖屏方向约束左右，文字超界时自适应缩小；超出部分不裁剪 */
    private var contentInset = 0

    /** 液态玻璃背景图层缓存（尺寸或深浅色变化时重建） */
    private var liquidLayers: List<LiquidLayer>? = null

    private val baseSpeedDp = 120f // 1x 时每秒滚动的 dp 数

    companion object {
        /** 动画重绘帧率上限：30fps 在视觉平滑与耗电间取得平衡（原 vsync 全帧率约 60~120fps） */
        const val ANIM_TARGET_FPS = 30

        /** 边框灯带绘制内缩（dp）：与 [drawBorderLight] 的绘制偏移一致 */
        const val BORDER_LIGHT_INSET_DP = 3
    }

    init {
        if (attrs != null) {
            val a = context.obtainStyledAttributes(attrs, R.styleable.MarqueeView, defStyleAttr, 0)
            val styleMask = a.getInt(R.styleable.MarqueeView_marqueeTextStyle, 0)
            val styles = TextStyle.entries.filter { styleMask and (1 shl it.ordinal) != 0 }.toSet()
            val density = resources.displayMetrics.scaledDensity
            contentInset = a.getDimensionPixelSize(
                R.styleable.MarqueeView_marqueeContentInset, 0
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
            // 文字大小受边界约束（横排上下/竖屏左右），方向切换需重算
            rebuildPaint()
        }
        if (old.borderLightColor != newConfig.borderLightColor ||
            old.borderLightWidthPx != newConfig.borderLightWidthPx
        ) {
            // 灯带宽度决定文字上下边距（横排）/左右边距（竖排），变化需重算文字约束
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
        if (w != oldw || h != oldh) rebuildPaint()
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
     * 文字大小受边界约束：内缩 > 0 时，文字沿与滚动方向垂直的方向占位
     * （横排占上下高度、竖屏占左右宽度），超出内容区时按比例缩小字号以保留边界；
     * 霓虹光晕等超出部分自然绘制、不裁剪。
     */
    private fun cappedTextSizePx(rawPx: Float, typeface: android.graphics.Typeface): Float {
        if (contentInset <= 0) return rawPx
        val band = crossContentSize().toFloat()
        if (band <= 0f || rawPx <= 0f) return rawPx
        val probe = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = rawPx
        }
        val glyphHeight = -probe.fontMetrics.ascent
        if (glyphHeight <= band) return rawPx
        return rawPx * band / glyphHeight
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
        val frameStart = SystemClock.uptimeMillis()
        drawBackground(canvas)
        drawBorderLight(canvas)
        var animating = borderLightAnimating
        if (config.text.isNotEmpty()) {
            // 帧推进（预览模式静止）
            if (!isInEditMode && config.playing && width > 0 && height > 0) {
                val now = SystemClock.uptimeMillis()
                if (lastFrameTime != 0L) {
                    val dt = min(50L, now - lastFrameTime) / 1000f
                    advance(dt)
                }
                lastFrameTime = now
                animating = true
            }
            drawStyledText(canvas)
        }
        // 帧率与耗电优化：文字滚动与灯带动画共用一个 30fps 上限的重绘循环，
        // 暂停/关闭时零重绘；按帧内耗时补偿延迟，避免额外空帧
        if (animating && !isInEditMode) {
            val interval = 1000L / ANIM_TARGET_FPS
            postInvalidateDelayed((interval - (SystemClock.uptimeMillis() - frameStart)).coerceAtLeast(1L))
        }
    }

    // ---------------- 边框灯带 ----------------

    /**
     * 边框灯带：沿视图边界绘制主灯带 + 柔光晕；随视图边界自适应，
     * 预览时贴合卡片圆角与固定宽度，全屏播放时视图铺满全屏、
     * 灯带自动扩展至全屏并使用全屏专属的宽度与圆角配置。
     * - STROBE：整体按正弦脉动频闪（速度 0 常亮）；
     * - LED：分段灯珠沿边框流动（速度 0 静止），速度档位复用频闪速度。
     * 动态效果严格跟随 [MarqueeConfig.playing]：播放中与文字帧循环同帧驱动
     * （同一配置同帧生效，播放/停止不可能出现灯带与文字不同步）；
     * 暂停时灯带静止常亮、停止持续重绘。
     * 重绘调度统一由 [onDraw] 按 [ANIM_TARGET_FPS] 节流，此处只更新 [borderLightAnimating] 标志。
     */
    private fun drawBorderLight(canvas: Canvas) {
        borderLightAnimating = false
        val color = config.borderLightColor ?: return
        val density = resources.displayMetrics.density
        val stroke = borderLightStrokePx()
        val speed = config.borderLightStrobeSpeed
        val now = SystemClock.uptimeMillis()
        var alpha = 255
        var dashPhase = 0f
        // 动画推进条件与文字帧循环一致（playing），保证灯带与跑马灯同步启停
        val animate = speed > 0 && config.playing && !isInEditMode
        if (animate) {
            when (config.borderLightStyle) {
                BorderLightStyle.STROBE -> {
                    val period = 1200f / speed.coerceIn(1, 10)
                    val phase = (now % period.toLong()) / period
                    val pulse = 0.5f - 0.5f * kotlin.math.cos(2.0 * Math.PI * phase)
                    alpha = (90 + 165 * pulse).toInt().coerceIn(0, 255)
                }
                BorderLightStyle.LED -> {
                    // 灯珠沿边框流动：相位随时间推进，按灯珠周期取模防止浮点溢出；
                    // 间距档位决定灯珠周期（越大越稀疏），方向由 DashPathEffect 相位符号决定
                    val spacing = config.borderLightSpacing.coerceIn(1, 10)
                    val periodPx = stroke * (0.3f + spacing * 0.4f)
                    dashPhase = (now * speed.coerceIn(1, 10) % (periodPx.toLong() * 100)) * 0.01f % periodPx
                }
            }
        }
        val inset = BORDER_LIGHT_INSET_DP * density
        val radius = config.borderLightCornerRadiusPx.coerceAtLeast(0f)
        val rect = RectF(inset, inset, width - inset, height - inset)
        val path = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        val dash = if (config.borderLightStyle == BorderLightStyle.LED && speed > 0) {
            val spacing = config.borderLightSpacing.coerceIn(1, 10)
            val periodPx = stroke * (0.3f + spacing * 0.4f)
            // 正向（顺时针）：相位沿路径递减推进；反向：相位递增推进
            val phaseParam = if (config.borderLightFlowReversed) dashPhase else -dashPhase
            DashPathEffect(floatArrayOf(periodPx * 0.55f, periodPx * 0.45f), phaseParam)
        } else {
            null
        }
        borderPaint.pathEffect = dash
        borderPaint.strokeCap = Paint.Cap.ROUND
        glowPaint.pathEffect = dash
        glowPaint.strokeCap = Paint.Cap.ROUND
        // 外圈柔光：宽度随灯带线性增长、模糊半径设上限，
        // 避免极端灯带宽度（如 48dp）时柔光漫射全屏
        glowPaint.color = withAlpha(color, (alpha * 0.55f).toInt().coerceIn(0, 255))
        glowPaint.strokeWidth = stroke + 6f * density
        glowPaint.maskFilter = BlurMaskFilter(min(stroke * 1.2f, 6f * density), BlurMaskFilter.Blur.NORMAL)
        canvas.drawPath(path, glowPaint)
        // 主灯带
        borderPaint.color = withAlpha(color, alpha)
        borderPaint.strokeWidth = stroke
        canvas.drawPath(path, borderPaint)
        // 频闪 / 灯珠流动需要持续重绘：仅在播放中与文字帧循环同步运行，
        // 暂停时灯带静止常亮、停止重绘（与跑马灯同帧启停）；调度由 onDraw 统一节流
        borderLightAnimating = animate
    }

    private fun advance(dt: Float) {
        val v = baseSpeedDp * resources.displayMetrics.density * config.speed * dt
        val contentWidth = textWidth
        when (config.direction) {
            ScrollDirection.LEFT, ScrollDirection.RIGHT -> {
                // 横向滚动沿全宽无缝循环；上下边界仅约束文字自适应大小
                val period = contentWidth + width
                if (period > 0) offsetPx = (offsetPx + v) % period
            }
            ScrollDirection.BOUNCE -> {
                // 以居中位置为起点，在左右各半个溢出距离之间往返
                val halfRange = max(0f, contentWidth - width) / 2f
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
                // 竖向滚动沿全高无缝循环；左右边界仅约束文字自适应大小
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

    /** 流光渐变底 + 玻璃光斑；色板为资源定义（values / values-night 自动跟随深浅色），与 App 主题背景（bg_ios27_background）一致 */
    private fun buildLiquidLayers(): List<LiquidLayer> {
        val w = width.toFloat()
        val h = height.toFloat()
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(
                    context.getColor(R.color.liquid_bg_start),
                    context.getColor(R.color.liquid_bg_center),
                    context.getColor(R.color.liquid_bg_end)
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
            blob(w * 1.05f, -h * 0.15f, radius, context.getColor(R.color.liquid_blob_a)),
            blob(-w * 0.05f, h * 1.1f, radius, context.getColor(R.color.liquid_blob_b)),
            blob(w * 0.8f, h * 0.75f, radius * 0.6f, context.getColor(R.color.liquid_sheen))
        )
    }

    /** 文字中心基线 Y（View 竖直居中；上下内缩相等时内容区中心与控件中心一致） */
    private fun centerBaselineY() = height / 2f + textHeight / 2f - textPaint.fontMetrics.descent

    /**
     * 文字边界净空（px）：
     * - 已配置边框灯带时，净空精确等于灯带宽度（全屏模式跑马灯上下边距与灯带宽度精确匹配；
     *   横排对应上下边距，竖排对应左右边距）。灯带描边以绘制偏移为中心、外半幅被屏幕边缘
     *   裁剪，内缘 = 偏移 + 宽度/2 < 灯带宽度，故文字不会压到灯带；
     * - 未配置灯带时沿用 XML 配置的 [contentInset]。
     */
    private fun effectiveInsetPx(): Int {
        if (config.borderLightColor == null) return contentInset
        return borderLightStrokePx().toInt().coerceAtLeast(0)
    }

    /** 灯带宽度（px）：与绘制主灯带的 [drawBorderLight] 使用同一取值逻辑 */
    private fun borderLightStrokePx(): Float =
        if (config.borderLightWidthPx > 0f) config.borderLightWidthPx
        else 4f * resources.displayMetrics.density

    /** 文字内容区宽度：左右各内缩 [effectiveInsetPx] */
    private fun contentAreaWidth() = (width - 2 * effectiveInsetPx()).coerceAtLeast(0)

    /** 文字内容区高度：上下各内缩 [effectiveInsetPx] */
    private fun contentAreaHeight() = (height - 2 * effectiveInsetPx()).coerceAtLeast(0)

    /** 与滚动方向垂直的内容区尺寸：横排为上下内缩后的高度，竖屏为左右内缩后的宽度 */
    private fun crossContentSize(): Int =
        if (config.direction == ScrollDirection.VERTICAL) contentAreaWidth() else contentAreaHeight()

    /**
     * 横向滚动时的文字左边界 X（沿控件全宽滚动循环）。
     * offsetPx == 0 时文字精确居中于控件（初始位置），随后按方向连续滚动并无缝循环：
     * - LEFT：居中 -> 向左移出 -> 从右侧重新进入；
     * - RIGHT：居中 -> 向右移出 -> 从左侧重新进入；
     * - BOUNCE：以居中为起点，在左右各半个溢出距离之间往返。
     */
    private fun horizontalX(tw: Float): Float {
        val period = tw + width
        return when (config.direction) {
            ScrollDirection.RIGHT -> {
                if (period <= 0f) (width - tw) / 2f
                else floorMod(offsetPx - (width + tw) / 2f, period) - tw
            }
            ScrollDirection.BOUNCE -> (width - tw) / 2f + offsetPx * bounceSign
            else -> {
                if (period <= 0f) (width - tw) / 2f
                else width - ((offsetPx + (width + tw) / 2f) % period)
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
        // 边界内缩仅约束文字自适应大小；超出边界的字形与光晕自然绘制，不做裁剪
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