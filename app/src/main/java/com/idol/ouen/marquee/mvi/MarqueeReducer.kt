package com.idol.ouen.marquee.mvi

import com.idol.ouen.marquee.appwidget.WidgetShape
import com.idol.ouen.marquee.data.MarqueeSlot
import com.idol.ouen.marquee.data.SlotConfig

/**
 * 纯函数 Reducer：(State, Intent) -> State，不持有任何 Android 引用。
 */
object MarqueeReducer {

    const val MIN_SPEED = 0.3f
    const val MAX_SPEED = 8f
    const val MIN_TEXT_SP = 12f
    const val MAX_TEXT_SP = 480f
    const val MIN_FPS = 15
    const val MAX_FPS = 30
    const val FPS_STEP = 5
    const val MIN_STROBE_SPEED = 0
    const val MAX_STROBE_SPEED = 10

    fun reduce(state: MarqueeState, intent: MarqueeIntent): MarqueeState = when (intent) {
        is MarqueeIntent.PageSelected -> state.copy(page = intent.page)

        is MarqueeIntent.SettingsTabSelected ->
            if (intent.tab in MarqueeSlot.settingsSlots) state.copy(settingsTab = intent.tab) else state

        is MarqueeIntent.TextChanged ->
            update(state, intent.slot) { it.copy(text = intent.text) }

        is MarqueeIntent.TextSizeChanged ->
            update(state, intent.slot) {
                it.copy(textSizeSp = intent.sizeSp.coerceIn(MIN_TEXT_SP, MAX_TEXT_SP))
            }

        is MarqueeIntent.ColorSelected ->
            update(state, intent.slot) { it.copy(textColor = intent.color) }

        is MarqueeIntent.StyleToggled ->
            update(state, intent.slot) { cfg ->
                val styles = cfg.styles.toMutableSet()
                if (!styles.add(intent.style)) styles.remove(intent.style)
                cfg.copy(styles = styles)
            }

        is MarqueeIntent.FontSelected ->
            update(state, intent.slot) { it.copy(font = intent.font) }

        is MarqueeIntent.DirectionChanged ->
            update(state, intent.slot) { it.copy(direction = intent.direction) }

        is MarqueeIntent.SpeedChanged ->
            update(state, intent.slot) {
                it.copy(speed = intent.speed.coerceIn(MIN_SPEED, MAX_SPEED))
            }

        is MarqueeIntent.PlayToggled ->
            update(state, intent.slot) { it.copy(playing = !it.playing) }

        is MarqueeIntent.FpsChanged ->
            update(state, intent.slot) {
                it.copy(frameRate = SlotConfig.normalizeFrameRate(intent.fps))
            }

        is MarqueeIntent.WidgetShapeSelected -> {
            val key = WidgetShape.fromKey(intent.shapeKey).key
            if (state.selectedWidgetId == null) {
                // 模板模式：尺寸即当前（模板）组件的尺寸
                state.copy(
                    configs = state.configs + (
                        MarqueeSlot.WIDGET to state.config(MarqueeSlot.WIDGET).copy(widgetShapeKey = key)
                    ),
                    widgetAddShapeKey = key
                )
            } else {
                // 实例模式：只改变“添加到桌面”所选尺寸，不修改已存在的实例配置
                state.copy(widgetAddShapeKey = key)
            }
        }

        is MarqueeIntent.WidgetBgColorChanged ->
            update(state, MarqueeSlot.WIDGET) { it.copy(widgetBgColor = intent.color) }

        // 实例切换需要读写存储，由 ViewModel 处理
        is MarqueeIntent.WidgetSelected -> state

        MarqueeIntent.ClearBackground ->
            update(state, MarqueeSlot.PREVIEW) {
                it.copy(
                    backgroundUri = null,
                    bgType = if (it.bgType == SlotConfig.BG_IMAGE) SlotConfig.BG_SOLID else it.bgType
                )
            }

        is MarqueeIntent.PreviewBgTypeChanged ->
            update(state, MarqueeSlot.PREVIEW) { it.copy(bgType = intent.type) }

        is MarqueeIntent.PreviewBgSolidColorChanged ->
            update(state, MarqueeSlot.PREVIEW) { it.copy(bgSolidColor = intent.color) }

        is MarqueeIntent.PreviewGradientStartChanged ->
            update(state, MarqueeSlot.PREVIEW) { it.copy(bgGradientStart = intent.color) }

        is MarqueeIntent.PreviewGradientEndChanged ->
            update(state, MarqueeSlot.PREVIEW) { it.copy(bgGradientEnd = intent.color) }

        is MarqueeIntent.PreviewGradientAngleChanged ->
            update(state, MarqueeSlot.PREVIEW) { it.copy(bgGradientAngle = intent.angle) }

        is MarqueeIntent.BorderLightEnabledChanged ->
            update(state, intent.slot) { it.copy(borderLightEnabled = intent.enabled) }

        is MarqueeIntent.BorderLightColorChanged ->
            update(state, intent.slot) { it.copy(borderLightColor = intent.color) }

        is MarqueeIntent.BorderLightStyleChanged ->
            update(state, intent.slot) {
                it.copy(
                    borderLightStyle = if (intent.style == SlotConfig.LIGHT_STYLE_LED) {
                        SlotConfig.LIGHT_STYLE_LED
                    } else {
                        SlotConfig.LIGHT_STYLE_STROBE
                    }
                )
            }

        is MarqueeIntent.BorderLightConfigReplaced ->
            update(state, intent.slot) { intent.config }

        MarqueeIntent.EnterFullscreen -> state.copy(
            fullscreen = true,
            configs = state.configs + (
                MarqueeSlot.PREVIEW to state.config(MarqueeSlot.PREVIEW).copy(playing = true)
            )
        )

        MarqueeIntent.ExitFullscreen -> state.copy(fullscreen = false)

        MarqueeIntent.PreviewLockToggled -> state.copy(previewLocked = !state.previewLocked)

        is MarqueeIntent.IslandEnabledChanged ->
            update(state, MarqueeSlot.ISLAND) { it.copy(islandEnabled = intent.enabled) }

        is MarqueeIntent.IslandLockedChanged ->
            update(state, MarqueeSlot.ISLAND) { it.copy(islandLocked = intent.locked) }

        is MarqueeIntent.IslandBgColorChanged ->
            update(state, MarqueeSlot.ISLAND) { it.copy(islandBgColor = intent.color) }

        is MarqueeIntent.IslandBgAlphaChanged ->
            update(state, MarqueeSlot.ISLAND) { cfg ->
                val alpha = intent.alpha.coerceIn(0, 255)
                cfg.copy(islandBgColor = (alpha shl 24) or (cfg.islandBgColor and 0x00FFFFFF))
            }

        // 异步意图在 ViewModel 中处理，Reducer 原样返回
        is MarqueeIntent.BackgroundPicked -> state
        MarqueeIntent.IslandRefreshRequested -> state
    }

    private inline fun update(
        state: MarqueeState,
        slot: MarqueeSlot,
        transform: (SlotConfig) -> SlotConfig
    ): MarqueeState {
        val updated = transform(state.config(slot))
        return state.copy(configs = state.configs + (slot to updated))
    }
}
