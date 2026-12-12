package com.rimu.toolbox.data

/** 网络不可用、接口改版、被限流时的内置兜底数据，保证 App 不白屏 */
object Fallback {

    val news = listOf(
        NewsItem("「地脉移涌」活动：「藏金之花」「启示之花」双倍掉落", "2026/12/05", "00000002", category = "活动"),
        NewsItem("她的「枷锁」、她的「慈爱」——安娜丝塔夏轶事", "2026/12/05", "00000001", category = "资讯"),
        NewsItem("7.2 版本活动祈愿预告", "2026/11/23", "00000003", category = "公告"),
    )

    val panel = EnkaPanel(
        nickname = "旅行者（离线示例）",
        level = 60,
        worldLevel = 8,
        abyss = "12-3",
        ttlSeconds = 300,
        characters = listOf(
            EnkaCharacter(10000002, "神里绫华", 90, 90, 5, 42.6, 88, 30, 0),
            EnkaCharacter(10000050, "雷电将军", 90, 90, 5, 38.2, 84, 27, 2),
            EnkaCharacter(10000046, "枫原万叶", 90, 80, 4, 35.1, 79, 24, 0),
        ),
    )

    val releases = listOf(
        ReleaseInfo(
            tag = "v0.2.27",
            name = "0.2.27 · 主题层与骨架重构 / 模糊记忆 / 指示器预留位置",
            body = "· 修复「App 重启后模糊会自动关闭」：撤销 0.2.25 的会话态安全网，Prefs.init 启动直接读 sp.getBoolean("blur_effect", false)；模糊层级与位置已在前两版修好且不再闪退，设置页写入仍是全局 Compose 状态 + sp 双写\n· 按用户确认的范围重构「主题层 + 主界面骨架」：新增 ui/ThemeState.kt，集中式 ThemeState 快照 + LocalThemeState，照 InstallerX 的 InstallerTheme / staticCompositionLocalOf 方案；RimuTheme 改为无参、自己订阅 Prefs 全部全局状态并下发快照，骨架层统一通过 RimuTheme.xxx 只读访问，不再由 RimuApp 逐项传 8 个参数、也不再散落读 Prefs.xxxState\n· RimuTheme 同上游引入 movableContentOf：主题切换时把内容整体搬家不重建 composition，减少「换个主题色页面状态被重置」这类反复出现的问题；controller 仍是官方 ThemeController（Monet 路径显式读 system_accent1_500），纯黑只覆盖 surface\n· 上游 InstallerTheme 同时支持 material3 引擎与 MIUIX UI 版本，本工程按之前约定排除 UI 引擎 / MIUIX UI 版本，只保留 Miuix 分支，不引入 material3 依赖\n· App.kt 骨架对齐 InstallerX SettingsCompactLayout：Scaffold / TopAppBar / NavigationBar / HorizontalPager 与 backdrop 层级保持 0.2.26 对齐结果（悬浮模式仍不传 bottomBar，这是 0.2.9 验证过的去背景修复，不照搬上游把浮动栏放进 bottomBar 槽的写法）；导航栈与其它业务页未动\n· 主题设置：把「Miuix」分组的设置项全部合并进「主题风格」分组的同一张 Card（启用悬浮底栏 / 主题模式 / AMOLED 纯黑背景 / 启用模糊 / 自定义颜色 / 动态颜色 / 调色板样式 / 颜色规格），移除底部「启用模糊需 Android 13 及以上…纯黑背景优先于动态颜色生成的背景色」两行说明；色板下的说明保留\n· 首页下拉刷新指示器恢复官方默认颜色：InfiniteProgressIndicator 不再传 color（官方默认 Color.Gray），此前取 MiuixTheme.colorScheme.primary 会随主题主色变化\n· 为指示器预留显示位置：删掉叠在内容上方的 align(TopCenter) 浮层，改为滚动列顶部一段 animateDpAsState(0→28dp) 的专属空间，指示器画在其中，内容自然下移/上移，不再覆盖任何卡片或文字；0.2.26 的「停 0.5s 再上移界面」与跟手 spring/tween 保留\n· 模糊效果位置修正并重构顶栏/底栏：参考 InstallerX-Revived 的 SettingsCompactLayout / InstallerMiuixTopAppBar / SettingsPagerContent，把 layerBackdrop 从外层 fillMaxSize Box 改挂到 HorizontalPager 自身，捕获层与内容同一坐标系，解决采样内容整体偏移\n· 通栏底栏改成上游同款 Box(textureBlur + background(barColor)) { NavigationBar(color=barColor) } 结构，模糊画在栏体容器上；顶栏照 InstallerMiuixTopAppBar 非 useOs4 分支，模糊直接挂 TopAppBar modifier\n· 悬浮底栏仍是官方 FloatingNavigationBar 叠加在 content，位于捕获层之外；未引入上游 FloatingBottomBar 的 liquid glass / tabsBackdrop 组合采样（本项目用的不是那个自绘组件）\n· 下拉刷新转圈调小：官方 InfiniteProgressIndicator 内部 .size(20.dp) 会覆盖外部 Modifier.size，0.2.24 传的 28.dp 其实未生效；改用 graphicsLayer 缩放视觉到约 14.4dp，不依赖 rc04 是否暴露 size 参数\n· 指示器直接嵌入界面：删掉 shadow + clip(CircleShape) + background(surface) + padding(10.dp) 的圆形悬浮胶囊，只保留跟手位移\n· 加载成功后停留 0.5s 再上移界面：刷新期间用 holdOffset 保持下拉位移、指示器继续转，finally 里 delay(500) 后归零；跟手阶段高刚度 spring，恢复阶段 tween(260) 平滑上移\n· 方案 3 受控恢复模糊：结合用户提供的 Miuix 官方源码（miuix-blur）与 InstallerX-Revived 源码定位闪退真因。官方 LayerBackdrop.shouldSkipSampling 要求 \"Place consumers outside the layerBackdrop capture\"，官方中文文档也写明「如果采样源由祖先捕获或正在录制，Miuix 会跳过该次采样」；InstallerX 的 InstallerMiuixBackdropSurface 把 layerBackdrop 放在 Scaffold content 内层，顶栏/底栏都在捕获层外。此前本工程把 layerBackdrop 挂在 body 外层 Box，悬浮底栏的 textureBlur 落在捕获层内部，自采样/录制中图层再绘制触发 RenderEffect 链路异常\n· 修复：App.kt 拆成两层 Box，捕获层只包 HorizontalPager 内容；TopAppBar / NavigationBar / FloatingNavigationBar 三个 textureBlur 消费者全部位于捕获层之外，与官方和 InstallerX 一致\n· 受控安全网：模糊开关改为「会话态」，Prefs.init 启动一律不读持久化的 true（sp 仍由 blurEffect 写入）。万一仍崩，重启自动回到不透明栏且必能进 App；需要记忆开关时把该行改回 sp.getBoolean(\"blur_effect\", false) 即可。不加回 0.2.22 的崩溃自愈（按要求已撤销）\n· 能力门控仍为 SDK_INT >= 33（等价官方 isRuntimeShaderSupported），依赖 / 设置面板「启用模糊」开关 / Backdrop.kt 全部保留\n· 首页下拉刷新的加载转圈动画改用 InstallerX-Revived 解析软件包（InstallerStage.Resolving / Analysing）时采用的 Miuix 官方组件 InfiniteProgressIndicator，来源：MiuixInstallerPage.kt → LoadingContent.kt / InstallPreparingContent.kt / MiuixBlockingLoadingDialog.kt。形态是「圆环 + 绕圈小点 + 无限旋转」，替换此前 Canvas 自绘的细环/中心点/渐变亮弧\n· 保留跟手显现：progress 用 graphicsLayer 控制透明度与轻微缩放，refreshing 时全显持续旋转；颜色取 Miuix 主色，跟随主题/莫奈/预设色\n· 与上游一致只传 color，不引用较新版本的 size / strokeWidth / orbitingDotSize 常量，避免 rc04 上 Unresolved reference\n· 模糊生效链路维持 0.2.23 诊断版的停用状态（不崩），依赖、设置面板开关、Backdrop.kt 都保留，未自行恢复或删除\n· 诊断版：用户确认此前那份崩溃栈是旧日志、本次崩溃未正确产生日志，故撤销 0.2.22 因日志加的「崩溃自愈」（未捕获异常时自动关闭 blur_effect）；崩溃日志落盘功能保留\n· 按要求临时停用模糊生效链路（App.kt 的 rememberBlurBackdrop 传 false，backdrop 恒 null，运行时完全不接触任何 blur API），用于验证闪退是否由模糊引起；miuix-blur-android 依赖、设置面板「启用模糊」开关、Backdrop.kt 工具文件全部保留，一行即可恢复\n· 用用户提供的 InstallerX-Revived-main 源码照搬主题设置面板：设置项名称与描述逐字取自 values-zh-rCN/strings.xml，组件类型与上游 MiuixThemeSettingsPage 一致（SmallTitle + Card 分组、WindowSpinnerPreference 单选、BasicComponent + Switch 开关行、Card 内色板网格、AnimatedVisibility 条件展开）\n· 修复「打开模糊直接闪退且无法再次启动」：根因是 0.2.21 直接 rememberLayerBackdrop() 不带 onDraw，内容层透明像素导致官方 blur 采样异常。现照搬 InstallerX 的 ui/theme/Backdrop.kt，先 drawRect(surfaceColor) 再 drawContent()，并给 textureBlur 传 80% surface 混合色；backdrop 为 null 时整条链路不接触任何 blur API\n· 增加崩溃自愈：未捕获异常发生时自动关掉已持久化的 blur_effect，保证下次能启动并查看「更多 → 使用说明 → 最近一次崩溃日志」，不再出现开了模糊就再也进不去\n· 修复「背景仍未莫奈取色」：0.2.21 把 keyColor 传 null 让库自己读壁纸，rc04 这条路径没生成整套 Monet 配色。现照搬 InstallerX 显式读 android.R.color.system_accent1_500 传给 ThemeController 并传 isDark，官方生成整套配色，background / surface 一起变\n· 修复「调整预设颜色没有反应」：照搬 InstallerX 的自定义颜色 / 动态颜色两级模型，动态颜色关闭时 keyColor = 预设种子色，点色板立即重建 controller 生效；动态颜色开启时色板按上游条件隐藏\n· 纯黑背景改为只把 surface 覆盖成黑色（colors.copy），不再整块绕过 controller，动态色其余角色保留\n· 编译修复：RectangleShape 正确包是 androidx.compose.ui.graphics（不是 foundation.shape）；设置页说明文字里的换行改成 \\n 转义，避免 Kotlin 字符串跨行语法错；miuix-blur 声明 minSdk 33 与项目 26 冲突，用 AGP 官方 suggestion 的 <uses-sdk tools:overrideLibrary=\"top.yukonga.miuix.kmp.blur\" /> 放行，minSdk 保持 26，运行时仍由 SDK_INT >= 33 门控\n· 移除「隐藏桌面图标」功能：删掉 AppIcon.kt、SecretCodeReceiver.kt 与 .Launcher activity-alias，LAUNCHER intent-filter 还原到 MainActivity，恢复成 0.2.19 的 Manifest 结构\n· 主题内核切到 Miuix 官方 ThemeController：动态取色用 ColorSchemeMode.Monet* + keyColor=null（系统壁纸），官方生成整套配色，**主界面 background / surface 一起跟着莫奈变**，修掉之前只换主色、背景不变的问题\n· 新增「纯黑背景」：深色态强制纯黑 surface/background，优先于莫奈生成的背景色，设置页写明该优先关系；主色仍可随莫奈变化\n· 新增「调色板样式」（10 个官方 ThemePaletteStyle 枚举）与「颜色规格」（Spec2021 / Spec2025），直接传给 ThemeController 的 paletteStyle / colorSpec，不做自绘算法\n· 模糊效果改为顶栏与底栏模糊：接入官方 miuix-blur 的 rememberLayerBackdrop / layerBackdrop / textureBlur，内容层作采样源，TopAppBar / NavigationBar / FloatingNavigationBar 透明化后叠模糊；不再给主界面背景加渐变模糊\n· miuix-blur 硬下限 API 33（RuntimeShader），用 Build.VERSION.SDK_INT >= 33 门控（与官方 isRuntimeShaderSupported() 的 Android 判定一致），低版本自动回退不透明栏、不闪退\n· 新增官方模块 miuix-preference-android / miuix-blur-android 两个依赖，版本沿用 0.9.5-rc04，未动 AGP / Kotlin\n· 按用户口径，InstallerX 主题页「完全照搬名称与描述、组件类型」本版暂缓，先交付简易可用设置面板；「MIUIX UI版本」按约定先不实现\n· 按 InstallerX-Revived 主题章节重构整个主题设置页：外观模式（主题模式锚定下拉 + 动态取色开关）、主题颜色（8 色手动主题色板）、界面效果（模糊效果 / 悬浮底栏）、桌面图标（隐藏图标 + 拨号代码 *#*#46789#*#* 恢复）\n· 按需排除四项：UI 引擎、多彩对话框、预测性返回动画、为安装应用获取系统图标；预测性返回仍由 Manifest enableOnBackInvokedCallback + NavDisplay 保持开启且不提供开关\n· 动态取色用 Android 12+ 系统壁纸 accent1_500，手动主题色通过官方 lightColorScheme/darkColorScheme(primary=...) 注入，Miuix 全组件（Switch/Checkbox/按钮/选中态）跟着换色；不引入 ThemeController，避免版本 API 风险\n· 模糊效果用主色径向渐变 + Modifier.blur 铺在内容底层，卡片与顶/底栏仍是 Miuix 官方组件\n· 桌面图标改用 activity-alias .Launcher，隐藏时只禁用别名；SecretCodeReceiver 监听 android_secret_code://46789 恢复图标并拉起主界面\n· 主题设置全部走 Prefs 全局 Compose 状态 + sp 双写，设置页一改 RimuTheme 立即重组\n· 收起态圆形 FAB 从 56×56 缩到 48×48dp（shape 24dp、图标 22dp），窗口与容器布局同步；纯 View 降级圆角 24dp\n· 悬浮窗菜单新增「重载」：销毁旧 WebView 实例并重新走打开流程 loadUrl(URL)，不是 WebView.reload() 那种刷新当前页，JS 状态与地图标记全部重置；窗口尺寸位置不变\n· 菜单顺序固定为：收起 / 全屏 / 重载 / 关闭 / 调整大小 / 恢复默认大小 / 浏览器打开\n· 复核底部 Tab 栏：通栏模式用 Miuix NavigationBar + NavigationBarItem，悬浮模式用 Miuix FloatingNavigationBar + FloatingNavigationBarItem，全库无 material3 导航栏组件\n· 三个 Tab 图标改为 Miuix 图标库 HomeScreen（首页）/ Item（工具）/ AppSettings（更多）；首页顶栏「板块排序」仍用 Settings\n· 顶栏收起按钮图标改成 Miuix 图标库 ZoomOut（top.yukonga.miuix.kmp.icon.symbol.ZoomOut），仍是同一个 28dp IconButton / 18dp 图标；纯 View 降级路径用 ⊖ 近似\n· 收起态「‹ 展开地图」文字胶囊换成 Miuix 官方 FloatingActionButton 圆形悬浮按钮（56×56dp、RoundedCornerShape(28.dp)）+ MapAlbum 图标（top.yukonga.miuix.kmp.icon.symbol.MapAlbum）\n· 圆形按钮走与顶栏相同的 Activity owner ComposeView 方案，容器 onInterceptTouchEvent 拦截全部触摸交给外层 OnTouchListener，拖动移窗 / 轻点展开两项行为完全保留；拿不到 Activity 时降级为圆形主色底 + ◎ 的纯 View 按钮\n· 收起时窗口缩到 56×56dp、根背景设透明、阴影归零，避免方角白底从圆形按钮后露出；展开时恢复白底与 4dp 阴影\n· 顶栏 20dp → 30dp（增加 10dp）；收起按钮恢复 28dp 容器 / 18dp 图标，两端各 34dp 放行区，Compose 与纯 View 降级路径一致\n· 顶栏右上角新增「关闭」按钮，与左侧收起按钮完全同款 Miuix IconButton（28dp 容器 / 18dp 图标），图标用 Compose ImageVector.Builder 画的极简 X，不依赖未验证的图标库常量；点击等价于菜单里的「关闭」，销毁 WebView 实例但保留应用数据缓存\n· BarRoot 手势改为「两端放行、中间拦截」，两端按钮可点，中间横条仍可轻点弹菜单 / 拖动移窗\n· 移除小窗菜单「全屏」按钮的蓝色主色背景，全部菜单项统一为同一套半透明蓝字 chip\n· 移除 0.2.15 的「不遮挡通知 / 系统小窗」开关与 TYPE_APPLICATION_PANEL 兼容模式（需保持前台、退后台窗口即消失，体验差）；恢复单一 TYPE_APPLICATION_OVERLAY\n· 参考 Capsulyric 桌面歌词悬浮窗：透明小窗 + FLAG_NOT_FOCUSABLE / NOT_TOUCH_MODAL 不抢焦点不吞触摸 + LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER + API 30 公开 setFitInsetsTypes/setFitInsetsSides 让系统栏与挖孔 insets 生效 + 阴影 12dp→4dp + dimAmount=0，视觉与交互上不再压住系统界面；拖动位置依旧不设限（不恢复 clampPos）\n· 说明：Capsulyric 的 Live Update / 超级岛是系统 UI 渲染（需 Android 16+ / HyperOS 3.0+ / Root 或 Shizuku），无法承载网页；Android 窗口层级决定 overlay(2038) 仍高于 TYPE_TOAST(2005)，这点没有公开 API 可绕，本版是按桌面歌词那套浮窗做法把遮挡感降到最低\n· 编译修复：AGP 9.2.1 的 *.gradle.plugin marker 在 CI 仓库同步滞后，报 Plugin not found；settings.gradle.kts 里把 com.android.application 直接映射到已验证可拉的实现 artifact com.android.tools.build:gradle:9.2.1，并把 google() 提到第一位 + dl.google.com 直连兜底。kotlin.compose 维持标准解析不动，版本号不变\n· 顶栏高度 30dp → 20dp（减小 10dp）；收起按钮 28dp→18dp 容器 / 18dp→13dp 图标、右侧等宽占位同步缩小，左侧触摸放行区 34dp→22dp，Compose 与纯 View 降级两条路径一致。webHost / 菜单的 topMargin 跟随 barH 自动变小\n· 取消窗口圆角：原先窗口 root 是 18dp 圆角白底，但顶栏深色带（#991C1F26）是方形且铺满整宽，方角凸出在圆角轮廓之外，形成顶部两角那块「黑色半透明直角」。统一成方角后两者完全贴合，直角消失；菜单 / 贴边把手 / 尺寸把手是独立圆角浮层，不受影响\n· 顶栏 20dp 内仍保留居中 40×4dp 圆角短横条拖动柄，轻点弹菜单、拖动移窗不变\n· 去除悬浮窗拖动位置限制：删掉 clampPos，顶栏、贴边把手、尺寸把手、收起/展开、恢复默认大小全部不再把窗口夹在「状态栏以下 / 屏幕以内」，可拖到任意位置、贴边甚至部分移出屏幕\n· 新增「不遮挡通知 / 系统小窗」菜单项：把窗口从 TYPE_APPLICATION_OVERLAY(2038) 降到 TYPE_APPLICATION_PANEL(1000 应用层) + Activity token，层级低于 TYPE_TOAST(2005) 与系统自由小窗装饰，不再压住它们；切换会重建窗口但 MapWebView 实例复用、网页不重载；系统拒绝 panel 时自动回退 overlay，绝不闪退\n· 注意：Android 窗口层级决定「桌面可见的跨应用浮层」与「不遮挡 toast/小窗」不能同时成立。兼容模式需保持日暮工具箱在前台或小窗中，App 完全退后台时窗口随 Activity 隐藏；默认仍用 overlay 保证桌面悬浮可用\n· 无论哪种模式都保留 FLAG_NOT_FOCUSABLE + FLAG_NOT_TOUCH_MODAL：即便视觉重叠，窗口外触摸仍透传给下层，系统小窗不受交互拦截\n· 顶栏改成小米自由小窗同款：半透明深色顶带 + 居中 40×4dp 圆角短横条拖动柄（轻点弹菜单 / 拖动移动窗口），删除原来的列表手柄图标；Compose 与纯 View 降级两条路径同步\n· 真因定位（靠「使用说明 → 最近一次崩溃日志」拿到栈）：WindowRecomposer 绑在窗口最顶层 root View 上，attach 时从 findRootView() 查 ViewTreeLifecycleOwner；0.2.13 只给 ComposeView 自己设了 owner，窗口 root 没设 → IllegalStateException: ViewTreeLifecycleOwner not found from FrameLayout{0,0-0,0} → 直接闪退\n· 现在在 WindowManager.addView 之前，把 Activity 级 LifecycleOwner / ViewModelStoreOwner / SavedStateRegistryOwner 注入到窗口根 FrameLayout（BarRoot 与 ComposeView 再各注入一份作双保险）；三个 setter 全部成功即视为注入完成\n· 编译修复：去掉无法解析的 findViewTreeLifecycleOwner 回读（当前 lifecycle 版本无此可解析顶层扩展），setter 与 getter 操作同一 ViewTree tag，注入结果直接作为 ownersReady\n· 注入失败则强制走纯 View 顶栏，不再创建 ComposeView，彻底杜绝 attach 期闪退\n· 0.2.13 的 Activity owner 改造、降级兜底、崩溃日志落盘继续使用说明页保留\n· 修复打开空荧酒馆直接闪退：根因是 0.2.12 把 ComposeView 用 applicationContext 创建，并自建 LifecycleRegistry / SavedStateRegistryController。ComposeView 官方文档要求宿主提供 Activity 级三个 owner，独立 overlay 窗口里自造的那套会崩。现改为解包出 ComponentActivity，直接用 Activity 自身的 LifecycleOwner / ViewModelStoreOwner / SavedStateRegistryOwner，组合策略设 DisposeOnDetachedFromWindow\n· 顶栏构造加 runCatching 降级：拿不到 Activity 或 Compose 构造失败时自动切到纯 View 顶栏，绝不闪退；FloatingMap.show 整体包 try/catch，失败只 toast 不崩进程\n· 新增崩溃栈落盘：万一仍闪退，「更多 → 使用说明 → 最近一次崩溃日志」可直接查看并截图反馈，支持一键清空\n· 全屏 ↔ 小窗切换不再重载页面：新增 MapWebView 单例，两边共用唯一 WebView，切换只把 View 从旧 parent 移到新 parent，不重新 loadUrl / destroy；地图标记、滚动位置、登录态全程保留\n· 悬浮窗顶栏高度 44dp → 30dp，删除「≡ 空荧酒馆 · 点我出菜单」文案；改用 Miuix 原生 IconButton + SmallWindowFold 图标（收起）和 Miuix Icon + DrawerListHandle 图标（拖动手柄）。点手柄弹菜单、拖手柄移动窗口\n· 全屏页右上「回小窗」图标换成 Miuix 图标库 SmallWindow（大矩形套小矩形的小窗符号）\n· 资讯缩略图改固定 96×56dp 框，图片按各自原图比例 Fit 完整显示，右侧标题起始位置统一，不再前后错 1~2 个字\n· 空荧酒馆全屏页右上角新增「回小窗」：与左上返回完全相同的 Miuix IconButton，仅图标无文本，点击把当前网页带回悬浮小窗\n· 悬浮窗去掉 FLAG_LAYOUT_NO_LIMITS 并手动把 y 限制在状态栏以下，加 FLAG_NOT_TOUCH_MODAL 让窗口外触摸透传，不再遮挡状态栏 / 系统提示 / 顶部歌词\n· 悬浮窗菜单改成 FrameLayout 叠加浮层（弹出式），显示时不再挤掉一半网页\n· 菜单新增「调整大小」：唤出右下角把手拖动改宽高，松手自动保存；另加「恢复默认大小」。只记忆尺寸、不记忆位置\n· 悬浮底栏真修复：根因是 Prefs.floatingTab 只是普通 SharedPreferences 属性、不是 Compose 状态，主题页开关写入后主界面不重组，实际一直在显示通栏 NavigationBar。现改为全局 mutableStateOf + sp 双写，切换即时生效\n· 同时去掉内容区底部那 78dp 整块纯色留白（看起来正是「底栏背景」），改为只在悬浮模式给各页面滚动内容末尾补 88dp\n· 资讯缩略图恢复列表左侧样式，但按**每张原图真实宽高比**渲染：米游社帖子封面常见 1080×608（≈1.78:1），官方公告/活动 banner 还有 2:1、1920×1080、1:1，并不统一是 16:9。BitmapLoader 现在缓存原图比例，缩略图固定 56dp 高、宽度由比例算出\n· 悬浮底栏背景彻底修复：Miuix Scaffold 只要声明了 bottomBar 槽就会画底栏背景，现在悬浮模式完全不传该参数（拆成两个 Scaffold 调用）\n· 首页资讯封面改为 16:9 横幅（图在上、标题日期在下），前 2 条与展开的 6 条封面在进首页时一并预取进内存缓存，展开不再重新加载\n· 加载圈按 HyperCeiler 作用域页截图重做澎湃 OS 样式：完整细圆环 + 圆心实心点 + 同色亮短弧旋转，去掉渐变弧与粗轨道\n· 全项目组件体检：主界面 0 个 material3 / 原生控件 import，Text/Card/Button/Switch/Checkbox/Scaffold/NavigationBar 等均为 Miuix 官方组件\n· 启动原神按钮改用 Miuix 官方 FloatingActionButton（原为 Box+shadow+clip+clickable 自绘胶囊）\n· 悬浮底栏修复：Miuix Scaffold 会为 bottomBar 槽绘制整条 surface 背景，悬浮模式现在让槽位留空，FloatingNavigationBar 改为叠加在 content 上，背后不再有背景条\n· 常用功能排序顶栏 ✕ / ✓ 改为无背景纯文字（Miuix Text + 无 indication clickable），对齐 HyperLyric 图 2\n· 空荧酒馆悬浮窗去掉系统默认方块按钮，改按 Miuix 主色/圆角/按压缩放绘制（系统级 WindowManager 窗口只能承载 View，Miuix 无 View 版控件）\n· 修复养成计算器打开就自动查看安柏：URL 里的 aid=10000021 正是安柏 avatarId，已移除\n· 资讯「更多」不再套娃：改用 mihoyobbs://home?game_id=2 直接进米游社原神专栏\n· 二级页面导航栏沉浸：窗口底色改为运行时跟随 Miuix surface，不再写死浅色\n· 加载圈换成 MIUI / HyperCeiler 风格渐变旋转环（轨道 + 渐变弧 + 呼吸缩放）\n· 主题设置改用 Miuix 官方锚定下拉 WindowListPopup（InstallerX 同款）\n· 悬浮 Tab 栏改用官方 FloatingNavigationBar，开关即时生效\n· 排序组件：整行可点切换、Miuix Checkbox 动画与触感、长按跟手拖拽 + 跨行触感",
            publishedAt = "2026-12-06",
            htmlUrl = "https://github.com/jinmu1757-ops/rimu-toolbox/releases",
            apkUrl = "",
        ),
    )

    val USAGE = """
日暮工具箱 · 0.2.27

【首页下拉刷新】
在首页列表顶部向下拉，出现「松开即可刷新」后松手，会一次刷新：官方资讯、签到状态、树脂与探索派遣详情。
资讯卡右上角「刷新」只刷新资讯；「实时状态」卡里的「刷新」只刷新树脂 / 探索派遣；两者互不影响，也不会动签到状态。

【实时状态 · 占位】
资讯上方的「实时状态」卡片展示原粹树脂、恢复至满、探索派遣、派遣详情四项，当前为占位数据；0.3 版本接入实时接口（需通行证 Cookie 与 DS 签名），刷新时会更新「上次刷新」时间。

【资讯折叠】
资讯默认只显示最新 2 条，其余收进底部「展开其余 N 条资讯」栏，点一下展开 / 收起。展开后按钮会随内容落到最下端；「更多 ›」小字按钮也在展开内容的最下端、收起栏上方，点它进米游社官方板块。

【登录渠道】
更多 → 账户设置 →「App 内登录获取 Cookie」会先弹出一个底部面板，让你选「国内 · 米游社通行证」或「国际服 · 原有入口」。原有 account.mihoyo.com 入口保留不删，国内新增 user.miyoushe.com。选完在 App 内 WebView 登录，Cookie 只存本机；抓 Cookie 时国内 / 国际两组域都会扫，避免漏抓。

【启动原神】
首页右下角有「启动原神」悬浮按钮。只装一个客户端会直接启动；同时装了官方 / B站 / 小米 / 国际服 / 官方云·原神 / 国际服云·原神等多个时，会弹底部面板问你启动哪个，可勾选「同时设为默认」。
以后想改，去「更多 → 个性化 → 默认启动原神」，也能设回「每次询问」。默认应用被卸载后会自动重新询问。

【数据从哪来】
· 官方资讯：米游社原神官方板块（公告 + 活动 + 资讯），点条目跳米游社 App，没装则走浏览器。
  接口全部不可用时会自动改读远程 JSON 数据快照，可在「更多 → 数据源设置」换成自己的服务器地址。
· 评分板块 6 个功能：Enka.Network 公开接口，只需 UID，不需要登录、不碰账号。
· 更新日志 / 检查更新：本仓库 GitHub Releases。

【角色图标与封面】
角色评分 / 角色展柜 / 角色伤害 / 配队选人里会加载**正脸**图标（不再用侧脸），
按 enka.network → ambr.top → yatta.moe 顺序回退，加载失败显示文字占位。
资讯列表会显示每条资讯自带的封面图，没有封面时才回退到分类色块。

【多个 UID】
账户设置里可保存多个 UID，点击列表项切换当前 UID；评分页顶部「切换 UID」也能快速换号。查询会自动记住当前使用的 UID。

【离线与限流】
所有请求都带缓存。断网、接口改版或被限流时，优先展示上次成功的数据，再退到内置示例；页面会标「实时 / 缓存 / 离线」，并显示具体失败原因。Enka 同 UID 至少间隔 5 分钟才重新请求。

【米哈游通行证】
通行证账号 →「App 内登录获取 Cookie」会先用底部面板询问登录渠道（国内米游社 / 国际服原有入口），再打开对应官方登录页。登录成功后只在本机保存 Cookie，不会上传到任何服务器。0.2 版本不会用它发起签到或任何账号请求，签到与树脂同步留到 0.3。Cookie 等同账号凭证，请自行保管，别截图外发。

【评分说明】
角色综合评分与圣遗物评分是社区通用近似算法（等级 / 武器 / 圣遗物副词条 / 天赋 / 命座加权），不是官方数据，仅供横向参考。角色名依据 Enka 官方角色表内置，未收录的新角色会显示「角色 #ID」。
"""
}
