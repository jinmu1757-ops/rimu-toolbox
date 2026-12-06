package com.rimu.toolbox.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/**
 * 原神客户端检测与启动（0.2.3）。
 *
 * 用户可能同时装：官方原神 / B站原神 / 小米原神 / 国际服原神 / 官方云原神 / 国际服云原神。
 * 一个条目允许多个历史包名（渠道服改过包名），命中第一个可启动的即可；
 * 除此之外还会扫一遍已安装应用里包名含 yuanshen / genshinimpact / cloudgames 的漏网客户端。
 *
 * Android 11+ 的包可见性由 Manifest 里的 <queries> + QUERY_ALL_PACKAGES 保证。
 */
object GenshinLauncher {

    data class AppInfo(
        val key: String,
        val badge: String,
        val label: String,
        val note: String,
        val pkg: String,
    )

    data class Candidate(
        val key: String,
        val badge: String,
        val label: String,
        val note: String,
        val aliases: List<String>,
    )

    /** 顺序即弹窗与设置页的展示顺序 */
    val CANDIDATES = listOf(
        Candidate(
            "official", "官", "官方原神", "天空岛服 · 米哈游官服",
            listOf("com.miHoYo.Yuanshen", "com.miHoYo.YuanShen"),
        ),
        Candidate(
            "bilibili", "B", "B站原神", "世界树服 · 哔哩哔哩渠道",
            listOf("com.miHoYo.ys.bilibili", "com.miHoYo.Yuanshen.bilibili"),
        ),
        Candidate(
            "xiaomi", "米", "小米原神", "小米渠道服",
            listOf("com.miHoYo.ys.mi", "com.miHoYo.Yuanshen.mi"),
        ),
        Candidate(
            "global", "国", "国际服原神", "HoYoverse / Genshin Impact",
            listOf("com.miHoYo.GenshinImpact", "com.HoYoverse.GenshinImpact"),
        ),
        Candidate(
            "cloud_cn", "云", "官方云原神", "云·原神（国服）",
            listOf("com.miHoYo.cloudgames.ys", "com.miHoYo.cloudgames.Yuanshen"),
        ),
        Candidate(
            "cloud_global", "际", "国际服云原神", "云·原神（国际服）",
            listOf("com.hoyoverse.cloudgames.GenshinImpact", "com.HoYoverse.cloudgames.GenshinImpact"),
        ),
    )

    /** 全部候选包名，供 Manifest <queries> 对齐 */
    val ALL_PACKAGES: List<String> = CANDIDATES.flatMap { it.aliases }

    private fun launchIntent(pm: PackageManager, pkg: String): Intent? = try {
        pm.getLaunchIntentForPackage(pkg)
    } catch (e: Exception) {
        null
    }

    /** 返回本机已安装、且能拿到启动 Intent 的原神客户端 */
    fun detect(ctx: Context): List<AppInfo> {
        val pm = ctx.packageManager
        val out = ArrayList<AppInfo>()
        val used = HashSet<String>()

        CANDIDATES.forEach { c ->
            c.aliases.firstOrNull { launchIntent(pm, it) != null }?.let { p ->
                out.add(AppInfo(c.key, c.badge, c.label, c.note, p))
                used.add(p)
            }
        }

        // 兜底：渠道服以后改包名也能认出来
        try {
            @Suppress("DEPRECATION")
            val installed = pm.getInstalledPackages(0)
            installed.forEach { pi ->
                val p = pi.packageName
                if (p in used) return@forEach
                val low = p.lowercase()
                if (!low.contains("yuanshen") && !low.contains("genshinimpact") &&
                    !low.contains("cloudgames")
                ) return@forEach
                if (launchIntent(pm, p) == null) return@forEach
                val label = try {
                    pi.applicationInfo?.let { pm.getApplicationLabel(it).toString() } ?: p
                } catch (e: Exception) {
                    p
                }
                out.add(AppInfo(p, "＋", label, "其他原神客户端", p))
                used.add(p)
            }
        } catch (e: Exception) {
            // 个别 ROM 会限制列表，忽略即可，已知 6 类仍然可用
        }
        return out
    }

    /** 启动指定包名；失败返回 false，调用方负责 Toast */
    fun launch(ctx: Context, pkg: String): Boolean {
        val intent = launchIntent(ctx.packageManager, pkg) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            ctx.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    /** 默认项显示名（可能已卸载，仍需能显示出来让用户清掉） */
    fun labelOf(ctx: Context, pkg: String): String {
        if (pkg.isBlank()) return "每次询问"
        CANDIDATES.forEach { c ->
            if (pkg in c.aliases) return c.label
        }
        return try {
            val ai = ctx.packageManager.getApplicationInfo(pkg, 0)
            ctx.packageManager.getApplicationLabel(ai).toString()
        } catch (e: Exception) {
            pkg
        }
    }
}
