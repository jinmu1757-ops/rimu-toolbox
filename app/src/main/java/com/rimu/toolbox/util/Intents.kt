package com.rimu.toolbox.util

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import android.widget.Toast

/** 所有「跳出去」的动作集中在这里：优先目标 App，失败回退系统默认浏览器 */
object Intents {
    const val MIYOUSHE_PKG = "com.mihoyo.hyperion"
    const val BILIBILI_PKG = "tv.danmaku.bili"

    /** 「你的影月月」B 站个人主页 mid：https://space.bilibili.com/431073645 */
    const val YINGYUEYUE_MID = "431073645"

    const val MAP_URL = "https://v3.yuanshen.site/"
    const val OFFICIAL_SITE = "https://ys.mihoyo.com/"
    const val FORUM_WEB = "https://www.miyoushe.com/ys/"
    const val PROJECT_URL = "https://github.com/jinmu1757-ops/rimu-toolbox"
    /**
     * 0.2.32：原神官网「游戏下载」按钮对应的官方跳转接口（官服 / 天空岛服）。
     * 它返回 302 重定向到当前版本的 APK 直链（autopatchcn.yuanshen.com/.../*.apk），
     * 所以这里只存这个固定入口，运行时再解析，不会因游戏版本更新而失效。
     */
    const val GAME_APK_PORTER =
        "https://ys-api.mihoyo.com/event/download_porter/link/ys_cn/official/android_default"


    /** 0.2.6：米游社正式版 / 内测版均已下线 App 内地图与计算器入口，改走官方网页版 */
    const val MAP_WEB = "https://webstatic.mihoyo.com/ys/app/interactive-map/index.html"
    // 0.2.7：去掉 aid=10000021 —— 那正好是「安柏」的 avatarId，
    // 官方计算器会把它当预选角色，打开就自动查看安柏养成。
    const val CALCULATOR_WEB =
        "https://act.mihoyo.com/ys/event/calculator/index.html?bbs_auth_required=true&bbs_presentation_style=fullscreen#/"

    fun toast(ctx: Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

    private fun installed(ctx: Context, pkg: String) = try {
        ctx.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    fun browser(ctx: Context, url: String) {
        try {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            toast(ctx, "没有找到可用的浏览器")
        }
    }

    private fun appOrWeb(ctx: Context, pkg: String, scheme: String, web: String) {
        if (installed(ctx, pkg)) {
            try {
                ctx.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(scheme))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                return
            } catch (e: Exception) {
                // scheme 失效时继续走浏览器
            }
        }
        browser(ctx, web)
    }

    /** 外显资讯 → 米游社 App 内对应帖子；没装 App 或 scheme 失效 → 浏览器 */
    fun openPost(ctx: Context, postId: String) = appOrWeb(
        ctx, MIYOUSHE_PKG,
        "mihoyobbs://article/$postId",
        "https://www.miyoushe.com/ys/article/$postId",
    )

    /**
     * 0.2.7 查看更多 → 米游社原神官方板块。
     * 旧版用 mihoyobbs://webview?link=米游社主站，等于在米游社内置浏览器里
     * 再开一个米游社网页，出现「套娃」且看不到官方资讯。
     * 改用原生 scheme mihoyobbs://home?game_id=2 直接进原神游戏专栏（含官方资讯区），
     * 失败才回退系统浏览器；不再用 webview 容器。
     */
    fun openForum(ctx: Context) = appOrWeb(
        ctx, MIYOUSHE_PKG,
        "mihoyobbs://home?game_id=2",
        FORUM_WEB,
    )

    /**
     * 0.2.6：提瓦特大地图 / 养成计算器。
     * 旧版用 mihoyobbs://map、mihoyobbs://calculator 调米游社内置功能，
     * 新版米游社（正式版与内测版）统一提示「当前版本不支持该功能」，
     * 因此改为：装了米游社就用它的 webview 容器打开官方网页，未安装则系统浏览器。
     */
    private fun openOfficialWeb(ctx: Context, web: String) {
        if (installed(ctx, MIYOUSHE_PKG)) {
            try {
                val link = java.net.URLEncoder.encode(web, "UTF-8")
                ctx.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("mihoyobbs://webview?link=$link"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                return
            } catch (e: Exception) {
                // webview 容器也失效时继续走浏览器
            }
        }
        browser(ctx, web)
    }

    fun openMiyousheMap(ctx: Context) = openOfficialWeb(ctx, MAP_WEB)

    fun openMiyousheCalculator(ctx: Context) = openOfficialWeb(ctx, CALCULATOR_WEB)

    fun openBilibili(ctx: Context) {
        if (installed(ctx, BILIBILI_PKG)) {
            try {
                ctx.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("bilibili://space/$YINGYUEYUE_MID"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                return
            } catch (e: Exception) {
                // 继续走网页
            }
        }
        browser(ctx, "https://space.bilibili.com/$YINGYUEYUE_MID")
    }

    fun canOverlay(ctx: Context) = Settings.canDrawOverlays(ctx)

    fun requestOverlay(ctx: Context) {
        try {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            toast(ctx, "请在系统设置里手动开启本应用的悬浮窗权限")
        }
    }

    /** 解析官网跳转接口的 302 Location，拿到当前版本 APK 直链；失败时回退入口本身 */
    private fun resolveGameApkUrl(): String {
        return try {
            val conn = java.net.URL(GAME_APK_PORTER).openConnection() as java.net.HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 " +
                        "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36",
            )
            conn.setRequestProperty("Referer", OFFICIAL_SITE)
            try {
                val code = conn.responseCode
                val loc = conn.getHeaderField("Location")
                if (code in 300..399 && !loc.isNullOrBlank()) {
                    java.net.URL(java.net.URL(GAME_APK_PORTER), loc).toString()
                } else GAME_APK_PORTER
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            GAME_APK_PORTER   // DownloadManager 自己也会跟随 302
        }
    }

    /**
     * 0.2.32：通过 Android 原生下载框架下载官服（天空岛）最新客户端。
     * 每次点击都重新解析官网「游戏下载」按钮的 302 目标，版本更新后无需发版。
     */
    fun downloadGameApk(ctx: Context) {
        val app = ctx.applicationContext
        Thread {
            val url = resolveGameApkUrl()
            val fileName = try {
                java.net.URL(url).path.substringAfterLast('/')
                    .takeIf { it.endsWith(".apk", true) && it.length < 120 }
                    ?: "GenshinImpact.apk"
            } catch (e: Exception) { "GenshinImpact.apk" }
            val ok = try {
                val req = DownloadManager.Request(Uri.parse(url))
                    .setTitle("原神官方客户端（官服 · 天空岛）")
                    .setNotificationVisibility(
                        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED,
                    )
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                val dm = app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                dm.enqueue(req)
                true
            } catch (e: Exception) {
                false
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                toast(app, if (ok) "已交给系统下载管理器（官服最新安装包）"
                    else "下载失败，请用「原神官网」入口打开下载页")
            }
        }.start()
    }
}
