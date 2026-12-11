package com.rimu.toolbox.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * 0.2.20：照搬 InstallerX Revived「桌面图标」设置。
 *
 * 桌面图标是 Manifest 里的 activity-alias `.Launcher`，禁用 alias 不会影响
 * MainActivity 本身，因此仍可从系统应用详情、或拨号代码 *#*#46789#*#*
 * 通过 SecretCodeReceiver 重新拉起。
 */
object AppIcon {
    private const val ALIAS = ".Launcher"

    fun isHidden(ctx: Context): Boolean = try {
        ctx.packageManager.getComponentEnabledSetting(
            ComponentName(ctx, ctx.packageName + ALIAS),
        ) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    } catch (e: Throwable) {
        false
    }

    fun setHidden(ctx: Context, hidden: Boolean) {
        try {
            ctx.packageManager.setComponentEnabledSetting(
                ComponentName(ctx, ctx.packageName + ALIAS),
                if (hidden) PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                else PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
        } catch (e: Throwable) {
            Intents.toast(ctx, "桌面图标设置失败：${e.message}")
        }
    }
}
