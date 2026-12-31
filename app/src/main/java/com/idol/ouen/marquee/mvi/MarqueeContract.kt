package com.idol.ouen.marquee.mvi

import android.graphics.Bitmap
import android.net.Uri
import com.idol.ouen.marquee.data.MarqueeSlot
import com.idol.ouen.marquee.data.SlotConfig
import com.idol.ouen.widget.MarqueeFont
import com.idol.ouen.widget.ScrollDirection
import com.idol.ouen.widget.TextStyle

/** App 一级页签：预览页 / 设置页 */
enum class MainPage { PREVIEW, SETTINGS }

/** 桌面上已添加的小组件实例（appWidgetId 为唯一标识） */
data class WidgetInstance(val widgetId: Int, val shapeKey: String)

/**
 * 跑马灯整体状态：
 * - 预览 / 灵动岛各自一份配置；
 * - 桌面组件在选中某个实例时，configs[WIDGET] 为该实例的独立配置；无实例时为默认模板配置；
 * - widgetAddShapeKey 为“添加到桌面”所选尺寸（与实例配置互不影响）。
 */
data class MarqueeState(
    val configs: Map<MarqueeSlot, SlotConfig> = SlotConfig.defaultsMap(),
    val page: MainPage = MainPage.PREVIEW,
    val settingsTab: MarqueeSlot = MarqueeSlot.WIDGET,
    val fullscreen: Boolean = false,
    val previewLocked: Boolean = false,
    val previewBackground: Bitmap? = null,
    val selectedWidgetId: Int? = null,
    val widgetInstances: List<WidgetInstance> = emptyList(),
    val widgetAddShapeKey: String = "4x2"
) {
    fun config(slot: MarqueeSlot): SlotConfig = configs[slot] ?: SlotConfig.defaults(slot)
}

/** 用户意图（View -> ViewModel 的唯一入口），配置类意图均携带槽位 */
sealed class MarqueeIntent {
    data class PageSelected(val page: MainPage) : MarqueeIntent()
    data class SettingsTabSelected(val tab: MarqueeSlot) : MarqueeIntent()

    data class TextChanged(val slot: MarqueeSlot, val text: String) : MarqueeIntent()
    data class TextSizeChanged(val slot: MarqueeSlot, val sizeSp: Float) : MarqueeIntent()
    data class ColorSelected(val slot: MarqueeSlot, val color: Int) : MarqueeIntent()
    data class StyleToggled(val slot: MarqueeSlot, val style: TextStyle) : MarqueeIntent()
    data class FontSelected(val slot: MarqueeSlot, val font: MarqueeFont) : MarqueeIntent()
    data class DirectionChanged(val slot: MarqueeSlot, val direction: ScrollDirection) : MarqueeIntent()
    data class SpeedChanged(val slot: MarqueeSlot, val speed: Float) : MarqueeIntent()
    data class PlayToggled(val slot: MarqueeSlot) : MarqueeIntent()
    data class FpsChanged(val slot: MarqueeSlot, val fps: Int) : MarqueeIntent()
    data class WidgetShapeSelected(val shapeKey: String) : MarqueeIntent()
    data class WidgetBgColorChanged(val color: Int) : MarqueeIntent()
    /** 设置页切换当前编辑的小组件实例（null 表示回退到默认模板） */
    data class WidgetSelected(val widgetId: Int?) : MarqueeIntent()

    data class BackgroundPicked(val uri: Uri) : MarqueeIntent()
    object ClearBackground : MarqueeIntent()
    data class PreviewBgTypeChanged(val type: String) : MarqueeIntent()
    data class PreviewBgSolidColorChanged(val color: Int) : MarqueeIntent()
    data class PreviewGradientStartChanged(val color: Int) : MarqueeIntent()
    data class PreviewGradientEndChanged(val color: Int) : MarqueeIntent()
    data class PreviewGradientAngleChanged(val angle: Int) : MarqueeIntent()

    data class BorderLightEnabledChanged(val slot: MarqueeSlot, val enabled: Boolean) : MarqueeIntent()
    data class BorderLightColorChanged(val slot: MarqueeSlot, val color: Int) : MarqueeIntent()
    /** 边框灯带样式切换（预览与全屏共用） */
    data class BorderLightStyleChanged(val slot: MarqueeSlot, val style: String) : MarqueeIntent()
    /**
     * 灯带配置整体替换：全屏"边框灯带"弹窗实时编辑时逐次提交草稿，
     * 取消时回放打开弹窗前的快照（还原即整体替换为旧值）。
     */
    data class BorderLightConfigReplaced(val slot: MarqueeSlot, val config: SlotConfig) : MarqueeIntent()

    object EnterFullscreen : MarqueeIntent()
    object ExitFullscreen : MarqueeIntent()
    object PreviewLockToggled : MarqueeIntent()

    data class IslandEnabledChanged(val enabled: Boolean) : MarqueeIntent()
    data class IslandLockedChanged(val locked: Boolean) : MarqueeIntent()
    data class IslandBgColorChanged(val color: Int) : MarqueeIntent()
    data class IslandBgAlphaChanged(val alpha: Int) : MarqueeIntent()
    /** 点击灵动岛配置页悬浮按钮：立即按最新配置刷新灵动岛组件 */
    object IslandRefreshRequested : MarqueeIntent()
}

/** 一次性副作用（ViewModel -> View） */
sealed class MarqueeEffect {
    data class ShowMessage(val message: String) : MarqueeEffect()
}
