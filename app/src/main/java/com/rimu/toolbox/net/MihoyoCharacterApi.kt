package com.rimu.toolbox.net

import android.content.Context
import com.rimu.toolbox.data.ApiResult
import com.rimu.toolbox.data.Cache
import com.rimu.toolbox.data.EnkaPanel
import com.rimu.toolbox.data.Fallback
import com.rimu.toolbox.data.PassportUid
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.data.SignAccount
import com.rimu.toolbox.data.UidEntry
import org.json.JSONArray
import org.json.JSONObject

/**
 * 0.3：米游社获取角色数据（对齐 gsuid_core / yunzai-bot 的 MysApi 角色链路）。
 *
 * 上游 `request.py`：
 *  - `get_info` → `PLAYER_INFO` = `/game_record/app/genshin/api/index`（`simple_mys_req`，DS2 带 query）
 *  - `get_character_detail` → `CHAR_DETAIL` = `/game_record/app/genshin/api/character/detail`
 *    POST body `{role_id, server, character_ids}`，`endpoint_request(ds_mode="auto", ds_body=body)`
 *    即 `get_ds_token(q="", b=body)` 的 `_random_int_ds`（盐 "25"）
 *  - `get_character` → `PLAYER_DETAIL_INFO` = `/character/list`（扁平结构）
 *
 * 本实现取 index 的 `data.avatars[].id` 作为 character_ids，再走 character/detail 拿
 * `base / weapon / relics(main_property + sub_property_list) / skills / constellations /
 * base_properties` 等，转换成 Enka 风格 JSON 后复用 `EnkaApi.parse`，使米游社角色数据
 * 能直接进现有的角色评分 / 圣遗物评分 / 角色伤害 / 角色详情链路。
 *
 * 角色数据缓存与展柜共用 `enka_<UID>.json`，按 avatarId 合并（唯一合并的内容）；
 * UID 条目、昵称、区服、来源均不合并。
 */
object MihoyoCharacterApi {

    private const val RECORD_HOST = "https://api-takumi-record.mihoyo.com"
    private const val INDEX_PATH = "/game_record/app/genshin/api/index"
    private const val DETAIL_PATH = "/game_record/app/genshin/api/character/detail"
    /** 与上游 gs_cache(360) 同量级，取 1 小时 */
    private const val TTL_SECONDS = 3600L

    /** 米游社战绩接口要网页态 Cookie：aid 作 ltuid_v2 / account_id_v2，mid 作 ltmid_v2 */
    private fun webCookie(account: SignAccount): String {
        val m = LinkedHashMap(PassportApi.parseCookies(account.cookie))
        val aid = account.aid.ifBlank {
            m["account_id_v2"] ?: m["ltuid_v2"] ?: m["stuid"].orEmpty()
        }
        if (aid.isNotBlank()) {
            m["ltuid_v2"] = aid
            m["account_id_v2"] = aid
        }
        m["mid"]?.let {
            m["account_mid_v2"] = it
            m["ltmid_v2"] = it
        }
        return m.entries.joinToString(";") { "${it.key}=${it.value}" }
    }

    /**
     * 从所有通行证账号读取绑定角色 UID（getUserGameRolesByStoken）。
     * 昵称与区服随条目单独保存，不写进展柜的 uid_names，避免两类 UID 被合并。
     */
    suspend fun syncPassportUids(ctx: Context): List<PassportUid> {
        val out = ArrayList<PassportUid>()
        val seen = HashSet<String>()
        Prefs.accounts.forEach { acc ->
            try {
                MihoyoBbsApi.roles(ctx, acc.cookie).forEach { r ->
                    if (r.uid.isBlank() || !seen.add("${acc.aid}:${r.uid}")) return@forEach
                    out += PassportUid(r.uid, acc.aid, r.region, r.nickname)
                }
            } catch (_: Exception) { }
        }
        Prefs.passportUids = out
        return out
    }

    private fun checkRetcode(root: JSONObject) {
        val code = root.optInt("retcode", -1)
        if (code != 0) throw Http.HttpException(code, root.optString("message"))
    }

    /** 米游社属性值形如 "12,345" / "35.2%"；去掉千分位与百分号后取数 */
    private fun num(raw: String): Double = raw.trim()
        .replace(",", "").replace("%", "").trim().toDoubleOrNull() ?: 0.0

    /** fightPropMap 里的百分比属性（Enka 用小数，parse 里再乘 100） */
    private val PERCENT_PROPS = setOf(
        3, 6, 9, 20, 22, 23, 26, 27, 29, 30,
        40, 41, 42, 43, 44, 45, 46,
        50, 51, 52, 53, 54, 55, 56,
        70, 71, 72, 73, 74, 75, 76, 80, 81,
    )

    /** 圣遗物词条数值保持百分比单位（如暴击 3.9），与 Enka statValue 及 rollScore 一致 */
    private fun statValue(raw: String): Double = num(raw)

    private fun equipType(pos: Int): String = when (pos) {
        1 -> "EQUIP_BRACER"; 2 -> "EQUIP_NECKLACE"; 3 -> "EQUIP_SHOES"
        4 -> "EQUIP_RING"; 5 -> "EQUIP_DRESS"
        else -> ""
    }

    /** character/detail 的嵌套 list → Enka 风格 JSON（可直接喂 EnkaApi.parse） */
    private fun toEnkaJson(list: JSONArray, role: JSONObject?, entry: UidEntry): String {
        val avatarList = JSONArray()
        for (i in 0 until list.length()) {
            val c = list.optJSONObject(i) ?: continue
            val base = c.optJSONObject("base") ?: continue
            val id = base.optInt("id", 0)
            if (id == 0) continue

            val a = JSONObject().put("avatarId", id).put("skillDepotId", 0)
            a.put("propMap", JSONObject().put("4001",
                JSONObject().put("ival", base.optInt("level", 1).toString())))

            val fp = JSONObject()
            listOf("base_properties", "extra_properties", "element_properties", "selected_properties")
                .forEach { key ->
                    val arr = c.optJSONArray(key) ?: return@forEach
                    for (j in 0 until arr.length()) {
                        val o = arr.optJSONObject(j) ?: continue
                        val t = o.optInt("property_type", 0)
                        val v = num(o.optString("final"))
                        if (t > 0 && v != 0.0) {
                            fp.put(t.toString(), if (t in PERCENT_PROPS) v / 100.0 else v)
                        }
                    }
                }
            a.put("fightPropMap", fp)

            val skills = JSONObject()
            c.optJSONArray("skills")?.let { arr ->
                for (j in 0 until arr.length()) {
                    val s = arr.optJSONObject(j) ?: continue
                    val sid = s.optInt("skill_id", 0)
                    if (sid > 0) skills.put(sid.toString(), s.optInt("level", 1))
                }
            }
            a.put("skillLevelMap", skills)

            var cons = 0
            c.optJSONArray("constellations")?.let { arr ->
                for (j in 0 until arr.length()) {
                    if (arr.optJSONObject(j)?.optBoolean("is_actived", false) == true) cons++
                }
            }
            a.put("talentIdList", JSONArray().apply { repeat(cons) { put(1000 + it) } })

            val equips = JSONArray()
            (c.optJSONObject("weapon") ?: base.optJSONObject("weapon"))?.let { w ->
                val eq = JSONObject()
                    .put("itemId", w.optInt("id", 0))
                    .put("weapon", JSONObject()
                        .put("level", w.optInt("level", 1))
                        .put("affixMap", JSONObject()
                            .put("0", (w.optInt("affix_level", 1) - 1).coerceIn(0, 4))))
                    .put("flat", JSONObject()
                        .put("itemType", "ITEM_WEAPON")
                        .put("rankLevel", w.optInt("rarity", 5)))
                equips.put(eq)
            }
            c.optJSONArray("relics")?.let { arr ->
                for (j in 0 until arr.length()) {
                    val r = arr.optJSONObject(j) ?: continue
                    val pos = r.optInt("pos", 0)
                    val abbr = MiaoSetInfo.abbrByName(
                        r.optJSONObject("set")?.optString("name").orEmpty())
                    val artId = abbr?.let { MiaoEquip.artifactIdFor(it, pos) } ?: 0
                    val flat = JSONObject()
                        .put("itemType", "ITEM_RELIQUARY")
                        .put("equipType", equipType(pos))
                        .put("rankLevel", r.optInt("rarity", 5))
                    Regex("UI_RelicIcon_\\w+").find(r.optString("icon"))?.value
                        ?.let { flat.put("icon", it) }
                    r.optJSONObject("main_property")?.let { m ->
                        flat.put("reliquaryMainstat", JSONObject()
                            .put("mainPropId", m.optInt("property_type", 0))
                            .put("statValue", statValue(m.optString("value"))))
                    }
                    val subs = JSONArray()
                    r.optJSONArray("sub_property_list")?.let { sa ->
                        for (k in 0 until sa.length()) {
                            val sp = sa.optJSONObject(k) ?: continue
                            subs.put(JSONObject()
                                .put("appendPropId", sp.optInt("property_type", 0))
                                .put("statValue", statValue(sp.optString("value"))))
                        }
                    }
                    flat.put("reliquarySubstats", subs)
                    equips.put(JSONObject()
                        .put("itemId", artId)
                        .put("reliquary", JSONObject().put("level", r.optInt("level", 0) + 1))
                        .put("flat", flat))
                }
            }
            a.put("equipList", equips)
            avatarList.put(a)
        }
        val level = role?.optInt("level", 0) ?: 0
        val nickname = role?.optString("nickname").orEmpty()
            .ifBlank { entry.nickname }.ifBlank { "旅行者" }
        return JSONObject()
            .put("playerInfo", JSONObject()
                .put("nickname", nickname)
                .put("level", level)
                .put("worldLevel", 0)
                .put("towerFloorIndex", 0)
                .put("towerLevelIndex", 0))
            .put("avatarInfoList", avatarList)
            .put("ttl", TTL_SECONDS)
            .toString()
    }

    /**
     * 通行证 UID 的角色数据：只走米游社，不发 Enka 请求。
     * 失败时回落同一个 `enka_<uid>.json` 本地角色数据缓存。
     */
    suspend fun load(ctx: Context, entry: UidEntry, force: Boolean): ApiResult<EnkaPanel> {
        val key = EnkaApi.key(entry.uid)
        if (!force && Cache.fresh(key, TTL_SECONDS)) {
            EnkaApi.cachedPanel(entry.uid)?.let { return it }
        }
        val account = Prefs.accounts.firstOrNull { it.aid == entry.aid }
            ?: Prefs.accounts.firstOrNull { it.aid.isBlank() }
        if (account == null) {
            return EnkaApi.cachedPanel(entry.uid)
                ?: ApiResult(Fallback.panel, ApiResult.FALLBACK, "对应的通行证账号已退出登录")
        }
        return try {
            val cookie = webCookie(account)
            val region = entry.region.ifBlank {
                if (entry.uid.startsWith("5")) "cn_qd01" else "cn_gf01"
            }
            // ① index：角色 id 列表与玩家信息（GS2 带 query 的 DS）
            val q = "role_id=${entry.uid}&server=$region"
            val idx = Http.getJson("$RECORD_HOST$INDEX_PATH?$q",
                MihoyoBbsApi.recordHeaders(ctx, cookie, q))
            checkRetcode(idx)
            val d = idx.optJSONObject("data") ?: throw IllegalStateException("战绩 index 返回为空")
            val ids = ArrayList<Int>()
            d.optJSONArray("avatars")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val cid = arr.optJSONObject(i)?.optInt("id", 0) ?: 0
                    if (cid > 0) ids += cid
                }
            }
            // ② character/detail：与上游 endpoint_request(ds_body=body) 同款签名
            val body = "{\"character_ids\": [${ids.joinToString(", ")}], " +
                    "\"role_id\": \"${entry.uid}\", \"server\": \"$region\"}"
            val headers = MihoyoBbsApi.recordHeaders(ctx, cookie, "").toMutableMap().apply {
                put("DS", MihoyoBbsApi.dsRecordBody(body))
            }
            val detail = Http.postJsonRaw("$RECORD_HOST$DETAIL_PATH", body, headers)
            checkRetcode(detail)
            val list = detail.optJSONObject("data")?.optJSONArray("list") ?: JSONArray()
            val raw = toEnkaJson(list, d.optJSONObject("role"), entry)
            val merged = EnkaApi.mergeAvatarList(Cache.read(key)?.first, raw)
            val panel = EnkaApi.parse(merged)
            Cache.write(key, merged)
            ApiResult(panel, ApiResult.LIVE, "米游社角色详情 · ${panel.characters.size} 位角色")
        } catch (e: Exception) {
            val c = EnkaApi.cachedPanel(entry.uid)
            if (c != null) ApiResult(c.data, ApiResult.CACHE,
                "米游社请求失败：${e.message}\n已展示本地角色数据")
            else ApiResult(Fallback.panel, ApiResult.FALLBACK, "米游社请求失败：${e.message}")
        }
    }
}
