package com.rimu.toolbox.net

import android.content.Context
import com.rimu.toolbox.data.NewsItem
import com.rimu.toolbox.data.SignAccount
import com.rimu.toolbox.data.Prefs

/**
 * 兼容包装层。0.2 的真实实现已拆到 NewsApi / EnkaApi / GithubApi / ScoreEngine，
 * 这里保留几个旧入口，方便以后接入更多数据源。
 *
 * 0.3 起实时状态（树脂 / 探索派遣）用本机 Cookie + DS 签名读官方实时便笺，
 * 实现见 MihoyoBbsApi；米游社签到见 MihoyoSignApi（对齐 gsuid_core 的
 * sign_request.py / sign.py，滑块验证需人工过码，本 App 不自动绕过）。
 */
object Api {

    suspend fun news(force: Boolean = false) = NewsApi.load(force)

    suspend fun panel(uid: String, force: Boolean = false) = EnkaApi.load(uid, force)

    suspend fun signInfo(ctx: Context, account: SignAccount?, force: Boolean = false): String =
        MihoyoSignApi.status(ctx, account, force).text

    suspend fun doSign(ctx: Context, account: SignAccount?): String =
        MihoyoSignApi.signAll(ctx, account).text

    /** 旧版占位页里用的文本查询；0.3 起按当前 UID 来源走展柜或米游社角色详情 */
    suspend fun enka(ctx: Context, uid: String): String {
        val e = Prefs.entryByUid(uid)
        val r = if (e != null) CharacterData.load(ctx, e, false) else EnkaApi.load(uid)
        val p = r.data
        return buildString {
            append("${r.source} · ${r.message}\n\n")
            append("昵称：${p.nickname}\n等级：${p.level}  世界等级：${p.worldLevel}  深渊：${p.abyss}\n\n")
            if (p.characters.isEmpty()) {
                append("对方未公开展示角色（需在游戏内开启「显示角色详情」）")
            } else {
                p.characters.forEach {
                    append("${it.name}  Lv.${it.level}  ${it.markClass} ${it.totalScore} 分\n")
                }
            }
        }
    }

}

/** 让旧 import 不报错的类型别名 */
typealias NewsList = List<NewsItem>
