package com.rimu.toolbox.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rimu.toolbox.data.ToolCatalog
import com.rimu.toolbox.data.ToolItem
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun ToolsScreen(onOpenTool: (ToolItem) -> Unit) {
    val title = MiuixTheme.colorScheme.onSurface
    val sub = MiuixTheme.colorScheme.onSurfaceVariantSummary

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        ToolCatalog.groups.forEach { group ->
            Text(group, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = title,
                modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 4.dp))
            Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                ToolCatalog.all.filter { it.group == group }.forEach { t ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        onClick = { onOpenTool(t) },
                    ) {
                        Text(t.name, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = title)
                        Spacer(Modifier.height(2.dp))
                        Text(t.desc, fontSize = 12.sp, color = sub)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
