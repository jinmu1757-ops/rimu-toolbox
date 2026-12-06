package com.rimu.toolbox.net

import com.rimu.toolbox.data.ApiResult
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
 * ttl = 服务端建议的「下次拉取前等待秒数」；我们取 max(5min, ttl) 做缓存，
 * 既遵守官方限流要求，也避免重复请求消耗额度。
 *
 * 无需登录、不碰账号；对方关闭「显示角色详情」时 avatarInfoList 为空。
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
        return try {
            parse(json)
        } catch (e: Exception) {
            null
        }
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
            val id = a.optInt("avatarId", 0)
            if (id == 0) continue
            val lv = a.optJSONObject("propMap")
                ?.optJSONObject("4001")?.optString("ival")?.toIntOrNull() ?: 1

            var weaponLevel = 1
            var weaponRarity = 1
            var artifactSum = 0.0
            val equips = a.optJSONArray("equipList") ?: JSONArray()
            for (j in 0 until equips.length()) {
                val eq = equips.optJSONObject(j) ?: continue
                val flat = eq.optJSONObject("flat") ?: continue
                when (flat.optString("itemType")) {
                    "ITEM_WEAPON" -> {
                        weaponLevel = eq.optJSONObject("weapon")
                            ?.optInt("level", 1) ?: 1
                        weaponRarity = flat.optInt("rankLevel", 1)
                    }
                    "ITEM_RELIQUARY" -> {
                        val subs = ArrayList<Pair<Int, Double>>()
                        val arr = flat.optJSONArray("reliquarySubstats") ?: JSONArray()
                        for (s in 0 until arr.length()) {
                            val o = arr.optJSONObject(s) ?: continue
                            subs.add(o.optInt("appendPropId", 0) to o.optDouble("statValue", 0.0))
                        }
                        artifactSum += ScoreEngine.artifact(subs)
                    }
                }
            }

            var talentTotal = 0
            val skills = a.optJSONObject("skillLevelMap")
            if (skills != null) {
                val it = skills.keys()
                while (it.hasNext()) talentTotal += skills.optInt(it.next(), 1)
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
