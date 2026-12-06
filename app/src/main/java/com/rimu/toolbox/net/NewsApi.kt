package com.rimu.toolbox.net

import com.rimu.toolbox.data.ApiResult
import com.rimu.toolbox.data.Cache
import com.rimu.toolbox.data.Fallback
import com.rimu.toolbox.data.NewsItem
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
 * 该接口不保证长期稳定、也可能被网络环境拦截，所以全程走
 * 「实时 → 过期缓存 → 内置示例」三级兜底。
 */
object NewsApi {
    private const val KEY = "news_v1"
    private const val TTL = 30 * 60L // 30 分钟
    private const val BASE = "https://bbs-api.miyoushe.com/post/wapi/getNewsList"

    suspend fun load(force: Boolean = false): ApiResult<List<NewsItem>> {
        if (!force && Cache.fresh(KEY, TTL)) {
            parseCached()?.let { return ApiResult(it, ApiResult.CACHE, "使用 30 分钟内的缓存") }
        }
        return try {
            val headers = mapOf(
                "Referer" to "https://www.miyoushe.com/ys/",
                "x-rpc-app_version" to "2.70.1",
                "x-rpc-client_type" to "4",
            )
            // 公告 + 资讯合并，按时间倒序
            val announce = fetch(1, headers)
            val news = fetch(3, headers)
            val merged = (announce + news)
                .distinctBy { it.postId }
                .sortedByDescending { it.date }
                .take(8)
            if (merged.isEmpty()) throw IllegalStateException("接口返回空列表")
            // 缓存原始合并结果里的 JSON（这里直接存一个自己拼的 array，便于解析函数复用）
            Cache.write(KEY, encode(merged))
            ApiResult(merged, ApiResult.LIVE, "米游社官方板块 · ${merged.size} 条")
        } catch (e: Exception) {
            val cached = parseCached()
            if (cached != null) {
                ApiResult(cached, ApiResult.CACHE, "请求失败：${e.message}\n已展示上次缓存")
            } else {
                ApiResult(Fallback.news, ApiResult.FALLBACK, "请求失败：${e.message}\n已展示内置示例")
            }
        }
    }

    private suspend fun fetch(type: Int, headers: Map<String, String>): List<NewsItem> {
        val raw = Http.get("$BASE?gids=2&type=$type&page_size=20", headers)
        val root = JSONObject(raw)
        if (root.optInt("retcode", -1) != 0) {
            throw IllegalStateException("retcode=${root.optInt("retcode")} ${root.optString("message")}")
        }
        val list = root.optJSONObject("data")?.optJSONArray("list")
            ?: throw IllegalStateException("缺少 data.list")
        val out = ArrayList<NewsItem>()
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val post = item.optJSONObject("post") ?: item
            val id = post.optString("post_id").ifBlank { continue }
            val subject = post.optString("subject").ifBlank { continue }
            val created = post.optLong("created_at", 0L)
            val date = if (created > 0L) {
                SimpleDateFormat("yyyy/MM/dd", Locale.CHINA).format(Date(created * 1000L))
            } else {
                post.optString("created_at_str", "")
            }
            // 封面字段在不同版本里叫法不一，逐个尝试
            var image = post.optString("cover", "")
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
                    category = if (type == 1) "公告" else "资讯",
                ),
            )
        }
        return out
    }

    private fun parseCached(): List<NewsItem>? {
        val (json, _) = Cache.read(KEY) ?: return null
        return try {
            val arr = org.json.JSONArray(json)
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

    private fun encode(items: List<NewsItem>): String = org.json.JSONArray().apply {
        items.forEach {
            put(
                JSONObject()
                    .put("title", it.title).put("date", it.date).put("postId", it.postId)
                    .put("image", it.image).put("category", it.category),
            )
        }
    }.toString()
}
