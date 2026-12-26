package com.rimu.toolbox.data

import android.content.Context
import org.json.JSONObject

/**
 * 极简磁盘缓存：把接口原始 JSON 连同时间戳存盘。
 *
 * 0.2.43 按内容分目录（见 AppStorage.cacheFile）：
 *  - enka_*  → 外部 files/characters/（角色数据）
 *  - news_v2 → 外部 cache/information/（资讯内容）
 *  - gh_latest_v1 / gh_releases_v1 → 外部 cache/update/（GitHub releases 与更新日志）
 *  - sign_*    → 外部 cache/sign/（米游社签到状态）
 *  - 其它未知 key → 仍用 shared_prefs/rimu_net_cache.xml 兜底，路径不变
 *
 * 策略（用户选定的「缓存 + 内置兜底」）：
 *  - 未过期 → 直接用，不再发请求（顺便遵守 Enka 限流）
 *  - 请求失败 → 即使过期也把旧数据拿出来用，标记「缓存」
 *  - 连旧数据都没有 → 调用方回退到内置示例，标记「离线」
 */
object Cache {
    private const val FILE = "rimu_net_cache"
    private lateinit var sp: android.content.SharedPreferences

    fun init(ctx: Context) {
        sp = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    }

    private fun wrap(json: String): String = JSONObject()
        .put("ts", System.currentTimeMillis())
        .put("json", json)
        .toString()

    /** 返回 (原始 JSON, 保存时间戳 ms)，没有则 null */
    fun read(key: String): Pair<String, Long>? {
        val f = AppStorage.cacheFile(key)
        if (f != null) {
            return try {
                if (!f.exists()) return null
                val o = JSONObject(f.readText())
                o.optString("json") to o.optLong("ts", 0L)
            } catch (_: Throwable) { null }
        }
        if (!::sp.isInitialized) return null
        val raw = sp.getString(key, null) ?: return null
        return try {
            val o = JSONObject(raw)
            o.optString("json") to o.optLong("ts", 0L)
        } catch (_: Throwable) {
            null
        }
    }

    fun write(key: String, json: String) {
        val f = AppStorage.cacheFile(key)
        if (f != null) {
            try {
                f.parentFile?.mkdirs()
                f.writeText(wrap(json))
            } catch (_: Throwable) { }
            return
        }
        if (!::sp.isInitialized) return
        sp.edit().putString(key, wrap(json)).apply()
    }

    /** 缓存是否仍在 TTL 内（秒） */
    fun fresh(key: String, ttlSeconds: Long): Boolean {
        val (_, ts) = read(key) ?: return false
        return System.currentTimeMillis() - ts < ttlSeconds * 1000L
    }

    fun clear(key: String) {
        val f = AppStorage.cacheFile(key)
        if (f != null) {
            try { f.delete() } catch (_: Throwable) { }
            return
        }
        if (::sp.isInitialized) sp.edit().remove(key).apply()
    }

    fun clearAll() {
        // 只清「网络缓存」，不动 images / logs / 角色数据文件以外的目录
        listOf(
            AppStorage.charactersDir, AppStorage.informationDir, AppStorage.updateDir,
            AppStorage.realtimeDir, AppStorage.signDir,
        ).forEach { dir ->
            try {
                dir.listFiles()?.forEach { f ->
                    if (f.isFile && (
                            f.name.startsWith("enka_") ||
                            f.name == "news_v2.json" ||
                            f.name.startsWith("gh_") ||
                            f.name.startsWith("realtime_") ||
                            f.name.startsWith("sign_")
                        )) {
                        f.delete()
                    }
                }
            } catch (_: Throwable) { }
        }
        if (::sp.isInitialized) sp.edit().clear().apply()
    }
}
