package com.rimu.toolbox.net

import android.content.Context
import android.os.Build
import com.rimu.toolbox.data.ApiResult
import com.rimu.toolbox.data.Cache
import com.rimu.toolbox.data.SignAccount
import org.json.JSONObject
import java.net.URLEncoder

/**
 * 0.3 米游社签到：对齐 gsuid_core 的 sign_request.py / sign.py。
 *
 *  - 绑定角色复用 MihoyoBbsApi.roles（getUserGameRolesByStoken + stoken Cookie + DS）
 *  - 签到信息 GET  {GS_BASE}/event/luna/hk4e/info?act_id=<ACT_ID>&lang=zh-cn&region=<r>&uid=<uid>
 *  - 奖励列表 GET  {GS_BASE}/event/luna/hk4e/home?act_id=<ACT_ID>&lang=zh-cn
 *  - 执行签到 POST {GS_BASE}/event/luna/hk4e/sign
 *    body = {act_id, lang, uid, region}
 *
 * 头口径（上游 _cn_sign_base_header / mys_sign）：
 *  - info/home 只带 Cookie、x-rpc-signgame=hk4e、Origin/Referer=act.mihoyo.com、
 *    X-Requested-With=com.mihoyo.hyperion、WebView UA，**不带 DS**
 *  - sign 用完整 _HEADER + Cookie + get_web_ds_token(True)（LK2 盐）+ 设备指纹头 +
 *    x-rpc-platform=2 + x-rpc-signgame=hk4e + x-rpc-device_model/name
 *
 * 业务流程照 sign_in()：先查 info，已签则跳过；未签再 POST，命中
 * risk_code ∈ {375, 5001} 表示需要 Geetest 滑块，上游 _pass 是抽象方法由外部
 * 插件实现，本 App 不提供打码服务，如实提示去米游社 App 验证；成功后重查
 * info + home，用「旧累计天数 + 1」定位今日奖励。
 *
 * Cookie 按上游 build_cn_account_cookie 补齐 v2 网页字段（account_id_v2 /
 * account_mid_v2 / ltuid_v2 / ltmid_v2 / cookie_token 等），否则签到 POST 会回
 * 10001 / -100「Cookie 已失效」。
 */
object MihoyoSignApi {

    private const val SIGN_BASE = "https://api-takumi.mihoyo.com"
    private const val ACT_ID = "e202311201442471"
    private const val SIGN_GAME = "hk4e"
    private const val SIGN_ORIGIN = "https://act.mihoyo.com"
    private const val SIGN_REFERER = "https://act.mihoyo.com/"
    /** 签到风控：需要 Geetest 滑块验证（上游 sign.py 的 risk_code 判定） */
    private val CAPTCHA_RISK = setOf(375, 5001)
    private const val TTL_SECONDS = 30 * 60L

    private data class Info(
        val totalSignDay: Int,
        val today: String,
        val isSign: Boolean,
        val missed: Int,
    )

    private data class Award(val name: String, val cnt: Int)

    data class Status(
        val text: String,
        val source: String,
        /** 命中风控时在卡片上给「去米游社验证」入口 */
        val needVerify: Boolean = false,
    )

    /** 上游 build_cn_account_cookie：补齐 v2 网页 Cookie 字段 */
    private fun signCookie(account: SignAccount): String {
        val map = PassportApi.parseCookies(account.cookie)
        val mid = map["account_mid_v2"] ?: map["ltmid_v2"] ?: map["mid"]
        ?: map["stmid_v2"] ?: map["stmid"].orEmpty()
        val aid = account.aid.ifBlank { map["account_id_v2"] ?: map["ltuid_v2"] ?: map["account_id"] ?: mid }
        val ck = map["cookie_token_v2"] ?: map["cookie_token"].orEmpty()
        val lt = map["ltoken_v2"] ?: map["ltoken"].orEmpty()
        val out = LinkedHashMap<String, String>()
        if (aid.isNotBlank()) out["account_id"] = aid
        if (ck.isNotBlank()) out["cookie_token"] = ck
        if (ck.isNotBlank()) {
            out["account_id_v2"] = aid
            out["cookie_token_v2"] = ck
            if (mid.isNotBlank()) out["account_mid_v2"] = mid
        }
        if (lt.isNotBlank()) {
            out["ltuid"] = aid
            out["ltoken"] = lt
            out["ltuid_v2"] = aid
            out["ltoken_v2"] = lt
            if (mid.isNotBlank()) out["ltmid_v2"] = mid
        }
        // stoken / mid 保留，供绑定角色与 Cookie 自动刷新使用
        map["stoken"]?.let { out["stoken"] = it }
        map["stoken_v2"]?.let { out["stoken_v2"] = it }
        if (mid.isNotBlank()) out["mid"] = mid
        return out.entries.joinToString(";") { "${it.key}=${it.value}" }
            .ifBlank { account.cookie }
    }

    /** _cn_sign_base_header 同款，info / home 用 */
    private fun infoHeaders(cookie: String): Map<String, String> = mapOf(
        "Cookie" to cookie,
        "x-rpc-signgame" to SIGN_GAME,
        "Origin" to SIGN_ORIGIN,
        "Referer" to SIGN_REFERER,
        "X-Requested-With" to "com.mihoyo.hyperion",
        "User-Agent" to MihoyoBbsApi.WEB_UA,
    )

    /** mys_sign 的国服完整头 */
    private suspend fun signHeaders(ctx: Context, cookie: String): Map<String, String> =
        MihoyoBbsApi.baseRecordHeaders().apply {
            put("Cookie", cookie)
            put("DS", MihoyoBbsApi.dsWeb(true))
            put("x-rpc-device_id", PassportApi.deviceId(ctx))
            put("x-rpc-device_fp", PassportApi.deviceFp(ctx))
            put("x-rpc-platform", "2")
            put("x-rpc-client_type", "5")
            put("X-Requested-With", "com.mihoyo.hyperion")
            put("Origin", SIGN_ORIGIN)
            put("Referer", SIGN_REFERER)
            put("x-rpc-signgame", SIGN_GAME)
            put("x-rpc-device_model", Build.MODEL ?: "PHK110")
            put("x-rpc-device_name",
                URLEncoder.encode("${Build.MANUFACTURER} ${Build.MODEL}", "UTF-8"))
        }

    private fun unwrap(root: JSONObject): JSONObject {
        val code = root.optInt("retcode", -1)
        if (code != 0) throw Http.HttpException(code, root.optString("message"))
        return root.optJSONObject("data") ?: throw IllegalStateException("签到接口返回为空")
    }

    private suspend fun signInfo(cookie: String, uid: String, region: String): Info {
        val q = "act_id=$ACT_ID&lang=zh-cn&region=$region&uid=$uid"
        val d = unwrap(Http.getJson("$SIGN_BASE/event/luna/hk4e/info?$q", infoHeaders(cookie)))
        val today = d.optString("today")
        val total = d.optInt("total_sign_day", 0)
        // 上游 sign_in 的漏签口径：当日日期 - 本月累计签到天数，接口给了 sign_cnt_missed 则优先
        val dayOfMonth = today.substringAfterLast('-').toIntOrNull() ?: 0
        val missed = d.optInt("sign_cnt_missed", -1).takeIf { it >= 0 }
            ?: (dayOfMonth - total).coerceAtLeast(0)
        return Info(total, today, d.optBoolean("is_sign", false), missed)
    }

    private suspend fun signList(cookie: String): List<Award> {
        val q = "act_id=$ACT_ID&lang=zh-cn"
        val d = unwrap(Http.getJson("$SIGN_BASE/event/luna/hk4e/home?$q", infoHeaders(cookie)))
        val arr = d.optJSONArray("awards") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let { Award(it.optString("name"), it.optInt("cnt", 0)) }
        }
    }

    /** 返回 (riskCode, gt, challenge)；riskCode != 0 且非白名单表示需要验证 */
    private suspend fun doSignOnce(
        ctx: Context, cookie: String, uid: String, region: String,
    ): Triple<Int, String, String> {
        val body = JSONObject()
            .put("act_id", ACT_ID)
            .put("lang", "zh-cn")
            .put("uid", uid)
            .put("region", region)
        val d = unwrap(Http.postJson("$SIGN_BASE/event/luna/hk4e/sign", body, signHeaders(ctx, cookie)))
        return Triple(
            d.optInt("risk_code", 0),
            d.optString("gt"),
            d.optString("challenge"),
        )
    }

    private fun cacheKey(account: SignAccount): String =
        "sign_" + account.aid.ifBlank { PassportApi.parseCookies(account.cookie)["mid"].orEmpty() }

    /** 无缓存 / 缓存损坏时返回 null，调用方据此区分「缓存」与「离线」 */
    private fun cached(key: String): Status? {
        val (raw, _) = Cache.read(key) ?: return null
        return try {
            val text = JSONObject(raw).optString("text")
            if (text.isBlank()) null else Status(text, ApiResult.CACHE)
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * 签到状态：遍历通行证下所有国服原神绑定角色，逐个查 info，
     * 汇总「今日已签/待签 + 本月累计 + 漏签 + 今日奖励」。
     */
    suspend fun status(ctx: Context, account: SignAccount?, force: Boolean = false): Status {
        if (account == null || account.cookie.isBlank()) {
            return Status("未登录米哈游通行证账号\n可在「更多 → 账号管理 → 通行证账号」登录",
                ApiResult.FALLBACK)
        }
        val key = cacheKey(account)
        if (!force && Cache.fresh(key, TTL_SECONDS)) {
            cached(key)?.let { return it }
        }
        return try {
            val cookie = signCookie(account)
            val roles = MihoyoBbsApi.roles(ctx, account.cookie)
                .filter { it.uid.isNotBlank() }
            if (roles.isEmpty()) {
                return Status("该通行证未绑定国服原神角色\n请先在米游社 App 绑定游戏角色", ApiResult.FALLBACK)
            }
            val text = buildString {
                append("当前账号：${account.nickname}\n")
                append("绑定角色：${roles.size} 个\n")
                roles.forEachIndexed { i, r ->
                    if (i > 0) append("\n")
                    val info = try { signInfo(cookie, r.uid, r.region) } catch (e: Exception) {
                        append("UID ${r.uid}（${r.nickname}）· 状态读取失败：${shortErr(e)}")
                        return@forEachIndexed
                    }
                    append("UID ${r.uid}（${r.nickname}）· ")
                    append(if (info.isSign) "今日已签到" else "今日待签到")
                    append(" · 本月累计 ${info.totalSignDay} 天 · 漏签 ${info.missed} 天")
                    if (!info.isSign) {
                        val awards = try { signList(cookie) } catch (_: Exception) { emptyList() }
                        val a = awards.getOrNull(info.totalSignDay)
                        if (a != null) append("\n  今日奖励：${a.name} ×${a.cnt}")
                    }
                }
            }
            Cache.write(key, JSONObject().put("text", text).toString())
            Status(text, ApiResult.LIVE)
        } catch (e: Exception) {
            val hint = "签到状态读取失败：${shortErr(e)}"
            val old = cached(key)
            if (old != null) Status(old.text, ApiResult.CACHE, old.needVerify)
            else Status(hint, ApiResult.FALLBACK)
        }
    }

    private fun isRiskCode(e: Exception): Boolean {
        val c = (e as? Http.HttpException)?.code ?: return false
        return c == 1034 || c == 5003
    }

    private fun shortErr(e: Exception): String = when (e) {
        is Http.HttpException -> when (e.code) {
            10001, -100 -> "登录态已失效(${e.code})，请重新登录通行证账号"
            1034, 5003 -> "触发人机/设备验证(${e.code})，请打开米游社 App 完成一次验证"
            -5003 -> "今日已签到"
            else -> "(${e.code}) ${e.message}"
        }
        else -> e.message ?: "网络异常"
    }

    /**
     * 一键签到：照 sign_in() 编排，遍历所有绑定角色。
     * 不做自动过码（上游 _pass 是抽象方法），风控如实透出并提示去米游社验证。
     */
    suspend fun signAll(ctx: Context, account: SignAccount?): Pair<String, Boolean> {
        if (account == null || account.cookie.isBlank()) {
            return "请先在「更多 → 账号管理 → 通行证账号」登录" to false
        }
        val cookie = signCookie(account)
        val roles = try {
            MihoyoBbsApi.roles(ctx, account.cookie).filter { it.uid.isNotBlank() }
        } catch (e: Exception) {
            return "绑定角色读取失败：${shortErr(e)}" to false
        }
        if (roles.isEmpty()) return "该通行证未绑定国服原神角色" to false

        var needVerify = false
        val lines = mutableListOf<String>()
        for (r in roles) {
            val before = try {
                signInfo(cookie, r.uid, r.region)
            } catch (e: Exception) {
                lines += "UID ${r.uid}：状态读取失败 ${shortErr(e)}"
                if (isRiskCode(e)) needVerify = true
                continue
            }
            if (before.isSign) {
                lines += "UID ${r.uid}：今日已签到 · 本月累计 ${before.totalSignDay} 天 · 漏签 ${before.missed} 天"
                continue
            }
            val (risk, _, _) = try {
                doSignOnce(ctx, cookie, r.uid, r.region)
            } catch (e: Exception) {
                lines += "UID ${r.uid}：签到失败 ${shortErr(e)}"
                if (isRiskCode(e)) needVerify = true
                continue
            }
            if (risk in CAPTCHA_RISK) {
                needVerify = true
                lines += "UID ${r.uid}：触发滑块验证(risk_code=$risk)，请打开米游社 App 手动签到一次后再试"
                continue
            }
            // 上游：签完重查 info + home，用「旧累计天数 + 1 - 1」取今日奖励
            val after = try { signInfo(cookie, r.uid, r.region) } catch (_: Exception) { null }
            val awards = try { signList(cookie) } catch (_: Exception) { emptyList() }
            val award = awards.getOrNull(before.totalSignDay)
            lines += buildString {
                append("UID ${r.uid}：")
                append(if (after?.isSign != false) "签到成功" else "签到未确认")
                val cnt = after?.totalSignDay ?: (before.totalSignDay + 1)
                append(" · 本月累计 $cnt 天")
                if (award != null) append(" · 获得 ${award.name} ×${award.cnt}")
                if (after != null) append(" · 漏签 ${after.missed} 天")
            }
        }
        // 签到后状态已变，作废 30 分钟缓存，让下次进页面重查
        Cache.clear(cacheKey(account))
        val head = if (needVerify) "部分角色需要米游社 App 内验证：\n" else ""
        return (head + lines.joinToString("\n")) to needVerify
    }
}
