# i应援（IdolOuenMarquee）

iOS 27 Liquid Glass 风格的 Android 应援跑马灯 App，严格 MVI 架构 + 原生自定义 View。

- 应用名：`i应援`；applicationId / namespace：`com.idol.ouen.marquee`
- 模块 namespace：`:core` → `com.idol.ouen.core`，`:widget` → `com.idol.ouen.widget`
- 应用图标：应援灯造型 + 镂空圆润体「应援」；`drawable-nodpi/ic_launcher.png` 为浅色模式（白灰底冷色绿调 + 荧光绿字），`drawable-night-nodpi/ic_launcher.png` 为深色模式（黑底暖色 + 荧光红字），随系统深浅色自动切换
- 桌面图标同步（`sync/LauncherIconSync` + `MainActivity` 两个 LAUNCHER 别名 `MainActivityAliasLight/Dark` + `MarqueeApp` + 后台服务）：部分桌面（实测小米 HyperOS 3 / Android 17 桌面）把图标按桌面入口组件长期缓存，切系统深浅色、更新甚至重装都不会重读 `-night` 资源，仅切换非入口组件（`IconRefreshProbe`）也不能让缓存失效；因此通过切换两个桌面入口别名的启用状态刷新图标，**两个别名各持一套静态图标**（Light → `ic_launcher_light`，Dark → `ic_launcher_dark`，均放 `drawable-nodpi` 不随 night 限定符解析），图标显示哪套由别名决定：应用主题为显式浅色/深色时跟随主题设置、不随系统深浅色切换（`AppTheme.setMode` 切换后立即调用 `LauncherIconSync.syncIfNeeded` 对账），仅「跟随系统」时按 `Resources.getSystem().configuration.uiMode` 判定目标模式；保留 `IconRefreshProbe` 切换兼容旧桌面；禁用旧别名前若当前任务由该别名启动，先用 `MULTIPLE_TASK` 新建以 `MainActivity` 为根的任务再切换，避免桌面启动或前台切换时任务被系统结束；`MainActivity.onResume` / `onConfigurationChanged` 前台对账，`MarqueeApp.onConfigurationChanged` 与小组件/灵动岛服务仅在应用无任务时直接切换；应用版本变化强制对账一次，仅切换成功后落盘；设备版本 versionCode=2 / versionName=1.1
- 应用主题（参考两套图标设计，`:core` 语义色 `values/colors.xml` 浅色 + `values-night/colors.xml` 深色，所有 drawable / 自绘控件 / 弹窗统一引用 `@color/ios_*` 语义色自动切换）：
  - 浅色模式（冷色绿调，对应浅色图标）：白灰 + 浅薄荷流光背景、翡翠绿 `#0E8F72` / 薄荷绿 `#2FCB8B` / 青柠绿 `#3ED9A0` 三层主色，白玻璃卡片与绿色光斑
  - 深色模式（暖色霓虹，对应深色图标）：黑底 + 玫红 `#FF4F8B` / 珊瑚橙 `#FF8A4B` / 琥珀金 `#FFC24B` 主色，深色暖玻璃卡片与玫红/琥珀光斑，荧光红点缀
  - 主题模式切换：设置页顶部标题行右侧 `themeModeSegment`（`IosSegmentedControl`：跟随系统 / 浅色 / 深色），模式存 `marquee_theme.xml`（`theme/AppTheme`），启动时 `MarqueeApp` 应用已保存模式，切换经 `AppCompatDelegate.setDefaultNightMode` 立即重建生效（`Theme.QwMarquee` 父主题改为 `Theme.AppCompat.DayNight.NoActionBar`）；显式深/浅色独立于系统设置

## 功能

- 文本内容、文字大小（12–480sp）、文字颜色（预设色 + 自定义 RGB；所有颜色调节（文字颜色、预览纯色/渐变起止色、桌面组件背景、灵动岛背景）均通过统一 `ColorPaletteRow` + `ColorPickerDialog` 支持自定义取色，带透明度的场景额外提供透明度滑杆）
- 文字风格可多选叠加：粗体、斜体、描边、投影、霓虹发光
- 界面采用 iOS 27 Liquid Glass 视觉：柔和流光背景、半透明玻璃卡片（渐变 + 亮边 + 投影）、胶囊控件、弹窗 API 31+ 背景模糊
- 字体切换：点击「字体」行弹出通用 iOS 27 悬浮玻璃底部弹窗（`IosBottomSheetDialog`）选择，覆盖系统默认、黑体、仿宋、小篆、毛草、正楷、行书、行楷、徐静蕾；优先加载 `assets/fonts/` 下的字体文件，缺失时回退系统字族，列表项以各自字体预览
- 滚动方向：向左 / 向右 / 往返（横屏），竖屏（文字旋转 90° 向上滚动）
- 滚动速度：0.3x – 8x
- 预览页背景：支持**图片**（系统文件选择器，centerCrop 铺满）/ **纯色**（预设色 + 自定义取色）/ **渐变**（起始色、结束色分别可选预设或自定义，方向可选横向 / 纵向 / 对角线）/ **液态玻璃**（iOS 27 流光玻璃质感：白→薄荷→冰蓝对角流光渐变底 + 顶部绿光斑、底部青柠光斑、中央白色高光，明暗主题各一套色板与 `bg_ios27_background` 一致，绘制在 `MarqueeView.drawLiquidGlass` 并按 View 尺寸缓存图层）；`MarqueeConfig` 增加 `backgroundLiquidGlass`，`MarqueeView` 按背景图 > 液态玻璃 > `LinearGradient` > 纯色顺序绘制；全屏播放共用同一背景
- 全屏播放：入口按钮「全屏播放」从预览页滚动内容中剥离，悬浮在页签栏上方 20dp 处（`activity_main.xml#bottomBarContainer`，宽度与页签栏一致），仅选中预览页时显示，预览页滚动内容底部为其预留空间避免遮挡；全屏内提供退出全屏 / 播放停止 / 锁定三个按钮；锁定后隐藏退出按钮（再点锁定解除）；锁定态下控制栏连续 5 秒无操作自动隐藏（解锁图标与播放/停止图标一并隐藏，`MainActivity#scheduleHideControls`），点击全屏任意位置重新显示并重新计时，解锁后控制栏常显；按钮 elevation 14dp + 指定 ambient/spot 阴影色呈现悬浮投影；全屏 `MarqueeView` 设 `marqueeContentInset=16dp`——边界内缩约束与滚动方向垂直的方向：横排（向左/向右/往返）约束上下、文字超界时按内容区高度自适应缩小字号，竖屏约束左右、竖排文字按内容区宽度自适应缩小（`MarqueeView.cappedTextSizePx`，方向/尺寸切换重算）；滚动始终沿滚动轴全宽/全高无缝循环；内容区仅约束文字自适应大小，超出边界的字形与光晕自然绘制、不做裁剪，背景仍铺满整屏
- 全面屏沉浸式：内容延伸到状态栏/导航栏/挖孔下方，按 WindowInsets 自动避让（设置页避开系统栏、挖孔与输入法；全屏播放跑马灯铺满整屏，控制条避开手势条与横向挖孔；底部弹窗同样处理系统栏与手势条）
- 自定义 View 支持 XML 属性配置与 Android Studio 布局预览（isInEditMode 静态首帧）

## 页签与配置存储

- 主界面底部悬浮玻璃页签栏：**预览页**（原主界面全部内容）/ **设置页**；页签栏 elevation 12dp + 阴影色、容器 `clipChildren=false`（否则容器边界与子 view 重合会裁掉 elevation 阴影），与悬浮按钮、灵动岛刷新按钮一样带可见投影呈现悬浮效果
- 设置页顶部：标题行右侧主题模式切换（跟随系统 / 浅色 / 深色）+ 下方 `IosSegmentedControl` 两个子页签：**桌面组件** / **灵动岛**
- 三个跑马灯槽位（预览、桌面组件、灵动岛）**各自独立存储**：`SharedPreferences` 文件 `marquee_slot_{preview|widget|island}.xml`，`SlotConfig` 以 JSON 序列化；其中 `marquee_slot_widget.xml` 仅作为新添加桌面小组件的默认模板，**每个已添加的桌面小组件实例按 `appWidgetId` 独立存储在 `marquee_widget_<appWidgetId>.xml`**（实例配置含各自的文字/颜色/帧率/背景与 `playing` 播放状态，同尺寸多实例也完全隔离），删除组件时同步清理其配置；当前页签 / 子页签 / 选中的组件实例存 `marquee_ui_state.xml`；首次启动 `ConfigStore.ensureAllStored()` 补齐默认配置并清理旧版 `marquee_slot_negative` 遗留存储

## 桌面小组件

- 9 种尺寸：4x2、4x1、1x4、2x4、5x3、3x5、1x5、5x1、4x4（对应 9 个 `AppWidgetProvider`，`resizeMode="none"`）
- 滚动方向按实际宽高判定：宽 > 高 → 向左 / 向右；宽 < 高 → 仅竖屏；宽 = 高（±2px 容差）→ 向左 / 向右 / 竖屏；在 `onAppWidgetOptionsChanged` 时随尺寸重算
- 帧率 15–30，步进 5（`SlotConfig.normalizeFrameRate` 四舍五入到 5 的倍数）
- 离屏渲染前台服务 `MarqueeWidgetService`：`HandlerThread` + `Handler.postDelayed` 按**每个实例各自的帧率与 `playing` 状态**独立调度绘制 `MarqueeFrameRenderer` 帧（Bitmap 像素上限 60,000 控制 Binder 体积），主线程 `AppWidgetManager.updateAppWidget`；`START_STICKY` + `stopWithTask="false"` + `onTaskRemoved` 空实现，App 从最近任务移除后仍持续播放
- 文字大小 = 较窄边高度（`(min(w,h) - 2×5dp)`），内容区距组件边界 5dp
- 每个实例的配置与播放状态按 `appWidgetId` 独立读写：组件右下角播放/暂停按钮发携带 `widget_id` 的 `ACTION_TOGGLE_PLAY` 广播，Provider 仅翻转该实例的 `playing` 并刷新；点击组件画面通过 PendingIntent 携带 `widget_id` 打开 App，设置页自动定位并展示该实例配置（「桌面组件」页提供实例标签切换、播放开关，所有编辑仅保存到当前选中实例；无组件时编辑默认模板）
- 组件右下角播放/暂停按钮：点击发 `ACTION_TOGGLE_PLAY` 广播，Provider 翻转该实例 `playing` 并刷新，服务据该实例 `playing` 暂停推进，不影响其他实例；刷新经 Provider 的 `refresh()` 统一处理——服务存活时不再补画 offset=0 静态帧（避免与服务动画帧形成双渲染源导致文字快速跳动），仅在服务未运行时补静态首帧再唤起服务；`requestRefresh` 会取消挂起调度并立即重绘一帧，播放/暂停即时生效
- 桌面组件背景颜色（`SlotConfig.widgetBgColor`，默认 `#0B0B10`）：设置页提供「透」完全透明预设 + 纯色预设 + 自定义颜色/透明度滑杆；渲染时底色含 alpha 传给 `MarqueeFrameRenderer.draw`，`RemoteViews` 将根布局 `@android:id/background` 设为透明，透明时仅显示滚动文字与右下角控制按钮
- 桌面「添加到桌面（当前尺寸）」走 `AppWidgetManager.requestPinAppWidget`（API 26+），不支持时 Toast 引导到系统小组件列表

### 各厂商桌面适配

| 品牌（桌面入口） | 一键添加 `requestPinAppWidget` | 手动添加入口 | 备注 |
|---|---|---|---|
| 小米 / Redmi（小部件 → 安卓小部件） | 受 MIUI 私有 AppOp 限制，未收录第三方默认被拒 | 小部件 → 支持小部件应用 → 全部 → 安卓小部件 → i应援 | 走标准 Android AppWidget 通路：**不声明 `miuiWidget` / `miuiWidgetVersion`**（否则 MIUI 会将其归入需小米小部件平台审核的「小米小部件中心」，未上线时在「安卓小部件」原生池中也会被隐藏）；保留根布局 `@android:id/background` + 背景、`exported=true`；按规范不声明曝光刷新、不拆 `:widgetProvider` 进程 |
| vivo / iQOO（原子组件） | 不支持 | 桌面双指捏合 → 原子组件 → 搜「i应援」 | 已补齐 `vivo_widget=true`、`vivoWidgetVersion=1`、`vivo.widget.description` |
| OPPO / 一加 / 真我（插件） | 支持 | 桌面双指捏合 → 插件 | 标准 AppWidget |
| 荣耀（经典小工具）/ 华为（窗口小工具）/ 三星（小部件）/ 通用 | 不支持（通用支持） | 桌面长按 → 小部件列表 | — |

- `WidgetVendorSupport`：运行期按 `Build.BRAND/MANUFACTURER` 识别品牌，输出 `VendorWidgetGuide`（品牌说明 + 手动添加步骤 + 是否支持一键添加），不支持一键添加或回查失败时弹窗展示对应品牌步骤
- `WidgetPinHelper`：小米/OPPO 走 `requestPinAppWidget`；小米桌面会校验 MIUI 私有 AppOp「桌面快捷方式」（`MIUIOP 10017`），未收录第三方应用默认 `ignore` 且静默失败——调用后回查 `getAppWidgetIds` 数量判断是否真的添加成功，成功才提示，失败弹出小米手动步骤；清单同时声明 `com.miui.home.launcher.permission.INSTALL_WIDGET` 与 `com.android.launcher.permission.INSTALL_SHORTCUT`
- 实测（Mi 10 Pro / HyperOS 1.0，Android 13）：9 个桌面 Provider 全部注册；把 `MIUIOP(10017)` 置为 `allow` 后一键添加成功绑定到桌面（`HostId{pkg:com.miui.home}`），桌面组件动画逐帧刷新、暂停按钮翻转 `playing` 生效

## 灵动岛

- 悬浮胶囊 `DynamicIslandService`（`TYPE_APPLICATION_OVERLAY`，API 26 以下回退 `TYPE_PHONE`），默认垂直居中，宽度 = 屏幕宽度的 3/4，高度 56dp，外框描边厚度 5dp；跑马灯 `MarqueeView` 左右各内缩半个胶囊高度（圆角半径），文字仅在胶囊中间的矩形区域内滚动，不进入两端圆角
- 未锁定：可上下拖动，松手将偏移写入 `islandOffsetY`；锁定：`FLAG_NOT_TOUCHABLE` 点击穿透到下方区域 + 位置固定；重新开启或重启 App 时恢复上次固定位置
- 背景色支持透明：7 个预设色点 + 自定义取色（保留当前透明度）+ 透明度滑杆（改 alpha 位），透传 `transparentBackground = true` 给 `MarqueeView`，`GradientDrawable` 圆角胶囊 + 亮边（alpha 为 0 时隐藏描边）
- 灵动岛配置页圆形纯图标悬浮刷新按钮（`activity_main.xml#islandRefreshFab`，52dp 圆形 `bg_fab_circle`，24dp `ic_refresh`，elevation 12dp + 阴影色，仅在设置页灵动岛子页签显示）：点击派发 `IslandRefreshRequested`，保存最新配置并立即调用 `DynamicIslandService.sync` 刷新悬浮窗，Toast 提示结果；未开启或未授权时提示原因
- 设置页「开启灵动岛」需 `SYSTEM_ALERT_WINDOW` 悬浮窗权限，未授权时弹确认框跳转授权，回到页面后自动续开

## Service 版本适配

- Android 8+：`startForegroundService` + 通知渠道（`marquee_widget` / `marquee_island`）
- Android 10+：`android:foregroundServiceType="dataSync"`，`ServiceCompat.startForeground(..., FOREGROUND_SERVICE_TYPE_DATA_SYNC)`
- Android 12+：`PendingIntent` 统一 `FLAG_IMMUTABLE`
- Android 13+：`POST_NOTIFICATIONS` 运行时申请（首启预览页时请求）
- Android 14+：Manifest 声明 `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_DATA_SYNC`
- 通知：`MarqueeNotifications` 统一构建，ongoing / onlyAlertOnce / 低优先级

## MVI 架构

```
ui/MainActivity ──Intent──▶ mvi/MarqueeViewModel ──▶ mvi/MarqueeReducer（纯函数）
      ▲                            │
      └────────State/Effect────────┘
```

- `mvi/MarqueeContract.kt`：State / Intent / Effect 契约
- `mvi/MarqueeReducer.kt`：纯函数状态迁移，无 Android 依赖
- `mvi/MarqueeViewModel.kt`：StateFlow + Effect Channel，异步解码背景图
- `core/`：通用基础能力模块（`:core`）
  - `core/.../ui/base/BaseActivity.kt`：泛型基类 `BaseActivity<Binding : ViewBinding>`，统一 inflate / setContentView / 销毁置空，子类只需提供 `bindingInflater`；默认开启全面屏沉浸式（透明系统栏、`decorFitsSystemWindows=false`、挖孔区域延伸、深浅色图标可配）
  - `core/.../ui/ios/`：iOS 风格通用组件——分段选择器、开关、滑杆、确认弹窗、底部弹窗（`IosBottomSheetDialog` + `IosSheetItem`，支持标题/副标题/自定义字体/禁用项/单选对勾/操作菜单，`Builder` 或 `show()` 两种用法）
- `app/ui/MainActivity.kt`：继承 `BaseActivity<ActivityMainBinding>`，只发 Intent、只渲染 State，不持业务逻辑；控件访问统一走 ViewBinding（`buildFeatures.viewBinding` 已开启）
- `app/ui/SlotEditorController.kt`：通用槽位编辑器（文本/字体/字号/风格/颜色/方向/速度/帧率），预览、桌面组件、灵动岛三处复用，`include @+id/xxxEditor` 绑定
- `app/ui/ColorPaletteRow.kt`：通用调色板行（预设圆点含透明「透」样式 + “+” 自定义入口，支持保留 alpha 或含 alpha 取色）与 `ColorPickerDialog`（RGB + 可选透明度滑杆弹窗）
- `app/data/MarqueeSlot.kt` / `SlotConfig.kt` / `ConfigStore.kt`：三槽位定义、配置模型与独立持久化
- `app/appwidget/`：`WidgetShape`（9 种尺寸、方向规则）、`WidgetRenderer`（离屏帧渲染 + RemoteViews）、`BaseMarqueeWidgetProvider`（9 个 Provider）、`MarqueeWidgetService`（前台渲染服务）、`WidgetVendorSupport`（品牌识别与手动添加说明）
- `app/island/DynamicIslandService.kt`：灵动岛悬浮窗服务（拖动/锁定穿透/透明/位置记忆）
- `widget/MarqueeFrameRenderer.kt`：与 `MarqueeView` 共享字体/风格/滚动算法的离屏帧渲染器，供小组件服务逐帧绘制
- `widget/MarqueeView.kt`：抽离的跑马灯组件，原生自定义 View，纯渲染（Canvas 动画），可独立复用
- `widget/MarqueeFonts.kt`：字体加载与缓存（assets 字体优先、系统字族回退，按字体+粗斜体缓存 Typeface）
- `widget/src/main/assets/fonts/`：内置毛草（云峰飞云体）、正楷（阿里妈妈东方大楷）、行书（鸿雷行书简体）、小篆（崇羲篆体，简体自动映射繁体篆形）、行楷（啬庐支离行楷）与徐静蕾（方正静蕾体）6 款字体，其余字体按同名文件放入即可启用，详见目录内 README
- 选择本机图片前会先弹出 iOS 风格确认弹窗（`IosAlertDialog`），用户点「允许」后才发起图片访问请求

## XML 用法（支持预览）

```xml
<com.idol.ouen.widget.MarqueeView
    android:layout_width="match_parent"
    android:layout_height="120dp"
    app:marqueeText="Hello"
    app:marqueeTextSize="40sp"
    app:marqueeTextColor="#FFCC00"
    app:marqueeTextStyle="bold|neon"
    app:marqueeFont="zhengkai"
    app:marqueeDirection="left"
    app:marqueeSpeed="2"
    app:marqueePlaying="true" />
```

`marqueeTextStyle` 为 flag，可 `|` 叠加：bold / italic / stroke / shadow / neon。
`marqueeFont` 取值：system / heiti / fangsong / xiaozhuan / maocao / zhengkai / xingshu / xingkai / xujinglei。

## 构建

- AGP 8.11.1 + Kotlin 1.9.22 + Gradle 8.14，compileSdk 34 / minSdk 24 / buildTools 35.0.0
- 构建脚本使用 Kotlin DSL + Version Catalog（`gradle/libs.versions.toml`）
- JDK 17（如 `C:\Users\Admin\.jdks\ms-17.0.18`）
- 首次构建需联网补齐 AGP 传递依赖（Google / MavenCentral），之后可离线

```bash
JAVA_HOME="C:/Users/Admin/.jdks/ms-17.0.18" ./gradlew clean :app:assembleDebug
```

也可直接用 Android Studio 打开本目录构建运行。

产物：`app/build/outputs/apk/debug/app-debug.apk`
## 全面屏沉浸式适配

- `BaseActivity` 默认开启 edge-to-edge：透明状态栏/导航栏、关闭对比度遮罩、挖孔区域延伸（API 30+ ALWAYS / API 28+ SHORT_EDGES），并按 `lightSystemBarIcons` 控制图标深浅；子类可用 `edgeToEdge = false` 关闭
- `MainActivity` 通过 `ViewCompat.setOnApplyWindowInsetsListener` 统一避让：设置页 padding 避开 systemBars + displayCutout + mandatorySystemGestures 与 IME；全屏控制条按安全区调整左右/底部边距；全屏播放时隐藏系统栏（上滑临时呼出），跑马灯铺满整屏
- `IosBottomSheetDialog` 窗口同样 edge-to-edge，根布局按安全区 padding 让悬浮面板避开手势条/导航栏/挖孔
- Manifest 增加 `windowSoftInputMode="adjustResize"`，主题窗口背景改为流光背景并设透明系统栏
