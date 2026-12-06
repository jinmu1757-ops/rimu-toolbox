package com.rimu.toolbox.net

import com.rimu.toolbox.data.ApiResult
import com.rimu.toolbox.data.Cache
import com.rimu.toolbox.data.Fallback
import com.rimu.toolbox.data.NewsItem
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 米游社原神官方板块资讯。
 *
 * GET https://bbs-api.miyoushe.com/post/wapi/getNewsList
 *   gids=2（原神），type=1 公告 / 2 活动 / 3 资讯，page_size=1~50
 * 返回 data.list[].post：post_id / subject / created_at / cover 等。
 *
 * 0.2.1 修复「无法更新」：
 *  - 米游社 WAF 会拦非浏览器 UA，改用真实移动端 UA + 完整 x-rpc / Referer / Origin 头。
 *  - 三种 type 独立尝试，任一成功即可用；旧版只要 type=1 失败就整体失败。
 *  - 多个候选域名依次回退（主站 → 静态站 → HoYoLAB 国际）。
 *  - 失败时把具体 HTTP / retcode 原因透出到 UI，不再悄悄退回缓存让人以为"没更新"。
 */
object NewsApi {
    private const val KEY = "news_v1"
    private const val TTL = 30 * 60L

    private val ENDPOINTS = listOf(
        "https://bbs-api.miyoushe.com/post/wapi/getNewsList",
        "https://bbs-api-static.miyoushe.com/post/wapi/getNewsList",
        "https://bbs-api-os.hoyolab.com/community/post/wapi/getNewsList",
    )

    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

    private val headers = mapOf(
        "User-Agent" to BROWSER_UA,   // 覆盖 Http 默认 UA，避开 WAF
        "Accept" to "application/json, text/plain, */*",
        "Referer" to "https://www.miyoushe.com/ys/",
        "Origin" to "https://www.miyoushe.com",
        "x-rpc-app_version" to "2.70.1",
        "x-rpc-client_type" to "4",
        "x-rpc-device_name" to "Android",
        "x-rpc-channel" to "miyousheluodi",
    )

    suspend fun load(force: Boolean = false): ApiResult<List<NewsItem>> {
        if (!force && Cache.fresh(KEY, TTL)) {
            parseCached()?.let { return ApiResult(it, ApiResult.CACHE, "30 分钟内的缓存，点「刷新」可强制重拉") }
        }

        val collected = ArrayList<NewsItem>()
        val errors = ArrayList<String>()
        var okTypes = 0

        for (type in listOf(3, 1, 2)) {   // 资讯 / 公告 / 活动
            var hit = false
            for (base in ENDPOINTS) {
                try {
                    val items = fetch(base, type)
                    if (items.isNotEmpty()) {
                        collected.addAll(items)
                        hit = true
                        okTypes++
                        break
                    } else {
                        errors.add("$base type=$type 返回空")
                    }
                } catch (e: Exception) {
                    val host = base.substringAfter("://").substringBefore("/")
                    errors.add("$host type=$type：${e.message}")
                }
            }
            if (!hit && okTypes > 0) {
                // 已有其它类型成功，这个类型失败只记录、不影响整体
            }
        }

        val merged = collected.distinctBy { it.postId }
            .sortedByDescending { it.date }
            .take(8)

        return if (merged.isNotEmpty()) {
            Cache.write(KEY, encode(merged))
            val note = if (okTypes >= 3) "" else "（部分板块未取到：${errors.take(2).joinToString("；")}）"
            ApiResult(merged, ApiResult.LIVE, "米游社官方板块 · ${merged.size} 条$note")
        } else {
            val reason = errors.take(3).joinToString("；").ifBlank { "全部接口无响应" }
            val cached = parseCached()
            if (cached != null) {
                ApiResult(cached, ApiResult.CACHE, "更新失败：$reason\n已展示上次缓存")
            } else {
                ApiResult(Fallback.news, ApiResult.FALLBACK, "更新失败：$reason\n已展示内置示例")
            }
        }
    }

    private suspend fun fetch(base: String, type: Int): List<NewsItem> {
        val raw = Http.get("$base?gids=2&type=$type&page_size=20", headers)
        val root = JSONObject(raw)
        val retcode = root.optInt("retcode", 0)
        // retcode 非 0 时仍尝试解析 list，某些版本会带数据
        val list = root.optJSONObject("data")?.optJSONArray("list")
        if (list == null && retcode != 0) {
            throw IllegalStateException("retcode=$retcode ${root.optString("message")}")
        }
        if (list == null) throw IllegalStateException("缺少 data.list")

        val out = ArrayList<NewsItem>()
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val post = item.optJSONObject("post") ?: item
            val id = firstNonBlank(post, "post_id", "id") ?: continue
            val subject = firstNonBlank(post, "subject", "title") ?: continue

            val createdRaw = post.opt("created_at")
            val created = when (createdRaw) {
                is Number -> createdRaw.toLong()
                else -> createdRaw?.toString()?.toLongOrNull() ?: 0L
            }
            val date = when {
                created <= 0L -> firstNonBlank(post, "created_at_str", "publish_time") ?: ""
                created > 1_000_000_000_000L -> fmt(created)            // 毫秒
                else -> fmt(created * 1000L)                              // 秒
            }

            var image = firstNonBlank(post, "cover", "cover_url") ?: ""
            if (image.isBlank()) {
                image = post.optJSONArray("image_list")
                    ?.optJSONObject(0)?.optString("url", "").orEmpty()
            }
            if (image.isBlank()) {
                image = post.optJSONObject("images")?.optString("url", "").orEmpty()
            }

            out.add(
                NewsItem(
                    title = subject.trim(),
                    date = date,
                    postId = id,
                    image = image,
                    category = when (type) { 1 -> "公告"; 2 -> "活动"; else -> "资讯" },
                ),
            )
        }
        return out
    }

    private fun fmt(ms: Long) =
        SimpleDateFormat("yyyy/MM/dd", Locale.CHINA).format(Date(ms))

    private fun firstNonBlank(o: JSONObject, vararg keys: String): String? {
        keys.forEach { k ->
            val v = o.optString(k, "").trim()
            if (v.isNotBlank() && v != "null") return v
        }
        return null
    }

    private fun parseCached(): List<NewsItem>? {
        val (json, _) = Cache.read(KEY) ?: return null
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull {
                val o = arr.optJSONObject(it) ?: return@mapNotNull null
                NewsItem(
                    o.optString("title"), o.optString("date"), o.optString("postId"),
                    o.optString("image"), o.optString("category", "资讯"),
                )
            }.ifEmpty { null }
        } catch (e: Exception) {
            null
        }
    }

    private fun encode(items: List<NewsItem>): String = JSONArray().apply {
        items.forEach {
            put(
                JSONObject()
                    .put("title", it.title).put("date", it.date).put("postId", it.postId)
                    .put("image", it.image).put("category", it.category),
            )
        }
    }.toString()
}
