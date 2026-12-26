package com.rimu.toolbox.net

import android.app.ActivityManager
import android.content.Context
import android.os.Environment
import android.os.Build
import android.provider.Settings
import android.util.Base64
import com.rimu.toolbox.data.AppStorage
import org.json.JSONObject
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.spec.X509EncodedKeySpec
import java.util.Locale
import java.util.UUID
import javax.crypto.Cipher

/**
 * 米哈游通行证登录接口层。
 *
 * 设计参考 HoYoGet-Next（VanillaNahida/HoYoGet-Next）的
 * `net/PassportApi.kt` + `net/DsV2.kt` + `net/DeviceFp.kt`：
 *  - 账号密码 / 短信 / 扫码三种登录都走官方 passport-api 的 SDK 请求头与 DS2 签名
 *  - 设备指纹先注册再放进 x-rpc-device_fp，避免风控
 *  - 登录拿到 stoken + mid 后，用 exchangeToken(stoken→ltoken) 读 getUserFullInfo，
 *    取 user_info.uid 作为米哈游通行证 ID（AID）与社区昵称；mid 只是 passport
 *    内部账号标识，留在 Cookie 里给 token 交换 / 绑定角色接口使用
 *  - 导入 Cookies 是纯本地解析 + 资料补全，不经任何第三方服务器
 *
 * 这里只负责「登录接口设计」，前台 UI 完全另行实现，不沿用上游的界面结构。
 */
object PassportApi {

    const val APP_ID_BBS = "bll8iq97cem8"
    const val APP_ID_QR = "ddxf5dufpuyo"
    private const val ACCOUNT_SDK_VERSION = "2.44.0"
    private const val BBS_SDK_VERSION = "2.120.0"
    private const val RSA_PUBLIC_KEY =
        "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDDvekdPMHN3AYhm/vktJT+YJr7cI5DcsNKqdsx5DZX0gDuWFuIjzdwButrIYPNmRJ1G8ybDIF7oDW2eEpm5sMbL9zs9ExXCdvqrn51qELbqj0XxtMTIpaCHFSI50PfPpTFV9Xt/hmyVwokoOXFlAEgCn+QCgGs52bFoYMtyi+xEQIDAQAB"
    private const val DS_SALT = "JwYDpKvLj6MrMqqYU6jTKF17KNO2PXoS"
    private const val DS_CHARS = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ1234567890"

    /** 扫码登录凭证：mid 是 passport 内部账号标识，通行证 ID 需再用 getUserFullInfo 取 uid */
    data class Credential(val mid: String, val stoken: String, val cookie: String)

    /** 登录接口统一结果 */
    sealed interface LoginResult {
        data class Success(val aid: String, val nickname: String, val cookie: String) : LoginResult
        /** challenge 非空 = 官方下发极验 v4 人机验证，UI 应另起「滑块验证」下拉栏 */
        data class NeedCaptcha(val message: String, val challenge: AigisChallenge? = null) : LoginResult
        data class Failed(val message: String) : LoginResult
    }

    /** 服务端 X-Rpc-Aigis 下发的人机验证参数（HoYoGet-Next net/PassportApi 同款） */
    data class AigisChallenge(val sessionId: String, val gt: String, val riskType: String)

    data class QrTicket(val url: String, val ticket: String)

    enum class QrState { INIT, SCANNED, CONFIRMED, EXPIRED, ERROR }
    data class QrStatus(
        val state: QrState,
        val credential: Credential? = null,
        val nickname: String = "",
        val message: String = "",
    )

    /** 会话 lifecycle id：每个进程一个，官方 getHeader 会带 */
    private val lifecycleId by lazy { UUID.randomUUID().toString() }

    private fun configString(key: String): String = try {
        AppStorage.configStore.read().optString(key, "")
    } catch (_: Throwable) { "" }

    private fun configPut(key: String, value: String) = try {
        AppStorage.configStore.edit { it.put(key, value) }
    } catch (_: Throwable) { }

    /** 0.3.0：命中设备风控码(5003)时强制重新签发指纹，下次请求带新 fp */
    fun invalidateDeviceFp() {
        configPut("passport_fp_done", "0")
        configPut("passport_fp", "")
        configPut("passport_fp_seed", "")
        configPut("passport_fp_time", "")
    }

    /** DS2 变体：md5("salt=&t=&r=&b=&q=")，返回 "t,r,md5" */
    /** 解析响应头 X-Rpc-Aigis：{"session_id":...,"data":"{\"success\":1,\"use_v4\":true,\"gt\":...,\"risk_type\":...}"} */
    fun parseAigis(headers: Map<String, String>): AigisChallenge? = runCatching {
        val raw = headers.entries.firstOrNull { it.key.equals("X-Rpc-Aigis", true) }?.value
            ?: return null
        val outer = JSONObject(raw)
        val sessionId = outer.getString("session_id")
        val data = JSONObject(outer.getString("data"))
        if (data.optInt("success") != 1 || !data.optBoolean("use_v4")) return null
        AigisChallenge(
            sessionId = sessionId,
            gt = data.getString("gt"),
            riskType = data.getString("risk_type"),
        )
    }.getOrNull()

    /** x-rpc-aigis = session_id + ";" + Base64(NO_WRAP, validateJson) */
    fun aigisHeader(sessionId: String, validateJson: String): String =
        sessionId + ";" + Base64.encodeToString(validateJson.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

    fun dsSign(bodyJson: String = "{}", query: String = ""): String {
        val t = (System.currentTimeMillis() / 1000).toString()
        val rnd = java.security.SecureRandom()
        val r = buildString { repeat(6) { append(DS_CHARS[rnd.nextInt(DS_CHARS.length)]) } }
        val raw = "salt=" + DS_SALT + "&t=" + t + "&r=" + r + "&b=" + bodyJson + "&q=" + query
        val hex = MessageDigest.getInstance("MD5").digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { String.format(Locale.ROOT, "%02x", it) }
        return "$t,$r,$hex"
    }

    /** 官方 RSAUtils.encryptByPublicKey：RSA/None/PKCS1Padding + Base64.NO_WRAP */
    fun rsa(s: String): String {
        val key = KeyFactory.getInstance("RSA")
            .generatePublic(X509EncodedKeySpec(Base64.decode(RSA_PUBLIC_KEY, Base64.NO_WRAP)))
        val cipher = Cipher.getInstance("RSA/None/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return Base64.encodeToString(cipher.doFinal(s.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    fun deviceId(ctx: Context): String {
        val cached = configString("passport_android_id")
        if (cached.isNotBlank()) return cached
        val id = runCatching {
            Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty().ifBlank { UUID.randomUUID().toString() }
        configPut("passport_android_id", id)
        return id
    }

    private fun deviceName() = "${Build.MANUFACTURER} ${Build.MODEL}"
    private fun deviceModel() = Build.MODEL ?: "Unknown"

    /** 注册设备指纹（public-data-api），失败时退化成随机串保证请求可发出 */
    suspend fun deviceFp(ctx: Context): String {
        val cached = configString("passport_fp")
        if (cached.length in 9..64 && configString("passport_fp_done") == "1") return cached
        val devId = deviceId(ctx)
        var seedId = configString("passport_fp_seed")
        if (seedId.isBlank()) {
            seedId = UUID.randomUUID().toString()
            configPut("passport_fp_seed", seedId)
        }
        val seedTime = configString("passport_fp_time").toLongOrNull() ?: run {
            val t = System.currentTimeMillis()
            configPut("passport_fp_time", t.toString())
            t
        }
        // 0.3.0：ext_fields 用真机档案，不再填 "unknown" 公共示例值
        // （公共示例值签出的 fp 容易被判定为设备验证不通过，dailyNote 返回 5003）
        val metrics = ctx.resources.displayMetrics
        val dataDir = try { Environment.getDataDirectory() } catch (_: Throwable) { null }
        val mem = ActivityManager.MemoryInfo()
        runCatching {
            (ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)
                ?.getMemoryInfo(mem)
        }
        val body = JSONObject()
            .put("app_name", "bbs_cn")
            .put("device_fp", "")
            .put("seed_id", seedId)
            .put("device_id", devId)
            .put("bbs_device_id", UUID.nameUUIDFromBytes("$devId$seedId".toByteArray()).toString())
            .put("ext_fields", JSONObject()
                .put("deviceName", Build.DEVICE)
                .put("model", Build.MODEL)
                .put("brand", Build.BRAND)
                .put("hardware", Build.HARDWARE)
                .put("deviceType", Build.TYPE)
                .put("productName", Build.PRODUCT)
                .put("board", Build.BOARD)
                .put("display", Build.DISPLAY)
                .put("screenSize", "${metrics.widthPixels}x${metrics.heightPixels}")
                .put("isTablet", 0)
                .put("buildTime", Build.TIME.toString())
                .put("buildUser", Build.USER)
                .put("devId", "REL")
                .put("romCapacity", (dataDir?.totalSpace ?: 0L).toString())
                .put("romRemain", (dataDir?.usableSpace ?: 0L).toString())
                .put("ramRemain", mem.availMem.toString())
                .put("aaid", "error_1008003")
                .put("proxyStatus", 0)
                .put("isRoot", 0).toString())
            .put("platform", "2")
            .put("seed_time", seedTime.toString())
        val headers = mapOf(
            "User-Agent" to Http.BBS_UA,
            "Content-Type" to "application/json",
            "x-rpc-app_version" to Http.BBS_VERSION,
            "x-rpc-client_type" to "2",
            "x-requested-with" to "com.mihoyo.hyperion",
        )
        val res = runCatching {
            Http.postJson("https://public-data-api.mihoyo.com/device-fp/api/getFp", body, headers)
        }.getOrNull()
        val fp = res?.optJSONObject("data")?.optString("device_fp").orEmpty()
            .ifBlank { UUID.randomUUID().toString().replace("-", "") }
        configPut("passport_fp", fp)
        configPut("passport_fp_done", "1")
        return fp
    }

    /** 官方账号 SDK 公共头（RequestUtils.getHeader） */
    private suspend fun porteHeaders(ctx: Context): MutableMap<String, String> {
        fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
        return mutableMapOf(
            "x-rpc-app_id" to APP_ID_BBS,
            "x-rpc-client_type" to "2",
            "x-rpc-device_id" to enc(deviceId(ctx)),
            "x-rpc-device_fp" to enc(deviceFp(ctx)),
            "x-rpc-device_name" to enc(deviceName()),
            "x-rpc-device_model" to enc(deviceModel()),
            "x-rpc-sys_version" to enc(Build.VERSION.RELEASE ?: "15"),
            "x-rpc-game_biz" to "bbs_cn",
            "x-rpc-app_version" to BBS_SDK_VERSION,
            "x-rpc-sdk_version" to ACCOUNT_SDK_VERSION,
            "x-rpc-lifecycle_id" to lifecycleId,
            "x-rpc-account_version" to ACCOUNT_SDK_VERSION,
            "Accept" to "application/json",
            "Content-Type" to "application/json",
            "User-Agent" to Http.BBS_UA,
        )
    }

    private suspend fun deviceHeaders(ctx: Context): MutableMap<String, String> = mutableMapOf(
        "User-Agent" to Http.BBS_UA,
        "Accept" to "application/json",
        "x-rpc-device_id" to deviceId(ctx),
        "x-rpc-device_fp" to deviceFp(ctx),
        "x-rpc-device_name" to deviceName(),
        "x-rpc-device_model" to deviceModel(),
    )

    private fun cookieOf(stoken: String, mid: String, ltoken: String = "", cookieToken: String = ""): String =
        buildString {
            append("mid=$mid;stoken=$stoken")
            if (ltoken.isNotBlank()) append(";ltoken_v2=$ltoken;ltmid_v2=$mid")
            if (cookieToken.isNotBlank()) append(";cookie_token_v2=$cookieToken")
        }

    /** stoken → ltoken / cookie_token（官方 ma-cn-session/app/exchange） */
    private suspend fun exchangeToken(ctx: Context, stoken: String, mid: String, dstTokenType: Int): String? = runCatching {
        val body = JSONObject()
            .put("dst_token_type", dstTokenType)
            .put("mid", mid)
            .put("src_token", JSONObject().put("token", stoken).put("token_type", 1))
        val headers = porteHeaders(ctx)
        headers["DS"] = dsSign(body.toString())
        val root = Http.postJson(
            "https://passport-api.mihoyo.com/account/ma-cn-session/app/exchange", body, headers)
        if (root.optInt("retcode") != 0) return null
        root.getJSONObject("data").getJSONObject("token").getString("token")
    }.getOrNull()

    /** getUserFullInfo：昵称（用 ltoken_v2 / ltmid_v2，网页端 client_type 4，不签名） */
    private suspend fun profileByLtoken(ctx: Context, ltoken: String, mid: String): Pair<String, String>? = runCatching {
        val headers = mutableMapOf(
            "Accept" to "application/json, text/plain, */*",
            "Accept-Language" to "zh-CN,zh;q=0.9",
            "Origin" to "https://www.miyoushe.com",
            "Referer" to "https://www.miyoushe.com/",
            "User-Agent" to "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36",
            "x-rpc-app_version" to "2.102.0",
            "x-rpc-client_type" to "4",
            "x-rpc-device_fp" to deviceFp(ctx),
            "x-rpc-device_id" to deviceId(ctx),
            "Cookie" to "ltoken_v2=$ltoken; ltmid_v2=$mid",
        )
        val root = Http.getJson("https://bbs-api.miyoushe.com/user/wapi/getUserFullInfo?gids=2", headers)
        if (root.optInt("retcode", -1) != 0) return null
        val ui = root.optJSONObject("data")?.optJSONObject("user_info") ?: return null
        val uid = ui.optString("uid")
        if (uid.isBlank()) return null
        uid to ui.optString("nickname")
    }.getOrNull()

    /** 用完整网页 Cookie 查询用户资料（导入 Cookies 时用），返回 (米游社 UID, 昵称) */
    private suspend fun webProfile(ctx: Context, rawCookie: String): Pair<String, String>? = runCatching {
        val map = parseCookies(rawCookie)
        val headers = mutableMapOf(
            "Accept" to "application/json, text/plain, */*",
            "Accept-Language" to "zh-CN,zh;q=0.9",
            "Origin" to "https://www.miyoushe.com",
            "Referer" to "https://www.miyoushe.com/",
            "User-Agent" to "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36",
            "x-rpc-app_version" to "2.102.0",
            "x-rpc-client_type" to "4",
            "x-rpc-device_fp" to map["DEVICEFP"].orEmpty().ifBlank { deviceFp(ctx) },
            "x-rpc-device_id" to map["_MHYUUID"].orEmpty().ifBlank { deviceId(ctx) },
            "Cookie" to rawCookie,
        )
        val root = Http.getJson("https://bbs-api.miyoushe.com/user/wapi/getUserFullInfo?gids=2", headers)
        if (root.optInt("retcode", -1) != 0) return null
        val ui = root.optJSONObject("data")?.optJSONObject("user_info") ?: return null
        val uid = ui.optString("uid")
        if (uid.isBlank()) return null
        uid to ui.optString("nickname")
    }.getOrNull()

    fun parseCookies(raw: String): Map<String, String> = raw.split(";")
        .mapNotNull {
            val i = it.indexOf('=')
            if (i > 0) it.substring(0, i).trim() to it.substring(i + 1).trim() else null
        }.toMap()

    /**
     * 登录成功后统一补全资料：通行证 ID 取 getUserFullInfo 的 user_info.uid（米游社 UID），
     * 不是 passport 的 mid；昵称优先取社区资料。取不到 uid 时才回落 mid，避免账号 ID 空白。
     * 返回 (aid, nickname, cookie)，cookie 里含 mid / stoken 及交换得到的 token。
     */
    suspend fun finishLogin(ctx: Context, stoken: String, mid: String, nicknameHint: String = ""): LoginResult.Success {
        var nickname = nicknameHint
        var aid = mid
        val ltoken = exchangeToken(ctx, stoken, mid, 2).orEmpty()
        val cookieToken = exchangeToken(ctx, stoken, mid, 4).orEmpty()
        if (ltoken.isNotBlank()) {
            val profile = profileByLtoken(ctx, ltoken, mid)
            if (profile != null) {
                if (profile.first.isNotBlank()) aid = profile.first
                if (profile.second.isNotBlank()) nickname = profile.second
            }
        }
        if (nickname.isBlank()) nickname = "未获取昵称"
        return LoginResult.Success(aid, nickname, cookieOf(stoken, mid, ltoken, cookieToken))
    }

    /** 已有 Cookie 的通行证 ID 校正：读 getUserFullInfo 的 uid，失败返回 null */
    suspend fun resolveAid(ctx: Context, cookie: String): String? {
        val map = parseCookies(cookie)
        val ltoken = map["ltoken_v2"] ?: map["ltoken"] ?: return null
        val mid = map["ltmid_v2"] ?: map["mid"] ?: return null
        return profileByLtoken(ctx, ltoken, mid)?.first?.takeIf { it.isNotBlank() }
    }

    // ---------- 扫码 ----------

    suspend fun createQrLogin(ctx: Context): QrTicket {
        val headers = deviceHeaders(ctx).apply {
            put("Content-Type", "application/json")
            put("x-rpc-app_id", APP_ID_QR)
            put("x-rpc-client_type", "3")
        }
        val root = Http.postJson(
            "https://passport-api.mihoyo.com/account/ma-cn-passport/app/createQRLogin", JSONObject(), headers)
        if (root.optInt("retcode") != 0) throw Http.HttpException(root.optInt("retcode"), root.optString("message"))
        val data = root.getJSONObject("data")
        return QrTicket(data.getString("url"), data.optString("ticket"))
    }

    suspend fun queryQrStatus(ctx: Context, ticket: String): QrStatus {
        val headers = deviceHeaders(ctx).apply {
            put("Content-Type", "application/json")
            put("x-rpc-app_id", APP_ID_QR)
            put("x-rpc-client_type", "3")
        }
        val root = Http.postJson(
            "https://passport-api.mihoyo.com/account/ma-cn-passport/app/queryQRLoginStatus",
            JSONObject().put("ticket", ticket), headers)
        val code = root.optInt("retcode")
        if (code == -3501) return QrStatus(QrState.EXPIRED)
        if (code != 0) return QrStatus(QrState.ERROR, message = root.optString("message"))
        val data = root.getJSONObject("data")
        return when (data.optString("status")) {
            "Scanned" -> QrStatus(QrState.SCANNED, message = "请在米游社 App 中确认登录")
            "Confirmed" -> {
                val token = runCatching {
                    data.getJSONArray("tokens").getJSONObject(0).getString("token")
                }.getOrNull().orEmpty()
                val info = data.optJSONObject("user_info")
                val mid = info?.optString("mid").orEmpty()
                QrStatus(
                    QrState.CONFIRMED,
                    credential = Credential(mid, token, cookieOf(token, mid)),
                    nickname = firstNonBlank(info, "nickname", "name"),
                )
            }
            else -> QrStatus(QrState.INIT)
        }
    }

    // ---------- 账号密码 ----------

    suspend fun loginByPassword(
        ctx: Context, account: String, password: String, aigis: String = "",
    ): LoginResult {
        val body = JSONObject().put("account", rsa(account)).put("password", rsa(password))
        val headers = porteHeaders(ctx)
        headers["DS"] = dsSign(body.toString())
        headers["x-rpc-aigis"] = aigis
        val res = Http.postJsonWithHeaders(
            "https://passport-api.mihoyo.com/account/ma-cn-passport/app/loginByPassword", body, headers)
        val code = res.json.optInt("retcode")
        if (code == -3101 && aigis.isBlank()) {
            val challenge = parseAigis(res.headers)
            return if (challenge != null)
                LoginResult.NeedCaptcha("该账号需要人机验证，请完成滑块验证", challenge)
            else LoginResult.NeedCaptcha("该账号需要人机验证，请改用二维码登录或导入 Cookies")
        }
        if (code == -3235) return LoginResult.Failed("请在新设备登录验证后重试($code)")
        if (code != 0) return LoginResult.Failed(
            res.json.optString("message").ifBlank { "账号密码登录失败" } + "($code)")
        val data = res.json.getJSONObject("data")
        val stoken = data.getJSONObject("token").getString("token")
        val mid = data.getJSONObject("user_info").getString("mid")
        return finishLogin(ctx, stoken, mid)
    }

    // ---------- 短信验证码 ----------

    suspend fun sendSmsCaptcha(ctx: Context, mobile: String, aigis: String = ""): LoginResult {
        val body = JSONObject().put("mobile", rsa(mobile)).put("area_code", rsa("+86"))
        val headers = porteHeaders(ctx)
        headers["DS"] = dsSign(body.toString())
        headers["x-rpc-aigis"] = aigis
        val res = Http.postJsonWithHeaders(
            "https://passport-api.mihoyo.com/account/ma-cn-verifier/verifier/createLoginCaptcha", body, headers)
        val code = res.json.optInt("retcode")
        if (code == 0) return LoginResult.Success("", "验证码已发送", "")
        if (code == -3101 && aigis.isBlank()) {
            val challenge = parseAigis(res.headers)
            return if (challenge != null)
                LoginResult.NeedCaptcha("需要人机验证，请完成滑块验证", challenge)
            else LoginResult.NeedCaptcha("需要人机验证，请改用二维码登录或导入 Cookies")
        }
        return LoginResult.Failed(res.json.optString("message").ifBlank { "请求验证码失败" })
    }

    suspend fun loginBySms(
        ctx: Context, mobile: String, captcha: String, aigis: String = "",
    ): LoginResult {
        val body = JSONObject()
            .put("area_code", rsa("+86"))
            .put("mobile", rsa(mobile))
            .put("action_type", "login_by_mobile_captcha")
            .put("captcha", captcha)
        val headers = porteHeaders(ctx)
        headers["DS"] = dsSign(body.toString())
        headers["x-rpc-aigis"] = aigis
        val res = Http.postJsonWithHeaders(
            "https://passport-api.mihoyo.com/account/ma-cn-passport/app/loginByMobileCaptcha", body, headers)
        val root = res.json
        if (root.optInt("retcode") == -3101 && aigis.isBlank()) {
            val challenge = parseAigis(res.headers)
            return if (challenge != null)
                LoginResult.NeedCaptcha("需要人机验证，请完成滑块验证", challenge)
            else LoginResult.NeedCaptcha("需要人机验证，请改用二维码登录或导入 Cookies")
        }
        if (root.optInt("retcode") != 0) return LoginResult.Failed(
            root.optString("message").ifBlank { "验证码登录失败" })
        val data = root.getJSONObject("data")
        val stoken = data.getJSONObject("token").getString("token")
        val info = data.optJSONObject("user_info")
        val mid = info?.optString("mid").orEmpty()
        return finishLogin(ctx, stoken, mid, firstNonBlank(info, "nickname", "name"))
    }

    // ---------- 导入 Cookies ----------

    /** 纯本地解析 + 官方资料补全；要求至少含 mid 与 stoken（或 ltoken_v2） */
    suspend fun loginByCookies(ctx: Context, raw: String): LoginResult {
        val map = parseCookies(raw)
        val mid = map["mid"] ?: map["stmid"] ?: map["ltmid"] ?: map["stmid_v2"] ?: map["ltmid_v2"]
        val stoken = map["stoken"] ?: map["stoken_v2"]
        if (mid.isNullOrBlank()) return LoginResult.Failed("输入的 Cookies 缺少 mid 字段")
        if (stoken.isNullOrBlank()) {
            // 只有 ltoken_v2 时无法交换 token，但仍可用网页资料补全通行证 ID 与昵称
            val profile = webProfile(ctx, raw)
            val aid = profile?.first?.takeIf { it.isNotBlank() } ?: mid
            val nickname = profile?.second?.takeIf { it.isNotBlank() } ?: "未获取昵称"
            return LoginResult.Success(aid, nickname, raw.trim())
        }
        val web = webProfile(ctx, cookieOf(stoken, mid))
        val success = finishLogin(ctx, stoken, mid, web?.second.orEmpty())
        return success.copy(
            aid = web?.first?.takeIf { it.isNotBlank() } ?: success.aid,
            cookie = raw.trim(),
        )
    }

    private fun firstNonBlank(o: JSONObject?, vararg keys: String): String {
        if (o == null) return ""
        for (k in keys) {
            val v = o.optString(k)
            if (v.isNotBlank() && v != "null") return v
        }
        return ""
    }
}
