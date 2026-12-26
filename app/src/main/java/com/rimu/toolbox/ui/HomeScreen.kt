package com.rimu.toolbox.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import android.os.SystemClock
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rimu.toolbox.data.ApiResult
import com.rimu.toolbox.data.AppStorage
import com.rimu.toolbox.data.Fallback
import com.rimu.toolbox.data.NewsItem
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.data.SampleData
import com.rimu.toolbox.data.ToolCatalog
import com.rimu.toolbox.data.ToolItem
import com.rimu.toolbox.net.NewsApi
import com.rimu.toolbox.net.MihoyoBbsApi
import com.rimu.toolbox.net.MihoyoSignApi
import com.rimu.toolbox.util.GenshinLauncher
import com.rimu.toolbox.util.Intents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.FloatingActionButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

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
            pressFeedbackType = PressFeedbackType.Sink,
            showIndication = pressFeedback,
            onClick = onClick,
            content = content,
        )
    }
}

/** 0.2.4：树脂 / 探索派遣占位行（0.3 接实时接口） */
@Composable
private fun StateLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, fontSize = 13.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.weight(1f))
        Text(value, fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface)
    }
}

/**
 * 单条资讯：0.2.11 固定缩略图框，保证右侧文字起始位置整齐。
 *
 * 0.2.10 让缩略图宽度随原图比例变化，结果每张图宽度不同，标题就跟着
 * 前后错 1~2 个字。本版改成**固定 96×56dp 的框**，图片用 ContentScale.Fit
 * 按各自原图真实比例完整显示（不拉伸、不裁剪，留白由浅色底补），
 * 文字永远从同一个 x 开始。封面仍按原图比例呈现，只是不再影响排版。
 */
@Composable
private fun NewsRow(n: NewsItem, onClick: () -> Unit) {
    val title = MiuixTheme.colorScheme.onSurface
    val sub = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val styles = MiuixTheme.textStyles
    val shape = RoundedCornerShape(12.dp)
    val thumbModifier = Modifier
        .size(96.dp, 56.dp)
        .clip(shape)
        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.08f))

    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RemoteImage(
            url = n.image,
            contentDescription = n.title,
            contentScale = ContentScale.Fit,
            modifier = thumbModifier,
            disk = AppStorage.informationDir,
            placeholder = {
                Box(modifier = thumbModifier, contentAlignment = Alignment.Center) {
                    Text(n.category.take(2), style = styles.footnote1,
                        color = MiuixTheme.colorScheme.primary)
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

@Composable
fun HomeScreen(
    refreshTick: Int,
    enterTick: Int,
    onOpenTool: (ToolItem) -> Unit,
    onHomeSettings: () -> Unit,
    onAccountSettings: () -> Unit,
    outerPadding: PaddingValues = PaddingValues(0.dp),
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val title = MiuixTheme.colorScheme.onSurface
    val sub = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val styles = MiuixTheme.textStyles
    val density = LocalDensity.current

    var quoteIndex by remember { mutableIntStateOf(0) }
    var quoteExpanded by remember { mutableStateOf(false) }
    var signText by remember { mutableStateOf("读取中…") }
    var signSource by remember { mutableStateOf(ApiResult.FALLBACK) }
    var signNeedVerify by remember { mutableStateOf(false) }
    var signBusy by remember { mutableStateOf(false) }
    var accountMenu by remember { mutableStateOf(false) }
    var newsResult by remember { mutableStateOf<ApiResult<List<NewsItem>>?>(null) }
    var newsExpanded by remember { mutableStateOf(false) }

    // 0.2.9：前 2 条 + 展开的 6 条封面一起预取进内存缓存。
    // 之前只在 NewsRow 进入组合时才拉图，展开剩下 6 条会明显"先空白再出图"。
    val newsForPrefetch = newsResult?.data ?: Fallback.news
    LaunchedEffect(newsForPrefetch) {
        withContext(Dispatchers.IO) {
            newsForPrefetch.take(8).forEach {
                BitmapLoader.prefetch(it.image, AppStorage.informationDir)
            }
        }
    }
    var refreshing by remember { mutableStateOf(false) }
    // 0.2.26：刷新期间界面保持的下拉位移；加载成功后再归零（"上移界面"）。
    var holdOffset by remember { mutableFloatStateOf(0f) }
    var newsRefreshing by remember { mutableStateOf(false) }
    var stateRefreshing by remember { mutableStateOf(false) }
    var stateRefreshAt by remember { mutableStateOf("") }
    // 0.3：实时状态（树脂 / 探索派遣）由通行证 Cookie + DS 签名从官方接口拉取
    var realtime by remember { mutableStateOf<MihoyoBbsApi.RealtimeState?>(null) }
    var realtimeSource by remember { mutableStateOf(ApiResult.FALLBACK) }
    var realtimeMessage by remember { mutableStateOf("") }
    var launchPicker by remember { mutableStateOf(false) }
    var launchApps by remember { mutableStateOf<List<GenshinLauncher.AppInfo>>(emptyList()) }
    var toolsSortShow by remember { mutableStateOf(false) }
    var localTick by remember { mutableIntStateOf(0) }

    // 板块顺序、常用功能：设置页改动后靠 refreshTick / localTick 触发重组
    val sections = remember(refreshTick, localTick) { Prefs.homeSections.filter { it.on } }
    val homeIds = remember(refreshTick, localTick) { Prefs.homeIds.take(8) }

    val scrollState = rememberScrollState()
    var pullPx by remember { mutableFloatStateOf(0f) }
    val thresholdPx = remember(density) { with(density) { 90.dp.toPx() } }
    val maxPullPx = remember(density) { with(density) { 150.dp.toPx() } }

    val accounts = Prefs.accounts
    val active = accounts.getOrNull(Prefs.activeAccount)

    fun stamp(): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

    /** 只刷资讯 */
    fun refreshNews() {
        newsRefreshing = true
        scope.launch {
            try { newsResult = NewsApi.load(true) }
            finally { newsRefreshing = false }
        }
    }

    /** 只刷实时状态（树脂 / 探索派遣） */
    fun refreshState(force: Boolean = true) {
        stateRefreshing = true
        scope.launch {
            try {
                val r = MihoyoBbsApi.load(ctx, active, force)
                realtime = r.state
                realtimeSource = r.source
                realtimeMessage = r.message
                if (r.state != null) stateRefreshAt = stamp()
            } finally { stateRefreshing = false }
        }
    }

    /** 只刷签到状态（对齐 gsuid_core sign.py：先查 info，不发起签到 POST） */
    fun refreshSign(force: Boolean = false) {
        scope.launch {
            val r = MihoyoSignApi.status(ctx, active, force)
            signText = r.text
            signSource = r.source
            signNeedVerify = false
        }
    }

    /** 下拉刷新：一键刷新全部 */
    fun refreshAll(forceNews: Boolean = true, indicator: Boolean = true) {
        if (indicator) {
            refreshing = true
            // 松手后不再瞬间弹回：刷新期间把界面留在下拉位置
            holdOffset = thresholdPx * 0.32f
        }
        // 0.2.33：记录圈的展示起点，让「最短展示时长 0.5s」从下拉松手算起，
        // 而不是从请求完成算起。
        val startedAt = SystemClock.elapsedRealtime()
        scope.launch {
            try {
                newsResult = NewsApi.load(forceNews)
                val sr = MihoyoSignApi.status(ctx, active, true)
                signText = sr.text
                signSource = sr.source
                signNeedVerify = false
                // 下拉刷新是明确的用户动作，允许穿透 60s 缓存与失败冷却
                val r = MihoyoBbsApi.load(ctx, active, true)
                realtime = r.state
                realtimeSource = r.source
                realtimeMessage = r.message
                if (r.state != null) stateRefreshAt = stamp()
            } finally {
                if (indicator) {
                    // 0.2.33：刷新在 0.5s 内完成时，补足剩余时间让圈转满 0.5s
                    // 再收起；超过 0.5s 的慢刷新则完成即收起，不再硬等半秒。
                    val left = 500L - (SystemClock.elapsedRealtime() - startedAt)
                    if (left > 0L) delay(left)
                    refreshing = false          // 圈淡出 + 预留空间收缩
                    delay(240L)                  // 等淡出/收缩完成
                    holdOffset = 0f              // 再上移界面
                }
            }
        }
    }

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

    LaunchedEffect(enterTick) {
        quoteIndex = kotlin.random.Random.nextInt(SampleData.quotes.size)
    }
    LaunchedEffect(refreshTick, active?.cookie) {
        refreshSign(false)
        refreshState(false)
    }
    LaunchedEffect(refreshTick) { refreshAll(false, false) }

    // Initial pass「旁听」下拉手势：不消费事件，verticalScroll 照常工作
    val refreshingNow = rememberUpdatedState(refreshing)
    val pullModifier = Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                var ev = awaitPointerEvent(PointerEventPass.Initial)
                val down = ev.changes.firstOrNull { it.pressed } ?: continue
                if (scrollState.value != 0) continue
                var lastY = down.position.y
                var accum = 0f
                var tracking = true
                while (tracking) {
                    ev = awaitPointerEvent(PointerEventPass.Initial)
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) { tracking = false; break }
                    val dy = ch.position.y - lastY
                    lastY = ch.position.y
                    if (dy > 0f && scrollState.value == 0) {
                        accum += dy
                        pullPx = (accum * 0.45f).coerceIn(0f, maxPullPx)
                    } else if (dy < 0f) {
                        accum = 0f
                        pullPx = 0f
                    }
                }
                // 0.2.30：下拉途中只显示圈、不发请求；松手且超过阈值才 refreshAll。
                // 未过阈值松手：pullPx 归零 => 圈淡出、专属空间收缩，不加载。
                if (pullPx >= thresholdPx && !refreshingNow.value) refreshAll(true)
                pullPx = 0f
            }
        }
    }

    // 0.2.26：跟手阶段用高刚度 spring 近似即时跟随；刷新结束归零时
    // 切 tween 平滑上移，不再是「指示器一消失、界面瞬间弹回」。
    // 0.2.28：位移只由 holdOffset 驱动，与 refreshing 解耦。
    // 这样「refreshing 变 false 隐藏圈」时界面仍停在下拉位置，
    // 直到 holdOffset 归零才上移，顺序清晰、圈不会被页面带走。
    val pullTarget = if (holdOffset > 0f) holdOffset else pullPx * 0.32f
    val smoothOffset by animateFloatAsState(
        targetValue = pullTarget,
        animationSpec = if (pullPx > 0f || holdOffset > 0f) {
            spring<Float>(stiffness = Spring.StiffnessHigh)
        } else {
            tween<Float>(durationMillis = 260)
        },
        label = "pullOffset",
    )

    // 0.2.34：Miuix `overScrollVertical`（经 pageScrollModifiers 挂在本滚动列上）
    // 会把阻尼位移 + 松手后的 spring 回弹叠加到整个 Column 的 placement 上。
    // 下拉时它把内容往下推，松手后一路弹回 0，于是加载过程中加载圈被一起
    // "自动上移"，只有手指按住不放时才能看到 —— 与 pullPx 归零叠加后更明显。
    // 同一个位移已由 onOffsetChanged 写进 TopAppBarState.overscrollOffset，
    // 这里读出来在放置前减掉：Column 总位移 = smoothOffset + overscrollOffset
    // - overscrollOffset = smoothOffset，恒等于跟手/保持位移，圈不再漂移。
    // 只读不写，TopAppBar 的「最上端下拉标题栏」联动完全不受影响。
    val pageOverscrollOffset = LocalPageScrollBehavior.current?.state?.overscrollOffset ?: 0f

    Box(modifier = Modifier.fillMaxSize().then(pullModifier)) {
        Column(
            modifier = Modifier.fillMaxSize()
                .offset { IntOffset(0, (smoothOffset - pageOverscrollOffset).roundToInt()) }
                .pageScrollModifiers()
                .scrollEndHaptic()
                .verticalScroll(scrollState, overscrollEffect = null)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            // 0.2.29：Scaffold 的 contentWindowInsets 改由滚动列首尾 spacer 承担，
            // 初始避开顶栏，滚动时卡片进入顶栏背后，顶栏模糊才能采到内容。
            Spacer(Modifier.height(outerPadding.calculateTopPadding()))
            // 0.2.27：为刷新指示器预留显示位置。指示器画在这段专属空间里，
            // 不再是叠在内容上方的浮层（align TopCenter 的 Box 会盖住卡片/文字）。
            // 高度随下拉/刷新展开→收起，内容自然下移/上移，互不覆盖。
            // 0.2.32：静止时隐藏（启动 App 不露出转圈）；下拉一开始就显示
            // 且整个下拉/加载过程常显不隐藏，加载成功后才淡出。
            // MiuixLoadingRing 的 progress 固定 1f，appear 恒 1f，
            // InfiniteProgressIndicator 自带无限旋转；发请求仍只在松手且
            // 超过阈值后（见手势处 refreshAll）。
            val indicatorVisible = pullPx > 0f || refreshing
            val indicatorHeight by animateDpAsState(
                targetValue = if (indicatorVisible) 36.dp else 0.dp,
                animationSpec = tween(durationMillis = 220),
                label = "indicatorSlot",
            )
            // 0.2.28：显式淡出。注意这里必须放在 Column 作用域、不能塞进
            // 下面的 Box { } 里 —— BoxScope 带 @LayoutScopeMarker 会屏蔽外层
            // ColumnScope 的隐式 receiver，Compose 的 ColumnScope.AnimatedVisibility
            // 成员扩展就会报 DSL_SCOPE_VIOLATION。与本文件其它 AnimatedVisibility
            // 同款写法，已验证可编译。
            AnimatedVisibility(
                visible = indicatorVisible,
                enter = fadeIn(tween(durationMillis = 120)),
                exit = fadeOut(tween(durationMillis = 150)),
            ) {
                Box(
                    // 0.2.29：加载动画整体上移 6dp（仍留在预留空间内，clip 不会裁到圈）。
                    modifier = Modifier.fillMaxWidth().height(indicatorHeight)
                        .offset(y = (-6).dp).clipToBounds(),
                    contentAlignment = Alignment.Center,
                ) {
                    // Box 高度收缩到 0 的过程中内容仍会绘制，
                    // clipToBounds 保证它随专属空间一起被裁掉，不会溢出到卡片上。
                    // 0.2.30：下拉一开始就完整转圈（progress 传 1f），
                    // 不再按跟手进度渐显；淡入淡出由外层 AnimatedVisibility 管。
                    MiuixLoadingRing(
                        progress = 1f,
                        refreshing = refreshing,
                    )
                }
            }
            // 0.2.6：按「板块排序」里的顺序渲染，隐藏的板块直接跳过
            sections.forEachIndexed { idx, sec ->
                when (sec.id) {

                    /* ---------------- ① 名台词 ---------------- */
                    "quote" -> {
                        val q = SampleData.quotes[quoteIndex % SampleData.quotes.size]
                        EnterCard(
                            index = idx,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            onClick = null,
                        ) {
                            AnimatedVisibility(visible = !quoteExpanded) {
                                Column(Modifier.fillMaxWidth().clickable { quoteExpanded = true }) {
                                    Text("「${q.text}」", fontSize = 15.sp, color = title)
                                    Spacer(Modifier.height(6.dp))
                                    Text("—— ${q.from}", style = styles.footnote1, color = sub,
                                        modifier = Modifier.align(Alignment.End))
                                }
                            }
                            AnimatedVisibility(visible = quoteExpanded) {
                                Column(Modifier.fillMaxWidth()) {
                                    SampleData.quotes.forEachIndexed { i, item ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { quoteIndex = i; quoteExpanded = false }
                                                .padding(vertical = 5.dp, horizontal = 4.dp),
                                        ) {
                                            Text("${i + 1}.", style = styles.footnote1, color = sub,
                                                modifier = Modifier.padding(end = 8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("「${item.text}」", fontSize = 13.sp, color = title)
                                                Spacer(Modifier.height(2.dp))
                                                Text("—— ${item.from}", style = styles.footnote1, color = sub)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text("收起", style = styles.footnote1, color = sub,
                                        modifier = Modifier.align(Alignment.End)
                                            .clickable { quoteExpanded = false }.padding(4.dp))
                                }
                            }
                        }
                    }

                    /* ---------------- ② 实时状态（0.3 接入官方实时便笺） ---------------- */
                    "state" -> EnterCard(
                        index = idx,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("实时状态", style = styles.title3, color = title,
                                modifier = Modifier.weight(1f))
                            NewsSourceChip(realtimeSource)
                            Spacer(Modifier.width(8.dp))
                            Text(if (stateRefreshing) "刷新中" else "刷新", style = styles.footnote1, color = sub,
                                modifier = Modifier.clickable { refreshState() }.padding(horizontal = 6.dp))
                        }
                        Spacer(Modifier.height(10.dp))
                        val s = realtime
                        val done = s?.expeditions?.count { it.finished } ?: 0
                        val ongoing = (s?.expeditions?.size ?: 0) - done
                        StateLine("原粹树脂", if (s != null) "${s.resin} / ${s.maxResin}" else "— / 200")
                        StateLine("恢复至满", if (s != null) MihoyoBbsApi.duration(s.resinRecoverySeconds) else "—")
                        StateLine("探索派遣", if (s != null) "${s.expeditionNum} / ${s.maxExpedition}" else "— / 5")
                        StateLine("派遣详情", if (s != null) "已完成 $done · 进行中 $ongoing" else "—")
                        Spacer(Modifier.height(8.dp))
                        Text(
                            (if (s != null) "游戏UID ${s.roleUid} · " else "") +
                                    (if (stateRefreshAt.isBlank()) "尚未刷新" else "上次刷新 $stateRefreshAt") +
                                    (if (realtimeMessage.isBlank()) "" else "  ·  $realtimeMessage"),
                            fontSize = 11.sp, color = sub,
                        )
                        // 5003 / 1034 是官方设备验证与人机验证，客户端不能自行绕过，
                        // 给一个直达米游社 App 的入口，验证完回来点「刷新」
                        if (realtimeMessage.contains("5003") || realtimeMessage.contains("1034")) {
                            Spacer(Modifier.height(6.dp))
                            Text("去米游社验证 ›", fontSize = 13.sp,
                                color = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.clickable { Intents.openForum(ctx) }.padding(vertical = 4.dp))
                        }
                    }

                    /* ---------------- ③ 官方资讯 ---------------- */
                    "news" -> {
                        val news = newsResult?.data ?: Fallback.news
                        val pinned = news.take(2)
                        val rest = news.drop(2)
                        EnterCard(
                            index = idx,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("最新资讯", style = styles.title3, color = title)
                                Spacer(Modifier.width(8.dp))
                                NewsSourceChip(newsResult?.source ?: "读取中")
                                Spacer(Modifier.weight(1f))
                                Text(if (newsRefreshing) "刷新中" else "刷新", style = styles.footnote1, color = sub,
                                    modifier = Modifier.clickable { refreshNews() }.padding(horizontal = 6.dp))
                            }
                            Spacer(Modifier.height(8.dp))
                            // 0.2.32：任何情况只显示「米游社官方资讯」，不再暴露缓存 / 条数 / 错误细节
                            Text("米游社官方资讯", style = styles.footnote1, color = sub)
                            Spacer(Modifier.height(12.dp))
                            pinned.forEach { n ->
                                NewsRow(n) {
                                    if (n.postId.isBlank()) Intents.openForum(ctx)
                                    else Intents.openPost(ctx, n.postId)
                                }
                                Spacer(Modifier.height(10.dp))
                            }

                            // 展开内容先渲染；「更多」放在展开菜单内部的最下端
                            AnimatedVisibility(visible = newsExpanded && rest.isNotEmpty()) {
                                Column {
                                    rest.forEach { n ->
                                        Spacer(Modifier.height(10.dp))
                                        NewsRow(n) {
                                            if (n.postId.isBlank()) Intents.openForum(ctx)
                                            else Intents.openPost(ctx, n.postId)
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text("更多 ›", style = styles.footnote1, color = sub,
                                        modifier = Modifier.align(Alignment.End)
                                            .clickable { Intents.openForum(ctx) }
                                            .padding(horizontal = 6.dp, vertical = 4.dp))
                                }
                            }

                            if (rest.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.08f))
                                        .clickable { newsExpanded = !newsExpanded }
                                        .padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        if (newsExpanded) "收起其余 ${rest.size} 条"
                                        else "展开其余 ${rest.size} 条资讯",
                                        fontSize = 13.sp, color = MiuixTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (newsExpanded) "⌃" else "⌄", fontSize = 14.sp,
                                        color = MiuixTheme.colorScheme.primary)
                                }
                            } else {
                                // 没有展开菜单时，「更多」仍作为唯一入口留在底部
                                Spacer(Modifier.height(8.dp))
                                Text("更多 ›", style = styles.footnote1, color = sub,
                                    modifier = Modifier.align(Alignment.End)
                                        .clickable { Intents.openForum(ctx) }
                                        .padding(horizontal = 6.dp, vertical = 4.dp))
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }

                    /* ---------------- ④ 米游社签到 ---------------- */
                    "sign" -> EnterCard(
                        index = idx,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("米游社签到", style = styles.title3, color = title,
                                modifier = Modifier.weight(1f))
                            NewsSourceChip(signSource)
                            Spacer(Modifier.width(8.dp))
                            Text("更多", style = styles.footnote1, color = sub,
                                modifier = Modifier.clickable { accountMenu = true })
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("当前账号：${active?.nickname ?: "未添加"}", style = styles.body2, color = title)
                        Spacer(Modifier.height(4.dp))
                        Text(signText, style = styles.footnote1, color = sub)
                        // 风控（risk_code 375/5001 或 1034/5003）需人工在米游社 App 内过码，
                        // 与实时状态卡一致的直达入口
                        if (signNeedVerify) {
                            Spacer(Modifier.height(6.dp))
                            Text("去米游社验证 ›", fontSize = 13.sp,
                                color = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.clickable { Intents.openForum(ctx) }
                                    .padding(vertical = 4.dp))
                        }
                        Spacer(Modifier.height(12.dp))
                        TextButton(
                            text = if (signBusy) "签到中…" else "一键签到",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                if (!signBusy) {
                                    signBusy = true
                                    scope.launch {
                                        try {
                                            val r = MihoyoSignApi.signAll(ctx, active)
                                            signText = r.text
                                            signNeedVerify = r.needVerify
                                            signSource = ApiResult.LIVE
                                            // 逐条弹出：成功 / 已签到按固定格式，社区酒馆签到单独一条
                                            r.toasts.forEach { Intents.toast(ctx, it) }
                                        } finally { signBusy = false }
                                    }
                                }
                            },
                        )
                    }

                    /* ---------------- ⑤ 常用功能 ---------------- */
                    "tools" -> EnterCard(
                        index = idx,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 4.dp)) {
                            Text("常用功能", style = styles.title3, color = title,
                                modifier = Modifier.weight(1f))
                            Text("更多", style = styles.footnote1, color = sub,
                                modifier = Modifier.clickable { toolsSortShow = true })
                        }
                        Spacer(Modifier.height(10.dp))
                        if (homeIds.isEmpty()) {
                            Text("还没有添加常用功能，点右上角设置", style = styles.footnote1, color = sub,
                                modifier = Modifier.padding(horizontal = 4.dp))
                        }
                        homeIds.chunked(2).forEach { rowIds ->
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
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        // 0.2.10：悬浮模式下给滚动内容末尾补一段，避免最后一张卡片被胶囊遮住；
        // 只在悬浮时加，通栏模式不多留空白。
        if (Prefs.floatingTabState.value) Spacer(Modifier.height(88.dp))
        // 0.2.29：补上 Scaffold 的 bottom inset / 通栏底栏高度，等价旧 Pager padding。
        Spacer(Modifier.height(outerPadding.calculateBottomPadding()))
        }

        // 0.2.8：改用 Miuix 官方 FloatingActionButton。
        // 之前是「Box + shadow + clip + background + clickable」自绘的胶囊，
        // 按下反馈、阴影、主色容器色全靠手写；官方组件自带这些，形状/尺寸可配。
        FloatingActionButton(
            onClick = { startGenshin() },
            // 0.2.30：上移到通栏底栏 / 悬浮胶囊之上，两种模式统一位置。
            // 通栏 NavigationBar 约 60~70dp，悬浮胶囊 52dp + 12dp 底距 +
            // 手势条约 24dp ≈ 88dp；取 96dp 留余量，后续 tab 增多（胶囊只变宽、
            // 不变高）也不会再遮住按钮。
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 96.dp),
            shape = RoundedCornerShape(28.dp),
            minWidth = 128.dp,
            minHeight = 48.dp,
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
            (if (i == Prefs.activeAccount) "● " else "○ ") + a.nickname to {
                Prefs.activeAccount = i
            }
        } + listOf("通行证账号" to onAccountSettings)
        SimpleMenuDialog(title = "切换签到账号", items = items, onDismiss = { accountMenu = false })
    }

    // 常用功能排序：HyperLyric 双行歌词同款下拉栏（勾选 + 拖拽，上限 8）
    if (toolsSortShow) {
        SortSheet(
            title = "常用功能排序",
            initial = ToolCatalog.all.map {
                SortItem(id = it.id, name = it.name, sub = it.group,
                    checked = it.id in Prefs.homeIds)
            },
            maxChecked = 8,
            onDismiss = { toolsSortShow = false },
            onConfirm = { list ->
                Prefs.homeIds = list.filter { it.checked }.map { it.id }.take(8)
                toolsSortShow = false
                localTick++
            },
            extraAction = {
                Spacer(Modifier.height(8.dp))
                SettingAction(
                    name = "板块排序 ›",
                    desc = "调整首页各板块的顺序与显隐",
                    onClick = { toolsSortShow = false; onHomeSettings() },
                )
            },
        )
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
