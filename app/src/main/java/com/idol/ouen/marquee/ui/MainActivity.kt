package com.idol.ouen.marquee.ui

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.idol.ouen.core.ui.base.BaseActivity
import com.idol.ouen.core.ui.ios.IosAlertDialog
import com.idol.ouen.marquee.R
import com.idol.ouen.marquee.appwidget.BaseMarqueeWidgetProvider
import com.idol.ouen.marquee.appwidget.MarqueeWidgetService
import com.idol.ouen.marquee.appwidget.WidgetRenderer
import com.idol.ouen.marquee.appwidget.WidgetShape
import com.idol.ouen.marquee.appwidget.allowedDirections
import com.idol.ouen.marquee.databinding.ActivityMainBinding
import com.idol.ouen.marquee.data.MarqueeSlot
import com.idol.ouen.marquee.data.SlotConfig
import com.idol.ouen.marquee.mvi.MainPage
import com.idol.ouen.marquee.mvi.MarqueeEffect
import com.idol.ouen.marquee.mvi.MarqueeIntent
import com.idol.ouen.marquee.mvi.MarqueeState
import com.idol.ouen.marquee.mvi.MarqueeViewModel
import com.idol.ouen.marquee.mvi.WidgetInstance
import com.idol.ouen.marquee.notify.MarqueeNotifications
import com.idol.ouen.marquee.sync.LauncherIconSync
import com.idol.ouen.marquee.theme.AppTheme
import com.idol.ouen.marquee.theme.ThemeMode
import com.idol.ouen.widget.MarqueeConfig
import com.idol.ouen.widget.ScrollDirection
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToInt

/**
 * 主界面：预览页 + 设置页（两个子页签：桌面组件 / 灵动岛）。
 * 三个跑马灯配置各自独立存储在 [com.idol.ouen.marquee.data.ConfigStore] 中。
 */
class MainActivity : BaseActivity<ActivityMainBinding>() {

    private companion object {
        /** 全屏锁定后无操作自动隐藏控制栏的延时 */
        const val CONTROLS_HIDE_DELAY_MS = 5000L
        /** 全屏播放按钮 54dp + 距页签栏 20dp 间隙：预览页滚动内容底部预留 */
        const val FULLSCREEN_BUTTON_RESERVE_DP = 74
        /** 页签栏 64dp + 底部边距 16dp：预览页滚动内容底部预留 */
        const val TAB_BAR_RESERVE_DP = 80
        /** 预览卡片圆角半径（bg_card 28dp）：边框灯带圆角与其贴合 */
        const val PREVIEW_CARD_RADIUS_DP = 28
    }

    private val vm: MarqueeViewModel by viewModels()

    override val bindingInflater: (android.view.LayoutInflater) -> ActivityMainBinding
        get() = ActivityMainBinding::inflate

    private lateinit var previewEditor: SlotEditorController
    private lateinit var widgetEditor: SlotEditorController
    private lateinit var islandEditor: SlotEditorController

    private val widgetSizeChips = linkedMapOf<String, TextView>()
    private val widgetInstanceChips = linkedMapOf<Int, TextView>()
    private var renderedWidgetInstances: List<WidgetInstance>? = null

    private lateinit var previewSolidColors: ColorPaletteRow
    private lateinit var previewGradientStart: ColorPaletteRow
    private lateinit var previewGradientEnd: ColorPaletteRow
    private lateinit var widgetBgColors: ColorPaletteRow
    private lateinit var islandBgColors: ColorPaletteRow

    private var controlsBaseBottomMargin = 0
    private var previewScrollBaseBottom = 0
    private var settingsContentBaseBottom = 0
    private var tabMarginStart = 0
    private var tabMarginEnd = 0
    private var tabMarginBottom = 0
    private var fabBaseBottomMargin = 0
    private var tabBarSpacePx = 0
    private var fullscreenButtonSpacePx = 0

    private var pendingIslandEnable = false
    private var lastFullscreen = false
    private var lifecycleStarted = false
    private var lastPreviewBitmap: Bitmap? = null

    /** 全屏锁定后控制栏是否处于显示状态：连续 5 秒无操作自动隐藏，任意操作重新显示 */
    private var fullscreenControlsRevealed = true
    private var lastPreviewLocked = false
    private var lastRenderedState: MarqueeState? = null
    /** 预览卡片等待首次布局的标记：布局完成后按实际高度收敛预览文字大小 */
    private var previewCardLayoutPending = false
    private val controlsHandler = Handler(Looper.getMainLooper())
    private val hideControlsRunnable = Runnable {
        val state = vm.state.value
        if (state.fullscreen && state.previewLocked) {
            fullscreenControlsRevealed = false
            lastRenderedState?.let { renderPreview(it) }
        }
    }

    private fun scheduleHideControls() {
        controlsHandler.removeCallbacks(hideControlsRunnable)
        controlsHandler.postDelayed(hideControlsRunnable, CONTROLS_HIDE_DELAY_MS)
    }

    private fun revealFullscreenControls() {
        fullscreenControlsRevealed = true
        lastRenderedState?.let { renderPreview(it) }
        scheduleHideControls()
    }

    private val pickImage =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri ?: return@registerForActivityResult
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            vm.dispatch(MarqueeIntent.BackgroundPicked(uri))
        }

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MarqueeNotifications.ensureChannels(this)
        requestNotificationPermissionIfNeeded()
        bindViews()
        setupEdgeToEdge()
        setupNavigation()
        setupSettingsPanels()
        setupPreviewControls()
        setupIslandControls()
        observeMvi()
        handleWidgetIntent(intent)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (vm.state.value.fullscreen) {
                    vm.dispatch(MarqueeIntent.ExitFullscreen)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetIntent(intent)
    }

    override fun onDestroy() {
        controlsHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    /** 从桌面小组件点击进入时，按 intent 携带的 appWidgetId 定位实例配置 */
    private fun handleWidgetIntent(intent: Intent?) {
        val id = intent?.getIntExtra(
            BaseMarqueeWidgetProvider.EXTRA_WIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
            vm.openWidgetFromIntent(id)
        }
    }

    override fun onResume() {
        super.onResume()
        // 回到前台时对账系统深浅色：补偿进程不在时错过的切换与未成功的图标刷新
        LauncherIconSync.syncIfNeeded(this)
        vm.reloadFromStore()
        if (pendingIslandEnable) {
            pendingIslandEnable = false
            if (Settings.canDrawOverlays(this)) {
                vm.dispatch(MarqueeIntent.IslandEnabledChanged(true))
            } else {
                binding.pageSettings.islandEnableSwitch.setChecked(false)
            }
        }
        if (WidgetRenderer.hasAnyWidget(this)) {
            MarqueeWidgetService.requestRefresh(this)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // 兜底：Android 17 起部分配置变更默认不再重建 Activity，改为回调 onConfigurationChanged
        LauncherIconSync.syncIfNeeded(this, newConfig)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }

    private fun bindViews() {
        binding.pagePreview.previewCard.apply {
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
            clipToOutline = true
        }

        previewEditor = SlotEditorController(
            activity = this,
            binding = binding.pagePreview.previewEditor,
            slot = MarqueeSlot.PREVIEW,
            vm = vm,
            showFps = false,
            showBorderLight = true,
            directionProvider = { ScrollDirection.entries.toList() }
        )

        widgetEditor = SlotEditorController(
            activity = this,
            binding = binding.pageSettings.widgetEditor,
            slot = MarqueeSlot.WIDGET,
            vm = vm,
            showFps = true,
            directionProvider = { cfg ->
                allowedDirections(WidgetShape.fromKey(cfg.widgetShapeKey).aspect)
            },
            hintProvider = { cfg -> widgetDirectionHint(WidgetShape.fromKey(cfg.widgetShapeKey)) }
        )

        islandEditor = SlotEditorController(
            activity = this,
            binding = binding.pageSettings.islandEditor,
            slot = MarqueeSlot.ISLAND,
            vm = vm,
            showFps = false,
            directionProvider = { listOf(ScrollDirection.LEFT, ScrollDirection.RIGHT) }
        )
    }

    private fun widgetDirectionHint(shape: WidgetShape): String = when (shape.aspect) {
        com.idol.ouen.marquee.appwidget.WidgetAspect.WIDE ->
            getString(R.string.hint_shape_wide, shape.label)
        com.idol.ouen.marquee.appwidget.WidgetAspect.TALL ->
            getString(R.string.hint_shape_tall, shape.label)
        com.idol.ouen.marquee.appwidget.WidgetAspect.SQUARE ->
            getString(R.string.hint_shape_square, shape.label)
    }

    /**
     * 全面屏沉浸式避让：页面内容延伸到系统栏/挖孔下方，再按 WindowInsets 给关键区域留白。
     * 底部额外留出悬浮页签栏的高度，避免内容被页签遮挡。
     */
    private fun setupEdgeToEdge() {
        controlsBaseBottomMargin =
            (binding.fullscreenControls.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin ?: 0
        previewScrollBaseBottom = binding.pagePreview.previewScrollContent.paddingBottom
        settingsContentBaseBottom = binding.pageSettings.settingsContent.paddingBottom
        tabBarSpacePx = (TAB_BAR_RESERVE_DP * resources.displayMetrics.density).toInt()
        // 悬浮全屏播放按钮高度 54dp + 距页签栏 20dp 间隙，滚动到底部时为其预留空间
        fullscreenButtonSpacePx = (FULLSCREEN_BUTTON_RESERVE_DP * resources.displayMetrics.density).toInt()

        (binding.bottomBarContainer.layoutParams as ViewGroup.MarginLayoutParams).apply {
            tabMarginStart = marginStart
            tabMarginEnd = marginEnd
            tabMarginBottom = bottomMargin
        }
        fabBaseBottomMargin =
            (binding.islandRefreshFab.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val safe = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.mandatorySystemGestures()
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())

            val previewRoot = binding.pagePreview.root
            previewRoot.setPadding(safe.left, safe.top, safe.right, ime.bottom)
            binding.pagePreview.previewScrollContent.setPadding(
                binding.pagePreview.previewScrollContent.paddingLeft,
                binding.pagePreview.previewScrollContent.paddingTop,
                binding.pagePreview.previewScrollContent.paddingRight,
                previewScrollBaseBottom + safe.bottom + tabBarSpacePx + fullscreenButtonSpacePx
            )

            val settingsRoot = binding.pageSettings.root
            settingsRoot.setPadding(safe.left, safe.top, safe.right, ime.bottom)
            binding.pageSettings.settingsContent.setPadding(
                binding.pageSettings.settingsContent.paddingLeft,
                binding.pageSettings.settingsContent.paddingTop,
                binding.pageSettings.settingsContent.paddingRight,
                settingsContentBaseBottom + safe.bottom + tabBarSpacePx
            )

            (binding.bottomBarContainer.layoutParams as ViewGroup.MarginLayoutParams).apply {
                marginStart = tabMarginStart + safe.left
                marginEnd = tabMarginEnd + safe.right
                bottomMargin = tabMarginBottom + safe.bottom
            }
            binding.bottomBarContainer.requestLayout()

            (binding.islandRefreshFab.layoutParams as ViewGroup.MarginLayoutParams).apply {
                marginEnd = (20 * resources.displayMetrics.density).toInt() + safe.right
                bottomMargin = fabBaseBottomMargin + safe.bottom
            }
            binding.islandRefreshFab.requestLayout()

            (binding.fullscreenControls.layoutParams as ViewGroup.MarginLayoutParams).apply {
                marginStart = safe.left
                marginEnd = safe.right
                bottomMargin = controlsBaseBottomMargin + safe.bottom
            }
            binding.fullscreenControls.requestLayout()
            WindowInsetsCompat.CONSUMED
        }
        ViewCompat.requestApplyInsets(binding.root)
    }

    private fun setupNavigation() {
        binding.tabPreview.setOnClickListener { vm.dispatch(MarqueeIntent.PageSelected(MainPage.PREVIEW)) }
        binding.tabSettings.setOnClickListener { vm.dispatch(MarqueeIntent.PageSelected(MainPage.SETTINGS)) }
        binding.pageSettings.settingsSegment.setItems(MarqueeSlot.settingsSlots.map { it.label }) { idx ->
            vm.dispatch(MarqueeIntent.SettingsTabSelected(MarqueeSlot.settingsSlots[idx]))
        }
        // 顶部主题模式：跟随系统 / 浅色 / 深色
        binding.pageSettings.themeModeSegment.setItems(
            ThemeMode.entries.map { it.label },
            AppTheme.current(this).ordinal
        ) { idx ->
            val mode = ThemeMode.entries[idx]
            if (mode != AppTheme.current(this)) {
                AppTheme.setMode(this, mode)
            }
        }
    }

    private fun setupSettingsPanels() {
        val density = resources.displayMetrics.density

        // 桌面组件：9 种尺寸选择（3 列网格）
        WidgetShape.homeShapes.chunked(3).forEach { rowShapes ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (4 * density).toInt() }
            }
            rowShapes.forEach { shape ->
                val chip = TextView(this).apply {
                    text = shape.label
                    gravity = Gravity.CENTER
                    textSize = 14f
                    setPadding(0, (10 * density).toInt(), 0, (10 * density).toInt())
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        .apply {
                            marginStart = (4 * density).toInt()
                            marginEnd = (4 * density).toInt()
                        }
                    setOnClickListener { vm.dispatch(MarqueeIntent.WidgetShapeSelected(shape.key)) }
                }
                widgetSizeChips[shape.key] = chip
                row.addView(chip)
            }
            binding.pageSettings.widgetSizeContainer.addView(row)
        }

        binding.pageSettings.widgetPlaySwitch.setOnCheckedChangeListener {
            vm.dispatch(MarqueeIntent.PlayToggled(MarqueeSlot.WIDGET))
        }

        binding.pageSettings.addWidgetButton.setOnClickListener {
            val shape = WidgetShape.fromKey(vm.state.value.widgetAddShapeKey)
            WidgetPinHelper.pinHome(this, shape)
        }

        // 桌面组件背景颜色（含透明预设，自定义支持透明度）
        widgetBgColors = ColorPaletteRow(
            activity = this,
            container = binding.pageSettings.widgetBgColorRow,
            presets = ColorPaletteRow.WIDGET_BG_PRESETS,
            preserveAlpha = false,
            showAlphaInPicker = true,
            pickerTitle = getString(R.string.picker_widget_bg)
        ) { color -> vm.dispatch(MarqueeIntent.WidgetBgColorChanged(color)) }

        // 灵动岛背景色预设 + 自定义颜色（透明度由上方滑杆单独控制）
        islandBgColors = ColorPaletteRow(
            activity = this,
            container = binding.pageSettings.islandColorRow,
            presets = ColorPaletteRow.ISLAND_BG_PRESETS,
            preserveAlpha = true,
            showAlphaInPicker = false,
            pickerTitle = getString(R.string.picker_island_bg)
        ) { color -> vm.dispatch(MarqueeIntent.IslandBgColorChanged(color)) }
    }

    private fun setupPreviewControls() {
        binding.pagePreview.playSwitch.setOnCheckedChangeListener {
            vm.dispatch(MarqueeIntent.PlayToggled(MarqueeSlot.PREVIEW))
        }
        binding.pagePreview.pickBgButton.setOnClickListener {
            IosAlertDialog.show(
                context = this,
                title = getString(R.string.dialog_media_permission_title),
                message = getString(R.string.dialog_media_permission_message),
                confirmText = getString(com.idol.ouen.core.R.string.dialog_allow),
                cancelText = getString(com.idol.ouen.core.R.string.dialog_deny)
            ) {
                pickImage.launch(arrayOf("image/*"))
            }
        }
        binding.pagePreview.clearBgButton.setOnClickListener {
            vm.dispatch(MarqueeIntent.ClearBackground)
        }
        val previewBgTypes = listOf(
            SlotConfig.BG_IMAGE, SlotConfig.BG_SOLID, SlotConfig.BG_GRADIENT, SlotConfig.BG_LIQUID_GLASS
        )
        binding.pagePreview.previewBgSegment.setItems(
            listOf(
                getString(R.string.bg_type_image),
                getString(R.string.bg_type_solid),
                getString(R.string.bg_type_gradient),
                getString(R.string.bg_type_liquid_glass)
            )
        ) { idx ->
            vm.dispatch(MarqueeIntent.PreviewBgTypeChanged(previewBgTypes[idx]))
        }
        previewSolidColors = ColorPaletteRow(
            activity = this,
            container = binding.pagePreview.previewSolidColorRow,
            presets = ColorPaletteRow.TEXT_PRESETS,
            preserveAlpha = false,
            showAlphaInPicker = false,
            pickerTitle = getString(R.string.picker_solid_bg)
        ) { color -> vm.dispatch(MarqueeIntent.PreviewBgSolidColorChanged(color)) }
        previewGradientStart = ColorPaletteRow(
            activity = this,
            container = binding.pagePreview.previewGradientStartRow,
            presets = ColorPaletteRow.TEXT_PRESETS,
            preserveAlpha = false,
            showAlphaInPicker = false,
            pickerTitle = getString(R.string.picker_gradient_start)
        ) { color -> vm.dispatch(MarqueeIntent.PreviewGradientStartChanged(color)) }
        previewGradientEnd = ColorPaletteRow(
            activity = this,
            container = binding.pagePreview.previewGradientEndRow,
            presets = ColorPaletteRow.TEXT_PRESETS,
            preserveAlpha = false,
            showAlphaInPicker = false,
            pickerTitle = getString(R.string.picker_gradient_end)
        ) { color -> vm.dispatch(MarqueeIntent.PreviewGradientEndChanged(color)) }

        val gradientAngles = listOf(0, 90, 135)
        binding.pagePreview.previewGradientAngleSegment.setItems(
            listOf(
                getString(R.string.gradient_angle_horizontal),
                getString(R.string.gradient_angle_vertical),
                getString(R.string.gradient_angle_diagonal)
            )
        ) { idx ->
            vm.dispatch(MarqueeIntent.PreviewGradientAngleChanged(gradientAngles[idx]))
        }

        binding.fsLightButton.setOnClickListener { showBorderLightSheet() }

        binding.fullscreenButton.setOnClickListener {
            vm.dispatch(MarqueeIntent.EnterFullscreen)
        }
        binding.exitButton.setOnClickListener { vm.dispatch(MarqueeIntent.ExitFullscreen) }
        binding.playButton.setOnClickListener {
            vm.dispatch(MarqueeIntent.PlayToggled(MarqueeSlot.PREVIEW))
        }
        binding.lockButton.setOnClickListener { vm.dispatch(MarqueeIntent.PreviewLockToggled) }
        // 锁定态下点击全屏任意位置：重新显示解锁/播放停止图标并重新开始 5 秒倒计时
        binding.fullscreenContainer.setOnClickListener {
            if (vm.state.value.previewLocked && !fullscreenControlsRevealed) {
                revealFullscreenControls()
            }
        }
    }

    /**
     * 全屏灯带配置入口：点击圆形图标按钮弹出底部"边框灯带"配置弹窗。
     * 弹窗实时生效；取消时回放打开前的配置快照还原。
     */
    private fun showBorderLightSheet() {
        val snapshot = vm.state.value.config(MarqueeSlot.PREVIEW)
        BorderLightSheetDialog.show(
            activity = this,
            initial = snapshot,
            onChanged = { draft ->
                vm.dispatch(MarqueeIntent.BorderLightConfigReplaced(MarqueeSlot.PREVIEW, draft))
            },
            onCancel = { initial ->
                vm.dispatch(MarqueeIntent.BorderLightConfigReplaced(MarqueeSlot.PREVIEW, initial))
            }
        )
    }

    private fun setupIslandControls() {
        val ps = binding.pageSettings
        ps.islandEnableSwitch.setOnCheckedChangeListener { enabled ->
            handleIslandEnableToggle(enabled)
        }
        ps.islandLockSwitch.setOnCheckedChangeListener { locked ->
            vm.dispatch(MarqueeIntent.IslandLockedChanged(locked))
        }
        ps.islandAlphaSlider.setRange(0f, 255f, 204f) { value ->
            vm.dispatch(MarqueeIntent.IslandBgAlphaChanged(value.roundToInt()))
        }
        binding.islandRefreshFab.setOnClickListener {
            vm.dispatch(MarqueeIntent.IslandRefreshRequested)
        }
    }

    private fun handleIslandEnableToggle(enabled: Boolean) {
        if (!enabled) {
            pendingIslandEnable = false
            vm.dispatch(MarqueeIntent.IslandEnabledChanged(false))
            return
        }
        if (Settings.canDrawOverlays(this)) {
            pendingIslandEnable = false
            vm.dispatch(MarqueeIntent.IslandEnabledChanged(true))
        } else {
            pendingIslandEnable = true
            binding.pageSettings.islandEnableSwitch.setChecked(false)
            IosAlertDialog.show(
                context = this,
                title = getString(R.string.dialog_overlay_permission_title),
                message = getString(R.string.dialog_overlay_permission_message),
                confirmText = getString(R.string.dialog_go_grant),
                cancelText = getString(com.idol.ouen.core.R.string.dialog_cancel)
            ) {
                runCatching {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                }
            }
        }
    }

    private fun observeMvi() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { vm.state.collect { render(it) } }
                launch {
                    vm.effects.collect { effect ->
                        when (effect) {
                            is MarqueeEffect.ShowMessage ->
                                Toast.makeText(this@MainActivity, effect.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    /** State -> UI，唯一渲染出口 */
    private fun render(state: MarqueeState) {
        lastRenderedState = state
        renderNavigation(state)
        renderPreview(state)
        renderSettingsEditors(state)
        renderIslandControls(state)
    }

    private fun renderNavigation(state: MarqueeState) {
        binding.pagePreview.root.isVisible = !state.fullscreen && state.page == MainPage.PREVIEW
        binding.pageSettings.root.isVisible = !state.fullscreen && state.page == MainPage.SETTINGS
        binding.bottomBarContainer.isVisible = !state.fullscreen
        // 全屏播放按钮悬浮于页签栏上方：仅在预览页显示
        binding.fullscreenButton.isVisible = !state.fullscreen && state.page == MainPage.PREVIEW
        binding.fullscreenContainer.isVisible = state.fullscreen

        if (state.fullscreen != lastFullscreen) {
            lastFullscreen = state.fullscreen
            applyFullscreenSystemBars(state.fullscreen)
            // 进入全屏且处于锁定态：控制栏先显示并开始 5 秒倒计时；退出全屏取消隐藏计时
            if (state.fullscreen && state.previewLocked) {
                fullscreenControlsRevealed = true
                scheduleHideControls()
            } else if (!state.fullscreen) {
                controlsHandler.removeCallbacks(hideControlsRunnable)
            }
        }

        val previewSelected = state.page == MainPage.PREVIEW
        styleTab(binding.tabPreview, binding.tabPreviewIcon, binding.tabPreviewLabel, previewSelected)
        styleTab(binding.tabSettings, binding.tabSettingsIcon, binding.tabSettingsLabel, !previewSelected)

        val tabs = MarqueeSlot.settingsSlots
        binding.pageSettings.settingsSegment.setSelected(tabs.indexOf(state.settingsTab).coerceAtLeast(0))
        binding.pageSettings.widgetPanel.isVisible = state.settingsTab == MarqueeSlot.WIDGET
        binding.pageSettings.islandPanel.isVisible = state.settingsTab == MarqueeSlot.ISLAND
        binding.islandRefreshFab.isVisible = !state.fullscreen &&
            state.page == MainPage.SETTINGS &&
            state.settingsTab == MarqueeSlot.ISLAND
    }

    private fun styleTab(tab: View, icon: ImageView, label: TextView, selected: Boolean) {
        tab.setBackgroundResource(
            if (selected) R.drawable.bg_tab_item_on else R.drawable.bg_tab_item_off
        )
        val color = getColor(
            if (selected) com.idol.ouen.core.R.color.ios_on_primary
            else com.idol.ouen.core.R.color.ios_secondary
        )
        icon.imageTintList = ColorStateList.valueOf(color)
        label.setTextColor(color)
    }

    private fun renderPreview(state: MarqueeState) {
        val pp = binding.pagePreview
        val cfg = state.config(MarqueeSlot.PREVIEW)
        previewEditor.render(cfg)
        pp.playSwitch.setChecked(cfg.playing)

        val isImageBg = cfg.bgType == SlotConfig.BG_IMAGE
        val bg = if (isImageBg) state.previewBackground else null
        val marqueeCfg: MarqueeConfig = cfg.toMarqueeConfig().copy(background = bg)
        // 预览灯带圆角与卡片圆角一致；全屏 MarqueeView 铺满屏幕、灯带自动扩展至全屏（圆角 0）
        val previewCfg = marqueeCfg.copy(
            borderLightCornerRadiusPx = PREVIEW_CARD_RADIUS_DP * resources.displayMetrics.density
        )
        val cardHeight = pp.previewCard.height
        if (cardHeight > 0) {
            // 预览文字按卡片高度收敛：字号 sp 超过卡片可容纳值时以卡片实际高度为准
            val maxSp = cardHeight / resources.displayMetrics.scaledDensity
            pp.previewMarquee.render(previewCfg.copy(textSizeSp = min(cfg.textSizeSp, maxSp)))
        } else {
            // 首帧渲染早于布局（onStart/onResume 的状态发射先于第一次 layout），
            // 高度未知不能收敛；先按原字号渲染，布局完成后按实际高度再渲染一次。
            // 修复：重启后首帧不收敛导致与重启前显示的文字大小不一致
            pp.previewMarquee.render(previewCfg)
            if (!previewCardLayoutPending) {
                previewCardLayoutPending = true
                pp.previewCard.viewTreeObserver.addOnGlobalLayoutListener(
                    object : ViewTreeObserver.OnGlobalLayoutListener {
                        override fun onGlobalLayout() {
                            pp.previewCard.viewTreeObserver.removeOnGlobalLayoutListener(this)
                            previewCardLayoutPending = false
                            if (pp.previewCard.height > 0) {
                                lastRenderedState?.let { renderPreview(it) }
                            }
                        }
                    }
                )
            }
        }
        binding.fullscreenMarquee.render(
            marqueeCfg.copy(
                // 全屏专属宽度/圆角：仅作用于全屏显示，不影响预览
                borderLightWidthPx = cfg.fsBorderLightWidthDp * resources.displayMetrics.density,
                borderLightCornerRadiusPx = cfg.fsBorderLightRadiusDp * resources.displayMetrics.density
            )
        )

        val bgTypes = listOf(
            SlotConfig.BG_IMAGE, SlotConfig.BG_SOLID, SlotConfig.BG_GRADIENT, SlotConfig.BG_LIQUID_GLASS
        )
        pp.previewBgSegment.setSelected(bgTypes.indexOf(cfg.bgType).coerceAtLeast(0))
        pp.previewImageSection.visibility = if (isImageBg) View.VISIBLE else View.GONE
        pp.previewSolidSection.visibility =
            if (cfg.bgType == SlotConfig.BG_SOLID) View.VISIBLE else View.GONE
        pp.previewGradientSection.visibility =
            if (cfg.bgType == SlotConfig.BG_GRADIENT) View.VISIBLE else View.GONE
        previewSolidColors.render(cfg.bgSolidColor)
        previewGradientStart.render(cfg.bgGradientStart)
        previewGradientEnd.render(cfg.bgGradientEnd)
        val angles = listOf(0, 90, 135)
        pp.previewGradientAngleSegment.setSelected(angles.indexOf(cfg.bgGradientAngle).coerceAtLeast(0))

        if (bg !== lastPreviewBitmap) {
            lastPreviewBitmap = bg
            if (bg != null) {
                pp.bgThumb.visibility = View.VISIBLE
                pp.bgThumb.setImageBitmap(bg)
            } else {
                pp.bgThumb.visibility = View.GONE
                pp.bgThumb.setImageDrawable(null)
            }
        }
        pp.clearBgButton.isEnabled = cfg.backgroundUri != null
        pp.clearBgButton.alpha = if (cfg.backgroundUri != null) 1f else 0.4f

        binding.exitButton.visibility = if (state.previewLocked) View.GONE else View.VISIBLE
        binding.lockButton.setImageResource(
            if (state.previewLocked) R.drawable.ic_lock else R.drawable.ic_unlock
        )
        binding.playButton.setImageResource(
            if (cfg.playing) R.drawable.ic_pause else R.drawable.ic_play
        )

        // 锁定后连续 5 秒无操作自动隐藏解锁/播放停止图标；任意操作重新显示并重新计时
        binding.fullscreenControls.isVisible = !(state.fullscreen && state.previewLocked && !fullscreenControlsRevealed)
        // 灯带配置按钮：随控制栏显隐；锁定状态下强制隐藏（需求约束）；灯带开启时才出现
        val lightOn = cfg.borderLightEnabled
        binding.fsLightButton.isVisible = binding.fullscreenControls.isVisible &&
            state.fullscreen && lightOn && !state.previewLocked
        if (state.fullscreen && state.previewLocked) {
            if (!lastPreviewLocked) fullscreenControlsRevealed = true
            scheduleHideControls()
        } else if (lastPreviewLocked) {
            controlsHandler.removeCallbacks(hideControlsRunnable)
            fullscreenControlsRevealed = true
        }
        lastPreviewLocked = state.previewLocked
    }

    private fun renderSettingsEditors(state: MarqueeState) {
        val widgetCfg = state.config(MarqueeSlot.WIDGET)
        val islandCfg = state.config(MarqueeSlot.ISLAND)

        widgetEditor.render(widgetCfg)
        islandEditor.render(islandCfg)

        val ps = binding.pageSettings
        renderWidgetInstances(state)

        val addShape = WidgetShape.fromKey(state.widgetAddShapeKey)
        widgetSizeChips.forEach { (key, chip) ->
            val on = key == addShape.key
            chip.setBackgroundResource(
                if (on) R.drawable.bg_chip_on else R.drawable.bg_chip_off
            )
            chip.setTextColor(
                getColor(
                    if (on) com.idol.ouen.core.R.color.ios_on_primary
                    else com.idol.ouen.core.R.color.ios_label
                )
            )
        }
        ps.widgetSizeHint.text = getString(R.string.widget_size_hint_fmt, addShape.label)
        ps.addWidgetButton.text = getString(R.string.widget_add_to_desktop_fmt, addShape.label)
        ps.widgetPlaySwitch.setChecked(widgetCfg.playing)
        widgetBgColors.render(widgetCfg.widgetBgColor)
    }

    /** 渲染桌面组件实例列表与当前编辑对象提示，实例间按 appWidgetId 区分 */
    private fun renderWidgetInstances(state: MarqueeState) {
        val ps = binding.pageSettings
        if (state.widgetInstances != renderedWidgetInstances) {
            renderedWidgetInstances = state.widgetInstances
            ps.widgetInstanceRow.removeAllViews()
            widgetInstanceChips.clear()
            val density = resources.displayMetrics.density
            state.widgetInstances.forEach { inst ->
                val shape = WidgetShape.fromKey(inst.shapeKey)
                val chip = TextView(this).apply {
                    text = "${shape.label} · #${inst.widgetId}"
                    textSize = 13f
                    gravity = Gravity.CENTER
                    setPadding(
                        (12 * density).toInt(),
                        (8 * density).toInt(),
                        (12 * density).toInt(),
                        (8 * density).toInt()
                    )
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = (8 * density).toInt() }
                    setOnClickListener { vm.dispatch(MarqueeIntent.WidgetSelected(inst.widgetId)) }
                }
                widgetInstanceChips[inst.widgetId] = chip
                ps.widgetInstanceRow.addView(chip)
            }
        }
        widgetInstanceChips.forEach { (id, chip) ->
            val on = id == state.selectedWidgetId
            chip.setBackgroundResource(if (on) R.drawable.bg_chip_on else R.drawable.bg_chip_off)
            chip.setTextColor(
                getColor(
                    if (on) com.idol.ouen.core.R.color.ios_on_primary
                    else com.idol.ouen.core.R.color.ios_label
                )
            )
        }
        val hasInstances = state.widgetInstances.isNotEmpty()
        ps.widgetInstanceRow.isVisible = hasInstances
        ps.widgetInstanceHint.text = when {
            !hasInstances ->
                getString(R.string.widget_instance_empty)
            state.selectedWidgetId == null ->
                getString(R.string.widget_edit_template)
            else -> {
                val shape = state.widgetInstances
                    .firstOrNull { it.widgetId == state.selectedWidgetId }
                    ?.let { WidgetShape.fromKey(it.shapeKey).label }
                    ?: ""
                getString(R.string.widget_edit_instance_fmt, state.selectedWidgetId, shape)
            }
        }
    }

    private fun renderIslandControls(state: MarqueeState) {
        val ps = binding.pageSettings
        val cfg = state.config(MarqueeSlot.ISLAND)
        ps.islandEnableSwitch.setChecked(cfg.islandEnabled)
        ps.islandLockSwitch.setChecked(cfg.islandLocked)
        ps.islandLockSwitch.alpha = if (cfg.islandEnabled) 1f else 0.5f

        ps.islandLockHint.text = if (cfg.islandLocked) {
            getString(R.string.island_lock_hint_on)
        } else {
            getString(R.string.island_lock_hint_off)
        }

        val alpha = Color.alpha(cfg.islandBgColor)
        ps.islandAlphaSlider.setValue(alpha.toFloat())
        ps.islandAlphaValue.text = "${(alpha / 2.55f).roundToInt()}%"
        islandBgColors.render(cfg.islandBgColor)
    }

    private fun applyFullscreenSystemBars(fullscreen: Boolean) {
        if (fullscreen) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            WindowInsetsControllerCompat(window, window.decorView).apply {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            WindowInsetsControllerCompat(window, window.decorView).apply {
                show(WindowInsetsCompat.Type.systemBars())
                val light = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) !=
                    Configuration.UI_MODE_NIGHT_YES
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            }
        }
    }
}
