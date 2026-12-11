package com.rimu.toolbox.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.rimu.toolbox.MainActivity

/**
 * 0.2.20：与 InstallerX 同款拨号代码入口。
 * 拨号盘输入 *#*#46789#*#* 会发出 android_secret_code://46789，
 * 这里先恢复桌面图标 alias，再拉起主界面。
 */
class SecretCodeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "android.provider.Telephony.SECRET_CODE") return
        AppIcon.setHidden(context.applicationContext, false)
        runCatching {
            context.startActivity(
                Intent(context.applicationContext, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
