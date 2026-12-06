package com.rimu.toolbox.data

import android.content.Context
import org.json.JSONObject

/**
 * 极简磁盘缓存：把接口原始 JSON 连同时间戳存进 SharedPreferences。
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

    /** 返回 (原始 JSON, 保存时间戳 ms)，没有则 null */
    fun read(key: String): Pair<String, Long>? {
        if (!::sp.isInitialized) return null
        val raw = sp.getString(key, null) ?: return null
        return try {
            val o = JSONObject(raw)
            o.optString("json") to o.optLong("ts", 0L)
        } catch (e: Exception) {
            null
        }
    }

    fun write(key: String, json: String) {
        if (!::sp.isInitialized) return
        sp.edit().putString(
            key,
            JSONObject()
                .put("ts", System.currentTimeMillis())
                .put("json", json)
                .toString(),
        ).apply()
    }

    /** 缓存是否仍在 TTL 内（秒） */
    fun fresh(key: String, ttlSeconds: Long): Boolean {
        val (_, ts) = read(key) ?: return false
        return System.currentTimeMillis() - ts < ttlSeconds * 1000L
    }

    fun clear(key: String) {
        if (::sp.isInitialized) sp.edit().remove(key).apply()
    }

    fun clearAll() {
        if (::sp.isInitialized) sp.edit().clear().apply()
    }
}
