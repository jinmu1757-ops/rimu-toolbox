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
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.net.GithubApi
import com.rimu.toolbox.util.Intents
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun MoreScreen(
    onUidManage: () -> Unit,
    onPassportAccount: () -> Unit,
    onShowcaseUid: () -> Unit,
    onTheme: () -> Unit,
    onHomeSettings: () -> Unit,
    onChangelog: () -> Unit,
    onUsage: () -> Unit,
    onDataSource: () -> Unit,
    onLaunchApp: () -> Unit,
    outerPadding: PaddingValues = PaddingValues(0.dp),
) {
    val ctx = LocalContext.current
    var showUpdate by remember { mutableStateOf(false) }
    var clearConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize()
            .pageScrollModifiers()
            .scrollEndHaptic()
            .verticalScroll(rememberScrollState(), overscrollEffect = null)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        // 0.2.29：同 ToolsScreen，让内容滚进顶栏背后供采样。
        Spacer(Modifier.height(outerPadding.calculateTopPadding()))
        Section("账号管理") {
            // 顺序按用户指定：UID管理 → 通行证账号 → 展柜UID
            SettingAction("UID管理", desc = "多 UID 切换、排序与账号昵称",
                onClick = onUidManage)
            SettingAction("通行证账号", desc = "App 内米哈游通行证登录（Cookie 仅存本机）",
                onClick = onPassportAccount)
            SettingAction("展柜UID", desc = "通过游戏内角色展柜获取角色数据",
                onClick = onShowcaseUid)
        }
        Section("个性化") {
            SettingAction("主题设置", desc = "浅色 / 深色 / 跟随系统", onClick = onTheme)
            SettingAction("板块排序", desc = "首页各板块的顺序与显隐", onClick = onHomeSettings)
            SettingAction("默认启动原神", desc = "首页右下角按钮 · 多客户端时可选择 / 设默认",
                onClick = onLaunchApp)
        }
        Section("数据与更新") {
            SettingAction("检查更新", desc = "从本仓库 GitHub Releases 查询", onClick = { showUpdate = true })
            SettingAction("更新日志", desc = "查看各版本改动", onClick = onChangelog)
            SettingAction("数据源设置", desc = "米游社官方板块 / Enka.Network / GitHub Releases",
                onClick = onDataSource)
            SettingAction("清除网络缓存", desc = "下次进入会重新拉取（有二次确认）",
                onClick = { clearConfirm = true })
        }
        Section("原神官方") {
            SettingAction("原神官网", desc = "ys.mihoyo.com · 系统浏览器打开",
                onClick = { Intents.browser(ctx, Intents.OFFICIAL_SITE) })
            SettingAction("原神下载", desc = "通过 Android 原生下载框架获取官方 APK",
                onClick = { Intents.downloadGameApk(ctx) })
        }
        Section("关于") {
            SettingAction("项目地址", desc = "GitHub 仓库 · 系统浏览器打开",
                onClick = { Intents.browser(ctx, Intents.PROJECT_URL) })
            SettingAction("使用说明", desc = "数据口径、评分说明与隐私提示", onClick = onUsage)
            SettingAction("当前版本", desc = "点击查看版本号", onClick = {
                Intents.toast(ctx, "日暮工具箱 ${GithubApi.LOCAL_VERSION}")
            })
        }
        Spacer(Modifier.height(20.dp))
        // 0.2.10：悬浮模式下给滚动内容末尾补一段，避免最后一张卡片被胶囊遮住；
        // 只在悬浮时加，通栏模式不多留空白。
        if (Prefs.floatingTabState.value) Spacer(Modifier.height(88.dp))
        // 0.2.29：补上 Scaffold 的 bottom inset / 通栏底栏高度，等价旧 Pager padding。
        Spacer(Modifier.height(outerPadding.calculateBottomPadding()))
    }

    if (showUpdate) {
        CheckUpdateDialog(onDismiss = { showUpdate = false })
    }

    // 0.2.6：清除缓存二次确认（Miuix 居中确认对话框）
    if (clearConfirm) {
        ConfirmDialog(
            title = "清除网络缓存",
            message = "将清空资讯、角色面板等本机缓存，下次进入会重新拉取。账号 Cookie 与设置不会被清除。",
            onDismiss = { clearConfirm = false },
            onConfirm = {
                com.rimu.toolbox.data.Cache.clearAll()
                Intents.toast(ctx, "已清除缓存，下次进入会重新拉取")
            },
        )
    }
}

@Composable
private fun Section(name: String, content: @Composable () -> Unit) {
    SmallTitle(name, insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp))
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        insideMargin = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    ) {
        content()
    }
}
