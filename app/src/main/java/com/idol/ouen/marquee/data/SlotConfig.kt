package com.idol.ouen.marquee.data

import android.graphics.Color
import com.idol.ouen.widget.MarqueeConfig
import com.idol.ouen.widget.MarqueeFont
import com.idol.ouen.widget.ScrollDirection
import com.idol.ouen.widget.TextStyle
import org.json.JSONArray
import org.json.JSONObject

/**
 * 单个跑马灯槽位的持久化配置（不可变值对象）。
 * 三个槽位共用这一结构，按 [MarqueeSlot] 分别存储；与平台相关的字段互不影响。
 */
data class SlotConfig(
    val text: String,
    val textSizeSp: Float = 48f,
    val textColor: Int = Color.WHITE,
    val styles: Set<TextStyle> = setOf(TextStyle.NEON),
    val font: MarqueeFont = MarqueeFont.DEFAULT,
    val direction: ScrollDirection = ScrollDirection.LEFT,
    val speed: Float = 1f,
    val playing: Boolean = false,
    val backgroundUri: String? = null,
    /** 预览页背景类型：image 图片 / solid 纯色 / gradient 渐变 / liquid 液态玻璃 */
    val bgType: String = BG_SOLID,
    /** 纯色背景颜色 */
    val bgSolidColor: Int = Color.BLACK,
    /** 渐变背景起始颜色 */
    val bgGradientStart: Int = 0xFF0A84FF.toInt(),
    /** 渐变背景结束颜色 */
    val bgGradientEnd: Int = 0xFFAF52DE.toInt(),
    /** 渐变方向角度：0 横向 / 90 纵向 / 135 对角线 */
    val bgGradientAngle: Int = 135,
    /** 桌面组件帧率：15~30，步进 5 */
    val frameRate: Int = 20,
    /** 桌面组件背景颜色（含 alpha，可设为全透明） */
    val widgetBgColor: Int = 0xFF0B0B10.toInt(),
    /** 桌面组件设置页当前预览/待添加的小组件尺寸，如 "4x2" */
    val widgetShapeKey: String = "4x2",
    /** 灵动岛开关 */
    val islandEnabled: Boolean = false,
    /** 灵动岛锁定：锁定后点击穿透、位置固定 */
    val islandLocked: Boolean = false,
    /** 灵动岛背景色（含 alpha，可设为透明） */
    val islandBgColor: Int = 0xCC000000.toInt(),
    /** 灵动岛相对垂直居中位置的偏移量（px），默认 0 即垂直居中 */
    val islandOffsetY: Int = 0
) {

    fun toMarqueeConfig(transparentBackground: Boolean = false): MarqueeConfig {
        val gradient = !transparentBackground && bgType == BG_GRADIENT
        val liquid = !transparentBackground && bgType == BG_LIQUID_GLASS
        val bgColor = when {
            transparentBackground -> Color.TRANSPARENT
            bgType == BG_SOLID -> bgSolidColor
            else -> Color.BLACK
        }
        return MarqueeConfig(
            text = text,
            textSizeSp = textSizeSp,
            textColor = textColor,
            styles = styles,
            font = font,
            direction = direction,
            speed = speed,
            playing = playing,
            background = null,
            backgroundColor = bgColor,
            backgroundGradientStart = if (gradient) bgGradientStart else null,
            backgroundGradientEnd = if (gradient) bgGradientEnd else null,
            backgroundGradientAngle = bgGradientAngle,
            backgroundLiquidGlass = liquid
        )
    }

    fun toJson(): String = JSONObject().apply {
        put("text", text)
        put("textSizeSp", textSizeSp.toDouble())
        put("textColor", textColor)
        put("styles", JSONArray(styles.map { it.name }))
        put("font", font.name)
        put("direction", direction.name)
        put("speed", speed.toDouble())
        put("playing", playing)
        put("backgroundUri", backgroundUri ?: "")
        put("bgType", bgType)
        put("bgSolidColor", bgSolidColor)
        put("bgGradientStart", bgGradientStart)
        put("bgGradientEnd", bgGradientEnd)
        put("bgGradientAngle", bgGradientAngle)
        put("frameRate", frameRate)
        put("widgetBgColor", widgetBgColor)
        put("widgetShapeKey", widgetShapeKey)
        put("islandEnabled", islandEnabled)
        put("islandLocked", islandLocked)
        put("islandBgColor", islandBgColor)
        put("islandOffsetY", islandOffsetY)
    }.toString()

    companion object {

        fun defaults(slot: MarqueeSlot): SlotConfig = when (slot) {
            MarqueeSlot.PREVIEW -> SlotConfig(
                text = "欢迎使用跑马灯，今天也要加油鸭！",
                playing = false
            )
            MarqueeSlot.WIDGET -> SlotConfig(
                text = "欢迎使用跑马灯，今天也要加油鸭！",
                playing = true,
                frameRate = 20,
                widgetShapeKey = "4x2"
            )
            MarqueeSlot.ISLAND -> SlotConfig(
                text = "灵动岛跑马灯",
                textSizeSp = 24f,
                playing = true,
                islandEnabled = false,
                islandLocked = false,
                islandBgColor = 0xCC000000.toInt()
            )
        }

        fun defaultsMap(): Map<MarqueeSlot, SlotConfig> =
            MarqueeSlot.entries.associateWith { defaults(it) }

        fun fromJson(json: String?, slot: MarqueeSlot): SlotConfig {
            val def = defaults(slot)
            if (json.isNullOrBlank()) return def
            return runCatching {
                val o = JSONObject(json)
                val styles = mutableSetOf<TextStyle>()
                o.optJSONArray("styles")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val name = arr.optString(i)
                        TextStyle.entries.firstOrNull { it.name == name }?.let { styles += it }
                    }
                }
                SlotConfig(
                    text = o.optString("text", def.text),
                    textSizeSp = o.optDouble("textSizeSp", def.textSizeSp.toDouble()).toFloat(),
                    textColor = o.optInt("textColor", def.textColor),
                    styles = styles,
                    font = MarqueeFont.entries.firstOrNull { it.name == o.optString("font") } ?: def.font,
                    direction = ScrollDirection.entries.firstOrNull { it.name == o.optString("direction") } ?: def.direction,
                    speed = o.optDouble("speed", def.speed.toDouble()).toFloat(),
                    playing = o.optBoolean("playing", def.playing),
                    backgroundUri = o.optString("backgroundUri", "").takeIf { it.isNotEmpty() },
                    bgType = o.optString("bgType").takeIf { it.isNotEmpty() } ?: run {
                        val uri = o.optString("backgroundUri", "")
                        if (uri.isNotEmpty()) BG_IMAGE else def.bgType
                    },
                    bgSolidColor = o.optInt("bgSolidColor", def.bgSolidColor),
                    bgGradientStart = o.optInt("bgGradientStart", def.bgGradientStart),
                    bgGradientEnd = o.optInt("bgGradientEnd", def.bgGradientEnd),
                    bgGradientAngle = o.optInt("bgGradientAngle", def.bgGradientAngle),
                    frameRate = normalizeFrameRate(o.optInt("frameRate", def.frameRate)),
                    widgetBgColor = o.optInt("widgetBgColor", def.widgetBgColor),
                    widgetShapeKey = o.optString("widgetShapeKey", def.widgetShapeKey),
                    islandEnabled = o.optBoolean("islandEnabled", def.islandEnabled),
                    islandLocked = o.optBoolean("islandLocked", def.islandLocked),
                    islandBgColor = o.optInt("islandBgColor", def.islandBgColor),
                    islandOffsetY = o.optInt("islandOffsetY", def.islandOffsetY)
                )
            }.getOrDefault(def)
        }

        fun normalizeFrameRate(fps: Int): Int =
            (Math.round(fps / 5f).coerceIn(3, 6) * 5).coerceIn(15, 30)

        const val BG_IMAGE = "image"
        const val BG_SOLID = "solid"
        const val BG_GRADIENT = "gradient"
        const val BG_LIQUID_GLASS = "liquid"
    }
}
