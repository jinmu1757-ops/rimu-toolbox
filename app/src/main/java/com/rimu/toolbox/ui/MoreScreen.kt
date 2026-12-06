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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rimu.toolbox.net.GithubApi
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
    onChangelog: () -> Unit,
    onUsage: () -> Unit,
    onDataSource: () -> Unit,
    onLaunchApp: () -> Unit,
) {
    val ctx = LocalContext.current
    val sub = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val styles = MiuixTheme.textStyles
    var showUpdate by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize()
            .overScrollVertical()
            .scrollEndHaptic()
            .verticalScroll(rememberScrollState(), overscrollEffect = null)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Section("账户管理") {
            MenuRow("账户设置") { onAccount() }
            Text("原神 UID、App 内米哈游通行证登录（Cookie 仅存本机）",
                style = styles.footnote1, color = sub,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        }
        Section("个性化") {
            MenuRow("主题设置") { onTheme() }
            MenuRow("首页功能") { onHomeSettings() }
            MenuRow("默认启动原神") { onLaunchApp() }
            Text("首页右下角按钮 · 多客户端时可选择 / 设默认",
                style = styles.footnote1, color = sub,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        }
        Section("数据与更新") {
            MenuRow("检查更新") { showUpdate = true }
            MenuRow("更新日志") { onChangelog() }
            MenuRow("数据源设置") { onDataSource() }
            Text("数据源：米游社官方板块 / Enka.Network / GitHub Releases",
                style = styles.footnote1, color = sub,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            MenuRow("清除网络缓存") {
                com.rimu.toolbox.data.Cache.clearAll()
                Intents.toast(ctx, "已清除缓存，下次进入会重新拉取")
            }
        }
        Section("原神官方") {
            MenuRow("原神官网") { Intents.browser(ctx, Intents.OFFICIAL_SITE) }
            MenuRow("原神下载") { Intents.downloadGameApk(ctx) }
        }
        Section("关于") {
            MenuRow("项目地址") { Intents.browser(ctx, Intents.PROJECT_URL) }
            MenuRow("使用说明") { onUsage() }
            MenuRow("当前版本") { Intents.toast(ctx, "日暮工具箱 ${GithubApi.LOCAL_VERSION}") }
        }
        Spacer(Modifier.height(20.dp))
    }

    if (showUpdate) {
        CheckUpdateDialog(onDismiss = { showUpdate = false })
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
