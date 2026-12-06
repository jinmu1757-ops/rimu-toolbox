package com.rimu.toolbox.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.data.ToolAction
import com.rimu.toolbox.data.ToolCatalog
import com.rimu.toolbox.data.ToolItem
import com.rimu.toolbox.util.FloatingMap
import com.rimu.toolbox.util.Intents
import com.rimu.toolbox.util.MapBridge
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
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
    var page by remember { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var mapUrl by remember { mutableStateOf(FloatingMap.URL) }
    var placeholder by remember { mutableStateOf("" to "") }

    // Miuix 的滚动折叠行为：首页滚动时大标题会平滑收起，这是「灵动感」的主要来源
    val scrollBehavior = MiuixScrollBehavior()

    val fullUrl by MapBridge.fullscreenUrl.collectAsState()
    LaunchedEffect(fullUrl) {
        if (fullUrl != null) {
            mapUrl = fullUrl!!
            page = "fullmap"
            MapBridge.consume()
        }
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
    val topTitle = when {
        isRoot -> when (tab) { 0 -> "日暮工具箱"; 1 -> "工具"; else -> "更多" }
        page == "history" -> "历史记录"
        page == "fullmap" -> "空荧酒馆 · 全屏"
        page == "placeholder:custom" -> placeholder.first
        page?.startsWith("placeholder:") == true -> page!!.removePrefix("placeholder:")
        else -> page ?: ""
    }
    val subtitle = when (tab) {
        0 -> "提瓦特的小工具，都在这里"
        1 -> "探索 · 评分 · 祈愿 · 养成"
        else -> "设置与关于"
    }

    // Scaffold 自带 contentWindowInsets = systemBars ∪ displayCutout，
    // TopAppBar / NavigationBar 又各自 defaultWindowInsetsPadding = true，
    // 所以状态栏、挖孔、手势条都会正确留白，不会再顶到最上面。
    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MiuixTheme.colorScheme.surface,
        topBar = {
            if (isRoot) {
                TopAppBar(
                    title = topTitle,
                    largeTitle = topTitle,
                    subtitle = subtitle,
                    scrollBehavior = scrollBehavior,
                    actions = {
                        if (tab == 0) {
                            IconButton(onClick = { dialog = "home_settings" }) {
                                Icon(
                                    imageVector = MiuixIcons.Symbol.Settings.toImageVector(),
                                    contentDescription = "首页功能设置",
                                    tint = sub,
                                )
                            }
                        }
                    },
                )
            } else {
                SmallTopAppBar(
                    title = topTitle,
                    navigationIcon = {
                        Text(
                            "‹",
                            fontSize = 30.sp,
                            color = onSurface,
                            modifier = Modifier.clickable { page = null }.padding(horizontal = 10.dp),
                        )
                    },
                )
            }
        },
        bottomBar = {
            NavigationBar {
                tabItems().forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = tab == i && isRoot,
                        onClick = { tab = i; page = null },
                        icon = icon,
                        label = label,
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                isRoot -> when (tab) {
                    0 -> HomeScreen(
                        refreshTick = refreshTick,
                        onOpenTool = ::handleTool,
                        onHomeSettings = { dialog = "home_settings" },
                        onAccountSettings = { dialog = "account" },
                    )
                    1 -> ToolsScreen(onOpenTool = ::handleTool)
                    else -> MoreScreen(
                        onAccount = { dialog = "account" },
                        onTheme = { dialog = "theme" },
                        onHomeSettings = { dialog = "home_settings" },
                        onPlaceholder = { t, d -> placeholder = t to d; page = "placeholder:custom" },
                    )
                }
                page == "history" -> MaterialHistoryScreen(onBack = { page = null })
                page == "fullmap" -> FullMapScreen(url = mapUrl, onBack = { page = null })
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

    when (dialog) {
        "home_settings" -> HomeSettingsDialog(
            onDismiss = { dialog = null },
            onChanged = { refreshTick++ },
        )
        "account" -> AccountDialog(
            onDismiss = { dialog = null },
            onChanged = { refreshTick++ },
        )
        "theme" -> ThemeDialog(
            current = Prefs.themeMode,
            onPick = onThemeChange,
            onDismiss = { dialog = null },
        )
    }
}

@Composable
private fun tabItems(): List<Pair<String, ImageVector>> = listOf(
    "首页" to MiuixIcons.Symbol.VerticalSplit.toImageVector(),
    "工具" to MiuixIcons.Symbol.Contacts.toImageVector(),
    "更多" to MiuixIcons.Symbol.Settings.toImageVector(),
)
