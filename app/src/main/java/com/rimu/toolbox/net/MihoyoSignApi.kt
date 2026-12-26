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
 * 0.3 后续：接入米游社原神社区酒馆签到（米游币），对应 GsCore api.py 的
 * BBS_SIGN = bbs-api.miyoushe.com/apihub/app/api/signIn，POST body 为
 * gids 字符串 2（原神社区）。社区签到有**专用盐** "22"(=x6)，DS 是带 body 的
 * get_ds_token/_random_int_ds，用 get_web_ds_token(True) 会固定回 -10001。
 * 这是账号级签到，与每个游戏 UID 的 luna 签到分开编排。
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
    /** GsCore api.py 的 BBS_SIGN：米游社社区(酒馆)米游币签到 */
    private const val BBS_BASE = "https://bbs-api.miyoushe.com"
    private const val BBS_SIGN_PATH = "/apihub/app/api/signIn"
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

    /** 一键签到结果：text 进卡片，toasts 逐条弹出 */
    data class SignResult(
        val text: String,
        val toasts: List<String>,
        val needVerify: Boolean,
    )

    private enum class BbsState { OK, ALREADY, FAILED }
    private data class BbsSignResult(
        val state: BbsState, val award: String, val message: String,
        /** 原始 retcode，用于 -10001 时换头口径重试 */
        val retcode: Int = 0,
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

    /**
     * 社区签到请求体：与上游 json.dumps({"gids": "2"}) 完全一致（含冒号后的空格）。
     * DS2 里签的 b 必须和发送出去的字节一模一样，否则固定 -10001。
     */
    private const val BBS_SIGN_BODY = "{\"gids\": \"2\"}"

    /**
     * 社区签到 DS：GsCore 盐表 "22"（= AutoMihoyoBBS mihoyobbs_salt_x6）的
     * get_ds_token / _random_int_ds，b=请求体、q 空。上一版误用 LK2 的
     * get_web_ds_token(True)（不带 body），正是 -10001 invalid request 的根因。
     */
    private fun bbsSignDs(): String = MihoyoBbsApi.dsBbsSign(BBS_SIGN_BODY)

    /** APP 口径头：client_type=2、Referer=app.mihoyo.com、okhttp UA（GsCore device_login 同款） */
    private suspend fun bbsAppHeaders(ctx: Context, cookie: String): Map<String, String> =
        mutableMapOf(
            "x-rpc-app_version" to MihoyoBbsApi.MYS_VERSION,
            "x-rpc-client_type" to "2",
            "X-Requested-With" to "com.mihoyo.hyperion",
            "User-Agent" to "okhttp/4.9.3",
            "Referer" to "https://app.mihoyo.com",
            "x-rpc-channel" to "miyousheluodi",
            "x-rpc-verify_key" to PassportApi.APP_ID_BBS,
            "x-rpc-device_id" to PassportApi.deviceId(ctx),
            "x-rpc-device_fp" to PassportApi.deviceFp(ctx),
            "Cookie" to cookie,
            "DS" to bbsSignDs(),
        )

    /** 备用 web 口径头：部分时段服务端按 client_type=5 校验，DS 仍用社区专用盐 */
    private suspend fun bbsWebHeaders(ctx: Context, cookie: String): Map<String, String> =
        MihoyoBbsApi.baseRecordHeaders().apply {
            put("x-rpc-verify_key", PassportApi.APP_ID_BBS)
            put("x-rpc-device_id", PassportApi.deviceId(ctx))
            put("x-rpc-device_fp", PassportApi.deviceFp(ctx))
            put("Cookie", cookie)
            put("DS", bbsSignDs())
        }

    private fun parseBbsResult(root: JSONObject): BbsSignResult {
        val code = root.optInt("retcode", -1)
        val msg = root.optString("message")
        if (code == -5003 || msg.contains("已签到")) {
            return BbsSignResult(BbsState.ALREADY, "", "")
        }
        if (code != 0) {
            return BbsSignResult(BbsState.FAILED, "", shortErr(Http.HttpException(code, msg)), code)
        }
        val d = root.optJSONObject("data")
        // data.success == 1 表示触发人机验证（上游协议速查口径）
        if (d != null && d.optInt("success", 0) == 1) {
            return BbsSignResult(BbsState.FAILED, "", "触发人机验证，请在米游社 App 内完成")
        }
        val pts = d?.optInt("points", -1) ?: -1
        val award = if (pts > 0) "米游币×$pts" else "签到奖励"
        return BbsSignResult(BbsState.OK, award, "")
    }

    /**
     * 米游社原神社区酒馆签到：POST BBS_SIGN，body 为 gids 字符串 2。
     * 主路径 APP 口径；若仍 -10001（头口径不符）用 web 口径重试一次，DS 都基于同一 body。
     * -5003 / 提示「已签到」视为已签到；-100 / 1034 等如实透出，不伪造成功。
     */
    private suspend fun doBbsSign(ctx: Context, cookie: String): BbsSignResult {
        val first = try {
            parseBbsResult(Http.postJsonRaw("$BBS_BASE$BBS_SIGN_PATH", BBS_SIGN_BODY,
                bbsAppHeaders(ctx, cookie)))
        } catch (e: Exception) {
            BbsSignResult(BbsState.FAILED, "", shortErr(e))
        }
        if (first.state != BbsState.FAILED || first.retcode != -10001) return first
        return try {
            parseBbsResult(Http.postJsonRaw("$BBS_BASE$BBS_SIGN_PATH", BBS_SIGN_BODY,
                bbsWebHeaders(ctx, cookie)))
        } catch (e: Exception) {
            BbsSignResult(BbsState.FAILED, "", shortErr(e))
        }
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
     * 一键签到：照 sign_in() 编排，遍历所有绑定角色，再执行一次原神社区酒馆签到。
     * 不做自动过码（上游 _pass 是抽象方法），风控如实透出并提示去米游社验证。
     *
     * toast 口径：游戏签到成功「UID:xxx 签到成功｜获得xxx」，已签到「UID:xxx 今日已签到」；
     * 社区酒馆签到是账号级，用「米游社原神社区」代替 UID 前缀。
     */
    suspend fun signAll(ctx: Context, account: SignAccount?): SignResult {
        if (account == null || account.cookie.isBlank()) {
            val msg = "请先在「更多 → 账号管理 → 通行证账号」登录"
            return SignResult(msg, listOf(msg), false)
        }
        val cookie = signCookie(account)
        val roles = try {
            MihoyoBbsApi.roles(ctx, account.cookie).filter { it.uid.isNotBlank() }
        } catch (e: Exception) {
            val msg = "绑定角色读取失败：${shortErr(e)}"
            return SignResult(msg, listOf(msg), false)
        }
        if (roles.isEmpty()) {
            val msg = "该通行证未绑定国服原神角色"
            return SignResult(msg, listOf(msg), false)
        }

        var needVerify = false
        val lines = mutableListOf<String>()
        val toasts = mutableListOf<String>()
        for (r in roles) {
            val before = try {
                signInfo(cookie, r.uid, r.region)
            } catch (e: Exception) {
                lines += "UID ${r.uid}：状态读取失败 ${shortErr(e)}"
                toasts += "UID:${r.uid} 状态读取失败 ${shortErr(e)}"
                if (isRiskCode(e)) needVerify = true
                continue
            }
            if (before.isSign) {
                lines += "UID ${r.uid}：今日已签到 · 本月累计 ${before.totalSignDay} 天 · 漏签 ${before.missed} 天"
                toasts += "UID:${r.uid} 今日已签到"
                continue
            }
            val (risk, _, _) = try {
                doSignOnce(ctx, cookie, r.uid, r.region)
            } catch (e: Exception) {
                lines += "UID ${r.uid}：签到失败 ${shortErr(e)}"
                toasts += "UID:${r.uid} 签到失败 ${shortErr(e)}"
                if (isRiskCode(e)) needVerify = true
                continue
            }
            if (risk in CAPTCHA_RISK) {
                needVerify = true
                val msg = "触发滑块验证(risk_code=$risk)，请在米游社 App 手动签到一次后再试"
                lines += "UID ${r.uid}：$msg"
                toasts += "UID:${r.uid} 签到失败 $msg"
                continue
            }
            // 上游：签完重查 info + home，用「旧累计天数 + 1 - 1」取今日奖励
            val after = try { signInfo(cookie, r.uid, r.region) } catch (_: Exception) { null }
            val awards = try { signList(cookie) } catch (_: Exception) { emptyList() }
            val award = awards.getOrNull(before.totalSignDay)
            val got = award?.let { "${it.name}×${it.cnt}" } ?: "签到奖励"
            val ok = after?.isSign != false
            lines += buildString {
                append("UID ${r.uid}：")
                append(if (ok) "签到成功" else "签到未确认")
                val cnt = after?.totalSignDay ?: (before.totalSignDay + 1)
                append(" · 本月累计 $cnt 天")
                if (award != null) append(" · 获得 ${award.name} ×${award.cnt}")
                if (after != null) append(" · 漏签 ${after.missed} 天")
            }
            toasts += if (ok) "UID:${r.uid} 签到成功｜获得$got" else "UID:${r.uid} 签到未确认"
        }

        // 原神社区酒馆签到：账号级一次，不按游戏 UID 重复执行
        val bbs = try {
            doBbsSign(ctx, cookie)
        } catch (e: Exception) {
            BbsSignResult(BbsState.FAILED, "", shortErr(e))
        }
        when (bbs.state) {
            BbsState.OK -> {
                lines += "原神社区酒馆：签到成功 · 获得 ${bbs.award}"
                toasts += "米游社原神社区 签到成功｜获得${bbs.award}"
            }
            BbsState.ALREADY -> {
                lines += "原神社区酒馆：今日已签到"
                toasts += "米游社原神社区 今日已签到"
            }
            BbsState.FAILED -> {
                lines += "原神社区酒馆：签到失败 ${bbs.message}"
                toasts += "米游社原神社区 签到失败：${bbs.message}"
                if (bbs.message.contains("1034") || bbs.message.contains("5003") ||
                    bbs.message.contains("人机")) needVerify = true
            }
        }

        // 签到后状态已变，作废 30 分钟缓存，让下次进页面重查
        Cache.clear(cacheKey(account))
        val head = if (needVerify) "部分签到需要米游社 App 内验证：\n" else ""
        return SignResult(head + lines.joinToString("\n"), toasts, needVerify)
    }

}
