package com.rimu.toolbox.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.window.WindowBottomSheet

/**
 * 米哈游通行证登录渠道（0.2.5）。
 * 原有入口保留不删；在此基础上新增国内米游社通行证入口。
 */
object LoginChannel {
    const val GLOBAL = "global"
    const val CN = "cn"

    data class Item(
        val key: String,
        val badge: String,
        val label: String,
        val desc: String,
        val url: String,
    )

    val ITEMS = listOf(
        Item(
            key = CN,
            badge = "国",
            label = "国内 · 米游社通行证",
            desc = "user.miyoushe.com · 国服 / 米游社账号",
            url = "https://user.miyoushe.com/#/login",
        ),
        Item(
            key = GLOBAL,
            badge = "际",
            label = "国际服 · 原有入口",
            desc = "account.mihoyo.com · 原有登录页（保留）",
            url = "https://account.mihoyo.com/#/login",
        ),
    )

    fun url(key: String): String =
        ITEMS.firstOrNull { it.key == key }?.url ?: ITEMS.last().url

    fun label(key: String): String =
        ITEMS.firstOrNull { it.key == key }?.label ?: "App 内登录"
}

/**
 * 登录入口的「底部下拉栏」：用的是 0.2.4 之前清空历史记录对话框那套
 * 底部滑起弹窗（标题 + 列表 + 取消），不是居中的窗口级对话框。
 * 点选渠道后回调 onPick(key)，由上层跳到登录页。
 */
@Composable
fun LoginChannelSheet(
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    var show by remember { mutableStateOf(true) }

    fun close() {
        show = false
        onDismiss()
    }

    WindowBottomSheet(
        show = show,
        title = "选择登录渠道",
        onDismissRequest = { close() },
    ) {
        Column(
            Modifier.fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 4.dp)
        ) {
            Text(
                "原有入口保留，新增国内米游社通行证。选一个后会在 App 内打开对应登录页。",
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(12.dp))
            LoginChannel.ITEMS.forEach { item ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    insideMargin = androidx.compose.foundation.layout.PaddingValues(12.dp),
                    pressFeedbackType = PressFeedbackType.Sink,
                    showIndication = true,
                    onClick = {
                        onPick(item.key)
                        close()
                    },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item.badge, fontSize = 16.sp, color = MiuixTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.label, style = MiuixTheme.textStyles.body1,
                                color = MiuixTheme.colorScheme.onSurface)
                            Spacer(Modifier.height(4.dp))
                            Text(item.desc, style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        }
                        Text("›", fontSize = 20.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Cookie 只存本机，不会上传；0.2 不会用它发起任何账号请求。",
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(10.dp))
            TextButton(
                text = "取消",
                minHeight = 44.dp,
                modifier = Modifier.fillMaxWidth(),
                onClick = { close() },
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}
