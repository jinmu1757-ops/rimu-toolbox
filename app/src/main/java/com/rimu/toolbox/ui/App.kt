package com.rimu.toolbox.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.data.ToolAction
import com.rimu.toolbox.data.ToolCatalog
import com.rimu.toolbox.data.ToolItem
import com.rimu.toolbox.util.AppBack
import com.rimu.toolbox.util.FloatingMap
import com.rimu.toolbox.util.Intents
import com.rimu.toolbox.util.MapBridge
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Contacts
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.VerticalSplit
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun RimuApp() {
    var themeMode by remember { mutableIntStateOf(Prefs.themeMode) }
    RimuTheme(mode = themeMode) {
        AppContent(onThemeChange = { themeMode = it })
    }
}

@Composable
private fun AppContent(onThemeChange: (Int) -> Unit) {
    val ctx = LocalContext.current
    val onSurface = MiuixTheme.colorScheme.onSurface
    val sub = MiuixTheme.colorScheme.onSurfaceVariantSummary

    var tab by remember { mutableIntStateOf(0) }
    // Tab 返回栈：按返回先回到上一个 Tab，栈见底才交给系统退出 App
    var tabHistory by remember { mutableStateOf(listOf(0)) }
    var page by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var mapUrl by remember { mutableStateOf(FloatingMap.URL) }
    var placeholder by remember { mutableStateOf("" to "") }

    // Miuix 的滚动折叠行为：所有页面共用，滚动时大标题平滑收起
    val scrollBehavior = MiuixScrollBehavior()

    val fullUrl by MapBridge.fullscreenUrl.collectAsState()
    LaunchedEffect(fullUrl) {
        if (fullUrl != null) {
            mapUrl = fullUrl!!
            page = "fullmap"
            MapBridge.consume()
        }
    }

    fun switchTab(i: Int) {
        page = null
        if (i == tab) return
        tabHistory = tabHistory + i
        tab = i
    }

    fun stepTab(delta: Int) {
        val next = (tab + delta).coerceIn(0, 2)
        if (next != tab) switchTab(next)
    }

    // 系统级返回：把「能否返回」与「返回动作」同步给 Activity 注册的回调。
    // 这样预测性返回手势一定先回页面 / 上一个 Tab，而不是直接把 App 退到后台。
    LaunchedEffect(page, tabHistory) {
        AppBack.handler = {
            when {
                page != null -> { page = null; true }
                tabHistory.size > 1 -> {
                    val h = tabHistory.dropLast(1)
                    tabHistory = h
                    tab = h.last()
                    true
                }
                else -> false
            }
        }
        AppBack.callback?.isEnabled = page != null || tabHistory.size > 1
    }

    fun handleTool(t: ToolItem) {
        when (val a = t.action) {
            ToolAction.FloatingMap -> FloatingMap.toggle(ctx)
            ToolAction.MiyousheMap -> Intents.openMiyousheMap(ctx)
            ToolAction.BilibiliYingyueyue -> Intents.openBilibili(ctx)
            ToolAction.MiyousheCalculator -> Intents.openMiyousheCalculator(ctx)
            is ToolAction.Page -> page = a.route
            is ToolAction.Link -> Intents.browser(ctx, a.url)
        }
    }

    val isRoot = page == null
    val isFullMap = page == "fullmap"
    val topTitle = when {
        isRoot -> when (tab) { 0 -> "日暮工具箱"; 1 -> "工具"; else -> "更多" }
        page == "history" -> "历史记录"
        page == "settings/home" -> "首页功能"
        page == "settings/account" -> "账户设置"
        page == "settings/theme" -> "主题设置"
        isFullMap -> "空荧酒馆"
        page == "placeholder:custom" -> placeholder.first
        page?.startsWith("placeholder:") == true -> page!!.removePrefix("placeholder:")
        else -> page ?: ""
    }
    val subtitle = when (tab) {
        0 -> "提瓦特的小工具，都在这里"
        1 -> "探索 · 评分 · 祈愿 · 养成"
        else -> "设置与关于"
    }

    // Scaffold 自带 contentWindowInsets = systemBars ∪ displayCutout。
    // 全屏地图时 topBar / bottomBar 都为空，Scaffold 的 contentPadding 自动包含
    // 状态栏与手势条留白，所以这里统一用 padding(padding)，不再强制 0。
    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MiuixTheme.colorScheme.surface,
        topBar = {
            when {
                isFullMap -> { /* 真·全屏：不显示顶栏，返回按钮画在网页上 */ }
                isRoot -> TopAppBar(
                    title = topTitle,
                    largeTitle = topTitle,
                    subtitle = subtitle,
                    scrollBehavior = scrollBehavior,
                    actions = {
                        if (tab == 0) {
                            IconButton(onClick = { page = "settings/home" }) {
                                Icon(
                                    imageVector = MiuixIcons.Symbol.Settings.toImageVector(),
                                    contentDescription = "首页功能设置",
                                    tint = sub,
                                )
                            }
                        }
                    },
                )
                // 二级页面也用大标题 TopAppBar：滚动时标题栏会跟着折叠移动
                else -> TopAppBar(
                    title = topTitle,
                    largeTitle = topTitle,
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        IconButton(onClick = { page = null }) {
                            Icon(
                                imageVector = MiuixIcons.Symbol.Back.toImageVector(),
                                contentDescription = "返回",
                                tint = onSurface,
                            )
                        }
                    },
                )
            }
        },
        // 二级页面（设置 / 工具 / 全屏地图）不显示底部 Tab 栏
        bottomBar = {
            if (isRoot) {
                NavigationBar {
                    tabItems().forEachIndexed { i, (label, icon) ->
                        NavigationBarItem(
                            selected = tab == i,
                            onClick = { switchTab(i) },
                            icon = icon,
                            label = label,
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                isRoot -> Box(
                    Modifier.fillMaxSize().pointerInput(tab) {
                        // 左右滑动切换 Tab；只认水平方向，垂直滚动照常交给页面内部
                        var total = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { total = 0f },
                            onHorizontalDrag = { _, d -> total += d },
                            onDragEnd = {
                                when {
                                    total < -110f -> stepTab(+1)
                                    total > 110f -> stepTab(-1)
                                }
                            },
                        )
                    },
                ) {
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            if (targetState > initialState) {
                                (slideInHorizontally { it } + fadeIn()) togetherWith
                                        (slideOutHorizontally { -it / 3 } + fadeOut())
                            } else {
                                (slideInHorizontally { -it } + fadeIn()) togetherWith
                                        (slideOutHorizontally { it / 3 } + fadeOut())
                            }
                        },
                        label = "tabSwitch",
                    ) { t ->
                        when (t) {
                            0 -> HomeScreen(
                                refreshTick = refreshTick,
                                onOpenTool = ::handleTool,
                                onHomeSettings = { page = "settings/home" },
                                onAccountSettings = { page = "settings/account" },
                            )
                            1 -> ToolsScreen(onOpenTool = ::handleTool)
                            else -> MoreScreen(
                                onAccount = { page = "settings/account" },
                                onTheme = { page = "settings/theme" },
                                onHomeSettings = { page = "settings/home" },
                                onPlaceholder = { t2, d -> placeholder = t2 to d; page = "placeholder:custom" },
                            )
                        }
                    }
                }
                page == "history" -> MaterialHistoryScreen(onBack = { page = null })
                page == "settings/home" -> HomeSettingsScreen(
                    onBack = { page = null }, onChanged = { refreshTick++ },
                )
                page == "settings/account" -> AccountScreen(
                    onBack = { page = null }, onChanged = { refreshTick++ },
                )
                page == "settings/theme" -> ThemeScreen(
                    current = Prefs.themeMode,
                    onPick = onThemeChange,
                    onBack = { page = null },
                )
                isFullMap -> FullMapScreen(url = mapUrl, onBack = { page = null })
                page == "placeholder:custom" -> PlaceholderScreen(
                    title = placeholder.first, desc = placeholder.second, onBack = { page = null },
                )
                page?.startsWith("placeholder:") == true -> {
                    val name = page!!.removePrefix("placeholder:")
                    val desc = ToolCatalog.all.find { it.name == name }?.desc ?: "功能占位"
                    PlaceholderScreen(title = name, desc = desc, onBack = { page = null })
                }
                else -> PlaceholderScreen(title = page ?: "", desc = "功能占位", onBack = { page = null })
            }
        }
    }
}

@Composable
private fun tabItems(): List<Pair<String, ImageVector>> = listOf(
    "首页" to MiuixIcons.Symbol.VerticalSplit.toImageVector(),
    "工具" to MiuixIcons.Symbol.Contacts.toImageVector(),
    "更多" to MiuixIcons.Symbol.Settings.toImageVector(),
)
