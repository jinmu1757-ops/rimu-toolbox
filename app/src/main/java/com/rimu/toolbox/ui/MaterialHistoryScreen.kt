package com.rimu.toolbox.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rimu.toolbox.data.HistoryRecord
import com.rimu.toolbox.data.Prefs
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MaterialHistoryScreen(onBack: () -> Unit) {
    val title = MiuixTheme.colorScheme.onSurface
    val sub = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val records = remember { mutableStateListOf<HistoryRecord>().apply { addAll(Prefs.history) } }
    var clearConfirm by remember { mutableStateOf(false) }
    var longPressed by remember { mutableStateOf<HistoryRecord?>(null) }
    var deleteConfirm by remember { mutableStateOf<HistoryRecord?>(null) }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp)) {
        // 标题与返回由 Scaffold 的 TopAppBar 统一提供，这里只放本页操作
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            TextButton(text = "清空", onClick = { clearConfirm = true })
        }
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier.weight(1f)
                .overScrollVertical()
                .scrollEndHaptic()
                .verticalScroll(rememberScrollState(), overscrollEffect = null),
        ) {
            if (records.isEmpty()) {
                Text("还没有历史记录，先算一次材料吧～", fontSize = 14.sp, color = sub)
            }
            records.forEach { r ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    onClick = { },
                    onLongPress = { longPressed = r },
                ) {
                    Text(r.title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = title)
                    Text(r.detail, fontSize = 13.sp, color = sub)
                    Text(r.time, fontSize = 11.sp, color = sub)
                    Text("长按可删除单条", fontSize = 11.sp, color = sub)
                }
            }
        }
        TextButton(text = "+ 添加一条模拟记录", onClick = {
            val time = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date())
            records.add(0, HistoryRecord(System.currentTimeMillis(), "材料计算 #${records.size + 1}", "示例：还需收集 12 个材料", time))
            Prefs.history = records.toList()
        })
    }

    if (clearConfirm) {
        ConfirmDialog(
            title = "清空历史记录",
            message = "确定清空全部历史记录吗？此操作不可恢复。",
            onDismiss = { clearConfirm = false },
            onConfirm = { records.clear(); Prefs.history = emptyList() },
        )
    }
    longPressed?.let { r ->
        SimpleMenuDialog(
            title = "记录操作",
            items = listOf("删除这条记录" to { deleteConfirm = r }),
            onDismiss = { longPressed = null },
        )
    }
    deleteConfirm?.let { r ->
        ConfirmDialog(
            title = "删除记录",
            message = "确定删除「${r.title}」吗？删除后无法恢复。",
            onDismiss = { deleteConfirm = null },
            onConfirm = { records.remove(r); Prefs.history = records.toList() },
        )
    }
}
