package com.rimu.toolbox.net

import com.rimu.toolbox.data.ApiResult
import com.rimu.toolbox.data.AppStorage
import com.rimu.toolbox.data.ArtifactInfo
import com.rimu.toolbox.data.Cache
import com.rimu.toolbox.data.EnkaCharacter
import com.rimu.toolbox.data.EnkaPanel
import com.rimu.toolbox.data.Fallback
import com.rimu.toolbox.data.GenshinMeta
import com.rimu.toolbox.data.Prefs
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max

/**
 * Enka.Network 公开角色展柜。
 *
 * GET https://enka.network/api/uid/{uid}   （自定义 User-Agent）
 * 响应含 playerInfo、avatarInfoList、ttl。
 * ttl = 服务端建议的「下次拉取前等待秒数」；取 max(24h, ttl) 做缓存，遵守官方限流。
 *
 * 0.2.2 解析修复：
 *  - `appendPropId` / `mainPropId` 在新版 Enka 里是**字符串枚举**
 *    （如 FIGHT_PROP_CRITICAL），旧代码用 optInt 一律读成 0，导致圣遗物词条全丢。
 *    现在统一走 GenshinMeta.propId()，数字 / 数字字符串 / 枚举名都兼容。
 *  - 兼容 reliquarySubstats 在 flat / equip 顶层、字段名 appendPropId / appendPropID /
 *    propType / type 等多种写法；statValue 兼容数字与字符串。
 *  - 解析 fightPropMap，得到角色真实面板数值，供「角色伤害」页展示与一键填入。
 *  - 旅行者元素按 avatarId 后缀或 skillDepotId 判定，不再默认写「风」。
 *  - 带上 SideIconName，供「角色评分 / 角色展柜」加载角色图标。
 */
object EnkaApi {
    private const val BASE = "https://enka.network/api/uid/"
    /** 0.2.37：同 UID 成功拉取后 24 小时内不再自动重复请求，仍可用 force 强制刷新 */
    private const val MIN_TTL = 24 * 60 * 60L

    /** 0.2.42 后续补丁：一次成功拉取相对旧缓存的角色变化统计，供刷新 toast 展示 */
    data class RefreshStats(
        val nickname: String = "",
        val added: Int = 0,
        val updated: Int = 0,
        val unchanged: Int = 0,
    )

    private val refreshStats = java.util.concurrent.ConcurrentHashMap<String, RefreshStats>()

    /** 取最近一次成功拉取的统计；缓存命中（未真正联网）时不会更新 */
    fun lastRefreshStats(uid: String): RefreshStats? = refreshStats[uid]

    /** 刷新前清掉旧统计，避免请求失败时误用上一次的结果 */
    fun clearRefreshStats(uid: String) { refreshStats.remove(uid) }

    internal fun key(uid: String) = "enka_$uid"

    /** 0.3：评分页首次进入先展示本地角色数据缓存（不联网），联网在后台进行 */
    fun cachedPanel(uid: String): ApiResult<EnkaPanel>? = try {
        parseCached(key(uid))?.let { ApiResult(it, ApiResult.CACHE, "本地角色数据缓存，正在后台更新") }
    } catch (_: Exception) { null }

    suspend fun load(uid: String, force: Boolean = false): ApiResult<EnkaPanel> {
        if (!Regex("^\\d{8,10}$").matches(uid)) {
            return ApiResult(Fallback.panel, ApiResult.FALLBACK, "请输入 8~10 位 UID")
        }
        val k = key(uid)
        val cachedTtl = readTtl(k)
        if (!force && Cache.fresh(k, cachedTtl)) {
            parseCached(k)?.let {
                return ApiResult(it, ApiResult.CACHE, "24 小时内已拉取过，直接读缓存（可点强制刷新）")
            }
        }
        return try {
            val raw = Http.get(BASE + uid)
            val oldRaw = Cache.read(k)?.first
            // 0.2.42 后续补丁：角色数据按 avatarId 合并而不是整体覆盖。
            // 老数据中独有的角色继续保留，新数据里的同 id 角色覆盖老数据，
            // 新出现的角色追加；playerInfo / ttl 等仍以最新响应为准。
            val merged = mergeAvatarList(oldRaw, raw)
            val panel = parse(merged)
            refreshStats[uid] = diffStats(oldRaw, raw, panel.nickname)
            Cache.write(k, merged)
            // 0.2.6：UID 管理页要显示账号昵称，查询成功后顺手记到本机
            try { if (panel.nickname.isNotBlank()) Prefs.setUidName(uid, panel.nickname) }
            catch (e: Exception) { }
            // 0.2.43：玩家昵称、世界等级、深渊螺旋等识别到的信息统一落
            // files/userinfo/userinfo.json（与 uid → 昵称映射同文件）
            try {
                AppStorage.userinfoStore.edit { o ->
                    o.put("playerinfo", JSONObject()
                        .put("uid", uid)
                        .put("nickname", panel.nickname)
                        .put("level", panel.level)
                        .put("worldLevel", panel.worldLevel)
                        .put("abyss", panel.abyss)
                        .put("ttlSeconds", panel.ttlSeconds)
                        .put("characters", panel.characters.size)
                        .put("ts", System.currentTimeMillis()))
                }
            } catch (e: Exception) { }
            ApiResult(panel, ApiResult.LIVE, "Enka 实时展柜 · ${panel.characters.size} 位角色")
        } catch (e: Exception) {
            val cached = parseCached(k)
            if (cached != null) {
                ApiResult(cached, ApiResult.CACHE, "请求失败：${e.message}\n已展示上次缓存")
            } else {
                ApiResult(Fallback.panel, ApiResult.FALLBACK, "请求失败：${e.message}\n已展示离线示例")
            }
        }
    }

    private fun readTtl(k: String): Long {
        val (json, _) = Cache.read(k) ?: return MIN_TTL
        return try {
            max(MIN_TTL, JSONObject(json).optLong("ttl", MIN_TTL))
        } catch (e: Exception) {
            MIN_TTL
        }
    }

    /**
     * 统计本次响应相对旧缓存的变化：新响应里的每个角色，旧缓存没有 → 新增，
     * 同 id 且内容一致 → 无变化，同 id 但内容不同 → 更新。
     * 旧缓存独有的角色属于「保留」，不计入这三项（added+updated+unchanged = 新响应角色数）。
     */
    private fun diffStats(oldRaw: String?, newRaw: String, nickname: String): RefreshStats {
        var added = 0
        var updated = 0
        var unchanged = 0
        try {
            val oldList = oldRaw?.let { JSONObject(it).optJSONArray("avatarInfoList") }
            val newList = JSONObject(newRaw).optJSONArray("avatarInfoList") ?: JSONArray()
            val oldById = HashMap<String, JSONObject>()
            if (oldList != null) {
                for (i in 0 until oldList.length()) {
                    val o = oldList.optJSONObject(i) ?: continue
                    val id = o.opt("avatarId")?.toString().orEmpty()
                    if (id.isNotBlank()) oldById[id] = o
                }
            }
            val seen = HashSet<String>()
            for (i in 0 until newList.length()) {
                val o = newList.optJSONObject(i) ?: continue
                val id = o.opt("avatarId")?.toString().orEmpty()
                if (id.isBlank() || !seen.add(id)) continue
                val prev = oldById[id]
                when {
                    prev == null -> added++
                    jsonEqual(prev, o) -> unchanged++
                    else -> updated++
                }
            }
        } catch (e: Exception) { }
        return RefreshStats(nickname, added, updated, unchanged)
    }

    /**
     * Android 自带的 org.json.JSONObject 没有 similar()（那是桌面版 org.json 的 API），
     * 所以自己递归比内容：JSONObject 逐 key、JSONArray 逐下标，键顺序无关。
     * 数字统一走 toDouble()，避免 3 与 3.0 被误判为「有变化」。
     */
    private fun jsonEqual(a: JSONObject, b: JSONObject): Boolean = try {
        jsonValueEqual(a, b)
    } catch (e: Throwable) {
        a.toString() == b.toString()
    }

    private fun jsonValueEqual(x: Any?, y: Any?): Boolean {
        if (x === y) return true
        if (x == null || y == null) return false
        if (x is JSONObject && y is JSONObject) {
            if (x.length() != y.length()) return false
            val it = x.keys()
            while (it.hasNext()) {
                val k = it.next()
                if (!y.has(k)) return false
                if (!jsonValueEqual(x.opt(k), y.opt(k))) return false
            }
            return true
        }
        if (x is JSONArray && y is JSONArray) {
            if (x.length() != y.length()) return false
            for (i in 0 until x.length()) {
                if (!jsonValueEqual(x.opt(i), y.opt(i))) return false
            }
            return true
        }
        if (x is Number && y is Number) return x.toDouble() == y.toDouble()
        return x == y
    }

    /**
     * 按 avatarId 合并新旧响应的 avatarInfoList。
     *
     * 顺序：先按新响应顺序放新角色（同 id 取新），再把老缓存里新响应没有的
     * 角色追加在后。avatarId 可能是 Int、String 或 "10000005-502" 这种带元素
     * 后缀的字符串，统一用 toString() 作 key，保持原始写法不动。
     * 解析失败时原样返回新响应，不影响正常拉取。
     */
    internal fun mergeAvatarList(oldRaw: String?, newRaw: String): String {
        if (oldRaw.isNullOrBlank()) return newRaw
        return try {
            val old = JSONObject(oldRaw)
            val now = JSONObject(newRaw)
            val oldList = old.optJSONArray("avatarInfoList") ?: return newRaw
            val newList = now.optJSONArray("avatarInfoList") ?: return newRaw

            val oldById = LinkedHashMap<String, JSONObject>()
            for (i in 0 until oldList.length()) {
                val o = oldList.optJSONObject(i) ?: continue
                val id = o.opt("avatarId")?.toString().orEmpty()
                if (id.isNotBlank()) oldById[id] = o
            }
            val merged = JSONArray()
            val seen = HashSet<String>()
            for (i in 0 until newList.length()) {
                val o = newList.optJSONObject(i) ?: continue
                val id = o.opt("avatarId")?.toString().orEmpty()
                if (id.isBlank() || !seen.add(id)) continue
                merged.put(o)
            }
            for ((id, o) in oldById) {
                if (seen.add(id)) merged.put(o)
            }
            now.put("avatarInfoList", merged)
            now.toString()
        } catch (e: Exception) {
            newRaw
        }
    }

    private fun parseCached(k: String): EnkaPanel? {
        val (json, _) = Cache.read(k) ?: return null
        return try { parse(json) } catch (e: Exception) { null }
    }

    /** avatarId 可能是 Int、String，或 "10000005-502" 这种带元素后缀的字符串 */
    private fun avatarId(a: JSONObject): Int {
        val v = a.opt("avatarId") ?: return 0
        return v.toString().substringBefore('-').trim().toIntOrNull() ?: 0
    }

    private fun num(v: Any?): Double = when (v) {
        is Number -> v.toDouble()
        is String -> v.trim().toDoubleOrNull() ?: 0.0
        else -> 0.0
    }

    /** fightPropMap 里同一个属性在不同版本有不同键，按顺序取第一个非零值 */
    private fun fight(fp: JSONObject?, vararg keys: String): Double {
        if (fp == null) return 0.0
        for (k in keys) {
            val v = fp.opt(k) ?: continue
            val d = num(v)
            if (d != 0.0) return d
        }
        return 0.0
    }

    /** 0.2.42：把一件圣遗物解析成 miao 套装简写。
     *
     * 口径来自 miao 的 EnkaData.getArtifact()：`Artifact.get(ds.itemId)`，
     * 而 Artifact.get 对 5 位数字走 `ArtifactSet.get(name.slice(0, 2))`——
     * 即 **equipList.itemId 就是那 5 位 id**，前两位是套装身份。
     * 之前误以为 itemId 是另一套编号、改成优先反解 flat.icon，导致全部分组
     * 回落到 h<hash>、界面清一色「未收录套装」。现在两条路径都试，以能命中
     * MiaoEquip.setAbbrFor 的为准，不再赌某一种响应格式。 */
    private fun relicKey(eq: JSONObject, flat: JSONObject): String {
        // 主路径：miao 官方用的 equipList.itemId
        val itemId = eq.optInt("itemId", 0)
        MiaoEquip.setAbbrFor(itemId)?.let { return it }

        // 候选路径：flat.icon / flat.iconName 里若带 UI_RelicIcon_<id> 也试一次
        val icon = flat.optString("icon").ifBlank { flat.optString("iconName") }
        Regex("UI_RelicIcon_(\\d{4,6})").find(icon)?.groupValues?.get(1)?.toIntOrNull()
            ?.let { MiaoEquip.setAbbrFor(it)?.let { key -> return key } }

        // 最后兜底：游戏直接给的套装身份 hash（仅保证件数统计不丢）
        val raw = firstVal(
            flat.opt("setNameTextMapHash"), flat.opt("setNameTextHashMap"),
        )
        val hash = raw?.toString()?.toLongOrNull() ?: 0L
        if (hash > 0L) return "h$hash"
        if (itemId > 0) return "p${itemId / 1000}"
        return ""
    }

    /** 元素 → 元素伤害加成 fightPropId */
    private fun bonusId(element: String): String = when (element) {
        "火" -> "40"; "雷" -> "41"; "水" -> "42"; "风" -> "43"
        "冰" -> "44"; "岩" -> "45"; "草" -> "46"
        else -> "30" // 物理 / 未知
    }

    internal fun parse(raw: String): EnkaPanel {
        val root = JSONObject(raw)
        val p = root.optJSONObject("playerInfo") ?: JSONObject()
        val floor = p.optInt("towerFloorIndex", 0)
        val level = p.optInt("towerLevelIndex", 0)
        val abyss = if (floor > 0) "$floor-$level" else "未挑战"

        val list = root.optJSONArray("avatarInfoList") ?: JSONArray()
        val chars = ArrayList<EnkaCharacter>()
        for (i in 0 until list.length()) {
            val a = list.optJSONObject(i) ?: continue
            val rawId = a.opt("avatarId")?.toString().orEmpty()
            val id = avatarId(a)
            if (id == 0) continue

            val skillDepotId = a.optInt("skillDepotId", 0)
            val element = GenshinMeta.travelerElement(id, rawId, skillDepotId)

            val lv = a.optJSONObject("propMap")
                ?.optJSONObject("4001")
                ?.let { it.optString("ival").ifBlank { it.optString("val") } }
                ?.toDoubleOrNull()?.toInt() ?: 1

            val fp = a.optJSONObject("fightPropMap")
            val hp = fight(fp, "2000", "2", "1")
            val atk = fight(fp, "2001", "5", "4")
            val def = fight(fp, "2002", "8", "7")
            val critRate = fight(fp, "20") * 100.0
            val critDmg = fight(fp, "22") * 100.0
            val recharge = fight(fp, "23") * 100.0
            val mastery = fight(fp, "28")
            val dmgBonus = fight(fp, bonusId(element)) * 100.0
            val healBonus = fight(fp, "26") * 100.0
            val healedBonus = fight(fp, "27") * 100.0

            var weaponLevel = 1
            var weaponRarity = 1
            val artifacts = ArrayList<ArtifactInfo>()
            // 0.2.39：装备字段（武器名 / 精炼 / 套装件数 / 主词条），
            // 供 artis.js 评分规则与武器/圣遗物套装 buff 使用
            var weaponName: String? = null
            var refine = 1
            val setCounts = LinkedHashMap<String, Int>()
            val mainKeys = LinkedHashMap<Int, String>()

            val equips = a.optJSONArray("equipList") ?: JSONArray()
            // 预扫描一遍：算单件评分时套装/主词条信息必须完整，不能只累计到当前件
            for (j in 0 until equips.length()) {
                val eq = equips.optJSONObject(j) ?: continue
                val flat = eq.optJSONObject("flat") ?: JSONObject()
                if (eq.has("weapon")) {
                    val w = eq.optJSONObject("weapon")
                    continue
                }
                if (eq.has("reliquary") || flat.optString("itemType") == "ITEM_RELIQUARY") {
                    // 0.2.42：与卡片 setName 用同一个 key，保证件数与标题口径一致
                    val rkey = relicKey(eq, flat)
                    if (rkey.isNotBlank()) setCounts[rkey] = (setCounts[rkey] ?: 0) + 1
                    val equipType = flat.optString("equipType").ifBlank { eq.optString("equipType") }
                    val idx = MiaoScore.slotIdx(equipType)
                    val main = flat.optJSONObject("reliquaryMainstat")
                        ?: eq.optJSONObject("reliquaryMainstat")
                    val pid = GenshinMeta.propId(
                        firstVal(main?.opt("mainPropId"), main?.opt("propType"), main?.opt("type")),
                    )
                    if (idx in 1..5) {
                        MiaoScore.attrKey(pid).takeIf { it.isNotEmpty() }?.let { mainKeys[idx] = it }
                    }
                }
            }
            for (j in 0 until equips.length()) {
                val eq = equips.optJSONObject(j) ?: continue
                val flat = eq.optJSONObject("flat") ?: JSONObject()

                if (eq.has("weapon")) {
                    val w = eq.optJSONObject("weapon")
                    weaponLevel = w?.optInt("level", 1) ?: 1
                    weaponRarity = flat.optInt("rankLevel", 1)
                    weaponName = MiaoEquip.weaponName(eq.optInt("itemId"))
                    val affix = w?.optJSONObject("affixMap")
                    if (affix != null) {
                        val it = affix.keys()
                        if (it.hasNext()) refine = (affix.optInt(it.next(), 0) + 1).coerceIn(1, 5)
                    }
                    continue
                }

                if (eq.has("reliquary") || flat.optString("itemType") == "ITEM_RELIQUARY") {
                    val rel = eq.optJSONObject("reliquary")

                    // 副词条数组：兼容多个位置与字段名
                    val arr = firstArray(
                        flat.optJSONArray("reliquarySubstats"),
                        eq.optJSONArray("reliquarySubstats"),
                        flat.optJSONArray("substats"),
                    ) ?: JSONArray()

                    val subs = ArrayList<Pair<Int, Double>>()
                    val subLines = ArrayList<String>()
                    for (s in 0 until arr.length()) {
                        val o = arr.optJSONObject(s) ?: continue
                        val pidRaw = firstVal(
                            o.opt("appendPropId"), o.opt("appendPropID"),
                            o.opt("propType"), o.opt("type"), o.opt("mainPropId"),
                        )
                        val pid = GenshinMeta.propId(pidRaw)
                        val value = num(firstVal(o.opt("statValue"), o.opt("value")))
                        subs.add(pid to value)
                        val v = if (value % 1.0 == 0.0) value.toInt().toString()
                        else "%.1f".format(value)
                        subLines.add(
                            "${GenshinMeta.subStatName(pid)} +$v" +
                                    (if (GenshinMeta.isPercent(pid)) "%" else ""),
                        )
                    }

                    // 万一上面拿不到，用 appendPropIdList 兜底显示（只是词条族，不计分）
                    if (subLines.isEmpty()) {
                        val rolls = rel?.optJSONArray("appendPropIdList") ?: JSONArray()
                        for (s in 0 until rolls.length()) {
                            val family = GenshinMeta.propId(rolls.opt(s)) / 10
                            subLines.add("${GenshinMeta.subStatName(family)} · 强化档位")
                        }
                    }

                    val main = flat.optJSONObject("reliquaryMainstat")
                        ?: eq.optJSONObject("reliquaryMainstat")
                    val mainId = GenshinMeta.propId(
                        firstVal(main?.opt("mainPropId"), main?.opt("propType"), main?.opt("type")),
                    )
                    val mainName = if (mainId != 0) GenshinMeta.subStatName(mainId) else "主词条"
                    val mainVal = num(firstVal(main?.opt("statValue"), main?.opt("value")))
                    val mainText = "$mainName +" +
                            (if (mainVal % 1.0 == 0.0) mainVal.toInt().toString()
                            else "%.1f".format(mainVal)) +
                            (if (GenshinMeta.isPercent(mainId)) "%" else "")

                    // 0.2.34：miao 评分需要角色名 / 部位 idx / 主词条 / 元素，
                    // 这些在解析里本来就有，展柜获取与缓存逻辑一行未动。
                    val equipType = flat.optString("equipType").ifBlank { eq.optString("equipType") }
                    val slotIdx = MiaoScore.slotIdx(equipType)
                    val score = ScoreEngine.artifact(
                        substats = subs,
                        charName = GenshinMeta.characterName(id),
                        slotIdx = slotIdx,
                        mainId = mainId,
                        mainValue = mainVal,
                        elem = element,
                        avatarId = id,
                        // 0.2.35：artis.js 自定义规则需要的面板与命座，全部来自本文件已解析的字段
                        critScore = critRate * 2 + critDmg,
                        mastery = mastery,
                        recharge = recharge,
                        hp = hp,
                        cons = a.optJSONArray("talentIdList")?.length() ?: 0,
                        // 0.2.39：启用 artis.js 里依赖 weapon.name / bonusKey /
                        // artis.is(套装) / 主词条位置的规则
                        weaponName = weaponName,
                        weaponBonusKey = MiaoEquip.weaponBonusKey(weaponName),
                        // artis.is('绝缘4') 判定的是「≥4 件套」，与上游 eachSet 一致
                        setAbbrs = setCounts.entries.flatMap { (ab, n) ->
                            listOfNotNull(
                                if (n >= 2) "${ab}2" else null,
                                if (n >= 4) "${ab}4" else null,
                            )
                        }.toSet(),
                        mainKeys = mainKeys.toMap(),
                    )
                    artifacts.add(
                        ArtifactInfo(
                            slot = GenshinMeta.slotName(equipType),
                            rarity = flat.optInt("rankLevel", 5),
                            // Enka reliquary.level 是 1~21，对应游戏内 +0~+20，
                            // 直接显示会多 1（+20 满级显示成 +21）。
                            level = ((rel?.optInt("level", 1) ?: 1) - 1).coerceIn(0, 20),
                            mainStat = mainText,
                            subStats = subLines,
                            score = score,
                            // 0.2.42：卡片标题要显示套装全名（千岩牢固），不是部位类别名
                            setName = relicKey(eq, flat)
                                .takeIf { it.isNotBlank() }?.let { MiaoSetInfo.name(it) } ?: "",
                            iconName = flat.optString("icon")
                                .ifBlank { flat.optString("iconName") },
                        ),
                    )
                }
            }

            val constellation = a.optJSONArray("talentIdList")?.length() ?: 0
            var talentTotal = 0
            val skills = a.optJSONObject("skillLevelMap")
            // 0.2.37：照 miao-plugin EnkaData.getTalent 的口径，skillLevelMap 按技能 id
            // 升序依次对应 a / e / q（无角色专属 talentId 映射时）。等级用于查 MiaoTalent 的 15 级倍率表。
            val talentLevels = LinkedHashMap<String, Int>()
            if (skills != null) {
                val ids = mutableListOf<Pair<String, Int>>()
                val it = skills.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val v = skills.opt(k)
                    val lv = when (v) {
                        is Number -> v.toInt()
                        is String -> v.trim().toIntOrNull() ?: 1
                        else -> 1
                    }
                    talentTotal += lv
                    ids.add(k to lv)
                }
                ids.sortedBy { it.first.toIntOrNull() ?: Int.MAX_VALUE }
                    .forEachIndexed { idx, (_, lv) ->
                        listOf("a", "e", "q").getOrNull(idx)?.let { talentLevels[it] = lv }
                    }
            }
            if (talentTotal <= 0) talentTotal = 3

            // 0.2.34：单件分数已由 miao 算出，这里按 getMarkDetail 口径取总分与评级
            val detail = ScoreEngine.detail(artifacts.map { it.score })
            chars.add(
                EnkaCharacter(
                    avatarId = id,
                    name = GenshinMeta.characterName(id),
                    level = lv,
                    weaponLevel = weaponLevel,
                    weaponRarity = weaponRarity,
                    artifactScore = detail.total,
                    totalScore = detail.total.toInt(),
                    markClass = detail.markClass,
                    talentTotal = talentTotal,
                    constellation = constellation,
                    element = element,
                    artifacts = artifacts.sortedBy { it.slot },
                    iconName = GenshinMeta.iconName(id),
                    hp = hp, atk = atk, def = def,
                    critRate = critRate, critDmg = critDmg,
                    talents = talentLevels,
                    energyRecharge = recharge, mastery = mastery,
                    dmgBonus = dmgBonus,
                    healBonus = healBonus, healedBonus = healedBonus,
                    weaponName = weaponName, refine = refine,
                    sets = setCounts.toMap(), mainKeys = mainKeys.toMap(),
                ),
            )
        }
        return EnkaPanel(
            nickname = p.optString("nickname", "旅行者"),
            level = p.optInt("level", 0),
            worldLevel = p.optInt("worldLevel", 0),
            abyss = abyss,
            ttlSeconds = max(MIN_TTL, root.optLong("ttl", MIN_TTL)),
            characters = chars.sortedByDescending { it.totalScore },
        )
    }

    private fun firstArray(vararg xs: JSONArray?): JSONArray? = xs.firstOrNull { it != null && it.length() > 0 }

    private fun firstVal(vararg xs: Any?): Any? = xs.firstOrNull { it != null && it.toString().isNotBlank() }
}
