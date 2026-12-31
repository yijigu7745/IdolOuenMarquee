package com.idol.ouen.marquee.theme

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.idol.ouen.marquee.sync.LauncherIconSync

/** 应用主题模式：深色 / 浅色 / 跟随系统 */
enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色"),
    DARK("dark", "深色");

    val delegateMode: Int
        get() = when (this) {
            SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            DARK -> AppCompatDelegate.MODE_NIGHT_YES
        }
}

/**
 * 主题模式持久化与应用：
 * - 独立存储在 marquee_theme.xml，默认跟随系统；
 * - 通过 [AppCompatDelegate.setDefaultNightMode] 让全 App 按深/浅色重新解析资源
 *   （浅色=冷色绿调、深色=暖色霓虹，见 core values / values-night colors.xml）。
 */
object AppTheme {

    private const val PREFS = "marquee_theme"
    private const val KEY_MODE = "theme_mode"

    fun current(context: Context): ThemeMode {
        val key = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_MODE, ThemeMode.SYSTEM.key)
        return ThemeMode.entries.firstOrNull { it.key == key } ?: ThemeMode.SYSTEM
    }

    /** 启动时应用已保存的模式（创建任何 Activity 之前调用） */
    fun applySaved(context: Context) {
        val mode = current(context)
        if (AppCompatDelegate.getDefaultNightMode() != mode.delegateMode) {
            AppCompatDelegate.setDefaultNightMode(mode.delegateMode)
        }
    }

    /**
     * 切换并持久化主题模式；模式变化时 AppCompat 会自动重建界面应用新主题。
     * 桌面图标目标模式随主题变化（显式浅/深色固定对应图标、不再随系统切换），
     * 切换后立即对账刷新桌面图标；跟随系统时目标模式不变，对账内会自动跳过。
     */
    fun setMode(context: Context, mode: ThemeMode) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_MODE, mode.key).apply()
        AppCompatDelegate.setDefaultNightMode(mode.delegateMode)
        LauncherIconSync.syncIfNeeded(context)
    }
}
