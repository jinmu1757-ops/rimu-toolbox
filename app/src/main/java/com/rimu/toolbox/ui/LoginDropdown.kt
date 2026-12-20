package com.rimu.toolbox.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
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
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowBottomSheet

/**
 * 登录下拉栏底层组件。
 *
 * 形态对照 InstallerX Revived「智能授权」下拉栏（LabPage 里
 * ModalBottomSheet + 居中标题 + 内容列），本工程用 Miuix 官方
 * WindowBottomSheet 复刻同款底部滑起下拉栏。
 *
 * 与上游默认行为不同的两点（按需求）：
 *  - allowDismiss = false + onDismissRequest = null：点击屏幕空白处**不会**关闭，
 *    避免误触丢失输入内容；
 *  - 关闭只允许两种明确动作：设备返回键（BackHandler）与向下拖动下拉栏
 *    （内容根上的垂直拖拽手势，累计超过 160px 关闭）。
 */
@Composable
fun LoginDropdownSheet(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    var show by remember { mutableStateOf(true) }
    fun close() { show = false }

    WindowBottomSheet(
        show = show,
        title = title,
        allowDismiss = false,
        onDismissRequest = null,
        onDismissFinished = onDismiss,
    ) {
        // 后注册优先消费系统返回键；库的 NavigationBackHandler 在 allowDismiss=false 时只回弹
        BackHandler(enabled = true) { close() }

        var dragAccum by remember { mutableStateOf(0f) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = { dragAccum = 0f },
                        onDragCancel = { dragAccum = 0f },
                    ) { _, dragAmount ->
                        if (dragAmount > 0f) {
                            dragAccum += dragAmount
                            if (dragAccum > 160f) {
                                dragAccum = 0f
                                close()
                            }
                        }
                    }
                },
        ) {
            content()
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
 * 的选项组件完全同款 —— 14dp 圆角 clip + primary 7% 底色 + clickable +
 * 左侧文本列 + 右侧 ›。
 */
@Composable
fun LoginOptionRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.07f))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 15.sp, color = MiuixTheme.colorScheme.onSurface)
        }
        Text("›", fontSize = 20.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
    Spacer(Modifier.height(8.dp))
}

/** 登录方式下拉栏：4 个选项 + 「取消登录」按钮 */
@Composable
fun LoginMethodSheet(
    onDismiss: () -> Unit,
    onPick: (LoginStage) -> Unit,
) {
    LoginDropdownSheet(title = "登录方式", onDismiss = onDismiss) {
        LoginOptionRow("账号密码登录") { onPick(LoginStage.PASSWORD) }
        LoginOptionRow("验证码登录") { onPick(LoginStage.SMS) }
        LoginOptionRow("二维码登录") { onPick(LoginStage.QR) }
        LoginOptionRow("导入Cookies") { onPick(LoginStage.COOKIES) }
        Spacer(Modifier.height(4.dp))
        LoginSheetButton("取消登录", onClick = { /* 由 BackHandler / 下拉手势之外，这里显式关闭 */ onDismiss() })
    }
}

enum class LoginStage { PASSWORD, SMS, QR, COOKIES }

/** 账号密码登录下拉栏：手机号/邮箱、密码、登录 */
@Composable
fun PasswordLoginSheet(
    onDismiss: () -> Unit,
    onSuccess: (PassportApi.LoginResult.Success) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var account by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    LoginDropdownSheet(title = "账号密码登录", onDismiss = onDismiss) {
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

/** 验证码登录下拉栏：手机号、验证码（内嵌「获取验证码」）、登录 */
@Composable
fun SmsLoginSheet(
    onDismiss: () -> Unit,
    onSuccess: (PassportApi.LoginResult.Success) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var mobile by remember { mutableStateOf("") }
    var captcha by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }

    LoginDropdownSheet(title = "验证码登录", onDismiss = onDismiss) {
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

/** 二维码登录下拉栏：二维码图片、描述、刷新二维码 */
@Composable
fun QrLoginSheet(
    onDismiss: () -> Unit,
    onSuccess: (PassportApi.LoginResult.Success) -> Unit,
) {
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
                        if (c != null && c.aid.isNotBlank()) {
                            busy = true
                            val r = try { PassportApi.finishLogin(ctx, c.stoken, c.aid, st.nickname) }
                                catch (e: Exception) { PassportApi.LoginResult.Success(c.aid, st.nickname, c.cookie) }
                            onSuccess(r)
                        }
                        break
                    }
                    else -> { }
                }
            }
        }
    }

    LoginDropdownSheet(title = "二维码登录", onDismiss = onDismiss) {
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

/** 导入 Cookies 下拉栏：Cookies 输入框、保存 */
@Composable
fun CookiesLoginSheet(
    onDismiss: () -> Unit,
    onSuccess: (PassportApi.LoginResult.Success) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var cookies by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    LoginDropdownSheet(title = "导入Cookies", onDismiss = onDismiss) {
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
