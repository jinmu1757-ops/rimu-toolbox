package com.rimu.toolbox.net

import com.rimu.toolbox.data.ApiResult
import com.rimu.toolbox.data.Cache
import com.rimu.toolbox.data.Fallback
import com.rimu.toolbox.data.NewsItem
import com.rimu.toolbox.data.Prefs
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 米游社原神官方板块资讯。
 *
 * 0.2.2 修复「仍无法同步」：截图里三个端点全 404/403，是**路径过期**不是 UA 问题。
 * 现在官方资讯列表走 `/painter/wapi/getNewsList`（带 client_type=4），
 * 旧 `/post/wapi/getNewsList` 只作为兼容回退。
 *
 * 同时按用户「后期采用服务器形式更新数据」的规划，加入了**可配置远程 JSON 数据源**：
 * 米游社全部失败时自动改拉这个 JSON（默认指向本仓库 data/news.json，
 * 也可在「更多 → 数据源设置」里换成自己的服务器地址），
 * 之后只要服务器更新文件，App 无需发版就能换数据。
 *
 * 顺序：缓存(未过期) → 米游社 → 远程 JSON → 过期缓存 → 内置示例。
 */
object NewsApi {
    private const val KEY = "news_v2"
    private const val TTL = 30 * 60L

    /** 当前可用的官方资讯路径（painter 优先，旧 post 兼容） */
    private val ENDPOINTS = listOf(
        "https://bbs-api-static.miyoushe.com/painter/wapi/getNewsList",
        "https://bbs-api.miyoushe.com/painter/wapi/getNewsList",
        "https://bbs-api.miyoushe.com/post/wapi/getNewsList",
        "https://bbs-api-os.hoyolab.com/community/painter/wapi/getNewsList",
    )

    /** 默认远程 JSON（后期把你自己的服务器地址填进设置即可替换） */
    val DEFAULT_JSON_URLS = listOf(
        "https://cdn.jsdelivr.net/gh/jinmu1757-ops/rimu-toolbox@main/data/news.json",
        "https://raw.githubusercontent.com/jinmu1757-ops/rimu-toolbox/main/data/news.json",
    )

    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

    private val headers = mapOf(
        "User-Agent" to BROWSER_UA,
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
            parseCached()?.let {
                return ApiResult(it, ApiResult.CACHE, "30 分钟内的缓存，点「刷新」可强制重拉")
            }
        }

        val errors = ArrayList<String>()
        val collected = ArrayList<NewsItem>()
        var liveSource = ""

        // ① 米游社官方接口：三种 type 各自独立尝试，任一成功即可用
        for (type in listOf(3, 1, 2)) {   // 资讯 / 公告 / 活动
            for (base in ENDPOINTS) {
                try {
                    val items = fetch(base, type)
                    if (items.isNotEmpty()) {
                        collected.addAll(items)
                        break
                    }
                    errors.add("${host(base)} type=$type 空列表")
                } catch (e: Exception) {
                    errors.add("${host(base)} type=$type：${e.message}")
                }
            }
        }
        if (collected.isNotEmpty()) liveSource = "米游社官方板块"

        // ② 米游社全挂 → 远程 JSON 数据源（服务器形式）
        if (collected.isEmpty()) {
            val urls = if (Prefs.newsUrl.isBlank()) DEFAULT_JSON_URLS
            else listOf(Prefs.newsUrl.trim()) + DEFAULT_JSON_URLS
            for (u in urls.distinct()) {
                try {
                    val items = fetchRemote(u)
                    if (items.isNotEmpty()) {
                        collected.addAll(items)
                        liveSource = if (Prefs.newsUrl.isBlank()) "仓库数据快照" else "自定义数据源"
                        break
                    }
                    errors.add("${host(u)} 无条目")
                } catch (e: Exception) {
                    errors.add("${host(u)}：${e.message}")
                }
            }
        }

        val merged = collected.distinctBy { it.title }
            .sortedByDescending { it.date }
            .take(8)

        return if (merged.isNotEmpty()) {
            Cache.write(KEY, encode(merged))
            ApiResult(merged, ApiResult.LIVE, "$liveSource · ${merged.size} 条")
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

    private fun host(u: String) = u.substringAfter("://").substringBefore("/")

    private suspend fun fetch(base: String, type: Int): List<NewsItem> {
        val raw = Http.get(
            "$base?client_type=4&gids=2&type=$type&page_size=20&last_id=",
            headers,
        )
        val root = JSONObject(raw)
        val retcode = root.optInt("retcode", 0)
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
            val created = num(post.opt("created_at"))
            val date = when {
                created <= 0L -> firstNonBlank(post, "created_at_str", "publish_time") ?: ""
                created > 1_000_000_000_000L -> fmt(created)
                else -> fmt(created * 1000L)
            }
            out.add(
                NewsItem(
                    title = subject.trim(),
                    date = date,
                    postId = id,
                    image = cover(post),
                    category = when (type) { 1 -> "公告"; 2 -> "活动"; else -> "资讯" },
                ),
            )
        }
        return out
    }

    /** 远程 JSON：支持 {"items":[...]} 和直接 [...] 两种格式 */
    private suspend fun fetchRemote(url: String): List<NewsItem> {
        val raw = Http.get(url)
        val arr = if (raw.trimStart().startsWith("[")) {
            JSONArray(raw)
        } else {
            val root = JSONObject(raw)
            root.optJSONArray("items") ?: root.optJSONArray("list") ?: return emptyList()
        }
        val out = ArrayList<NewsItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title", o.optString("subject", "")).trim()
            if (title.isBlank()) continue
            out.add(
                NewsItem(
                    title = title,
                    date = o.optString("date", o.optString("publishedAt", "")),
                    postId = o.optString("postId", ""),
                    image = o.optString("image", ""),
                    category = o.optString("category", "资讯"),
                ),
            )
        }
        return out
    }

    /**
     * 封面图（0.2.3）：新版 cover 是 {"url":...} 对象，旧版是字符串；
     * image_list / images 可能是对象数组也可能是字符串数组；
     * 都没有时再从正文里抓第一张图，尽量让首页显示资讯自带封面。
     */
    private fun cover(post: JSONObject): String {
        val c = post.opt("cover")
        when (c) {
            is JSONObject -> {
                firstNonBlank(c, "url", "image", "src")?.takeIf { it.startsWith("http") }
                    ?.let { return it }
            }
            is String -> c.takeIf { it.startsWith("http") }?.let { return it }
        }
        firstNonBlank(post, "cover_url", "coverUrl")?.takeIf { it.startsWith("http") }
            ?.let { return it }
        firstImage(post.optJSONArray("image_list"))?.let { return it }
        firstImage(post.optJSONArray("images"))?.let { return it }
        firstImage(post.optJSONArray("imageList"))?.let { return it }
        return firstImageInText(post.optString("content", ""))
    }

    /** 数组元素可能是 {"url":...} 或直接是 URL 字符串 */
    private fun firstImage(arr: JSONArray?): String? {
        if (arr == null) return null
        for (i in 0 until arr.length()) {
            when (val v = arr.opt(i)) {
                is JSONObject -> firstNonBlank(v, "url", "src", "image")
                    ?.takeIf { it.startsWith("http") }?.let { return it }
                is String -> v.takeIf { it.startsWith("http") }?.let { return it }
            }
        }
        return null
    }

    private val IMG_RE = Regex(
        "https?://[^\\s\"'<>\\]),;]+\\.(?:jpg|jpeg|png|webp|gif)(?:\\?[^\\s\"'<>\\]),;]*)?",
        RegexOption.IGNORE_CASE,
    )

    private fun firstImageInText(text: String): String =
        IMG_RE.find(text)?.value.orEmpty()

    private fun num(v: Any?): Long = when (v) {
        is Number -> v.toLong()
        is String -> v.trim().toLongOrNull() ?: 0L
        else -> 0L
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
