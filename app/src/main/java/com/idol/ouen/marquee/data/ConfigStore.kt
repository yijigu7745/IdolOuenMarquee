package com.idol.ouen.marquee.data

import android.content.Context
import android.content.SharedPreferences

/**
 * 配置存储：
 * - 预览 / 桌面组件模板 / 灵动岛使用各自独立的 SharedPreferences 文件
 *   （marquee_slot_preview / marquee_slot_widget / marquee_slot_island）；
 * - 每个已添加到桌面的小组件实例按 appWidgetId 使用独立文件
 *   （marquee_widget_<appWidgetId>）存储各自配置，即使尺寸相同也互不影响；
 *   marquee_slot_widget 仅作为新添加小组件的初始模板配置。
 */
class ConfigStore(context: Context) {

    private val appContext = context.applicationContext
    private val uiPrefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_UI_STATE, Context.MODE_PRIVATE)

    private fun slotPrefs(slot: MarqueeSlot): SharedPreferences =
        appContext.getSharedPreferences(PREFS_SLOT_PREFIX + slot.key, Context.MODE_PRIVATE)

    private fun widgetInstancePrefs(widgetId: Int): SharedPreferences =
        appContext.getSharedPreferences(PREFS_WIDGET_PREFIX + widgetId, Context.MODE_PRIVATE)

    fun load(slot: MarqueeSlot): SlotConfig =
        SlotConfig.fromJson(slotPrefs(slot).getString(KEY_CONFIG, null), slot)

    fun save(slot: MarqueeSlot, config: SlotConfig) {
        slotPrefs(slot).edit().putString(KEY_CONFIG, config.toJson()).apply()
    }

    fun loadAll(): Map<MarqueeSlot, SlotConfig> =
        MarqueeSlot.entries.associateWith { load(it) }

    fun hasWidgetConfig(widgetId: Int): Boolean =
        widgetInstancePrefs(widgetId).contains(KEY_CONFIG)

    fun loadWidget(widgetId: Int): SlotConfig =
        SlotConfig.fromJson(widgetInstancePrefs(widgetId).getString(KEY_CONFIG, null), MarqueeSlot.WIDGET)

    /**
     * 读取指定小组件实例的配置；不存在时（新添加组件 / 旧版本升级）以当前桌面组件模板初始化并落盘。
     * 实例的实际尺寸由所在 Provider 决定，这里同步写回 widgetShapeKey 保证展示与渲染约束一致。
     */
    fun ensureWidget(widgetId: Int, shapeKey: String? = null): SlotConfig {
        val stored = widgetInstancePrefs(widgetId).getString(KEY_CONFIG, null)
        if (stored != null) {
            val cfg = SlotConfig.fromJson(stored, MarqueeSlot.WIDGET)
            if (shapeKey != null && cfg.widgetShapeKey != shapeKey) {
                val synced = cfg.copy(widgetShapeKey = shapeKey)
                saveWidget(widgetId, synced)
                return synced
            }
            return cfg
        }
        val template = load(MarqueeSlot.WIDGET)
        val initial = template.copy(widgetShapeKey = shapeKey ?: template.widgetShapeKey)
        saveWidget(widgetId, initial)
        return initial
    }

    fun saveWidget(widgetId: Int, config: SlotConfig) {
        widgetInstancePrefs(widgetId).edit().putString(KEY_CONFIG, config.toJson()).apply()
    }

    fun deleteWidget(widgetId: Int) {
        appContext.deleteSharedPreferences(PREFS_WIDGET_PREFIX + widgetId)
    }

    /** 当前在设置页中编辑的小组件实例（null 表示无组件 / 模板） */
    fun loadSelectedWidgetId(): Int? =
        uiPrefs.getInt(KEY_SELECTED_WIDGET, NO_WIDGET_ID).takeIf { it != NO_WIDGET_ID }

    fun saveSelectedWidgetId(widgetId: Int?) {
        uiPrefs.edit().putInt(KEY_SELECTED_WIDGET, widgetId ?: NO_WIDGET_ID).apply()
    }

    /** 首次启动时为三个槽位分别写入默认配置，确保配置从开始就独立落盘 */
    fun ensureAllStored() {
        MarqueeSlot.entries.forEach { slot ->
            val prefs = slotPrefs(slot)
            if (!prefs.contains(KEY_CONFIG)) {
                prefs.edit().putString(KEY_CONFIG, SlotConfig.defaults(slot).toJson()).apply()
            }
        }
        // 负一屏功能已移除：清理旧版本遗留的槽位存储与子页签记录
        appContext.deleteSharedPreferences(PREFS_LEGACY_NEGATIVE)
        if (loadSettingsTab() == LEGACY_NEGATIVE_TAB) {
            saveSettingsTab(MarqueeSlot.WIDGET.key)
        }
    }

    /** 仅更新灵动岛的垂直偏移，供悬浮窗服务在拖动结束时写入，避免覆盖其他配置字段 */
    fun updateIslandOffset(offsetY: Int) {
        val current = load(MarqueeSlot.ISLAND)
        if (current.islandOffsetY != offsetY) {
            save(MarqueeSlot.ISLAND, current.copy(islandOffsetY = offsetY))
        }
    }

    fun loadPage(): String? = uiPrefs.getString(KEY_PAGE, null)
    fun savePage(page: String) = uiPrefs.edit().putString(KEY_PAGE, page).apply()

    fun loadSettingsTab(): String? = uiPrefs.getString(KEY_SETTINGS_TAB, null)
    fun saveSettingsTab(tab: String) = uiPrefs.edit().putString(KEY_SETTINGS_TAB, tab).apply()

    companion object {
        /** SharedPreferences 文件名（槽位 / 组件实例文件按前缀 + key/appWidgetId 拼接） */
        private const val PREFS_UI_STATE = "marquee_ui_state"
        private const val PREFS_SLOT_PREFIX = "marquee_slot_"
        private const val PREFS_WIDGET_PREFIX = "marquee_widget_"
        /** 已移除的负一屏功能遗留存储（ensureAllStored 时清理） */
        private const val PREFS_LEGACY_NEGATIVE = "marquee_slot_negative"
        private const val LEGACY_NEGATIVE_TAB = "negative"
        private const val KEY_CONFIG = "config"
        private const val KEY_PAGE = "selected_page"
        private const val KEY_SETTINGS_TAB = "selected_settings_tab"
        private const val KEY_SELECTED_WIDGET = "selected_widget_id"
        /** 与 AppWidgetManager.INVALID_APPWIDGET_ID 一致 */
        private const val NO_WIDGET_ID = -1
    }
}
