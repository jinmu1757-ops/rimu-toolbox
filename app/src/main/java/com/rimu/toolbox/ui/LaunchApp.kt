package com.rimu.toolbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.util.GenshinLauncher
import com.rimu.toolbox.util.Intents
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.window.WindowBottomSheet

@Composable private fun launchTitle() = MiuixTheme.colorScheme.onSurface
@Composable private fun launchSub() = MiuixTheme.colorScheme.onSurfaceVariantSummary

@Composable
private fun AppBadge(text: String, badgeSize: androidx.compose.ui.unit.Dp = 40.dp) {
    Box(
        modifier = Modifier.size(badgeSize)
            .clip(RoundedCornerShape(12.dp))
            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 15.sp, color = MiuixTheme.colorScheme.primary)
    }
}

/**
 * 检测到多个原神客户端时的选择弹窗（0.2.3）。
 * 用底部弹窗而不是居中对话框，跟系统「打开方式」的手感一致；
 * 顶部开关可直接把这次选择记成默认，免得再跑一趟设置页。
 */
@Composable
fun LaunchAppDialog(
    apps: List<GenshinLauncher.AppInfo>,
    onDismiss: () -> Unit,
    onLaunch: (String) -> Unit,
) {
    val ctx = LocalContext.current
    var show by remember { mutableStateOf(true) }
    var rememberChoice by remember { mutableStateOf(false) }

    fun close() {
        show = false
        onDismiss()
    }

    WindowBottomSheet(
        show = show,
        title = "选择启动的原神",
        onDismissRequest = { close() },
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Text(
                "检测到 ${apps.size} 个原神客户端，点一个就能启动。",
                fontSize = 13.sp, color = launchSub(),
            )
            Spacer(Modifier.height(12.dp))
            apps.forEach { app ->
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.07f))
                        .clickable {
                            if (rememberChoice) {
                                Prefs.defaultLaunchPkg = app.pkg
                                Intents.toast(ctx, "已把「${app.label}」设为默认")
                            }
                            onLaunch(app.pkg)
                            close()
                        }
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppBadge(app.badge)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(app.label, fontSize = 15.sp, color = launchTitle())
                        Spacer(Modifier.height(2.dp))
                        Text(app.note, fontSize = 11.sp, color = launchSub())
                        Text(app.pkg, fontSize = 10.sp, color = launchSub())
                    }
                    Text("›", fontSize = 20.sp, color = launchSub())
                }
                Spacer(Modifier.height(8.dp))
            }
            SwitchRow(
                "同时设为默认启动（以后不再询问）",
                rememberChoice,
                { rememberChoice = it },
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "也可以到「更多 → 个性化 → 默认启动原神」里改。",
                fontSize = 11.sp, color = launchSub(),
            )
            Spacer(Modifier.height(12.dp))
            TextButton(
                text = "取消",
                minHeight = 44.dp,
                modifier = Modifier.fillMaxWidth(),
                onClick = { close() },
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** 个性化 → 默认启动原神 */
@Composable
fun LaunchAppScreen(onBack: () -> Unit = {}) {
    val ctx = LocalContext.current
    val installed = remember(ctx) { GenshinLauncher.detect(ctx) }
    var current by remember { mutableStateOf(Prefs.defaultLaunchPkg) }

    /** 已装就用真实包名，未装也允许预设（用首个候选包名） */
    fun pkgOf(c: GenshinLauncher.AppInfo) = c.pkg

    fun select(pkg: String) {
        current = pkg
        Prefs.defaultLaunchPkg = pkg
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
            Text("默认启动原神", style = MiuixTheme.textStyles.title3, color = launchTitle())
            Spacer(Modifier.height(6.dp))
            Text(
                "首页右下角的「启动原神」按钮：只装了一个就直接启动；装了多个时弹窗问你选哪个。\n" +
                        "在这里设好默认后，以后点按钮会直接启动它，不再询问。",
                fontSize = 12.sp, color = launchSub(),
            )
        }

        Spacer(Modifier.height(8.dp))
        SmallTitle("启动方式", insideMargin = PaddingValues(vertical = 8.dp))
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
            SelectRow(
                badge = "?",
                label = "每次询问",
                note = "检测到多个客户端时弹窗选择",
                selected = current.isBlank(),
                installed = true,
                onClick = { select("") },
            )
            installed.filter { it.key !in GenshinLauncher.CANDIDATES.map { c -> c.key } }
                .forEach { app ->
                    SelectRow(
                        badge = app.badge,
                        label = app.label,
                        note = app.note,
                        selected = current == app.pkg,
                        installed = true,
                        onClick = { select(pkgOf(app)) },
                    )
                }
        }

        Spacer(Modifier.height(8.dp))
        SmallTitle("六类客户端", insideMargin = PaddingValues(vertical = 8.dp))
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
            GenshinLauncher.CANDIDATES.forEach { c ->
                val hit = installed.firstOrNull { it.key == c.key }
                val pkg = hit?.pkg ?: c.aliases.first()
                SelectRow(
                    badge = c.badge,
                    label = c.label,
                    note = "${c.note}  ·  ${pkg}",
                    selected = current == pkg || c.aliases.contains(current),
                    installed = hit != null,
                    onClick = { select(pkg) },
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            insideMargin = PaddingValues(14.dp),
        ) {
            Text("当前默认：${GenshinLauncher.labelOf(ctx, current)}",
                fontSize = 13.sp, color = launchTitle())
            Spacer(Modifier.height(4.dp))
            Text(
                "未安装也可以先预设，装好后会直接生效；如果默认应用被卸载，按钮会重新询问。\n" +
                        "本机共检测到 ${installed.size} 个原神客户端。",
                fontSize = 11.sp, color = launchSub(),
            )
            Spacer(Modifier.height(10.dp))
            TextButton(
                text = "用当前默认启动一次",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                minHeight = 44.dp,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (current.isBlank()) {
                        Intents.toast(ctx, "当前是「每次询问」，回首页点悬浮按钮即可")
                    } else if (!GenshinLauncher.launch(ctx, current)) {
                        Intents.toast(ctx, "启动失败：这个应用还没安装或不可启动")
                    }
                },
            )
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun SelectRow(
    badge: String,
    label: String,
    note: String,
    selected: Boolean,
    installed: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)
    else androidx.compose.ui.graphics.Color.Transparent
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppBadge(badge, 34.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontSize = 14.sp, color = launchTitle())
                Spacer(Modifier.width(6.dp))
                if (!installed) Text("未安装", fontSize = 10.sp, color = launchSub())
            }
            Spacer(Modifier.height(2.dp))
            Text(note, fontSize = 11.sp, color = launchSub(), maxLines = 1)
        }
        if (selected) Text("✓", fontSize = 16.sp, color = MiuixTheme.colorScheme.primary)
    }
}
