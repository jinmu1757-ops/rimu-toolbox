package com.rimu.toolbox.net

import com.rimu.toolbox.data.ApiResult
import com.rimu.toolbox.data.ArtifactInfo
import com.rimu.toolbox.data.Cache
import com.rimu.toolbox.data.EnkaCharacter
import com.rimu.toolbox.data.EnkaPanel
import com.rimu.toolbox.data.Fallback
import com.rimu.toolbox.data.GenshinMeta
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max

/**
 * Enka.Network 公开角色展柜。
 *
 * GET https://enka.network/api/uid/{uid}   （自定义 User-Agent）
 * 响应含 playerInfo、avatarInfoList、ttl。
 * ttl = 服务端建议的「下次拉取前等待秒数」；取 max(5min, ttl) 做缓存，遵守官方限流。
 *
 * 0.2.1 解析修复：
 *  - avatarId 兼容字符串 / 带皮肤后缀（如 "10000005-502"），旧代码 optInt 直接返回 0 把角色丢掉。
 *  - 武器 / 圣遗物改用 equipList 元素自身是否含 weapon / reliquary 判断，
 *    不再依赖 flat.itemType 字符串（不同版本大小写与字段都可能变）。
 *  - 圣遗物逐件收集部位、主词条、副词条与分数，供「圣遗物评分」页展示。
 */
object EnkaApi {
    private const val BASE = "https://enka.network/api/uid/"
    private const val MIN_TTL = 5 * 60L

    private fun key(uid: String) = "enka_$uid"

    suspend fun load(uid: String, force: Boolean = false): ApiResult<EnkaPanel> {
        if (!Regex("^\\d{8,10}$").matches(uid)) {
            return ApiResult(Fallback.panel, ApiResult.FALLBACK, "请输入 8~10 位 UID")
        }
        val k = key(uid)
        val cachedTtl = readTtl(k)
        if (!force && Cache.fresh(k, cachedTtl)) {
            parseCached(k)?.let {
                return ApiResult(it, ApiResult.CACHE, "服务端建议间隔 $cachedTtl 秒，直接读缓存")
            }
        }
        return try {
            val raw = Http.get(BASE + uid)
            val panel = parse(raw)
            Cache.write(k, raw)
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

    private fun parseCached(k: String): EnkaPanel? {
        val (json, _) = Cache.read(k) ?: return null
        return try { parse(json) } catch (e: Exception) { null }
    }

    /** avatarId 可能是 Int、String，或 "10000005-502" 这种带皮肤后缀的字符串 */
    private fun avatarId(a: JSONObject): Int {
        val v = a.opt("avatarId") ?: return 0
        val s = v.toString().substringBefore('-').trim()
        return s.toIntOrNull() ?: 0
    }

    private fun parse(raw: String): EnkaPanel {
        val root = JSONObject(raw)
        val p = root.optJSONObject("playerInfo") ?: JSONObject()
        val floor = p.optInt("towerFloorIndex", 0)
        val level = p.optInt("towerLevelIndex", 0)
        val abyss = if (floor > 0) "$floor-$level" else "未挑战"

        val list = root.optJSONArray("avatarInfoList") ?: JSONArray()
        val chars = ArrayList<EnkaCharacter>()
        for (i in 0 until list.length()) {
            val a = list.optJSONObject(i) ?: continue
            val id = avatarId(a)
            if (id == 0) continue

            val lv = a.optJSONObject("propMap")
                ?.optJSONObject("4001")
                ?.let { it.optString("ival").ifBlank { it.optString("val") } }
                ?.toDoubleOrNull()?.toInt() ?: 1

            var weaponLevel = 1
            var weaponRarity = 1
            var artifactSum = 0.0
            val artifacts = ArrayList<ArtifactInfo>()

            val equips = a.optJSONArray("equipList") ?: JSONArray()
            for (j in 0 until equips.length()) {
                val eq = equips.optJSONObject(j) ?: continue
                val flat = eq.optJSONObject("flat") ?: JSONObject()

                // 武器：元素自身带 weapon 对象
                if (eq.has("weapon")) {
                    val w = eq.optJSONObject("weapon")
                    weaponLevel = w?.optInt("level", 1) ?: 1
                    weaponRarity = flat.optInt("rankLevel", 1)
                    continue
                }

                // 圣遗物：元素自身带 reliquary 对象
                if (eq.has("reliquary") || flat.optString("itemType") == "ITEM_RELIQUARY") {
                    val rel = eq.optJSONObject("reliquary")
                    val subs = ArrayList<Pair<Int, Double>>()
                    val subLines = ArrayList<String>()
                    val arr = flat.optJSONArray("reliquarySubstats") ?: JSONArray()
                    for (s in 0 until arr.length()) {
                        val o = arr.optJSONObject(s) ?: continue
                        val pid = o.optInt("appendPropId", 0)
                        val value = o.optDouble("statValue", 0.0)
                        subs.add(pid to value)
                        val v = if (value % 1.0 == 0.0) value.toInt().toString()
                        else "%.1f".format(value)
                        val suffix = if (GenshinMeta.isPercent(pid)) "%" else ""
                        subLines.add("${GenshinMeta.subStatName(pid)} +$v$suffix")
                    }
                    val main = flat.optJSONObject("reliquaryMainstat")
                    val mainId = main?.optInt("mainPropId", 0) ?: 0
                    val mainName = if (mainId != 0) GenshinMeta.subStatName(mainId) else "主词条"
                    val mainVal = main?.optDouble("statValue", 0.0) ?: 0.0
                    val mainText = "$mainName +" +
                            (if (mainVal % 1.0 == 0.0) mainVal.toInt().toString()
                            else "%.1f".format(mainVal)) +
                            (if (GenshinMeta.isPercent(mainId)) "%" else "")
                    val score = ScoreEngine.artifact(subs)
                    artifactSum += score
                    artifacts.add(
                        ArtifactInfo(
                            slot = GenshinMeta.slotName(flat.optString("equipType")),
                            rarity = flat.optInt("rankLevel", 5),
                            level = rel?.optInt("level", 0) ?: 0,
                            mainStat = mainText,
                            subStats = subLines,
                            score = score,
                        ),
                    )
                }
            }

            var talentTotal = 0
            val skills = a.optJSONObject("skillLevelMap")
            if (skills != null) {
                val it = skills.keys()
                while (it.hasNext()) talentTotal += skills.optString(it.next()).toIntOrNull() ?: 1
            }
            if (talentTotal <= 0) talentTotal = 3
            val constellation = a.optJSONArray("talentIdList")?.length() ?: 0

            chars.add(
                EnkaCharacter(
                    avatarId = id,
                    name = GenshinMeta.characterName(id),
                    level = lv,
                    weaponLevel = weaponLevel,
                    weaponRarity = weaponRarity,
                    artifactScore = artifactSum,
                    totalScore = ScoreEngine.character(
                        lv, weaponLevel, artifactSum, talentTotal, constellation,
                    ),
                    talentTotal = talentTotal,
                    constellation = constellation,
                    element = GenshinMeta.element(id),
                    artifacts = artifacts.sortedBy { it.slot },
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
}
