package com.rimu.toolbox.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rimu.toolbox.util.Intents
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun MoreScreen(
    onAccount: () -> Unit,
    onTheme: () -> Unit,
    onHomeSettings: () -> Unit,
    onPlaceholder: (String, String) -> Unit,
) {
    val ctx = LocalContext.current
    val sub = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val styles = MiuixTheme.textStyles

    Column(
        modifier = Modifier.fillMaxSize()
            .overScrollVertical()
            .scrollEndHaptic()
            .verticalScroll(rememberScrollState(), overscrollEffect = null)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Section("账户管理") {
            MenuRow("账户设置") { onAccount() }
            Text("管理工具中调用的原神 UID 与米哈游通行证 Cookie",
                style = styles.footnote1, color = sub,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        }
        Section("个性化") {
            MenuRow("主题设置") { onTheme() }
            MenuRow("首页功能") { onHomeSettings() }
        }
        Section("原神官方") {
            MenuRow("原神官网") { Intents.browser(ctx, Intents.OFFICIAL_SITE) }
            MenuRow("原神下载") { Intents.downloadGameApk(ctx) }
        }
        Section("关于") {
            MenuRow("项目地址") { Intents.browser(ctx, Intents.PROJECT_URL) }
            MenuRow("检查更新") { Intents.toast(ctx, "检查更新：占位，v0.2 接入") }
            MenuRow("更新日志") { onPlaceholder("更新日志", "通过 GitHub 获取对应版本的更新日志（占位）") }
            MenuRow("使用说明") { onPlaceholder("使用说明", "日暮工具箱使用说明（占位）") }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun Section(name: String, content: @Composable () -> Unit) {
    SmallTitle(name, insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp))
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    ) {
        content()
    }
}
