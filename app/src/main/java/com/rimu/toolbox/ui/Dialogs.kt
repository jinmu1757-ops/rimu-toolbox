package com.rimu.toolbox.ui

import android.annotation.SuppressLint
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.rimu.toolbox.data.Cache
import com.rimu.toolbox.data.HomeSection
import com.rimu.toolbox.data.HomeSections
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.data.SignAccount
import com.rimu.toolbox.data.ToolCatalog
import com.rimu.toolbox.net.Api
import com.rimu.toolbox.net.EnkaApi
import com.rimu.toolbox.net.CharacterData
import com.rimu.toolbox.net.MihoyoCharacterApi
import com.rimu.toolbox.util.FloatingMap
import com.rimu.toolbox.util.MapWebView
import com.rimu.toolbox.util.Intents
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextButtonColors
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.preference.WindowSpinnerPreference
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.SmallWindow
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.window.WindowDialog
import top.yukonga.miuix.kmp.window.WindowListPopup

@Composable private fun titleColor() = MiuixTheme.colorScheme.onSurface
@Composable private fun subColor() = MiuixTheme.colorScheme.onSurfaceVariantSummary

/* ---------------- 统一的可滚动页面容器 ----------------
 * overScrollVertical()：Miuix 物理越界回弹，内容不足一屏也能触发；
 * 回弹 offset 会经 nestedScroll 传给 TopAppBar，标题栏跟着位移。
 * overscrollEffect = null：关掉主题级默认回弹，避免和显式回弹叠加两次。
 */
@Composable
private fun PageScrollColumn(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 0.2.31：Scaffold insets 由滚动列首尾 spacer 承担（同首页三页面），
    // 内容铺满整屏才能滚进顶栏背后被 textureBlur 采样。
    val insets = LocalPageInsets.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .pageScrollModifiers()
            .scrollEndHaptic()
            .verticalScroll(rememberScrollState(), overscrollEffect = null),
    ) {
        Spacer(Modifier.height(insets.calculateTopPadding()))
        content()
        Spacer(Modifier.height(insets.calculateBottomPadding()))
    }
}

/* ---------------- Miuix 弹窗 ---------------- */

/**
 * 确认框（0.2.4）：按 HyperLyric 采用的 Miuix **居中确认对话框**形态，
 * 不再使用底部抽屉（那套更像安装器 / 卸载确认界面）。
 * 标题 + 说明 + 底部「取消 / 确定」两个等宽按钮，没有多余的关闭按钮。
 * 用窗口级 WindowDialog，与工程现有弹窗体系一致，不依赖 Scaffold 弹层宿主。
 */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    var show by remember { mutableStateOf(true) }
    WindowDialog(
        show = show,
        title = title,
        onDismissRequest = { show = false; onDismiss() },
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Text(message, fontSize = 15.sp, color = subColor())
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth()) {
                TextButton(
                    text = "取消",
                    minHeight = 44.dp,
                    modifier = Modifier.weight(1f),
                    onClick = { show = false; onDismiss() },
                )
                Spacer(Modifier.width(12.dp))
                TextButton(
                    text = "确定",
                    minHeight = 44.dp,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                    onClick = { show = false; onConfirm(); onDismiss() },
                )
            }
        }
    }
}

/** 账号切换等短菜单：Miuix 居中对话框 */
@Composable
fun SimpleMenuDialog(
    title: String,
    items: List<Pair<String, () -> Unit>>,
    onDismiss: () -> Unit,
) {
    var show by remember { mutableStateOf(true) }
    WindowDialog(
        show = show,
        title = title,
        onDismissRequest = { show = false; onDismiss() },
    ) {
        Column(Modifier.fillMaxWidth()) {
            items.forEach { (label, action) ->
                MenuRow(label) { show = false; onDismiss(); action() }
            }
        }
    }
}

/** UID 切换弹窗的一项：uid 本身 + 「昵称 UID 天空岛/世界树」显示文本 */
/** 0.3：choiceKey 区分「同数字但来源不同」的展柜 UID 与通行证 UID */
data class UidChoice(val uid: String, val label: String, val choiceKey: String = uid)

/**
 * UID 切换弹窗：选择组件照 HyperIsland「重启作用域」弹窗的 RestartScopeRow。
 * 对照上游 compose/component/RestartScopeDialog.kt：
 *  - LazyColumn(fillMaxWidth + heightIn(max = 300.dp) + padding(bottom = 12.dp))、
 *    Arrangement.spacedBy(4.dp)
 *  - 行：clip(RoundedCornerShape(12.dp)) + clickable(role = Role.Checkbox)
 *    + padding(horizontal = 12.dp, vertical = 12.dp)
 *  - 左侧 Text(weight(1f), onSurface, headline1)，12dp Spacer，右侧
 *    Miuix Checkbox(state = ToggleableState(checked))
 * 上游是多选「重启作用域」，这里是单选切换 UID，故点击直接提交并关闭。
 */
@Composable
fun UidSwitchDialog(
    title: String,
    choices: List<UidChoice>,
    selectedIndex: Int,
    onDismiss: () -> Unit,
    onSelect: (Int, UidChoice) -> Unit,
) {
    var show by remember { mutableStateOf(true) }
    WindowDialog(
        show = show,
        title = title,
        onDismissRequest = { show = false; onDismiss() },
    ) {
        if (choices.isEmpty()) {
            Text(
                "还没有保存 UID，请先到账户设置添加",
                fontSize = 14.sp,
                color = subColor(),
                modifier = Modifier.padding(bottom = 12.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp)
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(choices, key = { _, c -> c.choiceKey }) { i, choice ->
                    UidChoiceRow(
                        label = choice.label,
                        checked = i == selectedIndex,
                        onClick = {
                            show = false
                            onDismiss()
                            onSelect(i, choice)
                        },
                    )
                }
            }
        }
    }
}

/** 与 HyperIsland 的 RestartScopeRow 逐行一致（仅改为单选） */
@Composable
private fun UidChoiceRow(label: String, checked: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            color = MiuixTheme.colorScheme.onSurface,
            style = MiuixTheme.textStyles.headline1,
        )
        Spacer(Modifier.width(12.dp))
        Checkbox(state = ToggleableState(checked), onClick = onClick)
    }
}

@Composable
fun MenuRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 16.sp, color = titleColor(), modifier = Modifier.weight(1f))
        Text("›", fontSize = 18.sp, color = subColor())
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 15.sp, color = titleColor(), modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/**
 * 复刻 HyperLyric「确认重启系统界面」用的 SimpleDialog。
 *
 * 对照上游 `ui/component/Dialogs.kt` 的 `SimpleDialog`（调用点 MainPage 的
 * showRestartDialog）：AdaptiveDialog(WindowDialog 同款 title + summary) +
 * Row(fillMaxWidth) 里两个等宽按钮、中间 20dp Spacer，确认按钮用
 * `ButtonDefaults.textButtonColorsPrimary()`。
 *
 * 本工程没有上游的 glass / OverlayDialog 那层，直接用同款 Miuix `WindowDialog`
 * 复刻其非 glass 分支；新增 `extra` 插槽用于「提示与按钮之间」的选项，
 * `confirmColors` 可覆盖确认按钮配色（删除 UID 用 InstallerX 的 error 配色）。
 */
@Composable
fun HyperConfirmDialog(
    show: Boolean,
    title: String,
    summary: String? = null,
    confirmText: String = "确定",
    cancelText: String = "取消",
    confirmColors: TextButtonColors? = null,
    extra: (@Composable () -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    WindowDialog(
        show = show,
        onDismissRequest = onDismiss,
    ) {
        Column(Modifier.fillMaxWidth()) {
            // 标题与提示都由 content 绘制：WindowDialog 内部标题固定
            // title4 字号且没有 textStyle 参数，这里自绘才能调大字号。
            // 视觉形态仍与上游 SimpleDialog 一致（居中、Medium 字重、上下留白）。
            Text(
                title,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                fontSize = 22.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                color = titleColor(),
            )
            if (!summary.isNullOrBlank()) {
                Text(summary, fontSize = 17.sp, color = subColor())
            }
            extra?.invoke()
            Spacer(Modifier.height(20.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                TextButton(text = cancelText, onClick = onDismiss, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(20.dp))
                TextButton(
                    text = confirmText,
                    onClick = { onConfirm(); onDismiss() },
                    colors = confirmColors ?: ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/* ---------------- 设置页面 ---------------- */

@Composable
private fun SettingsPage(content: @Composable ColumnScope.() -> Unit) {
    PageScrollColumn(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
        content()
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * 0.2.6：独立页面只放「板块排序」。
 * 用第 6 项那套 HyperLyric 双行歌词排序组件（圆形勾选 + ≡ 拖拽手柄）：
 * 勾选 = 在首页显示，拖动 = 改首页卡片顺序。
 */
@Composable
fun HomeSettingsScreen(onBack: () -> Unit, onChanged: () -> Unit) {
    val list = remember {
        mutableStateListOf<SortItem>().apply {
            addAll(HomeSections.normalize(Prefs.homeSections).map {
                SortItem(
                    id = it.id,
                    name = HomeSections.label(it.id),
                    sub = "",
                    checked = it.on,
                )
            })
        }
    }
    SettingsPage {
        SmallTitle("板块排序", insideMargin = PaddingValues(vertical = 8.dp))
        // 背景同主题设置选项：Miuix Card 默认 squircleSurface 纯色，无外加边框/描边，
        // 也不传 insideMargin，左右留白 4dp 让排序行更宽。
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(bottom = 12.dp),
        ) {
            SortableList(items = list)
        }
        Spacer(Modifier.height(10.dp))
        SettingAction(
            name = "保存顺序与显隐",
            desc = "保存后回到首页立即生效",
            onClick = {
                Prefs.homeSections = list.map { HomeSection(it.id, it.checked) }
                // 兼容旧开关，避免其它地方读到旧值
                val m = list.associate { it.id to it.checked }
                Prefs.showQuote = m[HomeSections.QUOTE] ?: true
                Prefs.showNews = m[HomeSections.NEWS] ?: true
                Prefs.showSign = m[HomeSections.SIGN] ?: true
                onChanged()
            },
        )
        Spacer(Modifier.height(8.dp))
        SettingAction(
            name = "恢复默认顺序",
            desc = "精选语句 → 实时状态 → 官方资讯 → 米游社签到 → 常用功能",
            onClick = {
                val d = HomeSections.defaults()
                Prefs.homeSections = d
                list.clear()
                list.addAll(d.map {
                    SortItem(it.id, HomeSections.label(it.id), "", it.on)
                })
                onChanged()
            },
        )
    }
}

/**
 * 「UID管理」独立页面：排序与选中当前 UID，勾选 / 拖动即时生效。
 *
 * 0.3：列表同时展示「展柜UID」与米哈游通行证账号下的绑定 UID，
 * 两者**不合并**（同数字也各占一行），通行证条目副标题在「昵称：xx」后
 * 追加「｜米哈游通行证」。排序顺序按 key 存 uid_order，展柜 UID 顺序仍写 Prefs.uids。
 */
@Composable
fun UidManageScreen(onBack: () -> Unit, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var syncing by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    var lastSelected by remember { mutableStateOf(Prefs.currentEntry()?.key ?: "") }

    // 进页面读一次通行证账号下的绑定 UID（含昵称与区服），不写进展柜列表
    LaunchedEffect(Unit) {
        try { MihoyoCharacterApi.syncPassportUids(ctx); tick++ } catch (_: Exception) { }
    }

    val entries = remember(tick) { Prefs.uidEntries() }
    val list = remember(tick) {
        mutableStateListOf<SortItem>().apply {
            addAll(entries.map { e ->
                SortItem(
                    id = e.key,
                    name = e.uid,
                    sub = "昵称：" + e.displayNickname +
                            (if (e.isPassport) "｜米哈游通行证" else ""),
                    checked = e.key == Prefs.currentEntry()?.key,
                )
            })
        }
    }

    /** 勾选或拖动后立刻写盘；SortableList 的 onChanged 就是这条链路 */
    fun persist() {
        Prefs.uidOrder = list.map { it.id }
        Prefs.uids = list.filter { it.id.startsWith("s:") }.map { it.id.removePrefix("s:") }
        val checked = list.firstOrNull { it.checked }?.id ?: list.firstOrNull()?.id
        if (checked != null) Prefs.selectEntry(checked)
        // 0.3：切换 UID 立即按条目来源更新数据——展柜 UID 只走 Enka，
        // 通行证 UID 只走米游社账号，不混用另一条链路
        val selected = Prefs.currentEntry()
        if (selected != null && selected.key != lastSelected) {
            lastSelected = selected.key
            scope.launch { try { CharacterData.load(ctx, selected, false) } catch (_: Exception) { } }
        }
        onChanged()
    }

    SettingsPage {
        SmallTitle("UID 列表",
            insideMargin = PaddingValues(vertical = 8.dp))
        // 同主题设置选项：纯色背景、无外加边框、不传 insideMargin
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(bottom = 12.dp),
        ) {
            if (list.isEmpty()) {
                Text("还没有保存 UID，请到「展柜UID」添加或登录通行证账号",
                    fontSize = 13.sp, color = subColor(),
                    modifier = Modifier.padding(12.dp))
            } else {
                SortableList(items = list, singleSelect = true, onChanged = { persist() })
            }
        }
        Spacer(Modifier.height(10.dp))
        SettingAction(
            name = if (syncing) "正在同步昵称…" else "同步账号昵称",
            desc = "展柜 UID 走 Enka，通行证 UID 走米游社绑定角色接口（有缓存，不会频繁请求）",
            onClick = {
                if (syncing) return@SettingAction
                syncing = true
                scope.launch {
                    val current = Prefs.uidEntries()
                    current.forEach { e ->
                        if (e.isPassport) return@forEach
                        try {
                            val r = EnkaApi.load(e.uid, false)
                            if (r.data?.nickname?.isNotBlank() == true) {
                                Prefs.setUidName(e.uid, r.data.nickname)
                            }
                        } catch (e2: Exception) { }
                    }
                    // 0.3：通行证 UID 下的昵称由绑定角色接口同步，不并进展柜 uid_names
                    try { MihoyoCharacterApi.syncPassportUids(ctx) } catch (_: Exception) { }
                    syncing = false
                    tick++
                    onChanged()
                    Intents.toast(ctx, "昵称同步完成")
                }
            },
        )
    }
}

/**
 * 0.2.42 后续补丁：「展柜UID」独立页面。
 *
 * 只列用户手动添加的 UID（Prefs.uids）；通行证账号是独立的 SignAccount 列表，
 * 不含 uid 字段，不会混进来。顺序与「UID管理」里的排布一致，
 * 本页不支持排序与选中。每行右侧「刷新」「删除」两个图标按钮。
 */
@Composable
fun ShowcaseUidScreen(
    confirmRefreshAll: Boolean,
    onDismissRefreshAll: () -> Unit,
    onChanged: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var uidInput by remember { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<String?>(null) }
    var deleteCache by remember { mutableStateOf(false) }

    val uids = remember(tick) { Prefs.uids }

    /** 同步游戏内昵称与角色数据并缓存到本地（EnkaApi.load 内部会写 enka_<uid>.json 与 uid_names） */
    suspend fun refreshOne(uid: String): EnkaApi.RefreshStats? = try {
        EnkaApi.clearRefreshStats(uid)
        EnkaApi.load(uid, true)
        EnkaApi.lastRefreshStats(uid)
    } catch (_: Exception) { null }

    /** 「昵称 UID 的信息更新成功，新增x项，更新x项，无变化x项」——括号只是占位标记，不输出 */
    fun statsLine(s: EnkaApi.RefreshStats) =
        "新增${s.added}项，更新${s.updated}项，无变化${s.unchanged}项"

    fun refresh(uid: String) {
        if (busy) return
        scope.launch {
            busy = true
            val s = refreshOne(uid)
            busy = false
            tick++
            if (s != null) {
                val name = s.nickname.ifBlank { Prefs.uidName(uid).ifBlank { "未获取" } }
                Intents.toast(ctx, "$name $uid 的信息更新成功，${statsLine(s)}")
            }
        }
    }

    fun refreshAll() {
        if (busy) return
        scope.launch {
            busy = true
            val all = uids.mapNotNull { refreshOne(it) }
            busy = false
            tick++
            if (all.isNotEmpty()) {
                var added = 0; var updated = 0; var unchanged = 0
                all.forEach { added += it.added; updated += it.updated; unchanged += it.unchanged }
                Intents.toast(ctx,
                    "全部${uids.size}个UID的信息更新成功，" +
                        "新增${added}项，更新${updated}项，无变化${unchanged}项")
            }
        }
    }

    fun remove(uid: String, withCache: Boolean) {
        val list = Prefs.uids.toMutableList()
        val idx = list.indexOf(uid)
        if (idx < 0) return
        list.removeAt(idx)
        Prefs.uids = list
        if (Prefs.activeUid >= list.size) Prefs.activeUid = (list.size - 1).coerceAtLeast(0)
        // 0.3：删掉当前选中的展柜条目后，清掉新口径的选择 key，回落到 activeUid
        if (Prefs.activeKey == "s:$uid") Prefs.activeKey = ""
        if (withCache) {
            // 角色数据缓存：外部 files/characters/enka_<uid>.json，顺带清掉昵称映射
            Cache.clear("enka_$uid")
            val m = Prefs.uidNames.toMutableMap()
            m.remove(uid)
            Prefs.uidNames = m
        }
        tick++
        onChanged()
        Intents.toast(ctx, "已删除 $uid")
    }

    SettingsPage {
        // 与「角色评分」页「miao-plugin … 评级取 5 件平均分」同一个 InfoCard 组件
        InfoCard {
            Text("角色数据来源于UID用户游戏内的角色展柜，请确保角色展柜中存在角色，并且已开启角色详情展示",
                fontSize = 12.sp, color = subColor())
        }
        SmallTitle("展柜 UID 列表", insideMargin = PaddingValues(vertical = 8.dp))
        // 同主题设置选项：纯色背景、无外加边框、不传 insideMargin
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(bottom = 12.dp),
        ) {
            if (uids.isEmpty()) {
                Text("还没有保存 UID，在下方添加一个吧", fontSize = 13.sp, color = subColor(),
                    modifier = Modifier.padding(12.dp))
            } else {
                uids.forEach { u ->
                    ShowcaseUidRow(
                        uid = u,
                        name = Prefs.uidName(u).ifBlank { "未获取" },
                        enabled = !busy,
                        onRefresh = { refresh(u) },
                        onDelete = { deleteCache = false; deleteTarget = u },
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        SmallTitle("添加 UID", insideMargin = PaddingValues(vertical = 8.dp))
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            insideMargin = PaddingValues(12.dp),
        ) {
            TextField(value = uidInput, onValueChange = { uidInput = it },
                label = "请输入添加的UID", modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            // 与「更新全部 UID」确认对话框的确认按钮同款：Miuix TextButton + 主色配色
            TextButton(
                text = "添加UID",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val v = uidInput.trim()
                    if (!Regex("^\\d{8,10}$").matches(v)) {
                        Intents.toast(ctx, "请输入 8~10 位数字 UID")
                    } else if (uids.any { it == v }) {
                        Intents.toast(ctx, "这个 UID 已经在列表里了")
                    } else {
                        val list = Prefs.uids.toMutableList()
                        list.add(v)
                        Prefs.uids = list
                        Prefs.activeUid = list.size - 1
                        Prefs.selectEntry("s:$v")
                        uidInput = ""
                        tick++
                        onChanged()
                        Intents.toast(ctx, "已添加并切换")
                    }
                },
            )
        }
    }

    // 删除二次确认：提示与按钮之间放「同时删除角色数据」开关
    deleteTarget?.let { uid ->
        val name = Prefs.uidName(uid).ifBlank { "未获取" }
        HyperConfirmDialog(
            show = true,
            title = "删除 UID",
            summary = "确认要删除UID:$uid(昵称:$name)吗",
            cancelText = "取消",
            confirmText = "删除UID",
            // InstallerX Revived 确认卸载应用对话框「确认」按钮同款配色
            confirmColors = ButtonDefaults.textButtonColors(
                color = MiuixTheme.colorScheme.errorContainer,
                textColor = MiuixTheme.colorScheme.error,
            ),
            extra = {
                SwitchRow("同时删除角色数据", deleteCache) { deleteCache = it }
            },
            onDismiss = { deleteTarget = null; deleteCache = false },
            onConfirm = { remove(uid, deleteCache) },
        )
    }

    // 顶栏 Refresh 触发的「更新全部」二次确认
    HyperConfirmDialog(
        show = confirmRefreshAll,
        title = "更新全部 UID",
        summary = "确认更新全部UID的角色数据吗",
        cancelText = "取消",
        confirmText = "更新",
        onDismiss = onDismissRefreshAll,
        onConfirm = { refreshAll() },
    )
}

/** 展柜 UID 行：左 UID / 昵称，右「刷新」「删除」（从左到右） */
@Composable
private fun ShowcaseUidRow(
    uid: String,
    name: String,
    enabled: Boolean,
    onRefresh: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(uid, fontSize = 18.sp, color = titleColor())
            Text(name, fontSize = 14.sp, color = subColor())
        }
        IconButton(onClick = onRefresh, enabled = enabled) {
            Icon(
                imageVector = MiuixIcons.Symbol.Refresh.toImageVector(),
                contentDescription = "刷新",
                tint = subColor(),
            )
        }
        IconButton(onClick = onDelete, enabled = enabled) {
            Icon(
                imageVector = MiuixIcons.Symbol.Delete.toImageVector(),
                contentDescription = "删除",
                tint = subColor(),
            )
        }
    }
}

/**
 * 「通行证账号」页（0.2.42 后续补丁完全重构）。
 *
 *  - 账号列表用同「UID管理」的排序组件：主文本昵称、副文本 AID、无选择组件、
 *    右侧「退出登录」(Import) + 拖动图标，顺序与增删即时写回 Prefs.accounts
 *  - 下方「登录米哈游通行证账号」按钮用同「展柜UID → 添加UID」的 TextButton
 *  - 点击后弹「登录方式」下拉栏，四个登录方式各自也是同款下拉栏
 */
@Composable
fun PassportAccountScreen(onBack: () -> Unit = {}, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var stage by remember { mutableStateOf<LoginStage?>(null) }
    var showMethod by remember { mutableStateOf(false) }
    var logoutTarget by remember { mutableStateOf<SignAccount?>(null) }
    var deleteLocal by remember { mutableStateOf(false) }
    val accounts = remember(tick) { mutableStateListOf<SignAccount>().apply { addAll(Prefs.accounts) } }

    fun persist() {
        Prefs.accounts = accounts.toList()
        if (Prefs.activeAccount >= accounts.size) Prefs.activeAccount = (accounts.size - 1).coerceAtLeast(0)
        tick++
        onChanged()
    }

    // 0.3：校正 0.2.42 把 passport mid 误存成通行证 ID 的旧记录（取 getUserFullInfo 的 uid）
    LaunchedEffect(tick) {
        accounts.toList().forEach { acc ->
            val map = com.rimu.toolbox.net.PassportApi.parseCookies(acc.cookie)
            val mid = map["mid"].orEmpty()
            if (acc.aid == mid || acc.aid.isBlank()) {
                val aid = com.rimu.toolbox.net.PassportApi.resolveAid(ctx, acc.cookie)
                if (!aid.isNullOrBlank() && aid != acc.aid) {
                    val i = accounts.indexOfFirst { it.cookie == acc.cookie }
                    if (i >= 0) accounts[i] = acc.copy(aid = aid)
                    Prefs.accounts = accounts.toList()
                    onChanged()
                }
            }
        }
    }

    fun onLoginSuccess(r: com.rimu.toolbox.net.PassportApi.LoginResult.Success) {
        if (r.aid.isBlank() || r.cookie.isBlank()) return
        // 0.3：旧版把 mid 存成了 aid，用通行证 ID / mid / Cookie 三路去重，避免同一账号重复
        val mid = com.rimu.toolbox.net.PassportApi.parseCookies(r.cookie)["mid"].orEmpty()
        val idx = accounts.indexOfFirst {
            it.aid == r.aid || it.cookie == r.cookie || (mid.isNotBlank() && it.aid == mid)
        }
        val acc = SignAccount(r.aid, r.nickname, r.cookie)
        if (idx >= 0) accounts[idx] = acc else accounts.add(acc)
        persist()
        showMethod = false
        stage = null
        Intents.toast(ctx, "登录成功")
    }

    fun logout(acc: SignAccount, withLocal: Boolean) {
        val idx = accounts.indexOfFirst { it.aid == acc.aid && it.cookie == acc.cookie }
        if (idx >= 0) accounts.removeAt(idx)
        if (withLocal) {
            // 「删除本地中该账号的全部信息」：账号凭证之外，连同本地保存的
            // 玩家昵称 / 深渊螺旋等用户信息和 UID 昵称映射一并清掉
            com.rimu.toolbox.data.AppStorage.userinfoStore.remove("playerinfo", "uid_names")
            com.rimu.toolbox.data.AppStorage.cookiesStore.remove(acc.aid)
        }
        persist()
        Intents.toast(ctx, "已退出登录")
    }

    SettingsPage {
        SmallTitle("米哈游通行证账号", insideMargin = PaddingValues(vertical = 8.dp))
        // 同「板块排序」「UID管理」：纯色背景、无外加边框、不传 insideMargin
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(bottom = 12.dp),
        ) {
            if (accounts.isEmpty()) {
                Text("还没有登录米哈游通行证账号", fontSize = 13.sp, color = subColor(),
                    modifier = Modifier.padding(12.dp))
            } else {
                SortableAccountList(
                    items = accounts,
                    // 拖拽只落盘、不重建 stateList，避免打断进行中的拖拽
                    onChanged = { Prefs.accounts = accounts.toList(); onChanged() },
                    onLogout = { acc -> deleteLocal = false; logoutTarget = acc },
                )
            }
        }
        // 与「展柜UID → 添加UID」同款按钮组件
        TextButton(
            text = "登录米哈游通行证账号",
            colors = ButtonDefaults.textButtonColorsPrimary(),
            minHeight = 44.dp,
            modifier = Modifier.fillMaxWidth(),
            onClick = { showMethod = true },
        )
    }

    // 全程只有一张登录下拉栏：选方式后同栏内平滑切换内容（照 InstallerX 安装下拉栏）
    if (showMethod) {
        LoginDropdownSheet(
            stage = stage,
            onStageChange = { stage = it },
            onDismiss = { showMethod = false; stage = null },
            onSuccess = { onLoginSuccess(it) },
        )
    }

    // 退出登录二次确认：照搬「删除 UID」对话框，仅替换口径
    logoutTarget?.let { acc ->
        HyperConfirmDialog(
            show = true,
            title = "删除米哈游通行证账号ID",
            summary = "确认要删除米哈游通行证账号ID:${acc.aid}吗",
            cancelText = "取消",
            confirmText = "退出登录",
            confirmColors = ButtonDefaults.textButtonColors(
                color = MiuixTheme.colorScheme.errorContainer,
                textColor = MiuixTheme.colorScheme.error,
            ),
            extra = {
                SwitchRow("删除本地中该账号的全部信息", deleteLocal) { deleteLocal = it }
            },
            onDismiss = { logoutTarget = null; deleteLocal = false },
            onConfirm = { logout(acc, deleteLocal) },
        )
    }
}

/* ---------------- 0.2.22 主题设置面板 ----------------
 * 按用户提供的 InstallerX-Revived-main 源码，照搬
 * ui/page/miuix/settings/preferred/theme/MiuixThemeSettingsPage.kt 的
 * 设置面板：设置项名称与描述逐字取自 values-zh-rCN/strings.xml，
 * 组件类型与上游一致：SmallTitle + Card 分组、WindowSpinnerPreference 单选、
 * BasicComponent + Switch 开关行（上游 MiuixSwitchWidget）、Card 内色板网格。
 *
 * 按既有约定排除：UI 引擎、Miuix UI 版本、多彩对话框、
 * 预测性返回动画、为安装应用获取系统图标、多彩实时活动进度。
 */
private val THEME_MODES = listOf("浅色主题", "深色主题", "跟随系统主题")
private const val AMOLED_DESC = "深色模式下为设置页面使用纯黑背景"

/** 上游 MiuixSwitchWidget：BasicComponent + endActions { Switch } */
@Composable
private fun ThemeSwitchRow(
    title: String,
    summary: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    BasicComponent(
        title = title,
        summary = summary,
        onClick = { onChange(!checked) },
        endActions = {
            Switch(checked = checked, onCheckedChange = onChange)
        },
    )
}

/** 上游 InstallerMiuixSpinnerPreference 的 OS3 路径：WindowSpinnerPreference */
@Composable
private fun ThemeSpinnerRow(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    summary: String? = null,
    enabled: Boolean = true,
) {
    WindowSpinnerPreference(
        title = title,
        summary = summary,
        items = items.map { DropdownItem(it) },
        selectedIndex = selectedIndex,
        enabled = enabled,
        onSelectedIndexChange = onSelectedIndexChange,
    )
}

@Composable
fun ThemeScreen(onBack: () -> Unit) {
    val mode by Prefs.themeModeState
    val customColors by Prefs.customColorsState
    val dynamicColor by Prefs.dynamicColorState
    val colorKey by Prefs.themeColorState
    val blur by Prefs.blurEffectState
    val floating by Prefs.floatingTabState
    val pureBlack by Prefs.pureBlackState
    val palette by Prefs.paletteStyleState
    val spec by Prefs.colorSpecState
    val primary = MiuixTheme.colorScheme.primary

    // 颜色规格：Miuix 文档明确 Spec2025 仅 TonalSpot / Neutral / Vibrant / Expressive 支持
    val spec2025 = palette in listOf("TonalSpot", "Neutral", "Vibrant", "Expressive")
    val specSummary = if (spec2025) null else "当前调色板样式仅支持 Spec 2021"
    // 上游色板显示条件：自定义颜色开 且（动态颜色关 或 SDK < S）
    val showSwatches = customColors &&
        (!dynamicColor || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S)

    SettingsPage {
        // ---- 主题风格（0.2.27：原「Miuix」分组的设置项合并进本组）----
        // 板块名称保留 14/10 内边距；选项卡片撤销上一版的 ToolsScreen 同款布局，
        // 回到无 insideMargin 写法，并把左右留白从 12dp 收到 4dp 让选项更宽。
        SmallTitle("主题风格", insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp))
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(bottom = 12.dp),
        ) {
            ThemeSwitchRow(
                title = "启用悬浮底栏",
                summary = "在屏幕底部使用悬浮样式的导航栏",
                checked = floating,
                onChange = { Prefs.floatingTab = it },
            )
            ThemeSpinnerRow(
                title = "主题模式",
                items = THEME_MODES,
                selectedIndex = when (mode) { 1 -> 0; 2 -> 1; else -> 2 },
                onSelectedIndexChange = { i ->
                    Prefs.themeMode = when (i) { 0 -> 1; 1 -> 2; else -> 0 }
                },
            )
            ThemeSwitchRow("AMOLED 纯黑背景", AMOLED_DESC, pureBlack) { Prefs.pureBlack = it }
            ThemeSwitchRow("启用模糊", "为应用启用模糊效果", blur) { Prefs.blurEffect = it }
            ThemeSwitchRow(
                title = "自定义颜色",
                summary = "在 Miuix 主题风格下自定义主题颜色",
                checked = customColors,
                onChange = { Prefs.customColors = it },
            )
            AnimatedVisibility(
                visible = customColors,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column {
                    ThemeSwitchRow("动态颜色", "基于壁纸的主题颜色", dynamicColor) {
                        Prefs.dynamicColor = it
                    }
                    ThemeSpinnerRow(
                        title = "调色板样式",
                        items = ThemeSpec.palettes.map { it.second },
                        selectedIndex = ThemeSpec.palettes.indexOfFirst { it.first == palette }
                            .coerceAtLeast(0),
                        onSelectedIndexChange = { i -> Prefs.paletteStyle = ThemeSpec.palettes[i].first },
                    )
                    ThemeSpinnerRow(
                        title = "颜色规格",
                        items = ThemeSpec.specs.map { it.second },
                        selectedIndex = if (spec == "Spec2025" && spec2025) 1 else 0,
                        summary = specSummary,
                        enabled = spec2025,
                        onSelectedIndexChange = { i ->
                            Prefs.colorSpec = ThemeSpec.specs[i].first
                        },
                    )
                }
            }
        }

        // ---- 主题颜色（色板网格，上游 BoxWithConstraints + chunked 行）----
        AnimatedVisibility(
            visible = showSwatches,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column {
                SmallTitle("主题颜色", insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp))
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(bottom = 12.dp),
                ) {
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 16.dp),
                    ) {
                        val columns = (this.maxWidth / 88.dp).toInt().coerceAtLeast(1)
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ThemeSpec.presets.chunked(columns).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    rowItems.forEach { preset ->
                                        Box(
                                            modifier = Modifier.weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { Prefs.themeColor = preset.key }
                                                .padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Box(
                                                    Modifier.size(28.dp)
                                                        .clip(CircleShape)
                                                        .background(preset.color),
                                                )
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    preset.label,
                                                    fontSize = 12.sp,
                                                    color = if (preset.key == colorKey) primary else subColor(),
                                                )
                                            }
                                        }
                                    }
                                    repeat(columns - rowItems.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "动态颜色开启时主题颜色由壁纸决定，关闭后可在此选择预设颜色。",
                    fontSize = 12.sp,
                    color = subColor(),
                )
            }
        }
    }
}

/* ---------------- 占位页 / 全屏网页 ---------------- */

@Composable
fun PlaceholderScreen(title: String, desc: String, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var uid by remember { mutableStateOf(Prefs.uid) }
    var result by remember { mutableStateOf("") }

    PageScrollColumn(modifier = Modifier.padding(16.dp)) {
        Spacer(Modifier.height(4.dp))
        Card(modifier = Modifier.fillMaxWidth()) {
            Text(desc, fontSize = 15.sp, color = titleColor())
            Spacer(Modifier.height(8.dp))
            Text("数据与算法接口在 v0.2 接入；本版先把入口、设置与交互跑通。",
                fontSize = 13.sp, color = subColor())
        }
        if (title == "角色详情") {
            Spacer(Modifier.height(12.dp))
            Card(modifier = Modifier.fillMaxWidth()) {
                TextField(value = uid, onValueChange = { uid = it }, label = "输入 9 位 UID",
                    modifier = Modifier.fillMaxWidth())
                TextButton(text = "查询公开面板", onClick = {
                    scope.launch { result = Api.enka(ctx, uid) }
                })
                if (result.isNotBlank()) Text(result, fontSize = 13.sp, color = subColor())
            }
        }
        if (title == "祈愿概率") {
            Spacer(Modifier.height(12.dp))
            Card(modifier = Modifier.fillMaxWidth()) {
                Text("已预留卡池：角色活动 / 武器活动 / 集录 / 奔行世间 / 新手 / 千星奇遇的颂愿",
                    fontSize = 14.sp, color = titleColor())
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun FullMapScreen(url: String, onBack: () -> Unit) {
    // NavDisplay 下这是独立 Route，不套 Scaffold，自己吃状态栏 / 手势条 insets。
    val context = LocalContext.current

    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // 0.2.12：复用 MapWebView 唯一实例，只换 parent，绝不重新 loadUrl。
        // 小窗 → 全屏、全屏 → 小窗都保留地图标记、滚动位置与登录态。
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                android.widget.FrameLayout(c).apply { MapWebView.attach(this, url) }
            },
            update = { host -> MapWebView.attach(host, url) },
        )
        // 左上：返回主界面（页面实例留在 holder，下次点工具图标可原样恢复）
        IconButton(
            onClick = { MapWebView.detach(); onBack() },
            modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
            backgroundColor = MiuixTheme.colorScheme.surface.copy(alpha = 0.92f),
        ) {
            Icon(
                imageVector = MiuixIcons.Symbol.Back.toImageVector(),
                contentDescription = "返回",
                tint = MiuixTheme.colorScheme.onSurface,
            )
        }
        // 右上：回小窗。Miuix「SmallWindow」图标（大矩形套小矩形的小窗符号）
        IconButton(
            onClick = {
                MapWebView.detach()
                FloatingMap.show(context, MapWebView.currentUrl ?: url)
                onBack()
            },
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
            backgroundColor = MiuixTheme.colorScheme.surface.copy(alpha = 0.92f),
        ) {
            Icon(
                imageVector = MiuixIcons.Symbol.SmallWindow.toImageVector(),
                contentDescription = "回小窗",
                tint = MiuixTheme.colorScheme.onSurface,
            )
        }
    }
}
