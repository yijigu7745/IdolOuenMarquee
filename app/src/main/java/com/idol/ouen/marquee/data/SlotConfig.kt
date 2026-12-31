package com.idol.ouen.marquee.data

import android.graphics.Color
import com.idol.ouen.widget.BorderLightStyle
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
    val islandOffsetY: Int = 0,
    /** 边框灯带开关（预览页与全屏播放生效） */
    val borderLightEnabled: Boolean = false,
    /** 边框灯带颜色（含 alpha） */
    val borderLightColor: Int = 0xFF0A84FF.toInt(),
    /** 边框灯带频闪速度档位 0~10：0 = 常亮不频闪；LED 样式下为灯点流动速度 */
    val borderLightStrobeSpeed: Int = 3,
    /** 边框灯带样式：strobe 频闪 / led LED 灯条（预览与全屏共用） */
    val borderLightStyle: String = LIGHT_STYLE_STROBE,
    /** LED 灯珠间距档位 1~10：数值越大灯珠间隔越大、灯珠越稀疏（预览与全屏共用，仅 LED 样式生效） */
    val borderLightSpacing: Int = LIGHT_SPACING_DEFAULT,
    /** LED 灯珠流动方向：false 正向（顺时针）/ true 反向（逆时针） */
    val borderLightFlowReversed: Boolean = false,
    /** 边框灯带宽度（dp）：仅全屏播放生效，预览固定 4dp；范围 1~宽度上限 */
    val fsBorderLightWidthDp: Int = FS_LIGHT_WIDTH_DEFAULT_DP,
    /** 边框灯带宽度上限（dp）：约束全屏宽度滑杆范围；范围 8~48，步进 4 */
    val fsBorderLightWidthMaxDp: Int = FS_LIGHT_WIDTH_LIMIT_DEFAULT_DP,
    /** 边框灯带圆角（dp）：仅全屏播放生效，0 = 直角；范围 0~48，按圆角步进对齐 */
    val fsBorderLightRadiusDp: Int = FS_LIGHT_RADIUS_MIN_DP,
    /** 边框灯带圆角步进（dp）：约束全屏圆角滑杆吸附间隔；范围 1~8 */
    val fsBorderLightRadiusStepDp: Int = FS_LIGHT_RADIUS_STEP_DEFAULT_DP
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
            backgroundLiquidGlass = liquid,
            borderLightColor = if (borderLightEnabled) borderLightColor else null,
            borderLightStrobeSpeed = borderLightStrobeSpeed.coerceIn(0, 10),
            borderLightStyle = BorderLightStyle.fromKey(borderLightStyle),
            borderLightSpacing = borderLightSpacing.coerceIn(LIGHT_SPACING_MIN, LIGHT_SPACING_MAX),
            borderLightFlowReversed = borderLightFlowReversed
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
        put("borderLightEnabled", borderLightEnabled)
        put("borderLightColor", borderLightColor)
        put("borderLightStrobeSpeed", borderLightStrobeSpeed)
        put("borderLightStyle", borderLightStyle)
        put("borderLightSpacing", borderLightSpacing)
        put("borderLightFlowReversed", borderLightFlowReversed)
        put("fsBorderLightWidthDp", fsBorderLightWidthDp)
        put("fsBorderLightWidthMaxDp", fsBorderLightWidthMaxDp)
        put("fsBorderLightRadiusDp", fsBorderLightRadiusDp)
        put("fsBorderLightRadiusStepDp", fsBorderLightRadiusStepDp)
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
                    islandOffsetY = o.optInt("islandOffsetY", def.islandOffsetY),
                    borderLightEnabled = o.optBoolean("borderLightEnabled", def.borderLightEnabled),
                    borderLightColor = o.optInt("borderLightColor", def.borderLightColor),
                    borderLightStrobeSpeed = o.optInt("borderLightStrobeSpeed", def.borderLightStrobeSpeed)
                        .coerceIn(0, 10),
                    borderLightStyle = o.optString("borderLightStyle", def.borderLightStyle),
                    borderLightSpacing = o.optInt("borderLightSpacing", def.borderLightSpacing)
                        .takeIf { o.has("borderLightSpacing") }
                        ?: migrateDensityToSpacing(o.optInt("borderLightDensity", LIGHT_DENSITY_DEFAULT)),
                    borderLightFlowReversed = o.optBoolean("borderLightFlowReversed", def.borderLightFlowReversed),
                    fsBorderLightWidthDp = normalizeFsLightWidth(
                        o.optInt("fsBorderLightWidthDp", def.fsBorderLightWidthDp),
                        o.optInt("fsBorderLightWidthMaxDp", def.fsBorderLightWidthMaxDp)
                    ),
                    fsBorderLightWidthMaxDp = normalizeFsLightWidthMax(
                        o.optInt("fsBorderLightWidthMaxDp", def.fsBorderLightWidthMaxDp)
                    ),
                    fsBorderLightRadiusDp = normalizeFsLightRadius(
                        o.optInt("fsBorderLightRadiusDp", def.fsBorderLightRadiusDp),
                        o.optInt("fsBorderLightRadiusStepDp", def.fsBorderLightRadiusStepDp)
                    ),
                    fsBorderLightRadiusStepDp = o.optInt("fsBorderLightRadiusStepDp", def.fsBorderLightRadiusStepDp)
                        .coerceIn(FS_LIGHT_RADIUS_STEP_MIN, FS_LIGHT_RADIUS_STEP_MAX)
                )
            }.getOrDefault(def)
        }

        fun normalizeFrameRate(fps: Int): Int =
            (Math.round(fps / 5f).coerceIn(3, 6) * 5).coerceIn(15, 30)

        const val BG_IMAGE = "image"
        const val BG_SOLID = "solid"
        const val BG_GRADIENT = "gradient"
        const val BG_LIQUID_GLASS = "liquid"

        /** 边框灯带样式：频闪 */
        const val LIGHT_STYLE_STROBE = "strobe"
        /** 边框灯带样式：LED 灯条 */
        const val LIGHT_STYLE_LED = "led"

        /** LED 灯珠间距范围（档位），间距越大灯珠越稀疏 */
        const val LIGHT_SPACING_MIN = 1
        const val LIGHT_SPACING_MAX = 10
        const val LIGHT_SPACING_DEFAULT = 4
        /** 旧"灯珠密度"档位范围（已由间距取代，仅用于旧存档迁移） */
        const val LIGHT_DENSITY_MIN = 1
        const val LIGHT_DENSITY_MAX = 10
        const val LIGHT_DENSITY_DEFAULT = 4

        /** 全屏边框灯带宽度范围（dp），上限受宽度上限配置约束 */
        const val FS_LIGHT_WIDTH_MIN_DP = 1
        /** 全屏边框灯带宽度默认值（dp） */
        const val FS_LIGHT_WIDTH_DEFAULT_DP = 4
        /** 全屏边框灯带宽度上限配置范围（dp），步进 4 */
        const val FS_LIGHT_WIDTH_LIMIT_MIN_DP = 8
        const val FS_LIGHT_WIDTH_LIMIT_MAX_DP = 48
        const val FS_LIGHT_WIDTH_LIMIT_STEP_DP = 4
        const val FS_LIGHT_WIDTH_LIMIT_DEFAULT_DP = 16
        /** 全屏边框灯带圆角绝对范围（dp） */
        const val FS_LIGHT_RADIUS_MIN_DP = 0
        const val FS_LIGHT_RADIUS_MAX_DP = 48
        /** 全屏边框灯带圆角步进范围（dp） */
        const val FS_LIGHT_RADIUS_STEP_MIN = 1
        const val FS_LIGHT_RADIUS_STEP_MAX = 8
        const val FS_LIGHT_RADIUS_STEP_DEFAULT_DP = 2
        /** 预览边框灯带固定宽度（dp）：宽度配置仅全屏可改，预览不受影响 */
        const val PREVIEW_LIGHT_WIDTH_DP = 4

        fun normalizeFsLightWidth(dp: Int, maxDp: Int = FS_LIGHT_WIDTH_LIMIT_DEFAULT_DP): Int =
            dp.coerceIn(FS_LIGHT_WIDTH_MIN_DP, maxDp.coerceIn(FS_LIGHT_WIDTH_MIN_DP, FS_LIGHT_WIDTH_LIMIT_MAX_DP))

        fun normalizeFsLightWidthMax(dp: Int): Int {
            val clamped = dp.coerceIn(FS_LIGHT_WIDTH_LIMIT_MIN_DP, FS_LIGHT_WIDTH_LIMIT_MAX_DP)
            // 以下限为基准按步进 4 对齐
            return FS_LIGHT_WIDTH_LIMIT_MIN_DP +
                (clamped - FS_LIGHT_WIDTH_LIMIT_MIN_DP) / FS_LIGHT_WIDTH_LIMIT_STEP_DP * FS_LIGHT_WIDTH_LIMIT_STEP_DP
        }

        fun normalizeFsLightRadius(dp: Int, stepDp: Int = FS_LIGHT_RADIUS_STEP_DEFAULT_DP): Int {
            val clamped = dp.coerceIn(FS_LIGHT_RADIUS_MIN_DP, FS_LIGHT_RADIUS_MAX_DP)
            val step = stepDp.coerceIn(FS_LIGHT_RADIUS_STEP_MIN, FS_LIGHT_RADIUS_STEP_MAX)
            // 按步进对齐，避免奇数档位抖动
            return clamped - (clamped % step)
        }

        /** 旧密度档位 → 新间距档位迁移：保持灯珠周期视觉一致（间距 = 密度的反相关映射） */
        fun migrateDensityToSpacing(density: Int): Int {
            val d = density.coerceIn(LIGHT_DENSITY_MIN, LIGHT_DENSITY_MAX)
            val spacing = ((11 - d) * 0.27f - 0.3f) / 0.4f
            return Math.round(spacing).coerceIn(LIGHT_SPACING_MIN, LIGHT_SPACING_MAX)
        }
    }
}
