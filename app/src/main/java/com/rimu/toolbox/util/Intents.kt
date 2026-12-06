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
    const val GAME_APK_URL = "https://ys.mihoyo.com/" // 占位：正式版换成官方 APK 直链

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

    /** 查看更多 → 米游社原神官方板块。webview scheme 比内部 forum id 更不容易随版本失效 */
    fun openForum(ctx: Context) = appOrWeb(
        ctx, MIYOUSHE_PKG,
        "mihoyobbs://webview?link=https%3A%2F%2Fwww.miyoushe.com%2Fys%2F",
        FORUM_WEB,
    )

    /** 提瓦特大地图 / 养成计算器：没装米游社只提示，不强开浏览器 */
    fun openMiyousheFeature(ctx: Context, scheme: String, webFallback: String) {
        if (!installed(ctx, MIYOUSHE_PKG)) {
            toast(ctx, "你还没有安装米游社呢，试一试「空荧酒馆」吧～")
            return
        }
        try {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(scheme))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            browser(ctx, webFallback)
        }
    }

    fun openMiyousheMap(ctx: Context) = openMiyousheFeature(
        ctx, "mihoyobbs://map", "https://www.miyoushe.com/ys/map/",
    )

    fun openMiyousheCalculator(ctx: Context) = openMiyousheFeature(
        ctx, "mihoyobbs://calculator", "https://www.miyoushe.com/ys/",
    )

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

    /** 通过 Android 原生下载框架下载官方客户端 */
    fun downloadGameApk(ctx: Context) {
        try {
            val req = DownloadManager.Request(Uri.parse(GAME_APK_URL))
                .setTitle("原神官方客户端")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "GenshinImpact.apk")
            val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(req)
            toast(ctx, "已交给系统下载管理器（当前是占位链接）")
        } catch (e: Exception) {
            toast(ctx, "下载失败：${e.message}")
        }
    }
}
