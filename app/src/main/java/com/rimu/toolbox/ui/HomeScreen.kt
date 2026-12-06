package com.rimu.toolbox.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rimu.toolbox.data.ApiResult
import com.rimu.toolbox.data.Fallback
import com.rimu.toolbox.data.NewsItem
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.data.SampleData
import com.rimu.toolbox.data.ToolCatalog
import com.rimu.toolbox.data.ToolItem
import com.rimu.toolbox.net.Api
import com.rimu.toolbox.net.NewsApi
import com.rimu.toolbox.util.GenshinLauncher
import com.rimu.toolbox.util.Intents
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** 资讯来源小标签 */
@Composable
private fun NewsSourceChip(source: String) {
    val tint = when (source) {
        ApiResult.LIVE -> MiuixTheme.colorScheme.primary
        ApiResult.CACHE -> Color(0xFFE8A33D)
        ApiResult.FALLBACK -> Color(0xFFE06C6C)
        else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(tint.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(source, style = MiuixTheme.textStyles.footnote1, color = tint)
    }
}

/** 统一的 Miuix 卡片：内边距 + 按下下沉反馈 + 交错淡入上滑进场 */
@Composable
private fun EnterCard(
    index: Int,
    modifier: Modifier = Modifier,
    insideMargin: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    pressFeedback: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val delay = 60 + index * 70
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(durationMillis = 320, delayMillis = delay)) +
                slideInVertically(animationSpec = tween(durationMillis = 320, delayMillis = delay)) { it / 5 },
    ) {
        Card(
            modifier = modifier,
            insideMargin = insideMargin,
            pressFeedbackType = if (pressFeedback) PressFeedbackType.Sink else PressFeedbackType.None,
            showIndication = pressFeedback,
            onClick = onClick,
            content = content,
        )
    }
}

@Composable
fun HomeScreen(
    refreshTick: Int,
    enterTick: Int,
    onOpenTool: (ToolItem) -> Unit,
    onHomeSettings: () -> Unit,
    onAccountSettings: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val title = MiuixTheme.colorScheme.onSurface
    val sub = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val styles = MiuixTheme.textStyles

    var quoteIndex by remember { mutableIntStateOf(0) }
    var quoteExpanded by remember { mutableStateOf(false) }
    var signText by remember { mutableStateOf("读取中…") }
    var accountMenu by remember { mutableStateOf(false) }
    var newsResult by remember { mutableStateOf<ApiResult<List<NewsItem>>?>(null) }
    var newsLoading by remember { mutableStateOf(false) }
    var launchPicker by remember { mutableStateOf(false) }
    var launchApps by remember { mutableStateOf<List<GenshinLauncher.AppInfo>>(emptyList()) }

    /**
     * 首页悬浮按钮：
     * 设了默认且能启动 → 直接走；只装一个 → 直接走；多个 → 底部弹窗选。
     * 默认应用被卸载时会自动退回「询问」，不会卡死。
     */
    fun startGenshin() {
        val def = Prefs.defaultLaunchPkg
        if (def.isNotBlank() && GenshinLauncher.launch(ctx, def)) return

        val apps = GenshinLauncher.detect(ctx)
        if (apps.isEmpty()) {
            Intents.toast(ctx, "没检测到原神客户端，先装一个原神或云·原神吧")
            return
        }
        if (apps.size == 1) {
            if (!GenshinLauncher.launch(ctx, apps[0].pkg)) {
                Intents.toast(ctx, "启动失败：这个应用暂时不可启动")
            }
            return
        }
        launchApps = apps
        launchPicker = true
    }

    val accounts = Prefs.accounts
    val active = accounts.getOrNull(Prefs.activeAccount)

    fun refreshNews(force: Boolean) {
        newsLoading = true
        scope.launch {
            newsResult = NewsApi.load(force)
            newsLoading = false
        }
    }

    // 每次「进入首页」（切回首页 Tab / 从二级页面返回）都重新抽一条语句
    LaunchedEffect(enterTick) {
        quoteIndex = kotlin.random.Random.nextInt(SampleData.quotes.size)
    }
    LaunchedEffect(refreshTick, active?.cookie) {
        signText = Api.signInfo(active)
    }
    LaunchedEffect(refreshTick) { refreshNews(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize()
                .overScrollVertical()
                .scrollEndHaptic()
                .verticalScroll(rememberScrollState(), overscrollEffect = null)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
        var card = 0

        // ① 名台词卡片（对标 HyperLyric：点开展示全部语句，点选切换）
        if (Prefs.showQuote) {
            val q = SampleData.quotes[quoteIndex % SampleData.quotes.size]
            EnterCard(
                index = card++,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                onClick = null,
                pressFeedback = true,
            ) {
                AnimatedVisibility(visible = !quoteExpanded) {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .clickable { quoteExpanded = true },
                    ) {
                        Text("「${q.text}」", style = styles.title2, color = title)
                        Spacer(Modifier.height(10.dp))
                        Text("—— ${q.from}", style = styles.footnote1, color = sub,
                            modifier = Modifier.align(Alignment.End))
                    }
                }
                AnimatedVisibility(visible = quoteExpanded) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SampleData.quotes.forEachIndexed { i, item ->
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        quoteIndex = i
                                        quoteExpanded = false
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                            ) {
                                Text("${i + 1}.", style = styles.footnote1, color = sub,
                                    modifier = Modifier.padding(end = 8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("「${item.text}」", style = styles.body2, color = title)
                                    Spacer(Modifier.height(3.dp))
                                    Text("—— ${item.from}", style = styles.footnote1, color = sub)
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("收起", style = styles.footnote1, color = sub,
                            modifier = Modifier.align(Alignment.End)
                                .clickable { quoteExpanded = false }
                                .padding(8.dp))
                    }
                }
            }
        }

        // ② 官方资讯卡片（米游社原神官方板块，实时 / 缓存 / 离线三级兜底）
        if (Prefs.showNews) {
            val news = newsResult?.data ?: Fallback.news
            EnterCard(
                index = card++,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("最新资讯", style = styles.title3, color = title)
                    Spacer(Modifier.width(8.dp))
                    NewsSourceChip(newsResult?.source ?: "读取中")
                    Spacer(Modifier.weight(1f))
                    Text(if (newsLoading) "刷新中" else "刷新", style = styles.footnote1, color = sub,
                        modifier = Modifier.clickable { refreshNews(true) }.padding(horizontal = 6.dp))
                    Text("更多 ›", style = styles.footnote1, color = sub,
                        modifier = Modifier.clickable { Intents.openForum(ctx) }.padding(horizontal = 6.dp))
                }
                Spacer(Modifier.height(8.dp))
                val src = newsResult?.source
                Text(
                    newsResult?.message?.takeIf { it.isNotBlank() }
                        ?: "正在获取米游社原神官方板块…",
                    style = styles.footnote1,
                    color = if (src == ApiResult.CACHE || src == ApiResult.FALLBACK) {
                        Color(0xFFE8A33D)
                    } else sub,
                )
                Spacer(Modifier.height(12.dp))
                news.forEachIndexed { i, n ->
                    if (i > 0) Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                if (n.postId.isBlank()) Intents.openForum(ctx)
                                else Intents.openPost(ctx, n.postId)
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RemoteImage(
                            url = n.image,
                            contentDescription = n.title,
                            modifier = Modifier.size(72.dp, 56.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            placeholder = {
                                Box(
                                    modifier = Modifier.size(72.dp, 56.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MiuixTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(n.category.take(2), style = styles.footnote1,
                                        color = Color.White)
                                }
                            },
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(n.title, style = styles.body2, color = title, maxLines = 2)
                            Spacer(Modifier.height(4.dp))
                            Text("${n.date}  ·  ${n.category}", style = styles.footnote1, color = sub)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("点条目跳米游社 App，没装则走浏览器", style = styles.footnote1, color = sub)
            }
        }

        // ③ 米游社签到卡片（右上角「更多」切换 Cookie 用户）
        if (Prefs.showSign) {
            EnterCard(
                index = card++,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("米游社签到", style = styles.title3, color = title,
                        modifier = Modifier.weight(1f))
                    Text("更多", style = styles.footnote1, color = sub,
                        modifier = Modifier.clickable { accountMenu = true })
                }
                Spacer(Modifier.height(10.dp))
                Text("当前账号：${active?.name ?: "未添加"}", style = styles.body2, color = title)
                Spacer(Modifier.height(4.dp))
                Text(signText, style = styles.footnote1, color = sub)
                Spacer(Modifier.height(12.dp))
                TextButton(
                    text = "一键签到",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        scope.launch {
                            val r = Api.doSign(active)
                            signText = r
                            Intents.toast(ctx, r)
                        }
                    },
                )
            }
        }

        // ④ 常用功能（上限 5，设置入口在首页右上角）
        EnterCard(
            index = card++,
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp)) {
                Text("常用功能", style = styles.title3, color = title,
                    modifier = Modifier.weight(1f))
                Text("更多", style = styles.footnote1, color = sub,
                    modifier = Modifier.clickable(onClick = onHomeSettings))
            }
            Spacer(Modifier.height(10.dp))
            val ids = Prefs.homeIds.take(5)
            if (ids.isEmpty()) {
                Text("还没有添加常用功能，点右上角设置", style = styles.footnote1, color = sub,
                    modifier = Modifier.padding(horizontal = 4.dp))
            }
            ids.chunked(2).forEach { rowIds ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    rowIds.forEach { id ->
                        ToolCatalog.byId(id)?.let { t ->
                            Card(
                                modifier = Modifier.weight(1f).padding(4.dp),
                                insideMargin = PaddingValues(12.dp),
                                pressFeedbackType = PressFeedbackType.Sink,
                                showIndication = true,
                                onClick = { onOpenTool(t) },
                            ) {
                                Text(t.name, style = styles.body2, color = title)
                                Spacer(Modifier.height(4.dp))
                                Text(t.desc, style = styles.footnote1, color = sub, maxLines = 2)
                            }
                        }
                    }
                    if (rowIds.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        }

        // 右下角悬浮按钮：一键启动原神
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 22.dp)
                .shadow(10.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(MiuixTheme.colorScheme.primary)
                .clickable { startGenshin() }
                .padding(horizontal = 18.dp, vertical = 13.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("▶", style = styles.body2, color = Color.White)
                Spacer(Modifier.width(6.dp))
                Text("启动原神", style = styles.body2, color = Color.White)
            }
        }
    }

    if (accountMenu) {
        val items = accounts.mapIndexed { i, a ->
            (if (i == Prefs.activeAccount) "● " else "○ ") + a.name to {
                Prefs.activeAccount = i
            }
        } + listOf("账户设置" to onAccountSettings)
        SimpleMenuDialog(title = "切换签到账号", items = items, onDismiss = { accountMenu = false })
    }

    if (launchPicker) {
        LaunchAppDialog(
            apps = launchApps,
            onDismiss = { launchPicker = false },
            onLaunch = { pkg ->
                if (!GenshinLauncher.launch(ctx, pkg)) {
                    Intents.toast(ctx, "启动失败：这个应用暂时不可启动")
                }
            },
        )
    }
}
