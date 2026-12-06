package com.rimu.toolbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rimu.toolbox.data.ApiResult
import com.rimu.toolbox.data.Fallback
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.data.ReleaseInfo
import com.rimu.toolbox.net.EnkaApi
import com.rimu.toolbox.net.GithubApi
import com.rimu.toolbox.net.ScoreEngine
import com.rimu.toolbox.util.Intents
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable private fun titleColor() = MiuixTheme.colorScheme.onSurface
@Composable private fun subColor() = MiuixTheme.colorScheme.onSurfaceVariantSummary

/** 来源小标签：实时 / 缓存 / 离线 */
@Composable
private fun SourceTag(source: String) {
    val tint = if (source == ApiResult.LIVE) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(tint.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(source, fontSize = 11.sp, color = tint)
    }
}

/* ---------------- 角色展柜 / 评分 ---------------- */

@Composable
fun EnkaPanelScreen() {
    val scope = rememberCoroutineScope()
    val styles = MiuixTheme.textStyles
    var uid by remember { mutableStateOf(Prefs.uid) }
    var result by remember { mutableStateOf<ApiResult<com.rimu.toolbox.data.EnkaPanel>?>(null) }
    var loading by remember { mutableStateOf(false) }

    fun query(force: Boolean) {
        loading = true
        scope.launch {
            Prefs.uid = uid
            result = EnkaApi.load(uid.trim(), force)
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        if (uid.isNotBlank()) query(false)
    }

    Column(
        Modifier.fillMaxSize()
            .overScrollVertical()
            .scrollEndHaptic()
            .verticalScroll(rememberScrollState(), overscrollEffect = null)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            insideMargin = PaddingValues(14.dp),
        ) {
            Text("公开角色展柜 · Enka.Network", style = styles.title3, color = titleColor())
            Spacer(Modifier.height(6.dp))
            Text(
                "只需 UID，不需要登录、不读取账号。对方需在游戏内开启「显示角色详情」。\n同 UID 至少间隔 5 分钟才会重新请求。",
                fontSize = 12.sp, color = subColor(),
            )
            Spacer(Modifier.height(10.dp))
            TextField(
                value = uid, onValueChange = { uid = it },
                label = "输入 8~10 位 UID", modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                TextButton(text = "查询", modifier = Modifier.weight(1f), onClick = { query(false) })
                Spacer(Modifier.width(10.dp))
                TextButton(text = "强制刷新", modifier = Modifier.weight(1f), onClick = { query(true) })
            }
        }

        if (loading) {
            Spacer(Modifier.height(12.dp))
            Text("正在拉取…", fontSize = 13.sp, color = subColor())
        }

        result?.let { r ->
            val p = r.data
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("面板数据", style = styles.title3, color = titleColor(), modifier = Modifier.weight(1f))
                SourceTag(r.source)
            }
            if (r.message.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(r.message, fontSize = 12.sp, color = subColor())
            }

            Spacer(Modifier.height(8.dp))
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                insideMargin = PaddingValues(14.dp),
            ) {
                Text(p.nickname, style = styles.title2, color = titleColor())
                Spacer(Modifier.height(6.dp))
                Text("冒险等阶 ${p.level}  ·  世界等级 ${p.worldLevel}  ·  深境螺旋 ${p.abyss}",
                    fontSize = 13.sp, color = subColor())
                if (p.characters.isEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("对方未公开展示角色", fontSize = 13.sp, color = subColor())
                }
            }

            if (p.characters.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                SmallTitle("展示角色（${p.characters.size}）",
                    insideMargin = PaddingValues(vertical = 8.dp))
                p.characters.forEach { c ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        insideMargin = PaddingValues(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${c.name}  Lv.${c.level}", style = styles.body2, color = titleColor())
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "武器 Lv.${c.weaponLevel} ${c.weaponRarity}★  ·  " +
                                            "天赋合计 ${c.talentTotal}  ·  命座 ${c.constellation}",
                                    fontSize = 12.sp, color = subColor(),
                                )
                                Spacer(Modifier.height(3.dp))
                                Text("圣遗物评分 ${"%.1f".format(c.artifactScore)} / 250",
                                    fontSize = 12.sp, color = subColor())
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text("${c.totalScore}", style = styles.title2, color = titleColor())
                                Text(ScoreEngine.grade(c.totalScore), fontSize = 11.sp, color = subColor())
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                "评分为社区通用近似算法（等级 / 武器 / 圣遗物副词条 / 天赋 / 命座加权），非官方数据。" +
                        "角色名使用内置常见映射，未收录会显示「角色 #ID」。",
                fontSize = 11.sp, color = subColor(),
            )
        }
        Spacer(Modifier.height(20.dp))
    }
}

/* ---------------- 更新日志 ---------------- */

@Composable
fun ChangelogScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<ApiResult<List<ReleaseInfo>>?>(null) }
    val styles = MiuixTheme.textStyles

    fun load(force: Boolean) {
        scope.launch { result = GithubApi.changelog(force) }
    }
    LaunchedEffect(Unit) { load(false) }

    Column(
        Modifier.fillMaxSize()
            .overScrollVertical()
            .scrollEndHaptic()
            .verticalScroll(rememberScrollState(), overscrollEffect = null)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("更新日志", style = styles.title3, color = titleColor(), modifier = Modifier.weight(1f))
            result?.let { SourceTag(it.source) }
        }
        result?.message?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, fontSize = 12.sp, color = subColor())
        }
        Spacer(Modifier.height(8.dp))
        result?.data?.forEach { r ->
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                insideMargin = PaddingValues(14.dp),
                onClick = { Intents.browser(ctx, r.htmlUrl) },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(r.tag, style = styles.title3, color = titleColor(), modifier = Modifier.weight(1f))
                    Text(r.publishedAt, fontSize = 12.sp, color = subColor())
                }
                if (r.name.isNotBlank() && r.name != r.tag) {
                    Spacer(Modifier.height(4.dp))
                    Text(r.name, style = styles.body2, color = titleColor())
                }
                Spacer(Modifier.height(8.dp))
                Text(r.body, fontSize = 13.sp, color = subColor())
                if (r.apkUrl.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text("含 APK 附件 · 点卡片前往 Release 页", fontSize = 12.sp, color = subColor())
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        TextButton(
            text = "强制刷新",
            colors = ButtonDefaults.textButtonColorsPrimary(),
            onClick = { load(true) },
        )
        Spacer(Modifier.height(20.dp))
    }
}

/* ---------------- 使用说明 ---------------- */

@Composable
fun UsageScreen() {
    Column(
        Modifier.fillMaxSize()
            .overScrollVertical()
            .scrollEndHaptic()
            .verticalScroll(rememberScrollState(), overscrollEffect = null)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(16.dp),
        ) {
            Text(Fallback.USAGE.trim(), fontSize = 13.sp, color = titleColor())
        }
        Spacer(Modifier.height(20.dp))
    }
}

/* ---------------- 检查更新弹窗 ---------------- */

@Composable
fun CheckUpdateDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<ApiResult<ReleaseInfo?>?>(null) }
    var show by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) { result = GithubApi.latest() }

    WindowDialog(
        show = show,
        title = "检查更新",
        onDismissRequest = { show = false; onDismiss() },
    ) {
        Column(Modifier.fillMaxWidth()) {
            when {
                result == null -> Text("正在向 GitHub 查询…", fontSize = 14.sp, color = subColor())
                else -> {
                    val r = result!!
                    SourceTag(r.source)
                    Spacer(Modifier.height(10.dp))
                    val rel = r.data
                    if (rel == null) {
                        Text("仓库还没有发布过 Release。", fontSize = 14.sp, color = titleColor())
                    } else {
                        val newer = GithubApi.isNewer(rel.tag)
                        Text(
                            "当前版本 ${GithubApi.LOCAL_VERSION}\n最新版本 ${rel.tag}（${rel.publishedAt}）\n" +
                                    if (newer) "发现新版本 🎉" else "已是最新版本",
                            fontSize = 14.sp, color = titleColor(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(rel.body.take(300), fontSize = 12.sp, color = subColor())
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                TextButton(
                    text = "关闭", modifier = Modifier.weight(1f),
                    onClick = { show = false; onDismiss() },
                )
                Spacer(Modifier.width(10.dp))
                TextButton(
                    text = "前往 Release",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val u = result?.data?.apkUrl?.takeIf { it.isNotBlank() }
                            ?: result?.data?.htmlUrl
                            ?: "https://github.com/jinmu1757-ops/rimu-toolbox/releases"
                        Intents.browser(ctx, u)
                        show = false; onDismiss()
                    },
                )
            }
        }
    }
}
