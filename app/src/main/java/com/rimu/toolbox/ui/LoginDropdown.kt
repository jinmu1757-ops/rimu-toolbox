package com.rimu.toolbox.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.rimu.toolbox.net.PassportApi
import com.rimu.toolbox.util.Intents
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowBottomSheet

/**
 * 与 InstallerX Revived 安装下拉栏（MiuixInstallerPage）的关闭按钮完全同款：
 * ui/icons/AppMiuixIcons.kt 的 AppMiuixIcons.Close（"Close.Regular"，1035f viewport
 * 的 X 形 path + 0.85 缩放 group），这里逐字移植成本地 ImageVector。
 */
private val InstallerCloseIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Close.Regular",
        defaultWidth = 24.0.dp,
        defaultHeight = 24.0.dp,
        viewportWidth = 1035.0f,
        viewportHeight = 1035.0f,
    ).apply {
        group(scaleX = 0.85f, scaleY = 0.85f, pivotX = 517.5f, pivotY = 517.5f) {
            group(scaleX = 1.0f, scaleY = -1.0f, translationX = -147.5f, translationY = 895.25f) {
                addPath(
                    pathData = listOf(
                        PathNode.MoveTo(665.0f, 441.0f),
                        PathNode.LineTo(1020.0f, 798.0f),
                        PathNode.QuadTo(1030.0f, 809.0f, 1041.0f, 809.0f),
                        PathNode.QuadTo(1052.0f, 809.0f, 1062.0f, 798.0f),
                        PathNode.LineTo(1084.0f, 776.0f),
                        PathNode.QuadTo(1094.0f, 766.0f, 1094.0f, 755.5f),
                        PathNode.QuadTo(1094.0f, 745.0f, 1084.0f, 734.0f),
                        PathNode.LineTo(729.0f, 377.0f),
                        PathNode.LineTo(1085.0f, 21.0f),
                        PathNode.QuadTo(1096.0f, 11.0f, 1096.0f, 0.0f),
                        PathNode.QuadTo(1096.0f, -11.0f, 1085.0f, -21.0f),
                        PathNode.LineTo(1063.0f, -43.0f),
                        PathNode.QuadTo(1042.0f, -64.0f, 1021.0f, -43.0f),
                        PathNode.LineTo(665.0f, 313.0f),
                        PathNode.LineTo(308.0f, -42.0f),
                        PathNode.QuadTo(298.0f, -52.0f, 287.0f, -52.0f),
                        PathNode.QuadTo(276.0f, -52.0f, 266.0f, -42.0f),
                        PathNode.LineTo(244.0f, -20.0f),
                        PathNode.QuadTo(234.0f, -10.0f, 234.0f, 1.0f),
                        PathNode.QuadTo(234.0f, 12.0f, 244.0f, 22.0f),
                        PathNode.LineTo(601.0f, 377.0f),
                        PathNode.LineTo(245.0f, 734.0f),
                        PathNode.QuadTo(235.0f, 745.0f, 235.0f, 755.5f),
                        PathNode.QuadTo(235.0f, 766.0f, 245.0f, 776.0f),
                        PathNode.LineTo(267.0f, 798.0f),
                        PathNode.QuadTo(278.0f, 809.0f, 288.5f, 809.0f),
                        PathNode.QuadTo(299.0f, 809.0f, 309.0f, 798.0f),
                        PathNode.Close,
                    ),
                    fill = SolidColor(Color.Black),
                    fillAlpha = 1f,
                    pathFillType = PathFillType.NonZero,
                )
            }
        }
    }.build()
}

enum class LoginStage { PASSWORD, SMS, QR, COOKIES }

private fun LoginStage?.title(): String = when (this) {
    LoginStage.PASSWORD -> "账号密码登录"
    LoginStage.SMS -> "验证码登录"
    LoginStage.QR -> "二维码登录"
    LoginStage.COOKIES -> "导入Cookies"
    null -> "登录方式"
}

/**
 * 通行证登录下拉栏：全程只有**一个** WindowBottomSheet。
 *
 * 形态对照 InstallerX Revived 安装下拉栏（MiuixInstallerPage）：
 *  - 动态 title（登录方式 / 四种登录方式各自的标题）
 *  - startAction 标题栏左侧按钮：登录方式页是关闭（AppMiuixIcons.Close 同款 X），
 *    四种登录方式页是返回（MiuixIcons.Symbol.Back），点它回到登录方式选择
 *  - 内容用 AnimatedContent(targetState = 当前界面标识，
 *    fadeIn(tween 150) togetherWith fadeOut(tween 150)) 平滑切换，
 *    不弹出新的下拉栏，与上游 MiuixSheetContentAnimation 同规格
 *
 * allowDismiss = true + onDismissRequest 直接交给 Miuix 官方处理：
 *  - 下拉拖动手柄 / 下拉内容：官方 DragHandle 的 draggable + settle 生效
 *  - 预测性返回手势：官方 NavigationBackHandler 带动画预览并关闭
 * 不再注册自定义 BackHandler 或自绘拖拽手势，避免抢掉官方手势通道。
 */
@Composable
fun LoginDropdownSheet(
    stage: LoginStage?,
    onStageChange: (LoginStage?) -> Unit,
    onDismiss: () -> Unit,
    onSuccess: (PassportApi.LoginResult.Success) -> Unit,
) {
    var show by remember { mutableStateOf(true) }
    // 同 InstallerX 安装下拉栏的 pendingDismissAction：登录成功先播关闭动画，
    // 动画结束再回调外层落账号，避免下拉栏瞬间消失
    var pendingSuccess by remember { mutableStateOf<PassportApi.LoginResult.Success?>(null) }
    fun close() { show = false }
    fun acceptSuccess(r: PassportApi.LoginResult.Success) {
        pendingSuccess = r
        show = false
    }

    WindowBottomSheet(
        show = show,
        title = stage.title(),
        startAction = {
            IconButton(
                onClick = { if (stage == null) close() else onStageChange(null) },
            ) {
                Icon(
                    imageVector = if (stage == null) InstallerCloseIcon
                    else MiuixIcons.Symbol.Back.toImageVector(),
                    contentDescription = if (stage == null) "关闭" else "返回",
                    tint = MiuixTheme.colorScheme.onSurface,
                )
            }
        },
        allowDismiss = true,
        onDismissRequest = { close() },
        onDismissFinished = {
            val r = pendingSuccess
            pendingSuccess = null
            if (r != null) onSuccess(r) else onDismiss()
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                // 12dp → 4dp，让选项按钮更宽
                .padding(horizontal = 4.dp),
        ) {
            AnimatedContent(
                targetState = stage?.name ?: "METHOD",
                label = "LoginSheetContentAnimation",
                transitionSpec = {
                    fadeIn(animationSpec = tween(durationMillis = 150)) togetherWith
                        fadeOut(animationSpec = tween(durationMillis = 150))
                },
            ) { key ->
                when (key) {
                    "PASSWORD" -> PasswordLoginContent { acceptSuccess(it) }
                    "SMS" -> SmsLoginContent { acceptSuccess(it) }
                    "QR" -> QrLoginContent { acceptSuccess(it) }
                    "COOKIES" -> CookiesLoginContent { acceptSuccess(it) }
                    else -> LoginMethodContent(
                        onPick = { onStageChange(it) },
                        onClose = { close() },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** 与「展柜UID → 添加UID」同一个按钮组件：Miuix TextButton + 主色配色 */
@Composable
fun LoginSheetButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    TextButton(
        text = text,
        enabled = enabled,
        colors = ButtonDefaults.textButtonColorsPrimary(),
        minHeight = 44.dp,
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
    )
}

/**
 * 下拉栏里的选项行：与「启动原神」多个客户端选择弹窗（LaunchAppDialog）
 * 的选项组件同款 —— 14dp 圆角 clip + primary 7% 底色 + clickable +
 * 左侧文本列 + 右侧 ›。左右内边距 12→16dp、上下 11→14dp，按钮更宽更高。
 */
@Composable
fun LoginOptionRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.07f))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 15.sp, color = MiuixTheme.colorScheme.onSurface)
        }
        Text("›", fontSize = 20.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
    Spacer(Modifier.height(8.dp))
}

/** 登录方式页：4 个选项 + 「取消登录」按钮 */
@Composable
private fun LoginMethodContent(
    onPick: (LoginStage) -> Unit,
    onClose: () -> Unit,
) {
    Column {
        LoginOptionRow("账号密码登录") { onPick(LoginStage.PASSWORD) }
        LoginOptionRow("验证码登录") { onPick(LoginStage.SMS) }
        LoginOptionRow("二维码登录") { onPick(LoginStage.QR) }
        LoginOptionRow("导入Cookies") { onPick(LoginStage.COOKIES) }
        Spacer(Modifier.height(4.dp))
        LoginSheetButton("取消登录", onClick = onClose)
    }
}

/** 账号密码登录：手机号/邮箱、密码、登录 */
@Composable
private fun PasswordLoginContent(onSuccess: (PassportApi.LoginResult.Success) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var account by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Column {
        TextField(value = account, onValueChange = { account = it }, label = "手机号/邮箱",
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        TextField(value = password, onValueChange = { password = it }, label = "密码",
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        LoginSheetButton(if (busy) "登录中…" else "登录", enabled = !busy, onClick = {
            if (account.isBlank() || password.isBlank()) {
                Intents.toast(ctx, "请输入账号和密码"); return@LoginSheetButton
            }
            busy = true
            scope.launch {
                val r = try { PassportApi.loginByPassword(ctx, account.trim(), password) }
                    catch (e: Exception) { PassportApi.LoginResult.Failed(e.message ?: "登录失败") }
                busy = false
                when (r) {
                    is PassportApi.LoginResult.Success -> onSuccess(r)
                    is PassportApi.LoginResult.NeedCaptcha -> Intents.toast(ctx, r.message)
                    is PassportApi.LoginResult.Failed -> Intents.toast(ctx, r.message)
                }
            }
        })
    }
}

/** 验证码登录：手机号、验证码（内嵌「获取验证码」）、登录 */
@Composable
private fun SmsLoginContent(onSuccess: (PassportApi.LoginResult.Success) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var mobile by remember { mutableStateOf("") }
    var captcha by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }

    Column {
        TextField(value = mobile, onValueChange = { mobile = it.filter { c -> c.isDigit() }.take(11) },
            label = "手机号", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        TextField(
            value = captcha,
            onValueChange = { captcha = it.filter { c -> c.isDigit() }.take(6) },
            label = "验证码",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = {
                TextButton(
                    text = if (sending) "发送中…" else "获取验证码",
                    enabled = !sending,
                    onClick = {
                        if (mobile.length != 11) {
                            Intents.toast(ctx, "请输入 11 位手机号"); return@TextButton
                        }
                        sending = true
                        scope.launch {
                            val r = try { PassportApi.sendSmsCaptcha(ctx, mobile) }
                                catch (e: Exception) { PassportApi.LoginResult.Failed(e.message ?: "发送失败") }
                            sending = false
                            when (r) {
                                is PassportApi.LoginResult.Success -> Intents.toast(ctx, "验证码已发送")
                                is PassportApi.LoginResult.NeedCaptcha -> Intents.toast(ctx, r.message)
                                is PassportApi.LoginResult.Failed -> Intents.toast(ctx, r.message)
                            }
                        }
                    },
                )
            },
        )
        Spacer(Modifier.height(12.dp))
        LoginSheetButton(if (busy) "登录中…" else "登录", enabled = !busy, onClick = {
            if (captcha.length != 6) { Intents.toast(ctx, "请输入六位数验证码"); return@LoginSheetButton }
            busy = true
            scope.launch {
                val r = try { PassportApi.loginBySms(ctx, mobile, captcha) }
                    catch (e: Exception) { PassportApi.LoginResult.Failed(e.message ?: "登录失败") }
                busy = false
                when (r) {
                    is PassportApi.LoginResult.Success -> onSuccess(r)
                    is PassportApi.LoginResult.NeedCaptcha -> Intents.toast(ctx, r.message)
                    is PassportApi.LoginResult.Failed -> Intents.toast(ctx, r.message)
                }
            }
        })
    }
}

/** 官方 ZXing 生成二维码位图（内容就是官方 createQRLogin 返回的 url，不外发第三方） */
private fun qrBitmap(content: String, size: Int = 600): Bitmap? = runCatching {
    val hints = mapOf(EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.MARGIN to 1)
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    for (x in 0 until size) for (y in 0 until size) {
        bmp.setPixel(x, y, if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
    }
    bmp
}.getOrNull()

/** 二维码登录：二维码图片、描述、刷新二维码 */
@Composable
private fun QrLoginContent(onSuccess: (PassportApi.LoginResult.Success) -> Unit) {
    val ctx = LocalContext.current
    var refreshKey by remember { mutableIntStateOf(0) }
    var ticket by remember { mutableStateOf<PassportApi.QrTicket?>(null) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(refreshKey) {
        ticket = null
        message = ""
        ticket = try { PassportApi.createQrLogin(ctx) } catch (e: Exception) {
            message = e.message ?: "二维码获取失败"; null
        }
    }

    val t = ticket
    if (t != null) {
        LaunchedEffect(t.ticket) {
            while (true) {
                delay(2000)
                val st = try { PassportApi.queryQrStatus(ctx, t.ticket) }
                    catch (_: Exception) { break }
                when (st.state) {
                    PassportApi.QrState.SCANNED -> message = st.message
                    PassportApi.QrState.EXPIRED -> { message = "二维码已过期，请刷新二维码"; break }
                    PassportApi.QrState.ERROR -> { message = st.message; break }
                    PassportApi.QrState.CONFIRMED -> {
                        val c = st.credential
                        if (c != null && c.mid.isNotBlank()) {
                            busy = true
                            val r = try { PassportApi.finishLogin(ctx, c.stoken, c.mid, st.nickname) }
                                catch (e: Exception) { PassportApi.LoginResult.Success(c.mid, st.nickname, c.cookie) }
                            onSuccess(r)
                        }
                        break
                    }
                    else -> { }
                }
            }
        }
    }

    Column {
        Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                val bmp = remember(t?.url) { t?.url?.let { qrBitmap(it) } }
                if (bmp != null) {
                    Image(bitmap = bmp.asImageBitmap(), contentDescription = "登录二维码",
                        modifier = Modifier.size(210.dp))
                } else {
                    Text(message.ifBlank { "正在获取二维码…" }, fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("请使用米游社/原神/云原神/其他米哈游游戏产品扫码登录",
            fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        if (message.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(message, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
        Spacer(Modifier.height(12.dp))
        LoginSheetButton(if (busy) "登录中…" else "刷新二维码", enabled = !busy,
            onClick = { refreshKey++ })
    }
}

/** 导入 Cookies：Cookies 输入框、保存 */
@Composable
private fun CookiesLoginContent(onSuccess: (PassportApi.LoginResult.Success) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var cookies by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Column {
        TextField(value = cookies, onValueChange = { cookies = it }, label = "Cookies",
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        LoginSheetButton(if (busy) "保存中…" else "保存", enabled = !busy, onClick = {
            if (cookies.isBlank()) { Intents.toast(ctx, "请输入 Cookies"); return@LoginSheetButton }
            busy = true
            scope.launch {
                val r = try { PassportApi.loginByCookies(ctx, cookies.trim()) }
                    catch (e: Exception) { PassportApi.LoginResult.Failed(e.message ?: "保存失败") }
                busy = false
                when (r) {
                    is PassportApi.LoginResult.Success -> onSuccess(r)
                    is PassportApi.LoginResult.NeedCaptcha -> Intents.toast(ctx, r.message)
                    is PassportApi.LoginResult.Failed -> Intents.toast(ctx, r.message)
                }
            }
        })
    }
}
