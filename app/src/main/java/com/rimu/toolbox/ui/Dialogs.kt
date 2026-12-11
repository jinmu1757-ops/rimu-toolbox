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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.rimu.toolbox.data.HomeSection
import com.rimu.toolbox.data.HomeSections
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.data.SignAccount
import com.rimu.toolbox.data.ToolCatalog
import com.rimu.toolbox.net.Api
import com.rimu.toolbox.net.EnkaApi
import com.rimu.toolbox.util.FloatingMap
import com.rimu.toolbox.util.MapWebView
import com.rimu.toolbox.util.Intents
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.SmallWindow
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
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
    Column(
        modifier = modifier
            .fillMaxSize()
            .overScrollVertical()
            .scrollEndHaptic()
            .verticalScroll(rememberScrollState(), overscrollEffect = null),
        content = content,
    )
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
                    sub = "按住右侧 ≡ 拖动调整首页顺序",
                    checked = it.on,
                )
            })
        }
    }
    SettingsPage {
        SmallTitle("板块排序", insideMargin = PaddingValues(vertical = 8.dp))
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text("勾选 = 首页显示该板块；按住右侧 ≡ 拖动排序。",
                fontSize = 12.sp, color = subColor())
            Spacer(Modifier.height(6.dp))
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
                    SortItem(it.id, HomeSections.label(it.id), "按住右侧 ≡ 拖动调整首页顺序", it.on)
                })
                onChanged()
            },
        )
    }
}

/**
 * 0.2.6：「UID管理」独立页面。
 * 同样用第 6 项排序组件，singleSelect = 勾选即当前 UID，拖拽即排序，
 * UID 下方显示账号昵称（Enka 查询成功后自动写入本机）。
 */
@Composable
fun UidManageScreen(onBack: () -> Unit, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var uidInput by remember { mutableStateOf("") }
    var syncing by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }

    val list = remember(tick) {
        mutableStateListOf<SortItem>().apply {
            addAll(Prefs.uids.mapIndexed { i, u ->
                SortItem(
                    id = u,
                    name = u,
                    sub = "昵称：" + (Prefs.uidName(u).ifBlank { "未获取" }),
                    checked = i == Prefs.activeUid,
                )
            })
        }
    }

    fun save() {
        Prefs.uids = list.map { it.id }
        val idx = list.indexOfFirst { it.checked }
        Prefs.activeUid = if (idx >= 0) idx else 0
        onChanged()
    }

    SettingsPage {
        SmallTitle("UID 列表（勾选 = 当前，≡ 拖动排序）",
            insideMargin = PaddingValues(vertical = 8.dp))
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            if (list.isEmpty()) {
                Text("还没有保存 UID，在下方添加一个吧", fontSize = 13.sp, color = subColor())
            } else {
                SortableList(items = list, singleSelect = true)
            }
        }
        Spacer(Modifier.height(10.dp))
        SettingAction(name = "保存排序与当前 UID", desc = "保存后角色评分 / 展柜会用选中的 UID",
            onClick = { save() })
        Spacer(Modifier.height(8.dp))
        SettingAction(
            name = if (syncing) "正在同步昵称…" else "同步账号昵称",
            desc = "从 Enka 读取每个 UID 的游戏内昵称（有缓存，不会频繁请求）",
            onClick = {
                if (syncing) return@SettingAction
                syncing = true
                scope.launch {
                    list.forEach { item ->
                        try {
                            val r = EnkaApi.load(item.id, false)
                            if (r.data?.nickname?.isNotBlank() == true) {
                                Prefs.setUidName(item.id, r.data.nickname)
                            }
                        } catch (e: Exception) { }
                    }
                    syncing = false
                    tick++
                    Intents.toast(ctx, "昵称同步完成")
                }
            },
        )
        Spacer(Modifier.height(10.dp))
        SmallTitle("添加 UID", insideMargin = PaddingValues(vertical = 8.dp))
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            insideMargin = PaddingValues(12.dp),
        ) {
            Text("用于角色展柜 / 评分数据，昵称会在查询展柜后自动补全。",
                fontSize = 12.sp, color = subColor())
            Spacer(Modifier.height(8.dp))
            TextField(value = uidInput, onValueChange = { uidInput = it },
                label = "输入 8~10 位 UID", modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            SettingAction(
                name = "添加并设为当前 UID",
                desc = "保存后可点圆形勾选切换",
                onClick = {
                    val v = uidInput.trim()
                    if (!Regex("^\\d{8,10}$").matches(v)) {
                        Intents.toast(ctx, "请输入 8~10 位数字 UID")
                    } else if (list.any { it.id == v }) {
                        Intents.toast(ctx, "这个 UID 已经在列表里了")
                    } else {
                        list.forEachIndexed { i, _ -> list[i] = list[i].copy(checked = false) }
                        list.add(SortItem(v, v, "昵称：未获取", checked = true))
                        uidInput = ""
                        save()
                        Intents.toast(ctx, "已添加并切换")
                    }
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        SettingAction(
            name = "删除当前 UID",
            desc = "移除勾选的那一项，列表为空时不操作",
            onClick = {
                val idx = list.indexOfFirst { it.checked }
                if (idx < 0 || list.isEmpty()) {
                    Intents.toast(ctx, "请先勾选一个 UID")
                } else {
                    list.removeAt(idx)
                    if (list.isNotEmpty()) list[0] = list[0].copy(checked = true)
                    save()
                }
            },
        )
    }
}

/** 0.2.6：「通行证账号」独立页面（Cookie / App 内登录 / 手动添加） */
@Composable
fun PassportAccountScreen(onBack: () -> Unit, onChanged: () -> Unit, onLogin: (String) -> Unit) {
    val ctx = LocalContext.current
    var channelSheet by remember { mutableStateOf(false) }
    val accounts = remember { mutableStateListOf<SignAccount>().apply { addAll(Prefs.accounts) } }
    var newName by remember { mutableStateOf("") }
    var newCookie by remember { mutableStateOf("") }

    SettingsPage {
        SmallTitle("米哈游通行证 Cookie", insideMargin = PaddingValues(vertical = 8.dp))
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            insideMargin = PaddingValues(12.dp),
        ) {
            Text("Cookie 等同账号凭证，仅存本机应用私有目录、不会上传；请自行保管。\n" +
                    "0.2 不会用它发起签到或任何账号请求，签到与树脂同步留到 0.3。",
                fontSize = 12.sp, color = subColor())
            Spacer(Modifier.height(10.dp))
            SettingAction(
                name = "App 内登录获取 Cookie",
                desc = "点此选择登录渠道（国内 / 国际服），WebView 登录后只存本机",
                onClick = { channelSheet = true },
            )
            Spacer(Modifier.height(6.dp))
            Text("也可以继续手动粘贴（备用）", fontSize = 12.sp, color = subColor())
            Spacer(Modifier.height(8.dp))
            accounts.forEachIndexed { i, a ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("${if (i == Prefs.activeAccount) "● " else "○ "}${a.name}",
                        fontSize = 14.sp, color = titleColor(), modifier = Modifier.weight(1f)
                            .clickable { Prefs.activeAccount = i; onChanged() })
                    Text("删除", fontSize = 13.sp, color = subColor(), modifier = Modifier.clickable {
                        accounts.removeAt(i); Prefs.accounts = accounts.toList()
                        if (Prefs.activeAccount >= accounts.size) Prefs.activeAccount = 0
                        onChanged()
                    }.padding(horizontal = 6.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            TextField(value = newName, onValueChange = { newName = it }, label = "账号备注",
                modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            TextField(value = newCookie, onValueChange = { newCookie = it }, label = "粘贴 Cookie",
                modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            SettingAction(
                name = "添加账号",
                desc = "用手动粘贴的 Cookie 新增一个账号",
                onClick = {
                    if (newName.isNotBlank() && newCookie.isNotBlank()) {
                        accounts.add(SignAccount(newName.trim(), newCookie.trim()))
                        Prefs.accounts = accounts.toList()
                        newName = ""; newCookie = ""
                        onChanged()
                    } else Intents.toast(ctx, "备注和 Cookie 都要填哦")
                },
            )
        }
    }

    if (channelSheet) {
        LoginChannelSheet(
            onDismiss = { channelSheet = false },
            onPick = { key -> channelSheet = false; onLogin(key) },
        )
    }
}

/* ---------------- 主题设置（0.2.21 简易可用版） ----------------
 * 按用户口径：InstallerX 主题页「完全照搬（含名称与描述、组件类型）」这项
 * 留到下次实现，本版只做一个简易可用的设置面板，把功能补齐。
 *
 * 预测性返回仍由 Manifest enableOnBackInvokedCallback + NavDisplay 保持开启，
 * 不提供关闭 / 切换入口；UI 引擎、多彩对话框、为安装应用获取系统图标同样不出现。
 */
private fun themeModeLabel(v: Int) = when (v) {
    1 -> "浅色主题"
    2 -> "深色主题"
    else -> "跟随系统主题"
}

@Composable
fun ThemeScreen(onBack: () -> Unit) {
    val mode by Prefs.themeModeState
    val dynamicColor by Prefs.dynamicColorState
    val colorKey by Prefs.themeColorState
    val blur by Prefs.blurEffectState
    val floating by Prefs.floatingTabState
    val pureBlack by Prefs.pureBlackState
    val palette by Prefs.paletteStyleState
    val spec by Prefs.colorSpecState
    val primary = MiuixTheme.colorScheme.primary

    var modeDialog by remember { mutableStateOf(false) }
    var colorDialog by remember { mutableStateOf(false) }
    var paletteDialog by remember { mutableStateOf(false) }
    var specDialog by remember { mutableStateOf(false) }

    SettingsPage {
        // ---- 外观模式 ----
        SmallTitle("外观模式", insideMargin = PaddingValues(vertical = 8.dp))
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Box {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(primary.copy(alpha = 0.06f))
                        .clickable { modeDialog = true }
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("主题模式", fontSize = 15.sp, color = titleColor(),
                        modifier = Modifier.weight(1f))
                    Text(themeModeLabel(mode), fontSize = 14.sp, color = subColor())
                    Spacer(Modifier.width(6.dp))
                    Text("⌄", fontSize = 16.sp, color = subColor())
                }
                WindowListPopup(show = modeDialog, onDismissRequest = { modeDialog = false }) {
                    ListPopupColumn {
                        listOf("浅色主题" to 1, "深色主题" to 2, "跟随系统主题" to 0)
                            .forEach { (label, v) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth()
                                        .clickable { Prefs.themeMode = v; modeDialog = false }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(label, fontSize = 15.sp,
                                        color = if (v == mode) primary else titleColor(),
                                        modifier = Modifier.weight(1f))
                                    if (v == mode) Text("✓", fontSize = 15.sp, color = primary)
                                }
                            }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            SwitchRow("动态取色（莫奈）", dynamicColor) { Prefs.dynamicColor = it }
        }
        Spacer(Modifier.height(8.dp))
        Text("开启后由系统壁纸生成整套配色，主色与页面背景一起变化；关闭时使用下方的手动主题色。",
            fontSize = 12.sp, color = subColor())

        // ---- 主题颜色 ----
        SmallTitle("主题颜色", insideMargin = PaddingValues(vertical = 8.dp))
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Box {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(primary.copy(alpha = 0.06f))
                        .clickable(enabled = !dynamicColor) { colorDialog = true }
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("主题色", fontSize = 15.sp, color = titleColor(),
                        modifier = Modifier.weight(1f))
                    Box(Modifier.size(14.dp).clip(CircleShape)
                        .background(ThemeSpec.colorOf(colorKey)))
                    Spacer(Modifier.width(8.dp))
                    Text(ThemeSpec.labelOf(colorKey), fontSize = 14.sp, color = subColor())
                    Spacer(Modifier.width(6.dp))
                    Text("⌄", fontSize = 16.sp, color = subColor())
                }
                WindowListPopup(show = colorDialog, onDismissRequest = { colorDialog = false }) {
                    ListPopupColumn {
                        ThemeSpec.presets.forEach { preset ->
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .clickable { Prefs.themeColor = preset.key; colorDialog = false }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(14.dp).clip(CircleShape)
                                    .background(preset.color))
                                Spacer(Modifier.width(10.dp))
                                Text(preset.label, fontSize = 15.sp,
                                    color = if (preset.key == colorKey) primary else titleColor(),
                                    modifier = Modifier.weight(1f))
                                if (preset.key == colorKey) {
                                    Text("✓", fontSize = 15.sp, color = primary)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            // 0.2.21：纯黑背景优先于莫奈生成的背景色
            SwitchRow("纯黑背景", pureBlack) { Prefs.pureBlack = it }
        }
        Spacer(Modifier.height(8.dp))
        Text(if (pureBlack)
            "深色模式下背景强制为纯黑，优先于动态取色生成的背景色；主色仍可随莫奈变化。"
        else if (dynamicColor)
            "动态取色已开启，手动主题色暂不生效。"
        else
            "主题色会同步到按钮、开关、选中态等全部 Miuix 组件。",
            fontSize = 12.sp, color = subColor())

        // ---- 动态配色（调色板样式 / 颜色规格）----
        SmallTitle("动态配色", insideMargin = PaddingValues(vertical = 8.dp))
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Box {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(primary.copy(alpha = 0.06f))
                        .clickable(enabled = dynamicColor) { paletteDialog = true }
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("调色板样式", fontSize = 15.sp, color = titleColor(),
                        modifier = Modifier.weight(1f))
                    Text(ThemeSpec.paletteLabel(palette), fontSize = 14.sp, color = subColor())
                    Spacer(Modifier.width(6.dp))
                    Text("⌄", fontSize = 16.sp, color = subColor())
                }
                WindowListPopup(show = paletteDialog, onDismissRequest = { paletteDialog = false }) {
                    ListPopupColumn {
                        ThemeSpec.palettes.forEach { (key, label) ->
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .clickable { Prefs.paletteStyle = key; paletteDialog = false }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(label, fontSize = 15.sp,
                                    color = if (key == palette) primary else titleColor(),
                                    modifier = Modifier.weight(1f))
                                if (key == palette) Text("✓", fontSize = 15.sp, color = primary)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Box {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(primary.copy(alpha = 0.06f))
                        .clickable(enabled = dynamicColor) { specDialog = true }
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("颜色规格", fontSize = 15.sp, color = titleColor(),
                        modifier = Modifier.weight(1f))
                    Text(ThemeSpec.specLabel(spec), fontSize = 14.sp, color = subColor())
                    Spacer(Modifier.width(6.dp))
                    Text("⌄", fontSize = 16.sp, color = subColor())
                }
                WindowListPopup(show = specDialog, onDismissRequest = { specDialog = false }) {
                    ListPopupColumn {
                        ThemeSpec.specs.forEach { (key, label) ->
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .clickable { Prefs.colorSpec = key; specDialog = false }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(label, fontSize = 15.sp,
                                    color = if (key == spec) primary else titleColor(),
                                    modifier = Modifier.weight(1f))
                                if (key == spec) Text("✓", fontSize = 15.sp, color = primary)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(if (dynamicColor)
            "仅动态取色时生效；2025 规范仅部分调色板样式支持，不支持时自动降级为 2021 规范。"
        else
            "开启动态取色后可调整调色板样式与颜色规格。",
            fontSize = 12.sp, color = subColor())

        // ---- 界面效果 ----
        SmallTitle("界面效果", insideMargin = PaddingValues(vertical = 8.dp))
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
            SwitchRow("模糊效果（顶栏与底栏）", blur) { Prefs.blurEffect = it }
            SwitchRow("悬浮底栏（默认关闭）", floating) { Prefs.floatingTab = it }
        }
        Spacer(Modifier.height(8.dp))
        Text("模糊效果作用于顶栏与底栏的背景采样，不改变主界面背景；需 Android 13 及以上，低版本自动回退。\n开启悬浮底栏后，底部导航会变成带圆角的悬浮胶囊；关闭则恢复通栏。",
            fontSize = 12.sp, color = subColor())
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
        if (title == "角色展柜") {
            Spacer(Modifier.height(12.dp))
            Card(modifier = Modifier.fillMaxWidth()) {
                TextField(value = uid, onValueChange = { uid = it }, label = "输入 9 位 UID",
                    modifier = Modifier.fillMaxWidth())
                TextButton(text = "查询公开面板", onClick = {
                    scope.launch { result = Api.enka(uid) }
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
