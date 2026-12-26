package com.rimu.toolbox.net

import android.content.Context
import android.os.Build
import com.rimu.toolbox.data.ApiResult
import com.rimu.toolbox.data.Cache
import com.rimu.toolbox.data.SignAccount
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 0.3 实时状态数据层：原粹树脂与探索派遣。
 *
 * 接口与签名口径：
 *  - 绑定角色：GET api-takumi.miyoushe.com/binding/api/getUserGameRolesByStoken
 *    Cookie = stoken + mid，DS 用 HoYoGet-Next net/Ds.kt 的 sign(2)
 *    （md5("salt=b7c29e6ed1f40ee65b10f1285f081232&t=<t>&r=<r>")，返回 t,r,hex）
 *  - 实时便笺主路径（GsCore get_widget_resin_data 同款）：
 *    GET api-takumi-record.mihoyo.com/game_record/genshin/aapi/widget/v2?game_id=2
 *    Cookie = stoken + mid，DS 用 get_web_ds_token(True)（LK2 盐，不带 b/q），
 *    基础头对齐 GsCore _HEADER（2.102.1 / client_type 5 / X-Requested-With / WebView UA）
 *    + x-rpc-channel: miyousheluodi。此路径无 /app/、不要求设备指纹。
 *  - 回退路径：GET .../game_record/app/genshin/api/dailyNote
 *    ?role_id=<uid>&server=<region>，DS2 用 RECORD_SALT 做 md5(salt & t & r & b & q)，
 *    命中 _DEAD_CODE（5003/1034/10041/10035）时补 _CHALLENGE_META["gs"] 头、
 *    重算 DS 重试一次（x-rpc-challenge 需人工过码，本 App 不提供）
 *
 * 0.3.0 修复：game_record 专用域名是 api-takumi-record.mihoyo.com，写成
 * api-takumi.mihoyo.com 会被网关拒成 HTTP 503。两个 GET 都带备用域，遇 5xx
 * 换域重试一次；失败后 30 秒冷却，避免 503 期间反复 hammer 官方接口。
 *
 * 只在本机用已保存的 Cookie 调官方接口，不经过任何第三方服务；
 * 账号风控（1034 / 10001 / -10001）原样透出 retcode 与 message，不伪造数据。
 */
object MihoyoBbsApi {

    private const val ROLE_SALT = "b7c29e6ed1f40ee65b10f1285f081232"
    /** 与 GsCore tools.py 的 2.102.1 盐表一致：25 = K2/LK2 体系 */
    private const val RECORD_SALT = "xV8v4Qu54lUKrEYFZkJhB8cuOh9Asafs"
    private const val WEB_SALT = "yBh10ikxtLPoIhgwgPZSv5dmfaOTSJ6a"   // LK2, web=True
    private const val APP_SALT = "lX8m5VO5at5JG7hR8hzqFwzyL5aB1tYo"   // K2, web=False
    /** GsCore 盐表 "22" / AutoMihoyoBBS mihoyobbs_salt_x6：社区签到专用盐 */
    private const val BBS_SIGN_SALT = "t0qEgfub6cvueAPgR5m9aQWWVciEer7v"
    internal const val MYS_VERSION = "2.102.1"
    private const val RECORD_APP_VERSION = MYS_VERSION
    private const val DS_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    private const val WEB_DS_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789"
    /** GsCore _HEADER 同款 WebView UA */
    internal const val WEB_UA =
        "Mozilla/5.0 (Linux; Android 13; PHK110 Build/SKQ1.221119.001; wv) " +
                "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 " +
                "Chrome/126.0.6478.133 Mobile Safari/537.36 miHoYoBBS/$MYS_VERSION"
    /** GsCore _CHALLENGE_META["gs"]：命中 5003/1034/10041/10035 后补的头 */
    private val CHALLENGE_META_GS = mapOf(
        "x-rpc-challenge_game" to "2",
        "x-rpc-page" to "v4.1.5-ys_#ys",
        "x-rpc-tool-verison" to "v4.1.5-ys",
    )
    private val DEAD_CODES = setOf(10035, 5003, 10041, 1034)
    private const val TTL_SECONDS = 60L
    private const val FAIL_COOLDOWN_MS = 30_000L
    /** 命中设备风控(5003)后拉长冷却，避免反复请求加重风控 */
    private const val RISK_COOLDOWN_MS = 5 * 60_000L
    /** game_record 的 UA 版本号要与 x-rpc-app_version 对齐，否则易被风控 */
    private const val RECORD_UA = WEB_UA
    private val ROLE_HOSTS = listOf(
        "https://api-takumi.miyoushe.com", "https://api-takumi.mihoyo.com")
    private val RECORD_HOSTS = listOf(
        "https://api-takumi-record.mihoyo.com", "https://api-takumi.mihoyo.com")
    private val rnd = SecureRandom()
    private val mutex = Mutex()
    private val nextRetryAt = ConcurrentHashMap<String, Long>()

    /** 给异常标注失败阶段，让卡片能直接显示是「绑定角色」还是「实时便笺」挂了 */
    private class StageException(val stage: String, cause: Throwable) : Exception(cause)
    private suspend fun <T> stage(name: String, block: suspend () -> T): T = try {
        block()
    } catch (e: Exception) {
        throw StageException(name, e)
    }
    /** Http.get 对非 2xx 抛 IllegalStateException("HTTP 5xx…") */
    private fun isGateway5xx(e: Exception): Boolean =
        e is IllegalStateException && e.message?.startsWith("HTTP 5") == true

    data class GameRole(val uid: String, val region: String, val nickname: String)

    /** 一条探索派遣的摘要；finished 一律以接口 status 为准，不用剩余时间反推 */
    data class Expedition(val index: Int, val remainSeconds: Long, val finished: Boolean)

    data class RealtimeState(
        val resin: Int,
        val maxResin: Int,
        val resinRecoverySeconds: Long,
        val expeditionNum: Int,
        val maxExpedition: Int,
        val expeditions: List<Expedition>,
        val roleUid: String,
        val refreshedAt: Long,
    )

    data class StateResult(
        val state: RealtimeState?,
        val source: String,
        val message: String = "",
    )

    private fun md5(raw: String): String = MessageDigest.getInstance("MD5")
        .digest(raw.toByteArray(Charsets.UTF_8))
        .joinToString("") { String.format(Locale.ROOT, "%02x", it) }

    private fun randomR(): String = buildString { repeat(6) { append(DS_CHARS[rnd.nextInt(DS_CHARS.length)]) } }
    private fun randomWebR(): String = buildString { repeat(6) { append(WEB_DS_CHARS[rnd.nextInt(WEB_DS_CHARS.length)]) } }

    /** 绑定角色接口的 DS（HoYoGet Ds.sign(2) 同款） */
    private fun dsRole(): String {
        val t = (System.currentTimeMillis() / 1000).toString()
        val r = randomR()
        return "$t,$r," + md5("salt=$ROLE_SALT&t=$t&r=$r")
    }

    /** GsCore get_web_ds_token：LK2 盐、6 位小写字母数字，不带 b/q */
    internal fun dsWeb(isHigh: Boolean = true): String {
        val t = (System.currentTimeMillis() / 1000).toString()
        val r = randomWebR()
        return "$t,$r," + md5("salt=${if (isHigh) WEB_SALT else APP_SALT}&t=$t&r=$r")
    }

    /**
     * 米游社社区(酒馆)签到专用 DS：对应 GsCore get_ds_token(salt_id="22") 的
     * _random_int_ds，与 get_web_ds_token(web=True) 的 LK2 完全不同。
     * 用错盐（或 DS 不带 body）会固定回 -10001 invalid request。
     * b 必须与实际 HTTP body 字节一致，q 留空，r 是 100000~200000 的随机整数。
     */
    internal fun dsBbsSign(body: String): String {
        val t = (System.currentTimeMillis() / 1000).toString()
        val r = (rnd.nextInt(100001) + 100000).toString()
        return "$t,$r," + md5("salt=$BBS_SIGN_SALT&t=$t&r=$r&b=$body&q=")
    }

    /** game_record 的 DS2：query 必须按参数名字典序拼接 */
    private fun dsRecord(query: String): String {
        val t = (System.currentTimeMillis() / 1000).toString()
        val r = randomR()
        return "$t,$r," + md5("salt=$RECORD_SALT&t=$t&r=$r&b=&q=$query")
    }

    private fun cookieMap(raw: String): Map<String, String> = PassportApi.parseCookies(raw)

    private fun cacheKey(account: SignAccount): String =
        "realtime_" + account.aid.ifBlank { cookieMap(account.cookie)["mid"].orEmpty() }

    /** 绑定角色列表：只取国服原神（hk4e_cn），与上游过滤条件一致 */
    internal suspend fun roles(ctx: Context, cookie: String): List<GameRole> {
        val map = cookieMap(cookie)
        val stoken = map["stoken"] ?: map["stoken_v2"] ?: ""
        val mid = map["mid"] ?: map["stmid"] ?: map["ltmid_v2"] ?: ""
        if (stoken.isBlank() || mid.isBlank()) {
            throw IllegalStateException("Cookie 缺少 stoken / mid，无法查询绑定角色")
        }
        val headers = mapOf(
            "x-rpc-client_type" to "2",
            "x-rpc-verify_key" to "bll8iq97cem8",
            "User-Agent" to Http.BBS_UA,
            "x-rpc-app_version" to Http.BBS_VERSION,
            "DS" to dsRole(),
            "Cookie" to "stoken=$stoken;mid=$mid;",
        )
        var root: JSONObject? = null
        var lastGateway: Exception? = null
        for (host in ROLE_HOSTS) {
            try {
                root = Http.getJson("$host/binding/api/getUserGameRolesByStoken", headers)
                break
            } catch (e: Exception) {
                if (!isGateway5xx(e)) throw e
                lastGateway = e
            }
        }
        val result = root ?: throw (lastGateway ?: IllegalStateException("绑定角色接口无响应"))
        val code = result.optInt("retcode", -1)
        if (code != 0) throw Http.HttpException(code, result.optString("message"))
        val list = result.optJSONObject("data")?.optJSONArray("list") ?: return emptyList()
        val out = mutableListOf<GameRole>()
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            if (o.optString("game_biz") != "hk4e_cn") continue
            out += GameRole(
                uid = o.optString("game_uid"),
                region = o.optString("region"),
                nickname = o.optString("nickname"),
            )
        }
        return out
    }

    /** GsCore _HEADER 的国服基础头，widget 与 dailyNote 共用 */
    internal fun baseRecordHeaders(): MutableMap<String, String> = mutableMapOf(
        "x-rpc-app_version" to MYS_VERSION,
        "X-Requested-With" to "com.mihoyo.hyperion",
        "User-Agent" to WEB_UA,
        "x-rpc-client_type" to "5",
        "Referer" to "https://webstatic.mihoyo.com/",
        "Origin" to "https://webstatic.mihoyo.com/",
    )

    /**
     * 主路径：GsCore get_widget_resin_data 同款「桌面小组件」接口。
     * 路径无 /app/，用 stoken Cookie + get_web_ds_token(True)（LK2 盐），
     * 参数只有 game_id=2，不传 role_id/server，也不要求设备指纹。
     * 返回 WidgetResin，字段与 dailyNote 一致，可直接喂给 toState。
     */
    private suspend fun widgetResin(cookie: String): JSONObject {
        val map = cookieMap(cookie)
        val stoken = map["stoken"] ?: map["stoken_v2"].orEmpty()
        val mid = map["mid"] ?: map["stmid"] ?: map["ltmid_v2"].orEmpty()
        if (stoken.isBlank()) throw IllegalStateException("Cookie 缺少 stoken，无法查询桌面小组件便笺")
        val headers = baseRecordHeaders().apply {
            put("x-rpc-channel", "miyousheluodi")
            put("DS", dsWeb(true))
            put("Cookie", "stoken=$stoken;mid=$mid;")
        }
        var lastGateway: Exception? = null
        for (host in RECORD_HOSTS) {
            try {
                val root = Http.getJson("$host/game_record/genshin/aapi/widget/v2?game_id=2", headers)
                val code = root.optInt("retcode", -1)
                if (code != 0) throw Http.HttpException(code, root.optString("message"))
                return root.optJSONObject("data") ?: throw IllegalStateException("小组件便笺返回为空")
            } catch (e: Exception) {
                if (!isGateway5xx(e)) throw e
                lastGateway = e
            }
        }
        throw lastGateway ?: IllegalStateException("小组件便笺接口无响应")
    }

    /** 0.3：带 body 的 DS2（GsCore get_ds_token 的 _random_int_ds，盐 "25"） */
    internal fun dsRecordBody(body: String): String {
        val t = (System.currentTimeMillis() / 1000).toString()
        val r = (rnd.nextInt(100001) + 100000).toString()
        return "$t,$r," + md5("salt=$RECORD_SALT&t=$t&r=$r&b=$body&q=")
    }

    /** game_record 完整设备头（dailyNote 回退路径 / 0.3 米游社角色数据共用） */
    internal suspend fun recordHeaders(ctx: Context, cookie: String, query: String): Map<String, String> {
        val map = cookieMap(cookie)
        // 网页端便笺接口习惯用 ltuid_v2 / account_id；没有时用 mid 补一个，避免 10001
        val uid = map["ltuid_v2"] ?: map["account_id"] ?: map["ltuid"] ?: map["uid"] ?: map["mid"].orEmpty()
        val webCookie = if (uid.isNotBlank() && map["ltuid_v2"] == null && map["account_id"] == null) {
            "$cookie; ltuid_v2=$uid"
        } else cookie
        return baseRecordHeaders().apply {
            put("x-rpc-language", "zh-cn")
            put("x-rpc-device_id", PassportApi.deviceId(ctx))
            put("x-rpc-device_fp", PassportApi.deviceFp(ctx))
            put("x-rpc-device_name", "${Build.MANUFACTURER} ${Build.MODEL}")
            put("x-rpc-device_model", Build.MODEL ?: "Unknown")
            put("x-rpc-sys_version", Build.VERSION.RELEASE ?: "15")
            put("x-rpc-app_id", PassportApi.APP_ID_BBS)
            put("x-rpc-verify_key", PassportApi.APP_ID_BBS)
            put("DS", dsRecord(query))
            put("Cookie", webCookie)
        }
    }

    /**
     * 回退路径：dailyNote。命中 GsCore _DEAD_CODE（5003/1034/10041/10035）时
     * 按 _mys_request 的做法补 _CHALLENGE_META["gs"] 三个头、重算 DS 再重试一次；
     * 不再重新签发设备指纹（上游不这么做，换 fp 反而易被判为新设备）。
     * x-rpc-challenge 需人工过码服务，本 App 未提供，故只做「补头 + 重试」。
     */
    private suspend fun dailyNote(ctx: Context, cookie: String, role: GameRole): JSONObject {
        val query = "role_id=${role.uid}&server=${role.region}" // 已按字典序

        suspend fun fetch(extra: Map<String, String> = emptyMap()): JSONObject {
            val headers = recordHeaders(ctx, cookie, query).toMutableMap().apply {
                putAll(extra)
                // 重试时 DS 必须基于同一 query 重算，不能复用上一次的时间戳
                if (extra.isNotEmpty()) put("DS", dsRecord(query))
            }
            var lastGateway: Exception? = null
            for (host in RECORD_HOSTS) {
                try {
                    return Http.getJson("$host/game_record/app/genshin/api/dailyNote?$query", headers)
                } catch (e: Exception) {
                    if (!isGateway5xx(e)) throw e
                    lastGateway = e
                }
            }
            throw lastGateway ?: IllegalStateException("实时便笺接口无响应")
        }

        var result = fetch()
        var code = result.optInt("retcode", -1)
        if (code in DEAD_CODES) {
            result = fetch(CHALLENGE_META_GS)
            code = result.optInt("retcode", -1)
        }
        if (code != 0) throw Http.HttpException(code, result.optString("message"))
        return result.optJSONObject("data") ?: throw IllegalStateException("实时便笺返回为空")
    }

    /**
     * remained_time 兼容纯秒数与 "HH:MM:SS" / "MM:SS"。
     * 解析不出来返回 0，但绝不据此判定「已完成」——小组件便笺里未完成的派遣
     * 也可能给 0 或非秒格式，用时间反推会把进行中误读成已完成。
     */
    private fun parseRemainSeconds(raw: String): Long {
        val s = raw.trim()
        if (s.isEmpty()) return 0L
        s.toLongOrNull()?.let { return it.coerceAtLeast(0L) }
        val parts = s.split(":")
        if (parts.size in 2..3 && parts.all { it.toLongOrNull() != null }) {
            return parts.fold(0L) { acc, p -> acc * 60L + p.toLong() }.coerceAtLeast(0L)
        }
        return 0L
    }

    /** 上游 Expedition.status 是 "Ongoing" / "Finished"；只有完全无 status 才用时间兜底 */
    private fun expeditionFinished(o: JSONObject, remain: Long): Boolean {
        val status = o.optString("status").trim()
        return when {
            status.equals("Finished", ignoreCase = true) -> true
            status.equals("Ongoing", ignoreCase = true) -> false
            status.isNotEmpty() -> false
            else -> remain <= 0L
        }
    }

    private fun toState(data: JSONObject, roleUid: String, refreshedAt: Long): RealtimeState {
        val arr = data.optJSONArray("expeditions")
        val list = mutableListOf<Expedition>()
        if (arr != null) for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val remain = parseRemainSeconds(o.optString("remained_time"))
            list += Expedition(i + 1, remain, expeditionFinished(o, remain))
        }
        return RealtimeState(
            resin = data.optInt("current_resin", 0),
            maxResin = data.optInt("max_resin", 200),
            resinRecoverySeconds = data.optString("resin_recovery_time").toLongOrNull() ?: 0L,
            expeditionNum = data.optInt("current_expedition_num", list.size),
            maxExpedition = data.optInt("max_expedition_num", 5),
            expeditions = list,
            roleUid = roleUid,
            refreshedAt = refreshedAt,
        )
    }

    private fun cached(key: String, message: String = ""): StateResult {
        val (raw, _) = Cache.read(key) ?: return StateResult(null, ApiResult.FALLBACK, message)
        return try {
            val o = JSONObject(raw)
            val state = o.optJSONObject("data")?.let {
                toState(it, o.optString("role_uid"), o.optLong("refreshed_at"))
            }
            StateResult(state, ApiResult.CACHE, message)
        } catch (_: Throwable) {
            StateResult(null, ApiResult.FALLBACK, message)
        }
    }

    /**
     * @param force true 忽略 60 秒缓存直接请求；失败时回落旧缓存并标记「缓存」。
     */
    suspend fun load(ctx: Context, account: SignAccount?, force: Boolean): StateResult =
        mutex.withLock { loadLocked(ctx, account, force) }

    /** 串行执行：首页进入时多个 LaunchedEffect 并发，避免同一接口被重复请求 */
    private suspend fun loadLocked(ctx: Context, account: SignAccount?, force: Boolean): StateResult {
        if (account == null || account.cookie.isBlank()) {
            return StateResult(null, ApiResult.FALLBACK,
                "未登录米哈游通行证账号，可在「更多 → 账号管理 → 通行证账号」登录")
        }
        val key = cacheKey(account)
        if (!force && Cache.fresh(key, TTL_SECONDS)) return cached(key)
        // 5xx 期间不要每次进页面都重发；手动点「刷新」(force) 可立即重试
        val waitMs = (nextRetryAt[key] ?: 0L) - System.currentTimeMillis()
        if (!force && waitMs > 0L) {
            return cached(key, "上次实时状态请求失败，${(waitMs / 1000L + 1L)} 秒冷却中；点「刷新」可立即重试")
        }
        // 主路径失败原因，供最终错误提示带上「两条路径都试过」的信息
        var widgetErr: Throwable? = null
        try {
            val roleList = stage("绑定角色") { roles(ctx, account.cookie) }
            val role = roleList.firstOrNull { it.uid.isNotBlank() }
                ?: return cached(key, "该通行证未绑定国服原神角色")
            // 主路径走桌面小组件便笺（stoken + web DS，不走设备验证）；
            // 失败才回退 dailyNote
            val data = try {
                stage("小组件便笺") { widgetResin(account.cookie) }
            } catch (e: Exception) {
                widgetErr = (e as? StageException)?.cause ?: e
                stage("实时便笺") { dailyNote(ctx, account.cookie, role) }
            }
            nextRetryAt.remove(key)
            val now = System.currentTimeMillis()
            val stored = JSONObject()
                .put("role_uid", role.uid)
                .put("refreshed_at", now)
                .put("data", data)
            Cache.write(key, stored.toString())
            return StateResult(toState(data, role.uid, now), ApiResult.LIVE)
        } catch (e: Exception) {
            val wrapped = e as? StageException
            val cause = wrapped?.cause ?: e
            val tag = wrapped?.stage?.let { "[$it]" } ?: ""
            val hint = when (cause) {
                is Http.HttpException -> when (cause.code) {
                    1034 -> "接口触发人机验证（1034），请打开米游社 App 进入「战绩工具 → 实时便笺」完成验证后再刷新"
                    5003 -> "实时便笺触发设备验证/风控(5003)：已依次尝试桌面小组件便笺与补 challenge 头重试。请打开米游社 App 进「战绩工具 → 实时便笺」完成一次验证，或切换网络（WiFi/流量）后点「刷新」"
                    10001, -10001 -> "登录态已失效或签名被拒（${cause.code}），请重新登录通行证账号"
                    else -> "实时状态请求失败$tag(${cause.code})：${cause.message}"
                }
                else -> buildString {
                    append("实时状态读取失败$tag：${cause.message ?: "网络异常"}")
                    val we = widgetErr
                    if (we != null) {
                        val w = (we as? Http.HttpException)?.let { "${it.code}:${it.message}" }
                            ?: (we.message ?: "未知")
                        append("；小组件便笺亦失败（$w）")
                    }
                }
            }
            val risk = (cause as? Http.HttpException)?.code == 5003 ||
                (cause as? Http.HttpException)?.code == 1034
            nextRetryAt[key] = System.currentTimeMillis() +
                (if (risk) RISK_COOLDOWN_MS else FAIL_COOLDOWN_MS)
            val old = cached(key, hint)
            return if (old.state != null) old else StateResult(null, ApiResult.FALLBACK, hint)
        }
    }

    /** 秒 → 「x小时y分」，用于「恢复至满」 */
    fun duration(seconds: Long): String {
        if (seconds <= 0L) return "已充满"
        val totalMin = (seconds + 59L) / 60L
        val h = totalMin / 60L
        val m = totalMin % 60L
        return when {
            h <= 0L -> "${m}分钟"
            m == 0L -> "${h}小时"
            else -> "${h}小时${m}分"
        }
    }
}
