package com.rimu.toolbox.net

import com.rimu.toolbox.data.ApiResult
import com.rimu.toolbox.data.Cache
import com.rimu.toolbox.data.Fallback
import com.rimu.toolbox.data.ReleaseInfo
import org.json.JSONArray
import org.json.JSONObject

/**
 * 本仓库 GitHub Releases：检查更新 + 更新日志。
 * 公开仓库无需 token，未认证 60 次/小时；缓存 1 小时足够。
 */
object GithubApi {
    private const val OWNER = "jinmu1757-ops"
    private const val REPO = "rimu-toolbox"
    private const val BASE = "https://api.github.com/repos/$OWNER/$REPO"
    private const val KEY_LATEST = "gh_latest_v1"
    private const val KEY_LIST = "gh_releases_v1"
    private const val TTL = 60 * 60L

    const val LOCAL_VERSION = "0.2.24"

    private val headers = mapOf(
        "Accept" to "application/vnd.github+json",
        "X-GitHub-Api-Version" to "2026-03-10",
    )

    suspend fun latest(force: Boolean = false): ApiResult<ReleaseInfo?> {
        if (!force && Cache.fresh(KEY_LATEST, TTL)) {
            parseOne(Cache.read(KEY_LATEST)?.first.orEmpty())?.let {
                return ApiResult(it, ApiResult.CACHE, "1 小时内的缓存")
            }
        }
        return try {
            val raw = Http.get("$BASE/releases/latest", headers)
            val r = parseOne(raw) ?: throw IllegalStateException("解析失败")
            Cache.write(KEY_LATEST, raw)
            ApiResult(r, ApiResult.LIVE, "GitHub Releases")
        } catch (e: Exception) {
            // 404 = 还没发过 Release，不算故障
            val cached = parseOne(Cache.read(KEY_LATEST)?.first.orEmpty())
            if (cached != null) {
                ApiResult(cached, ApiResult.CACHE, "请求失败：${e.message}")
            } else {
                ApiResult(
                    Fallback.releases.firstOrNull(), ApiResult.FALLBACK,
                    "暂无 Release 或请求失败：${e.message}",
                )
            }
        }
    }

    suspend fun changelog(force: Boolean = false): ApiResult<List<ReleaseInfo>> {
        if (!force && Cache.fresh(KEY_LIST, TTL)) {
            parseList(Cache.read(KEY_LIST)?.first.orEmpty())?.let {
                return ApiResult(it, ApiResult.CACHE, "1 小时内的缓存")
            }
        }
        return try {
            val raw = Http.get("$BASE/releases?per_page=10", headers)
            val list = parseList(raw) ?: throw IllegalStateException("解析失败")
            Cache.write(KEY_LIST, raw)
            ApiResult(list, ApiResult.LIVE, "共 ${list.size} 个版本")
        } catch (e: Exception) {
            val cached = parseList(Cache.read(KEY_LIST)?.first.orEmpty())
            if (cached != null) {
                ApiResult(cached, ApiResult.CACHE, "请求失败：${e.message}")
            } else {
                ApiResult(Fallback.releases, ApiResult.FALLBACK, "请求失败：${e.message}\n已展示内置日志")
            }
        }
    }

    /** 语义化版本比较：remote > local 返回 true */
    fun isNewer(remoteTag: String, local: String = LOCAL_VERSION): Boolean {
        fun nums(s: String) = Regex("""\d+""").findAll(s)
            .map { it.value.toIntOrNull() ?: 0 }.toList()
        val a = nums(remoteTag)
        val b = nums(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x > y) return true
            if (x < y) return false
        }
        return false
    }

    private fun parseOne(raw: String): ReleaseInfo? {
        if (raw.isBlank()) return null
        return try {
            fromJson(JSONObject(raw))
        } catch (e: Exception) {
            null
        }
    }

    private fun parseList(raw: String): List<ReleaseInfo>? {
        if (raw.isBlank()) return null
        return try {
            val arr = JSONArray(raw)
            val out = (0 until arr.length()).mapNotNull {
                arr.optJSONObject(it)?.let { o -> fromJson(o) }
            }
            // 过滤草稿与预发布
            out.filter { !it.tag.contains("draft", true) }.ifEmpty { null }
        } catch (e: Exception) {
            null
        }
    }

    private fun fromJson(o: JSONObject): ReleaseInfo {
        val tag = o.optString("tag_name", "")
        val assets = o.optJSONArray("assets") ?: JSONArray()
        var apk = ""
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val u = a.optString("browser_download_url", "")
            if (u.endsWith(".apk", true)) { apk = u; break }
        }
        return ReleaseInfo(
            tag = tag,
            name = o.optString("name", tag).ifBlank { tag },
            body = o.optString("body", "（该版本没有填写说明）"),
            publishedAt = o.optString("published_at", o.optString("created_at", "")).take(10),
            htmlUrl = o.optString("html_url", "https://github.com/$OWNER/$REPO/releases"),
            apkUrl = apk,
        )
    }
}
