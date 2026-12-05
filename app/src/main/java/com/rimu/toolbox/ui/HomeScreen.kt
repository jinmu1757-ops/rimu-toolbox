package com.rimu.toolbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.data.SampleData
import com.rimu.toolbox.data.ToolCatalog
import com.rimu.toolbox.data.ToolItem
import com.rimu.toolbox.net.Api
import com.rimu.toolbox.util.Intents
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun HomeScreen(
    refreshTick: Int,
    onOpenTool: (ToolItem) -> Unit,
    onHomeSettings: () -> Unit,
    onAccountSettings: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val title = MiuixTheme.colorScheme.onSurface
    val sub = MiuixTheme.colorScheme.onSurfaceVariantSummary

    var quoteIndex by remember { mutableIntStateOf(0) }
    var signText by remember { mutableStateOf("读取中…") }
    var accountMenu by remember { mutableStateOf(false) }

    val accounts = Prefs.accounts
    val active = accounts.getOrNull(Prefs.activeAccount)
    LaunchedEffect(refreshTick, active?.cookie) {
        signText = Api.signInfo(active)
    }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        // ① 名台词卡片（对标 HyperLyric 的诗词卡片）
        if (Prefs.showQuote) {
            val q = SampleData.quotes[quoteIndex % SampleData.quotes.size]
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                onClick = { quoteIndex++ },
            ) {
                Text("精选语句 · 点一下换一句", fontSize = 12.sp, color = sub)
                Spacer(Modifier.height(10.dp))
                Text("「${q.text}」", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = title)
                Spacer(Modifier.height(8.dp))
                Text("—— ${q.from}", fontSize = 13.sp, color = sub)
            }
        }

        // ② 官方资讯卡片（对标小米游戏空间「最新资讯」）
        if (Prefs.showNews) {
            Card(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("最新资讯", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = title,
                        modifier = Modifier.weight(1f))
                    Text("查看更多 ›", fontSize = 13.sp, color = sub,
                        modifier = Modifier.clickable { Intents.openForum(ctx) })
                }
                Spacer(Modifier.height(8.dp))
                SampleData.news.forEach { n ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { Intents.openPost(ctx, n.postId) }
                            .padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.size(62.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF3A5A8C)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("原神", fontSize = 12.sp, color = Color.White)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(n.title, fontSize = 14.sp, color = title)
                            Spacer(Modifier.height(4.dp))
                            Text(n.date, fontSize = 12.sp, color = sub)
                        }
                    }
                }
                Text("示例数据 · v0.2 接米游社原神官方板块", fontSize = 11.sp, color = sub)
            }
        }

        // ③ 米游社签到卡片（右上角「更多」切换 Cookie 用户）
        if (Prefs.showSign) {
            Card(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("米游社签到", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = title,
                        modifier = Modifier.weight(1f))
                    Text("更多", fontSize = 13.sp, color = sub,
                        modifier = Modifier.clickable { accountMenu = true })
                }
                Spacer(Modifier.height(6.dp))
                Text("当前账号：${active?.name ?: "未添加"}", fontSize = 14.sp, color = title)
                Text(signText, fontSize = 13.sp, color = sub)
                Spacer(Modifier.height(6.dp))
                TextButton(text = "一键签到", onClick = {
                    scope.launch {
                        val r = Api.doSign(active)
                        signText = r
                        Intents.toast(ctx, r)
                    }
                })
            }
        }

        // ④ 常用功能（上限 5，设置入口在首页右上角「更多」）
        Card(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("常用功能", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = title,
                    modifier = Modifier.weight(1f))
                Text("更多", fontSize = 13.sp, color = sub,
                    modifier = Modifier.clickable(onClick = onHomeSettings))
            }
            Spacer(Modifier.height(6.dp))
            val ids = Prefs.homeIds.take(5)
            if (ids.isEmpty()) Text("还没有添加常用功能，点右上角「更多」设置", fontSize = 13.sp, color = sub)
            ids.chunked(2).forEach { rowIds ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    rowIds.forEach { id ->
                        ToolCatalog.byId(id)?.let { t ->
                            Card(
                                modifier = Modifier.weight(1f).padding(4.dp),
                                onClick = { onOpenTool(t) },
                            ) {
                                Text(t.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = title)
                                Text(t.desc, fontSize = 11.sp, color = sub)
                            }
                        }
                    }
                    if (rowIds.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (accountMenu) {
        val items = accounts.mapIndexed { i, a ->
            (if (i == Prefs.activeAccount) "● " else "○ ") + a.name to {
                Prefs.activeAccount = i
            }
        } + listOf("账户设置" to onAccountSettings)
        SimpleMenuDialog(title = "切换签到账号", items = items, onDismiss = { accountMenu = false })
    }
}
