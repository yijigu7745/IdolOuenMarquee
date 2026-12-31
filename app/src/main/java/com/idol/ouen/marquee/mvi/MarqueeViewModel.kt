package com.idol.ouen.marquee.mvi

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.idol.ouen.marquee.appwidget.MarqueeWidgetService
import com.idol.ouen.marquee.appwidget.WidgetRenderer
import com.idol.ouen.marquee.data.ConfigStore
import com.idol.ouen.marquee.data.MarqueeSlot
import com.idol.ouen.marquee.data.SlotConfig
import com.idol.ouen.marquee.island.DynamicIslandService
import com.idol.ouen.marquee.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * MVI 的 Model 层：接收 Intent，经 Reducer 产出 State；
 * 配置类意图同步写入对应槽位独立的存储，并通知小组件渲染服务 / 灵动岛服务刷新。
 */
class MarqueeViewModel(app: Application) : AndroidViewModel(app) {

    private val store = ConfigStore(app).also { it.ensureAllStored() }

    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<MarqueeState> = _state.asStateFlow()

    private val _effects = Channel<MarqueeEffect>(Channel.BUFFERED)
    val effects: Flow<MarqueeEffect> = _effects.receiveAsFlow()

    private var lastPreviewBgUri: String? = null

    private fun initialState(): MarqueeState {
        val page = when (store.loadPage()) {
            "settings" -> MainPage.SETTINGS
            else -> MainPage.PREVIEW
        }
        val tab = store.loadSettingsTab()
            ?.let { key -> MarqueeSlot.settingsSlots.firstOrNull { it.key == key } }
            ?: MarqueeSlot.WIDGET
        val specs = WidgetRenderer.allWidgetSpecs(getApplication())
        val template = store.load(MarqueeSlot.WIDGET)
        val savedId = store.loadSelectedWidgetId()
        val selectedSpec = specs.firstOrNull { it.widgetId == savedId } ?: specs.firstOrNull()
        val configs = store.loadAll().toMutableMap()
        configs[MarqueeSlot.WIDGET] = if (selectedSpec != null) {
            store.ensureWidget(selectedSpec.widgetId, selectedSpec.shape.key)
        } else {
            template
        }
        return MarqueeState(
            configs = configs,
            page = page,
            settingsTab = tab,
            selectedWidgetId = selectedSpec?.widgetId,
            widgetInstances = specs.map { WidgetInstance(it.widgetId, it.shape.key) },
            widgetAddShapeKey = template.widgetShapeKey
        )
    }

    init {
        restorePreviewBackground()
        // 若上次开启了灵动岛且仍有悬浮窗权限，重新拉起悬浮窗并恢复上次位置
        DynamicIslandService.sync(getApplication())
    }

    fun dispatch(intent: MarqueeIntent) {
        when (intent) {
            is MarqueeIntent.PageSelected -> {
                apply(intent)
                store.savePage(if (intent.page == MainPage.SETTINGS) "settings" else "preview")
            }

            is MarqueeIntent.SettingsTabSelected -> {
                apply(intent)
                store.saveSettingsTab(intent.tab.key)
            }

            is MarqueeIntent.BackgroundPicked -> loadBackground(intent.uri)

            MarqueeIntent.ClearBackground -> {
                apply(intent)
                lastPreviewBgUri = null
                _state.update { it.copy(previewBackground = null) }
                persist(MarqueeSlot.PREVIEW)
            }

            is MarqueeIntent.EnterFullscreen -> {
                apply(intent)
                persist(MarqueeSlot.PREVIEW)
            }

            MarqueeIntent.ExitFullscreen -> apply(intent)

            MarqueeIntent.PreviewLockToggled -> apply(intent)

            is MarqueeIntent.WidgetShapeSelected -> {
                apply(intent)
                if (_state.value.selectedWidgetId == null) {
                    // 模板模式：尺寸随模板配置一起保存
                    persist(MarqueeSlot.WIDGET)
                } else {
                    // 实例模式：仅更新“添加到桌面”的尺寸选择（模板），不影响已存在的实例
                    val template = store.load(MarqueeSlot.WIDGET)
                        .copy(widgetShapeKey = _state.value.widgetAddShapeKey)
                    store.save(MarqueeSlot.WIDGET, template)
                }
            }

            is MarqueeIntent.WidgetSelected -> selectWidget(intent.widgetId)

            is MarqueeIntent.WidgetBgColorChanged -> {
                apply(intent)
                persist(MarqueeSlot.WIDGET)
                MarqueeWidgetService.requestRefresh(getApplication())
            }

            is MarqueeIntent.PreviewBgTypeChanged,
            is MarqueeIntent.PreviewBgSolidColorChanged,
            is MarqueeIntent.PreviewGradientStartChanged,
            is MarqueeIntent.PreviewGradientEndChanged,
            is MarqueeIntent.PreviewGradientAngleChanged,
            is MarqueeIntent.BorderLightEnabledChanged,
            is MarqueeIntent.BorderLightColorChanged,
            is MarqueeIntent.BorderLightStyleChanged,
            is MarqueeIntent.BorderLightConfigReplaced -> {
                apply(intent)
                persist(MarqueeSlot.PREVIEW)
            }

            is MarqueeIntent.IslandEnabledChanged,
            is MarqueeIntent.IslandLockedChanged,
            is MarqueeIntent.IslandBgColorChanged,
            is MarqueeIntent.IslandBgAlphaChanged -> {
                apply(intent)
                persist(MarqueeSlot.ISLAND)
                DynamicIslandService.sync(getApplication())
            }

            MarqueeIntent.IslandRefreshRequested -> refreshIsland()

            is MarqueeIntent.TextChanged,
            is MarqueeIntent.TextSizeChanged,
            is MarqueeIntent.ColorSelected,
            is MarqueeIntent.StyleToggled,
            is MarqueeIntent.FontSelected,
            is MarqueeIntent.DirectionChanged,
            is MarqueeIntent.SpeedChanged,
            is MarqueeIntent.PlayToggled,
            is MarqueeIntent.FpsChanged -> {
                apply(intent)
                val slot = slotOf(intent)
                persist(slot)
                if (slot == MarqueeSlot.WIDGET) {
                    MarqueeWidgetService.requestRefresh(getApplication())
                }
            }
        }
    }

    /** 灵动岛配置页悬浮按钮：按当前已保存的配置立即刷新灵动岛组件 */
    private fun refreshIsland() {
        val app = getApplication<Application>()
        val cfg = _state.value.config(MarqueeSlot.ISLAND)
        if (!cfg.islandEnabled) {
            _effects.trySend(MarqueeEffect.ShowMessage(app.getString(R.string.toast_enable_island_first)))
            return
        }
        if (!Settings.canDrawOverlays(app)) {
            _effects.trySend(MarqueeEffect.ShowMessage(app.getString(R.string.toast_grant_overlay_first)))
            return
        }
        persist(MarqueeSlot.ISLAND)
        DynamicIslandService.sync(app)
        _effects.trySend(MarqueeEffect.ShowMessage(app.getString(R.string.toast_island_refreshed)))
    }

    /** 从桌面小组件点击进入：定位该实例并打开其配置面板 */
    fun openWidgetFromIntent(widgetId: Int) {
        val specs = WidgetRenderer.allWidgetSpecs(getApplication())
        val spec = specs.firstOrNull { it.widgetId == widgetId } ?: return
        val cfg = store.ensureWidget(spec.widgetId, spec.shape.key)
        val template = store.load(MarqueeSlot.WIDGET)
        store.saveSelectedWidgetId(spec.widgetId)
        store.saveSettingsTab(MarqueeSlot.WIDGET.key)
        store.savePage("settings")
        _state.update { st ->
            st.copy(
                configs = st.configs + (MarqueeSlot.WIDGET to cfg),
                page = MainPage.SETTINGS,
                settingsTab = MarqueeSlot.WIDGET,
                fullscreen = false,
                selectedWidgetId = spec.widgetId,
                widgetInstances = specs.map { WidgetInstance(it.widgetId, it.shape.key) },
                widgetAddShapeKey = template.widgetShapeKey
            )
        }
    }

    /** 设置页切换当前编辑的小组件实例；null 表示无组件时编辑默认模板 */
    private fun selectWidget(widgetId: Int?) {
        val specs = WidgetRenderer.allWidgetSpecs(getApplication())
        val spec = widgetId?.let { id -> specs.firstOrNull { it.widgetId == id } }
        val template = store.load(MarqueeSlot.WIDGET)
        val cfg = if (spec != null) store.ensureWidget(spec.widgetId, spec.shape.key) else template
        store.saveSelectedWidgetId(spec?.widgetId)
        _state.update { st ->
            st.copy(
                configs = st.configs + (MarqueeSlot.WIDGET to cfg),
                selectedWidgetId = spec?.widgetId,
                widgetInstances = specs.map { WidgetInstance(it.widgetId, it.shape.key) },
                widgetAddShapeKey = template.widgetShapeKey
            )
        }
    }

    /** 从存储重新载入配置（例如桌面组件上点击播放/暂停后返回 App，或组件增删后返回） */
    fun reloadFromStore() {
        val specs = WidgetRenderer.allWidgetSpecs(getApplication())
        val template = store.load(MarqueeSlot.WIDGET)
        val savedId = store.loadSelectedWidgetId()
        val prevSelected = _state.value.selectedWidgetId
        val selectedSpec = specs.firstOrNull { it.widgetId == prevSelected }
            ?: specs.firstOrNull { it.widgetId == savedId }
            ?: specs.firstOrNull()
        if (selectedSpec?.widgetId != savedId) {
            store.saveSelectedWidgetId(selectedSpec?.widgetId)
        }
        val stored = store.loadAll().toMutableMap()
        stored[MarqueeSlot.WIDGET] = if (selectedSpec != null) {
            store.ensureWidget(selectedSpec.widgetId, selectedSpec.shape.key)
        } else {
            template
        }
        _state.update { st ->
            st.copy(
                configs = stored,
                selectedWidgetId = selectedSpec?.widgetId,
                widgetInstances = specs.map { WidgetInstance(it.widgetId, it.shape.key) },
                widgetAddShapeKey = template.widgetShapeKey
            )
        }
        restorePreviewBackground()
        DynamicIslandService.sync(getApplication())
    }

    private fun apply(intent: MarqueeIntent) {
        _state.update { MarqueeReducer.reduce(it, intent) }
    }

    private fun slotOf(intent: MarqueeIntent): MarqueeSlot = when (intent) {
        is MarqueeIntent.TextChanged -> intent.slot
        is MarqueeIntent.TextSizeChanged -> intent.slot
        is MarqueeIntent.ColorSelected -> intent.slot
        is MarqueeIntent.StyleToggled -> intent.slot
        is MarqueeIntent.FontSelected -> intent.slot
        is MarqueeIntent.DirectionChanged -> intent.slot
        is MarqueeIntent.SpeedChanged -> intent.slot
        is MarqueeIntent.PlayToggled -> intent.slot
        is MarqueeIntent.FpsChanged -> intent.slot
        else -> MarqueeSlot.PREVIEW
    }

    private fun persist(slot: MarqueeSlot) {
        val cfg = _state.value.config(slot)
        if (slot == MarqueeSlot.WIDGET) {
            val selected = _state.value.selectedWidgetId
            if (selected != null) {
                store.saveWidget(selected, cfg)
            } else {
                store.save(MarqueeSlot.WIDGET, cfg)
            }
            return
        }
        if (slot == MarqueeSlot.ISLAND) {
            // 灵动岛位置由悬浮窗服务拖动时维护，保存其他配置时保留存储中的最新位置
            val storedOffset = store.load(MarqueeSlot.ISLAND).islandOffsetY
            store.save(slot, cfg.copy(islandOffsetY = storedOffset))
            if (cfg.islandOffsetY != storedOffset) {
                _state.update { st ->
                    st.copy(
                        configs = st.configs + (
                            slot to st.config(slot).copy(islandOffsetY = storedOffset)
                        )
                    )
                }
            }
        } else {
            store.save(slot, cfg)
        }
    }

    private fun restorePreviewBackground() {
        val uri = _state.value.config(MarqueeSlot.PREVIEW).backgroundUri
        if (uri.isNullOrEmpty()) {
            lastPreviewBgUri = null
            if (_state.value.previewBackground != null) {
                _state.update { it.copy(previewBackground = null) }
            }
            return
        }
        if (uri == lastPreviewBgUri && _state.value.previewBackground != null) return
        loadBackground(Uri.parse(uri))
    }

    private fun loadBackground(uri: Uri) {
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) { decodeScaled(uri) }
            if (bitmap != null) {
                lastPreviewBgUri = uri.toString()
                _state.update { st ->
                    st.copy(
                        configs = st.configs + (
                            MarqueeSlot.PREVIEW to st.config(MarqueeSlot.PREVIEW)
                                .copy(backgroundUri = uri.toString(), bgType = SlotConfig.BG_IMAGE)
                        ),
                        previewBackground = bitmap
                    )
                }
                persist(MarqueeSlot.PREVIEW)
            } else {
                _effects.send(MarqueeEffect.ShowMessage(getApplication<Application>().getString(R.string.toast_bg_image_failed)))
            }
        }
    }

    /** 按最长边 2560px 采样解码，避免大图 OOM */
    private fun decodeScaled(uri: Uri): Bitmap? = runCatching {
        val resolver = getApplication<Application>().contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2560) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }.getOrNull()
}
