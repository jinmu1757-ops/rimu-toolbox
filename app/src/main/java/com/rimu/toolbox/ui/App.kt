package com.rimu.toolbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RectangleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rimu.toolbox.data.Prefs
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
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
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
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.navBackStackOf
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun RimuApp() {
    // 0.2.20：主题设置全部走 Prefs 全局状态，设置页一改这里立即重组，
    // 不再需要「onThemeChange 回调 + 本地 remember」那套中转。
    val mode by Prefs.themeModeState
    val dynamicColor by Prefs.dynamicColorState
    val themeColor by Prefs.themeColorState
    val pureBlack by Prefs.pureBlackState
    val paletteStyle by Prefs.paletteStyleState
    val colorSpec by Prefs.colorSpecState
    RimuTheme(
        mode = mode,
        dynamicColor = dynamicColor,
        themeColor = themeColor,
        pureBlack = pureBlack,
        paletteStyle = paletteStyle,
        colorSpec = colorSpec,
    ) {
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
                SubPage(enkaTitle(key.mode)) { EnkaPanelScreen(mode = key.mode) }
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

    // 0.2.10：读全局 Compose 状态。主题页开关一改，这里立即重组，
    // 不会再出现「开了悬浮但主界面仍是通栏底栏（看起来像有背景）」。
    val floatingTab = Prefs.floatingTabState.value

    // 0.2.21：模糊效果只作用于顶栏与底栏，不再给主界面背景加模糊。
    // 官方 miuix-blur 的 LayerBackdrop 捕获内容层，栏体用 textureBlur 采样其内容。
    // Android 端硬下限 API 33（RuntimeShader），与官方 isRuntimeShaderSupported()
    // 的 Android 判定一致；低版本自动回退成不透明栏配色，不闪退。
    val backdrop = rememberLayerBackdrop()
    val blurOn = Prefs.blurEffectState.value &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val barBlur: Modifier = if (blurOn) {
        Modifier.textureBlur(backdrop = backdrop, shape = RectangleShape, blurRadius = 20f)
    } else Modifier
    val barColor = if (blurOn) Color.Transparent else MiuixTheme.colorScheme.surface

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
            modifier = Modifier.fillMaxWidth().then(barBlur),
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
        Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
                    .padding(padding),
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
                    )
                    1 -> ToolsScreen(onOpenTool = ::handleTool)
                    else -> MoreScreen(
                        onUidManage = { navigator.navigate(Route.UidManage) },
                        onPassportAccount = { navigator.navigate(Route.PassportAccount) },
                        onTheme = { navigator.navigate(Route.Theme) },
                        onHomeSettings = { navigator.navigate(Route.HomeSettings) },
                        onChangelog = { navigator.navigate(Route.Changelog) },
                        onUsage = { navigator.navigate(Route.Usage) },
                        onDataSource = { navigator.navigate(Route.DataSource) },
                        onLaunchApp = { navigator.navigate(Route.LaunchApp) },
                    )
                }
            }

            // 官方 FloatingNavigationBar 直接浮在内容上；因为没有 bottomBar 槽，
            // 背后不会再有 Scaffold 绘制的底栏背景条。
            if (floating) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                        .then(
                            if (blurOn) Modifier.textureBlur(
                                backdrop = backdrop,
                                shape = RoundedCornerShape(28.dp),
                                blurRadius = 20f,
                            ) else Modifier,
                        ),
                ) {
                    FloatingNavigationBar(
                        color = if (blurOn) Color.Transparent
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

    if (floatingTab) {
        Scaffold(
            modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = MiuixTheme.colorScheme.surface,
            topBar = topBarContent,
        ) { padding -> body(padding) }
    } else {
        Scaffold(
            modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = MiuixTheme.colorScheme.surface,
            topBar = topBarContent,
            bottomBar = {
                NavigationBar(
                    modifier = Modifier.then(barBlur),
                    color = barColor,
                ) {
                    tabItems().forEachIndexed { i, (label, icon) ->
                        NavigationBarItem(
                            selected = currentTab == i,
                            onClick = { switchTo(i) },
                            icon = icon,
                            label = label,
                        )
                    }
                }
            },
        ) { padding -> body(padding) }
    }
}

/* ---------------- 二级页面：每个 Route 独立 Scaffold / 滚动行为 / 生命周期 ---------------- */

@Composable
private fun SubPage(
    title: String,
    content: @Composable () -> Unit,
) {
    val navigator = LocalNavigator.current
    val onSurface = MiuixTheme.colorScheme.onSurface
    // 每个页面自己的 scrollBehavior：标题栏折叠互不影响，页面真正独立
    val scrollBehavior = MiuixScrollBehavior()

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MiuixTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = title,
                largeTitle = title,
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
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            content()
        }
    }
}

/** 工具名 → 独立页面 mode */
private val ENKA_MODES = mapOf(
    "角色评分" to "role",
    "圣遗物评分" to "artifact",
    "角色伤害" to "damage",
    "角色展柜" to "showcase",
    "配队评分" to "team",
    "共鸣覆盖率" to "resonance",
)

private fun enkaTitle(mode: String) = when (mode) {
    "role" -> "角色评分"
    "artifact" -> "圣遗物评分"
    "damage" -> "角色伤害"
    "showcase" -> "角色展柜"
    "team" -> "配队评分"
    "resonance" -> "共鸣覆盖率"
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
