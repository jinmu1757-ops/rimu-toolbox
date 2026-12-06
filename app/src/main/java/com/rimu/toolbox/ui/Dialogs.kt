package com.rimu.toolbox.ui

import android.annotation.SuppressLint
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.data.SignAccount
import com.rimu.toolbox.data.ToolCatalog
import com.rimu.toolbox.net.Api
import com.rimu.toolbox.util.Intents
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable private fun titleColor() = MiuixTheme.colorScheme.onSurface
@Composable private fun subColor() = MiuixTheme.colorScheme.onSurfaceVariantSummary

@Composable
fun RimuDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // 限制最大高度 + 固定底部按钮 + 内容区独立滚动，
        // 避免长列表把弹窗撑成截图里那种「全屏大白块」。
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).heightIn(max = 620.dp),
            cornerRadius = 24.dp,
            insideMargin = PaddingValues(20.dp),
        ) {
            Text(title, style = MiuixTheme.textStyles.title2, color = titleColor())
            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
            ) {
                content()
            }
            Spacer(Modifier.height(14.dp))
            TextButton(text = "关闭", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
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
fun ConfirmDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    RimuDialog(title, onDismiss) {
        Text(message, fontSize = 15.sp, color = subColor())
        Spacer(Modifier.height(12.dp))
        Row {
            TextButton(text = "取消", onClick = onDismiss)
            TextButton(text = "确定", onClick = { onConfirm(); onDismiss() })
        }
    }
}

@Composable
fun SimpleMenuDialog(
    title: String,
    items: List<Pair<String, () -> Unit>>,
    onDismiss: () -> Unit,
) {
    RimuDialog(title, onDismiss) {
        items.forEach { (label, action) ->
            MenuRow(label) { onDismiss(); action() }
        }
    }
}

/** 首页右上角「更多」与「更多 → 首页功能」共用同一个设置界面 */
@Composable
fun HomeSettingsDialog(onDismiss: () -> Unit, onChanged: () -> Unit) {
    val selected = remember { mutableStateListOf<String>().apply { addAll(Prefs.homeIds) } }
    var showQuote by remember { mutableStateOf(Prefs.showQuote) }
    var showNews by remember { mutableStateOf(Prefs.showNews) }
    var showSign by remember { mutableStateOf(Prefs.showSign) }
    var full by remember { mutableStateOf(false) }

    fun save() {
        Prefs.homeIds = selected.toList()
        onChanged()
    }

    RimuDialog("首页功能设置", onDismiss) {
        SmallTitle("常用功能（最多 5 个，可排序）",
            insideMargin = PaddingValues(vertical = 8.dp))
        Spacer(Modifier.height(6.dp))
        selected.forEachIndexed { i, id ->
            val t = ToolCatalog.byId(id) ?: return@forEachIndexed
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                Text("↑", fontSize = 16.sp, color = titleColor(),
                    modifier = Modifier.clickable {
                        if (i > 0) { val tmp = selected[i - 1]; selected[i - 1] = id; selected[i] = tmp; save() }
                    }.padding(horizontal = 8.dp))
                Text("↓", fontSize = 16.sp, color = titleColor(),
                    modifier = Modifier.clickable {
                        if (i < selected.size - 1) { val tmp = selected[i + 1]; selected[i + 1] = id; selected[i] = tmp; save() }
                    }.padding(horizontal = 8.dp))
                Text(t.name, fontSize = 14.sp, color = titleColor(), modifier = Modifier.weight(1f))
                Text("移除", fontSize = 13.sp, color = subColor(),
                    modifier = Modifier.clickable { selected.remove(id); save() }.padding(horizontal = 6.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        SmallTitle("添加功能", insideMargin = PaddingValues(vertical = 8.dp))
        // 按「显示名」去重：探索与养成各有一个「空荧酒馆」，
        // 只按 id 过滤会让同名项重复出现在待添加列表里。
        val selectedNames = selected.mapNotNull { ToolCatalog.byId(it)?.name }.toSet()
        ToolCatalog.all.filter { it.id !in selected && it.name !in selectedNames }.forEach { t ->
            Row(modifier = Modifier.fillMaxWidth().clickable {
                if (selected.size >= 5) full = true
                else { selected.add(t.id); save() }
            }.padding(vertical = 7.dp)) {
                Text("+ ${t.name}", fontSize = 14.sp, color = titleColor())
            }
        }
        if (full) Text("已达上限 5 个，先移除一个再添加哦", fontSize = 13.sp, color = subColor())
        Spacer(Modifier.height(12.dp))
        SmallTitle("卡片显示", insideMargin = PaddingValues(vertical = 8.dp))
        SwitchRow("精选语句", showQuote) { showQuote = it; Prefs.showQuote = it; onChanged() }
        SwitchRow("官方资讯", showNews) { showNews = it; Prefs.showNews = it; onChanged() }
        SwitchRow("米游社签到", showSign) { showSign = it; Prefs.showSign = it; onChanged() }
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

@Composable
fun AccountDialog(onDismiss: () -> Unit, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    var uid by remember { mutableStateOf(Prefs.uid) }
    var accounts = remember { mutableStateListOf<SignAccount>().apply { addAll(Prefs.accounts) } }
    var newName by remember { mutableStateOf("") }
    var newCookie by remember { mutableStateOf("") }

    RimuDialog("账户设置", onDismiss) {
        Text("原神 UID（用于角色展柜 / 评分数据）", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = titleColor())
        TextField(value = uid, onValueChange = { uid = it }, label = "9 位 UID", modifier = Modifier.fillMaxWidth())
        TextButton(text = "保存 UID", onClick = { Prefs.uid = uid; Intents.toast(ctx, "已保存"); onChanged() })
        Spacer(Modifier.height(12.dp))
        Text("米哈游通行证 Cookie", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = titleColor())
        Text("Cookie 等同账号凭证，仅存本机应用私有目录、不会上传；请自行保管。\n本版可在 App 内粘贴，v0.2 再接入内置登录页。",
            fontSize = 12.sp, color = subColor())
        Spacer(Modifier.height(6.dp))
        accounts.forEachIndexed { i, a ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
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
        TextField(value = newName, onValueChange = { newName = it }, label = "账号备注", modifier = Modifier.fillMaxWidth())
        TextField(value = newCookie, onValueChange = { newCookie = it }, label = "粘贴 Cookie", modifier = Modifier.fillMaxWidth())
        TextButton(text = "添加账号", onClick = {
            if (newName.isNotBlank() && newCookie.isNotBlank()) {
                accounts.add(SignAccount(newName.trim(), newCookie.trim()))
                Prefs.accounts = accounts.toList()
                newName = ""; newCookie = ""
                onChanged()
            } else Intents.toast(ctx, "备注和 Cookie 都要填哦")
        })
    }
}

@Composable
fun ThemeDialog(current: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    RimuDialog("主题设置", onDismiss) {
        listOf("跟随系统" to 0, "浅色" to 1, "深色" to 2).forEach { (label, v) ->
            MenuRow(if (v == current) "$label  ✓" else label) { Prefs.themeMode = v; onPick(v); onDismiss() }
        }
    }
}

@Composable
fun PlaceholderScreen(title: String, desc: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var uid by remember { mutableStateOf(Prefs.uid) }
    var result by remember { mutableStateOf("") }

    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        // 标题与返回由 Scaffold 的 SmallTopAppBar 统一提供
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
                TextField(value = uid, onValueChange = { uid = it }, label = "输入 9 位 UID", modifier = Modifier.fillMaxWidth())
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
    Column(Modifier.fillMaxSize()) {
        // 标题与返回由 Scaffold 的 SmallTopAppBar 统一提供
        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    webViewClient = WebViewClient()
                    loadUrl(url)
                }
            },
        )
    }
}
