package com.idol.ouen.marquee.sync

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.util.Log
import com.idol.ouen.marquee.theme.AppTheme
import com.idol.ouen.marquee.theme.ThemeMode
import com.idol.ouen.marquee.ui.MainActivity

/**
 * 启动器图标同步：应用图标资源分为浅色（冷色）/ 深色（暖色）两套，
 * 由资源限定符 drawable-nodpi / drawable-night-nodpi 按系统 uiMode 自动解析。
 *
 * 为什么需要切换桌面入口别名：
 * - 部分桌面（实测 MIUI / HyperOS 3 桌面）把应用图标按桌面入口组件缓存在桌面进程内，
 *   即使系统切到深色、甚至应用被重新安装/更新，也不会重新解析 -night 资源；
 * - 实测在 Android 17（HyperOS 3）上，切换非桌面入口的占位组件（PACKAGE_CHANGED）或切换
 *   单独的占位 alias 都不会让桌面图标缓存失效，只有桌面入口组件本身变化才刷新图标。
 * 因此在系统深浅色变化时切换主界面两个 LAUNCHER 别名（MainActivityAliasLight /
 * MainActivityAliasDark，图标都指向 @drawable/ic_launcher）的启用状态，让桌面重建图标缓存；
 * 同时保留 IconRefreshProbe 切换以兼容旧版桌面的 PACKAGE_CHANGED 刷新通路。
 *
 * 任务保护：通过 activity-alias 启动后，任务记录绑定的是别名组件，直接禁用该别名会让系统
 * 结束对应任务（实测 Android 17 打开 App 时切换会直接退回桌面）。因此禁用某别名前先检查
 * 当前任务是否基于该别名，是则先用 MULTIPLE_TASK 新建以 MainActivity 为根的任务再切换；
 * 无法迁移时放弃本次切换，留待下次前台入口重试。
 *
 * 兼容性说明：
 * - 图标目标模式优先跟随应用内主题设置（AppTheme）：显式浅色/深色时桌面图标固定为对应
 *   静态图标（别名各持 ic_launcher_light / ic_launcher_dark），不随系统深浅色切换；
 *   仅「跟随系统」模式才读取系统 night 位（[Resources.getSystem] 的 Configuration，不受
 *   AppCompat setDefaultNightMode / 厂商单应用深色影响；系统 night 位未定义时才退回应用
 *   自身 Configuration）。别名图标为静态资源后，桌面进程不再按自身 uiMode 解析 -night，
 *   应用内显式主题也能正确反映到桌面图标。
 * - 监听入口：MainActivity.onResume / MainActivity.onConfigurationChanged（前台对账，可安全
 *   迁移别名任务）；Application.onConfigurationChanged 与小组件/灵动岛服务仅在应用当前没有
 *   任务时直接切换（后台服务进程场景），有任务时交给前台对账，避免误杀后台任务。
 *   Android 17 起部分配置变更默认不再重启 Activity，且后台缓存进程收不到配置变更回调，
 *   回到前台对账可补偿进程被回收或后台期间错过的切换。
 * - 应用版本变化后强制对账一次，修复更新后桌面仍缓存旧图标的问题；
 *   别名或探针切换成功后才落盘状态，失败下次入口重试。
 */
object LauncherIconSync {

    private const val TAG = "LauncherIconSync"
    private const val PREFS = "marquee_icon_sync"
    private const val KEY_APPLIED_NIGHT = "applied_night"
    private const val KEY_LAST_VERSION = "last_version"
    private const val ALIAS_LIGHT = ".ui.MainActivityAliasLight"
    private const val ALIAS_DARK = ".ui.MainActivityAliasDark"

    /**
     * 解析桌面图标当前应展示的目标模式（true = 深色图标）。
     * 应用主题为显式浅色/深色时直接跟随主题设置；「跟随系统」时读系统级
     * [Resources.getSystem] 配置，其 UI_MODE_NIGHT 位未定义时，
     * 依次退回回调传入的 Configuration 与应用自身 Configuration。
     */
    private fun isTargetNight(app: Context, config: Configuration?): Boolean {
        return when (AppTheme.current(app)) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
            ThemeMode.SYSTEM -> isSystemNight(app, config)
        }
    }

    /** 系统是否处于深色模式：优先系统级配置，night 位未定义时退回传入/应用自身 Configuration */
    private fun isSystemNight(app: Context, config: Configuration?): Boolean {
        val systemMode = Resources.getSystem().configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK
        if (systemMode == Configuration.UI_MODE_NIGHT_YES) return true
        if (systemMode == Configuration.UI_MODE_NIGHT_NO) return false

        val fallback = config ?: app.resources.configuration
        return (fallback.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    @Suppress("DEPRECATION")
    private fun versionCodeOf(context: Context): Int = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionCode
    } catch (e: Exception) {
        -1
    }

    /** 当前应用是否存在任务（前台界面或最近任务残留） */
    fun hasAppTask(context: Context): Boolean {
        val am = context.applicationContext
            .getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        return try {
            !am.appTasks.isNullOrEmpty()
        } catch (e: RuntimeException) {
            false
        }
    }

    /**
     * 目标图标模式与上次已应用到桌面的模式不一致（或应用版本刚变化）时刷新桌面图标。
     * 目标模式跟随应用主题（显式浅/深色）或系统深浅色（跟随系统），可安全重复调用。
     */
    fun syncIfNeeded(context: Context, config: Configuration? = null) {
        val app = context.applicationContext
        val night = isTargetNight(app, config)
        val target = if (night) 1 else 0
        val version = versionCodeOf(app)
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val nightMatches = prefs.getInt(KEY_APPLIED_NIGHT, -1) == target
        val versionChanged = prefs.getInt(KEY_LAST_VERSION, -1) != version
        if (nightMatches && !versionChanged) return
        // 先确认刷新触发成功再记录状态：触发失败时不落盘，后续入口可重试
        if (!applyIconForNight(context, app, night, forceRefresh = versionChanged && nightMatches)) {
            return
        }
        prefs.edit()
            .putInt(KEY_APPLIED_NIGHT, target)
            .putInt(KEY_LAST_VERSION, version)
            .apply()
    }

    /**
     * 切换桌面入口别名到目标模式，并切换占位组件触发 PACKAGE_CHANGED。
     * @param forceRefresh 模式未变但需要强制刷新（如应用更新后桌面缓存了旧图标）
     */
    private fun applyIconForNight(
        context: Context,
        app: Context,
        night: Boolean,
        forceRefresh: Boolean
    ): Boolean {
        val pm = app.packageManager
        val pkg = app.packageName
        val lightAlias = ComponentName(pkg, pkg + ALIAS_LIGHT)
        val darkAlias = ComponentName(pkg, pkg + ALIAS_DARK)
        val targetAlias = if (night) darkAlias else lightAlias
        val otherAlias = if (night) lightAlias else darkAlias
        val probe = ComponentName(app, IconRefreshProbe::class.java)
        return try {
            // 若当前任务基于即将被禁用的别名，先迁移到稳定的 MainActivity 组件，避免任务被系统结束
            if (isTaskBasedOnAlias(app, otherAlias) && !migrateTaskToMainActivity(context)) {
                return false
            }
            if (forceRefresh) {
                // 目标别名保持不变，临时启用再禁用另一个桌面别名，让桌面感知入口组件变化并重建图标缓存
                pm.setComponentEnabledSetting(
                    otherAlias,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
                pm.setComponentEnabledSetting(
                    targetAlias,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
                pm.setComponentEnabledSetting(
                    otherAlias,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            } else {
                // 先启用目标别名再禁用另一个，避免出现无桌面入口的空窗
                pm.setComponentEnabledSetting(
                    targetAlias,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
                pm.setComponentEnabledSetting(
                    otherAlias,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
            // 兼容只监听 PACKAGE_CHANGED 刷新图标的旧版桌面
            pm.setComponentEnabledSetting(
                probe,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            pm.setComponentEnabledSetting(
                probe,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
            true
        } catch (e: RuntimeException) {
            Log.w(TAG, "switch launcher icon alias failed", e)
            false
        }
    }

    /** 当前应用任务是否以指定桌面别名组件为入口 */
    private fun isTaskBasedOnAlias(app: Context, alias: ComponentName): Boolean {
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        val tasks = try {
            am.appTasks
        } catch (e: RuntimeException) {
            null
        } ?: return false
        for (task in tasks) {
            val info = task.taskInfo ?: continue
            if (info.baseIntent?.component == alias) return true
            if (info.baseActivity == alias) return true
            if (info.topActivity == alias) return true
        }
        return false
    }

    /**
     * 把基于别名的任务迁移为直接以 MainActivity 为根的新任务。
     * 返回 false 表示启动被系统限制（如后台不允许启动 Activity），调用方应放弃本次别名切换。
     */
    private fun migrateTaskToMainActivity(context: Context): Boolean {
        // MULTIPLE_TASK 保证新建独立任务（baseIntent 组件为 MainActivity）；若复用旧任务，
        // 任务 baseIntent 仍是即将被禁用的别名组件，禁用别名时旧任务仍会被系统清理
        val intent = Intent(context, MainActivity::class.java).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK
        )
        return try {
            context.startActivity(intent)
            true
        } catch (e: RuntimeException) {
            Log.w(TAG, "migrate task to MainActivity failed", e)
            false
        }
    }
}
