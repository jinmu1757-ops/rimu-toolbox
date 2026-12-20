package com.rimu.toolbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rimu.toolbox.data.ToolAction
import com.rimu.toolbox.data.ToolCatalog
import com.rimu.toolbox.data.ToolItem
import com.rimu.toolbox.ui.nav.LocalNavigator
import com.rimu.toolbox.ui.nav.Navigator
import com.rimu.toolbox.ui.nav.Route
import com.rimu.toolbox.util.FloatingMap
import com.rimu.toolbox.util.Intents
import com.rimu.toolbox.util.MapBridge
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarItem
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AppSettings
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Item
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Replace
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.navBackStackOf
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun RimuApp() {
    // 0.2.27：主题参数不再逐项上浮到 RimuApp。RimuTheme 自己订阅 Prefs
    // 的全局状态并下发 ThemeState 快照，骨架层通过 RimuTheme.xxx 只读访问，
    // 对应 InstallerX 的 InstallerTheme / LocalInstallerColorScheme 那套结构。
    RimuTheme {
        AppNavigation()
    }
}

@Composable
private fun AppNavigation() {
    // 内存页面栈：栈底固定 Main。不用 @Serializable，也不需要额外插件。
    val backStack = remember { navBackStackOf(Route.Main) }
    val navigator = remember(backStack) { Navigator(backStack) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var homeEnterTick by remember { mutableIntStateOf(0) }
    val cornerRadius = rememberNavSystemCornerRadius()

    // 从任意二级页面返回到 Main 时，通知首页换一条随机语句
    val onMain = backStack.lastOrNull() == Route.Main
    LaunchedEffect(onMain) { if (onMain) homeEnterTick++ }

    // 悬浮窗「全屏」把网页搬进主程序窗口
    val fullUrl by MapBridge.fullscreenUrl.collectAsState()
    LaunchedEffect(fullUrl) {
        if (fullUrl != null) {
            navigator.navigate(Route.FullMap(fullUrl!!))
            MapBridge.consume()
        }
    }

    CompositionLocalProvider(LocalNavigator provides navigator) {
        // NavDisplay 自带 Miuix 转场 + 预测性返回（仅在栈深 > 1 时注册返回回调）。
        // 栈见底时完全不拦截 → 主页第 0 页手势返回直接退出 App。
        NavDisplay(
            backStack = backStack,
            onBack = { navigator.pop() },
            effects = NavDisplayEffects(cornerClipRadius = cornerRadius),
        ) {
            entry<Route.Main> {
                MainPage(refreshTick = refreshTick, homeEnterTick = homeEnterTick)
            }
            entry<Route.HomeSettings> {
                SubPage("板块排序") {
                    HomeSettingsScreen(onBack = { navigator.pop() }, onChanged = { refreshTick++ })
                }
            }
            entry<Route.UidManage> {
                SubPage("UID管理") {
                    UidManageScreen(onBack = { navigator.pop() }, onChanged = { refreshTick++ })
                }
            }
            entry<Route.PassportAccount> {
                SubPage("通行证账号") {
                    PassportAccountScreen(
                        onBack = { navigator.pop() },
                        onChanged = { refreshTick++ },
                        onLogin = { channel -> navigator.navigate(Route.Login(channel)) },
                    )
                }
            }
            entry<Route.ShowcaseUid> {
                // 顶栏 Refresh 的二次确认状态放在路由层，按钮与页面共用
                var confirmRefreshAll by remember { mutableStateOf(false) }
                SubPage(
                    title = "展柜UID",
                    actions = {
                        IconButton(onClick = { confirmRefreshAll = true }) {
                            Icon(
                                imageVector = MiuixIcons.Symbol.Refresh.toImageVector(),
                                contentDescription = "更新全部",
                                tint = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                    },
                ) {
                    ShowcaseUidScreen(
                        confirmRefreshAll = confirmRefreshAll,
                        onDismissRefreshAll = { confirmRefreshAll = false },
                        onChanged = { refreshTick++ },
                    )
                }
            }
            entry<Route.Theme> {
                SubPage("主题设置") {
                    ThemeScreen(onBack = { navigator.pop() })
                }
            }
            entry<Route.History> {
                SubPage("历史记录") {
                    MaterialHistoryScreen(onBack = { navigator.pop() })
                }
            }
            entry<Route.Login> { key ->
                SubPage(LoginChannel.label(key.channel)) {
                    LoginScreen(
                        channel = key.channel,
                        onSaved = { refreshTick++; navigator.pop() },
                        onBack = { navigator.pop() },
                    )
                }
            }
            entry<Route.EnkaPanel> { key ->
                // 0.2.43：原「公开角色展柜」卡片里的「切换 UID」提到顶栏右侧，
                // 图标用 Miuix Replace；菜单状态提升到路由层，页面与按钮共用。
                var showUidMenu by remember { mutableStateOf(false) }
                SubPage(
                    title = enkaTitle(key.mode),
                    actions = {
                        IconButton(onClick = { showUidMenu = true }) {
                            Icon(
                                imageVector = MiuixIcons.Symbol.Replace.toImageVector(),
                                contentDescription = "切换",
                                tint = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                    },
                ) {
                    EnkaPanelScreen(
                        mode = key.mode,
                        showUidMenu = showUidMenu,
                        onDismissUidMenu = { showUidMenu = false },
                    )
                }
            }
            entry<Route.Changelog> {
                SubPage("更新日志") { ChangelogScreen() }
            }
            entry<Route.Usage> {
                SubPage("使用说明") { UsageScreen() }
            }
            entry<Route.DataSource> {
                SubPage("数据源设置") { DataSourceScreen() }
            }
            entry<Route.LaunchApp> {
                SubPage("默认启动原神") { LaunchAppScreen() }
            }
            entry<Route.FullMap> { key ->
                // 真·全屏：不套 Scaffold / 顶栏 / Tab 栏，状态栏适配由 FullMapScreen 自己处理
                FullMapScreen(url = key.url, onBack = { navigator.pop() })
            }
            entry<Route.Placeholder> { key ->
                SubPage(key.name) {
                    PlaceholderScreen(
                        title = key.name,
                        desc = key.desc,
                        onBack = { navigator.pop() },
                    )
                }
            }
        }
    }
}

/* ---------------- 主界面：HorizontalPager 跟手滑动 ---------------- */

@Composable
private fun MainPage(refreshTick: Int, homeEnterTick: Int) {
    val ctx = LocalContext.current
    val navigator = LocalNavigator.current
    val sub = MiuixTheme.colorScheme.onSurfaceVariantSummary

    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    var enterTick by remember { mutableIntStateOf(0) }

    // 切回首页 Tab，或从二级页面返回首页，都算「进入首页」
    LaunchedEffect(homeEnterTick) { enterTick++ }
    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage == 0) enterTick++
    }

    fun switchTo(i: Int) {
        scope.launch { pagerState.animateScrollToPage(i) }
    }

    // 只在「非首页 Tab」时拦截返回，回到第 0 页；
    // 已经在第 0 页时 BackHandler 关闭 → 系统预测性返回直接退出 App。
    // 不记录点过哪些 Tab，也就不会按顺序倒着回退。
    BackHandler(enabled = pagerState.currentPage != 0) {
        scope.launch { pagerState.animateScrollToPage(0) }
    }

    fun handleTool(t: ToolItem) {
        when (val a = t.action) {
            ToolAction.FloatingMap -> FloatingMap.toggle(ctx)
            ToolAction.MiyousheMap -> Intents.openMiyousheMap(ctx)
            ToolAction.BilibiliYingyueyue -> Intents.openBilibili(ctx)
            ToolAction.MiyousheCalculator -> Intents.openMiyousheCalculator(ctx)
            is ToolAction.Page -> {
                val r = a.route
                val name = r.removePrefix("placeholder:")
                when {
                    r == "history" -> navigator.navigate(Route.History)
                    // 0.2.1：评分板块 6 个入口 → 6 个独立页面（不同 mode）
                    name in ENKA_MODES -> navigator.navigate(Route.EnkaPanel(ENKA_MODES.getValue(name)))
                    else -> {
                        val desc = ToolCatalog.all.find { it.name == name }?.desc ?: "功能占位"
                        navigator.navigate(Route.Placeholder(name, desc))
                    }
                }
            }
            is ToolAction.Link -> Intents.browser(ctx, a.url)
        }
    }

    val currentTab = pagerState.currentPage
    val title = when (currentTab) { 0 -> "日暮工具箱"; 1 -> "工具"; else -> "更多" }
    val subtitle = when (currentTab) {
        0 -> "提瓦特的小工具，都在这里"
        1 -> "探索 · 评分 · 祈愿 · 养成"
        else -> "设置与关于"
    }

    // 0.2.27：骨架层统一从主题状态快照读取，不再散落 Prefs.xxxState。
    // theme 是 CompositionLocal 下发的不可变快照，主题页一改这里立即重组，
    // 不会再出现「开了悬浮但主界面仍是通栏底栏（看起来像有背景）」。
    val theme = RimuTheme.state
    val floatingTab = theme.useFloatingBar

    // 0.2.25 修闪退 / 0.2.26 修位置：按 InstallerX
    // InstallerMiuixBackdropSurface 与 SettingsPagerContent 的层级，
    // 捕获层只包 Pager 内容，所有 textureBlur 消费者都在它外面。
    // 0.2.27：模糊开关恢复记忆状态（Prefs.init 读持久化值），会话态安全网撤销。
    val backdrop = rememberBlurBackdrop(theme.useBlur)
    val barColor = backdrop.appBarColor()

    // 0.2.9：悬浮模式下必须「完全不传 bottomBar」。
    // Miuix Scaffold 只要声明了 bottomBar 槽，哪怕 lambda 里什么都不画，
    // 仍会为这个槽绘制一条 surface 底栏背景并占用高度 —— 这就是上一版
    // 把 FloatingNavigationBar 叠加到 content 后，胶囊背后仍露着的那条背景条。
    // 所以拆成两个 Scaffold 调用：悬浮版不传 bottomBar，通栏版才传。
    val topBarContent: @Composable () -> Unit = {
        TopAppBar(
            title = title,
            largeTitle = title,
            subtitle = subtitle,
            // 0.2.26：照 InstallerX InstallerMiuixTopAppBar 的非 useOs4 分支，
            // 模糊直接挂在 TopAppBar 的 modifier 上，color 由 appBarColor 决定。
            modifier = Modifier.barBlurEffect(backdrop),
            color = barColor,
            scrollBehavior = scrollBehavior,
            actions = {
                if (currentTab == 0) {
                    IconButton(onClick = { navigator.navigate(Route.HomeSettings) }) {
                        Icon(
                            imageVector = MiuixIcons.Symbol.Settings.toImageVector(),
                            contentDescription = "板块排序",
                            tint = sub,
                        )
                    }
                }
            },
        )
    }

    val body: @Composable (PaddingValues) -> Unit = { padding ->
        val floating = floatingTab
        // HorizontalPager 自带跟手：手指拖到哪，页面就跟到哪；松手按速度吸附。
        // 0.2.25 修闪退：官方 LayerBackdrop.shouldSkipSampling 要求
        // "Place consumers outside the layerBackdrop capture"，所有 textureBlur
        // 消费者（顶栏/通栏底栏/悬浮底栏）都必须在捕获层之外。
        // 0.2.29 修「顶栏模糊消失」：对齐 InstallerX SettingsPagerContent ——
        // Scaffold 的 contentWindowInsets 只通过 outerPadding 下发给各页面，
        // HorizontalPager 自身**不带 padding**、铺满整屏，backdrop 挂在它外层
        // 的全屏捕获 Box 上。各页面把 outerPadding 变成滚动列首尾的 spacer：
        // 初始时内容避开顶栏，向下滚动时卡片会滚进顶栏背后被采样到，顶栏
        // 才有真正的毛玻璃。此前 Pager 带 .padding(padding)，捕获层顶部是
        // rememberLayerBackdrop 铺的纯 surface，顶栏采到纯色 = 看起来没模糊。
        // 所有消费者仍在捕获层外，不触发官方 shouldSkipSampling。
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().contentBackdrop(backdrop)) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                // 0.2.10：不再给整个内容区留 78dp 纯色空白 —— 那一整条
                // surface 色块看起来正是「底栏背景」。改由各页面滚动内容
                // 末尾按需补 spacer，内容一直铺到底，胶囊浮在内容之上。
            ) { page ->
                when (page) {
                    0 -> HomeScreen(
                        refreshTick = refreshTick,
                        enterTick = enterTick,
                        onOpenTool = ::handleTool,
                        onHomeSettings = { navigator.navigate(Route.HomeSettings) },
                        onAccountSettings = { navigator.navigate(Route.PassportAccount) },
                        outerPadding = padding,
                    )
                    1 -> ToolsScreen(onOpenTool = ::handleTool, outerPadding = padding)
                    else -> MoreScreen(
                        onUidManage = { navigator.navigate(Route.UidManage) },
                        onPassportAccount = { navigator.navigate(Route.PassportAccount) },
                        onShowcaseUid = { navigator.navigate(Route.ShowcaseUid) },
                        onTheme = { navigator.navigate(Route.Theme) },
                        onHomeSettings = { navigator.navigate(Route.HomeSettings) },
                        onChangelog = { navigator.navigate(Route.Changelog) },
                        onUsage = { navigator.navigate(Route.Usage) },
                        onDataSource = { navigator.navigate(Route.DataSource) },
                        onLaunchApp = { navigator.navigate(Route.LaunchApp) },
                        outerPadding = padding,
                    )
                }
            }
            } // ← 捕获层到此结束；下面的悬浮栏是它的兄弟、在捕获层外


            // 官方 FloatingNavigationBar 直接浮在内容上；因为没有 bottomBar 槽，
            // 背后不会再有 Scaffold 绘制的底栏背景条。
            // 0.2.29 修「底栏模糊依旧不正常」：查官方 NavigationBar.kt 发现
            // FloatingNavigationBar 的根是 Column(Modifier.fillMaxWidth())，
            // 胶囊只是内部用 align(CenterHorizontally) 的 Row。0.2.28 把模糊
            // 挂在外层 Box 上，尺寸被 fillMaxWidth 撑成整行，textureBlur 就画出
            // 截图里那条比胶囊宽一大圈的灰白带。
            // 官方实现里传给 FloatingNavigationBar 的 modifier 是接在
            // .squircleBackground(color).then(modifier).padding(horizontal) 之后，
            // 正好作用于胶囊本体 Row。把 barBlurEffect 传进这个 modifier，
            // shape 用官方同款 50.dp 圆角，模糊就只覆盖胶囊；外层 padding
            // 仅负责定位，官方自带 dropShadow 保留在胶囊外。
            if (floating) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                ) {
                    FloatingNavigationBar(
                        modifier = Modifier.barBlurEffect(backdrop, RoundedCornerShape(50.dp)),
                        color = if (backdrop != null) Color.Transparent
                                else MiuixTheme.colorScheme.surfaceContainer,
                    ) {
                        tabItems().forEachIndexed { i, (label, icon) ->
                            FloatingNavigationBarItem(
                                selected = currentTab == i,
                                onClick = { switchTo(i) },
                                icon = icon,
                                label = label,
                            )
                        }
                    }
                }
            }
        }
    }

    // 0.2.31：照 Miuix 官方 PageUtils.pageScrollModifiers，nestedScroll connection
    // 由各滚动列自己挂（经 LocalPageScrollBehavior 下发），Scaffold 上不再挂，
    // 否则同一个 connection 会在父子两处各消费一次、标题栏折叠双倍。
    CompositionLocalProvider(LocalPageScrollBehavior provides scrollBehavior) {
    if (floatingTab) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MiuixTheme.colorScheme.surface,
            topBar = topBarContent,
        ) { padding -> body(padding) }
    } else {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MiuixTheme.colorScheme.surface,
            topBar = topBarContent,
            bottomBar = {
                // 0.2.26：照 InstallerX SettingsCompactLayout 的 non-floating 分支。
                // 模糊画在栏体容器 Box 上（textureBlur + background(barColor)），
                // NavigationBar 自身只负责内容与 color，不再直接挂 textureBlur。
                Box(modifier = Modifier.barSurfaceBlur(backdrop)) {
                    NavigationBar(color = barColor) {
                        tabItems().forEachIndexed { i, (label, icon) ->
                            NavigationBarItem(
                                selected = currentTab == i,
                                onClick = { switchTo(i) },
                                icon = icon,
                                label = label,
                            )
                        }
                    }
                }
            },
        ) { padding -> body(padding) }
    }
    }
}

/* ---------------- 二级页面：每个 Route 独立 Scaffold / 滚动行为 / 生命周期 ---------------- */

@Composable
private fun SubPage(
    title: String,
    actions: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val navigator = LocalNavigator.current
    val onSurface = MiuixTheme.colorScheme.onSurface
    // 每个页面自己的 scrollBehavior：标题栏折叠互不影响，页面真正独立
    val scrollBehavior = MiuixScrollBehavior()
    // 0.2.30：二级页顶栏按首页顶栏 + InstallerX 二级页结构重构。
    // 上游 MiuixPreferredPage 也是每个页面自己 rememberMiuixBlurBackdrop(enableBlur)，
    // topBar 用 installerMiuixBlurEffect + 透明 appBarColor，content 根用
    // InstallerMiuixBackdropSurface（全屏 Box + layerBackdrop），消费者在捕获层外。
    // 这里同款：backdrop 在 SubPage 内创建，TopAppBar 挂 barBlurEffect，
    // content 根挂 contentBackdrop，padding 放在捕获层内部的内层 Box。
    val backdrop = rememberBlurBackdrop(RimuTheme.useBlur)
    val barColor = backdrop.appBarColor()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MiuixTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = title,
                largeTitle = title,
                // 0.2.30：与首页 topBarContent 完全同款两行
                modifier = Modifier.barBlurEffect(backdrop),
                color = barColor,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = { navigator.pop() }) {
                        Icon(
                            imageVector = MiuixIcons.Symbol.Back.toImageVector(),
                            contentDescription = "返回",
                            tint = onSurface,
                        )
                    }
                },
                actions = { actions?.invoke() },
            )
        },
    ) { padding ->
        // 0.2.31：照 InstallerX 二级页 + 首页 0.2.29 的结构。
        // 捕获层全屏（从顶栏背后铺到屏幕底），内容 Box 不再吃 padding；
        // padding 通过 LocalPageInsets 下发给各滚动列的首尾 spacer，
        // 初始避开顶栏、滚动时卡片进入顶栏背后，textureBlur 才有内容可采。
        // TopAppBar 在 Scaffold topBar 槽，位于捕获层外，不触发
        // 官方 shouldSkipSampling 自采样保护。
        CompositionLocalProvider(
            LocalPageScrollBehavior provides scrollBehavior,
            LocalPageInsets provides padding,
        ) {
            Box(Modifier.fillMaxSize().contentBackdrop(backdrop)) {
                Box(Modifier.fillMaxSize()) {
                    content()
                }
            }
        }
    }
}

/** 工具名 → 独立页面 mode */
private val ENKA_MODES = mapOf(
    "角色评分" to "role",
    "圣遗物评分" to "artifact",
    "角色伤害" to "damage",
    "角色展柜" to "showcase",
)

private fun enkaTitle(mode: String) = when (mode) {
    "role" -> "角色评分"
    "artifact" -> "圣遗物评分"
    "damage" -> "角色伤害"
    "showcase" -> "角色展柜"
    else -> "角色数据"
}

// 0.2.19：三个 Tab 图标按需求换成 Miuix 图标库 HomeScreen / Item / AppSettings。
// Settings 仍用于首页顶栏的「板块排序」按钮，不属于 Tab 图标。
@Composable
private fun tabItems(): List<Pair<String, ImageVector>> = listOf(
    "首页" to MiuixIcons.Symbol.HomeScreen.toImageVector(),
    "工具" to MiuixIcons.Symbol.Item.toImageVector(),
    "更多" to MiuixIcons.Symbol.AppSettings.toImageVector(),
)
