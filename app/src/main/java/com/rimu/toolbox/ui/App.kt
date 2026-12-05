package com.rimu.toolbox.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.data.ToolAction
import com.rimu.toolbox.data.ToolCatalog
import com.rimu.toolbox.data.ToolItem
import com.rimu.toolbox.util.FloatingMap
import com.rimu.toolbox.util.Intents
import com.rimu.toolbox.util.MapBridge
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Text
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
    val title = MiuixTheme.colorScheme.onSurface
    val sub = MiuixTheme.colorScheme.onSurfaceVariantSummary

    var tab by remember { mutableIntStateOf(0) }
    var page by remember { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var mapUrl by remember { mutableStateOf(FloatingMap.URL) }
    var placeholder by remember { mutableStateOf("" to "") }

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

    Column(Modifier.fillMaxSize()) {
        // 顶部栏：标题 + 首页右上角「更多」
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("日暮工具箱", fontSize = 23.sp, fontWeight = FontWeight.Bold, color = title,
                modifier = Modifier.weight(1f))
            if (page == null && tab == 0) {
                Text("更多", fontSize = 14.sp, color = sub,
                    modifier = Modifier.clickable { dialog = "home_settings" })
            }
        }

        Box(Modifier.weight(1f)) {
            when {
                page == null -> when (tab) {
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

        NavigationBar {
            tabItems().forEachIndexed { i, (label, icon) ->
                NavigationBarItem(
                    selected = tab == i && page == null,
                    onClick = { tab = i; page = null },
                    icon = icon,
                    label = label,
                )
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
