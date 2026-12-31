package com.idol.ouen.core.ui.base

import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.viewbinding.ViewBinding

/**
 * 泛型基类：统一 ViewBinding 的 inflate 与 setContentView，
 * 并默认开启全面屏沉浸式（内容延伸到状态栏、导航栏、挖孔/刘海区域下方）。
 * 子类只需提供 [bindingInflater]，通过 [binding] 访问控件；
 * 系统栏/挖孔避让由子类按 WindowInsets 自行处理。
 */
abstract class BaseActivity<Binding : ViewBinding> : AppCompatActivity() {

    private var _binding: Binding? = null

    /** 仅在 onCreate 之后、onDestroy 之前可用 */
    protected val binding: Binding
        get() = requireNotNull(_binding) { "ViewBinding 尚未初始化或已销毁" }

    /** 子类提供绑定类的 inflate 方法引用，如 ActivityMainBinding::inflate */
    protected abstract val bindingInflater: (android.view.LayoutInflater) -> Binding

    /** 是否开启全面屏沉浸式；设为 false 时退回系统自动避让模式 */
    protected open val edgeToEdge: Boolean = true

    /** 状态栏/导航栏图标是否为深色（浅色背景用 true；默认随深浅色主题自动切换） */
    protected open val lightSystemBarIcons: Boolean
        get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) !=
            Configuration.UI_MODE_NIGHT_YES

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (edgeToEdge) applyEdgeToEdge()
        _binding = bindingInflater(layoutInflater)
        setContentView(binding.root)
    }

    /**
     * 全面屏适配：
     * - 关闭 decor 自动避让，内容铺满整块屏幕；
     * - 状态栏/导航栏透明并关闭系统对比度遮罩；
     * - 挖孔/刘海区域允许内容延伸（API 30+ ALWAYS，API 28+ SHORT_EDGES）；
     * - 按 [lightSystemBarIcons] 设置系统栏图标深浅。
     */
    private fun applyEdgeToEdge() {
        WindowCompat.setDecorFitsSystemWindows(window, false)

        @Suppress("DEPRECATION")
        run {
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }

        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = lightSystemBarIcons
            isAppearanceLightNavigationBars = lightSystemBarIcons
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        _binding = null
    }
}
