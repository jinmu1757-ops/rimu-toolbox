package com.rimu.toolbox.net

import android.content.Context
import com.rimu.toolbox.data.ApiResult
import com.rimu.toolbox.data.EnkaPanel
import com.rimu.toolbox.data.UidEntry

/**
 * 0.3：按 UID 来源分发角色数据请求。
 *  - 展柜 UID → EnkaApi（Enka.Network 展柜），不使用通行证账号
 *  - 通行证 UID → MihoyoCharacterApi（米游社战绩 / character/detail），不发 Enka 请求
 *
 * 两类来源共用 `enka_<UID>.json` 角色数据缓存并按 avatarId 合并；
 * 除角色数据外的 UID 条目、昵称、区服、来源信息都不合并。
 */
object CharacterData {
    /** 进入评分页时先展示的本地缓存（不联网） */
    fun cached(entry: UidEntry): ApiResult<EnkaPanel>? = EnkaApi.cachedPanel(entry.uid)

    suspend fun load(ctx: Context, entry: UidEntry, force: Boolean): ApiResult<EnkaPanel> =
        if (entry.isPassport) MihoyoCharacterApi.load(ctx, entry, force)
        else EnkaApi.load(entry.uid, force)
}
