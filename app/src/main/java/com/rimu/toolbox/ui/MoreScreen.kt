package com.rimu.toolbox.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rimu.toolbox.util.Intents
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun MoreScreen(
    onAccount: () -> Unit,
    onTheme: () -> Unit,
    onHomeSettings: () -> Unit,
    onPlaceholder: (String, String) -> Unit,
) {
    val ctx = LocalContext.current
    val title = MiuixTheme.colorScheme.onSurface
    val sub = MiuixTheme.colorScheme.onSurfaceVariantSummary

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Section("账户管理", title) {
            MenuRow("账户设置") { onAccount() }
            Text("管理工具中调用的原神 UID 与米哈游通行证 Cookie", fontSize = 12.sp, color = sub)
        }
        Section("个性化", title) {
            MenuRow("主题设置") { onTheme() }
            MenuRow("首页功能") { onHomeSettings() }
        }
        Section("原神官方", title) {
            MenuRow("原神官网") { Intents.browser(ctx, Intents.OFFICIAL_SITE) }
            MenuRow("原神下载") { Intents.downloadGameApk(ctx) }
        }
        Section("关于", title) {
            MenuRow("项目地址") { Intents.browser(ctx, Intents.PROJECT_URL) }
            MenuRow("检查更新") { Intents.toast(ctx, "检查更新：占位，v0.2 接入") }
            MenuRow("更新日志") { onPlaceholder("更新日志", "通过 GitHub 获取对应版本的更新日志（占位）") }
            MenuRow("使用说明") { onPlaceholder("使用说明", "日暮工具箱使用说明（占位）") }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Section(name: String, titleColor: androidx.compose.ui.graphics.Color, content: @Composable () -> Unit) {
    Text(name, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = titleColor,
        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 4.dp))
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        content()
    }
}
