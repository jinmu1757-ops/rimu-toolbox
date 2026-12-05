package com.rimu.toolbox.net

import com.rimu.toolbox.data.NewsItem
import com.rimu.toolbox.data.SampleData
import com.rimu.toolbox.data.SignAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * 数据层占位：UI 已经全部就位，这里按 v0.2 逐个接真实接口。
 * - 资讯：米游社原神官方板块没有公开稳定接口，且带签名 / 风控，先用静态数据。
 * - 签到：需要 Cookie + DS 签名 + 设备风控，本版不发起请求，避免账号风险。
 * - Enka：公开面板查询，无需登录，可直接使用。
 */
object Api {

    suspend fun news(): List<NewsItem> = withContext(Dispatchers.IO) {
        // TODO v0.2：换成米游社官方板块数据源（建议走自己的后端做缓存与代理）
        SampleData.news
    }

    suspend fun signInfo(account: SignAccount?): String = withContext(Dispatchers.IO) {
        if (account == null || account.cookie.isBlank()) "未配置米哈游通行证 Cookie"
        else "已选择账号：${account.name}\n签到数据接口待接入（v0.2）"
    }

    suspend fun doSign(account: SignAccount?): String = withContext(Dispatchers.IO) {
        if (account == null || account.cookie.isBlank()) "请先在「更多 → 账户设置」里添加 Cookie"
        else "一键签到未启用：需要 DS 签名与风控校验，v0.2 接入"
    }

    /** Enka.Network 公开面板，输入 UID 即可，不需要登录 */
    suspend fun enka(uid: String): String = withContext(Dispatchers.IO) {
        if (!Regex("^\\d{9}$").matches(uid)) return@withContext "请输入 9 位 UID"
        val urls = listOf(
            "https://enka.network/api/gi/uid/$uid",
            "https://enka.network/api/uid/$uid",
        )
        for (u in urls) {
            try {
                val conn = (URL(u).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("User-Agent", "RimuToolbox/0.1 (personal, non-commercial)")
                    requestMethod = "GET"
                }
                val code = conn.responseCode
                if (code == 200) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    conn.disconnect()
                    return@withContext "Enka 返回成功（${body.length} 字节）\n" +
                            "角色名反查与展示将在 v0.2 接 TextMap。\n原始数据已可在本方法内解析。"
                }
                conn.disconnect()
            } catch (e: Exception) {
                // 继续尝试下一个地址
            }
        }
        "查询失败：检查网络 / UID / 对方是否开启角色展示"
    }
}
