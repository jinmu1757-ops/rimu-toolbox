package com.rimu.toolbox.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.data.SignAccount
import com.rimu.toolbox.util.Intents
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 0.2.5：保留原有 account.mihoyo.com 入口，并新增国内米游社通行证入口。
 * 两个 URL 都由 LoginChannel 按渠道给出；抓 Cookie 时国内 / 国际两组域都扫。
 */

/** 登录成功后需要抓的键；v2 是现行版本，旧键做兼容 */
private val COOKIE_KEYS = listOf(
    "ltoken_v2", "ltuid_v2", "cookie_token_v2", "account_mid_v2", "ltmid_v2",
    "ltoken", "ltuid", "cookie_token", "account_id", "login_ticket", "stoken", "stuid", "mid",
)

/**
 * 国内 + 国际两组域的并集：不管用户选哪个渠道，都把可能落 Cookie 的域扫一遍，
 * 避免国内登录页把 Cookie 写在 miyoushe 域、国际页写在 hoyolab 域而漏抓。
 */
private val COOKIE_URLS = listOf(
    // 国服 / 米游社域
    "https://account.mihoyo.com/",
    "https://user.mihoyo.com/",
    "https://user.miyoushe.com/",
    "https://www.miyoushe.com/ys/",
    "https://bbs-api.miyoushe.com/",
    "https://webapi.account.mihoyo.com/",
    "https://api-takumi.mihoyo.com/",
    "https://api-takumi-record.mihoyo.com/",
    // 国际服 / HoYoLAB 域
    "https://account.hoyolab.com/",
    "https://www.hoyolab.com/",
    "https://api-account-os.hoyolab.com/",
    "https://bbs-api-os.hoyolab.com/",
)

/**
 * App 内米哈游通行证登录页。
 *
 * 只做一件事：用户登录成功后，从 WebView 的 CookieManager 读出会话串并**存到本机**。
 * 0.2 不会拿它去请求任何接口（签到 / 树脂留到 0.3），也不上传到任何服务器。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(
    channel: String = LoginChannel.GLOBAL,
    onSaved: () -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val sub = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val title = MiuixTheme.colorScheme.onSurface
    val loginUrl = remember(channel) { LoginChannel.url(channel) }
    var status by remember { mutableStateOf("请在下方页面完成登录…") }
    var cookie by remember { mutableStateOf("") }

    val cm = remember {
        CookieManager.getInstance().apply { setAcceptCookie(true) }
    }

    fun detect(): String {
        val merged = LinkedHashMap<String, String>()
        COOKIE_URLS.forEach { u ->
            try {
                val raw = cm.getCookie(u) ?: return@forEach
                raw.split(";").forEach { pair ->
                    val idx = pair.indexOf('=')
                    if (idx > 0) {
                        val k = pair.substring(0, idx).trim()
                        val v = pair.substring(idx + 1).trim()
                        if (k in COOKIE_KEYS && v.isNotBlank()) merged[k] = v
                    }
                }
            } catch (e: Exception) {
                // 单个域读不到不影响其它域
            }
        }
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    fun save(c: String) {
        if (c.isBlank()) {
            Intents.toast(ctx, "还没检测到登录信息，请先完成登录")
            return
        }
        val accounts = Prefs.accounts.toMutableList()
        val name = "米哈游通行证 ${accounts.size + 1}"
        accounts.add(SignAccount(name, c))
        Prefs.accounts = accounts
        Prefs.activeAccount = accounts.lastIndex
        try { cm.flush() } catch (e: Exception) { }
        Intents.toast(ctx, "已保存到本机，仅本 App 可读")
        onSaved()
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            insideMargin = PaddingValues(14.dp),
        ) {
            Text("App 内登录", style = MiuixTheme.textStyles.title3, color = title)
            Spacer(Modifier.height(8.dp))
            Text(
                "当前渠道：${LoginChannel.label(channel)}\n" +
                        "登录后只在本机保存通行证 Cookie，不会上传。\n" +
                        "0.2 版本不会用它发起签到或任何账号请求；签到与树脂同步留到 0.3。\n" +
                        "Cookie 等同账号凭证，请勿截图或外发。",
                fontSize = 13.sp, color = sub,
            )
            Spacer(Modifier.height(10.dp))
            Text(status, fontSize = 13.sp, color = sub)
        }

        Spacer(Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth().weight(1f),
            insideMargin = PaddingValues(0.dp),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { c ->
                    WebView(c).apply {
                        cm.setAcceptThirdPartyCookies(this, true)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        settings.userAgentString =
                            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 " +
                                    "(KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                val c = detect()
                                if (c.isNotBlank()) {
                                    cookie = c
                                    status = "已检测到登录信息，点下方按钮保存"
                                }
                            }
                        }
                        loadUrl(loginUrl)
                    }
                },
            )
        }

        Spacer(Modifier.height(8.dp))
        // 0.2.6：两个按钮原来撑满整行、下方留白也偏大，和小尺寸页面不协调。
        // 改成靠右的紧凑并排按钮，并给手势条留安全区。
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            TextButton(
                text = "重新检测",
                minHeight = 36.dp,
                onClick = {
                    val c = detect()
                    cookie = c
                    status = if (c.isBlank()) "暂未检测到登录信息" else "已检测到登录信息"
                },
            )
            Spacer(Modifier.width(8.dp))
            TextButton(
                text = "保存并返回",
                minHeight = 36.dp,
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = { save(cookie.ifBlank { detect() }) },
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}
