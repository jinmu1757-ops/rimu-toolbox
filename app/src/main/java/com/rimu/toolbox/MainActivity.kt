package com.rimu.toolbox

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.rimu.toolbox.data.Cache
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.ui.RimuApp

class MainActivity : ComponentActivity() {
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 0.2.13：崩溃栈落盘到 filesDir/last_crash.txt，
        // 「更多 → 使用说明」里可直接查看/复制，方便一次定位残留闪退。
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                File(filesDir, "last_crash.txt").writeText(
                    "Thread: ${thread.name}\n\n" + Log.getStackTraceString(throwable)
                )
            } catch (_: Throwable) { }
            // 0.2.22 自愈：万一模糊链路在个别机型上仍抛未捕获异常，
            // 先关掉已持久化的 blur 开关，保证下次能启动并查看崩溃日志，
            // 不会像 0.2.21 那样「开了模糊就再也进不去」。
            try {
                getSharedPreferences("rimu_prefs", MODE_PRIVATE)
                    .edit().putBoolean("blur_effect", false).apply()
            } catch (_: Throwable) { }
            previous?.uncaughtException(thread, throwable)
        }
        // edge-to-edge：内容画到状态栏/导航栏后面，
        // 留白交给各页面自己的 Scaffold / TopAppBar / NavigationBar 处理。
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        // 小米澎湃 OS / Android 15+ 全面屏手势导航栏沉浸：
        // 1. 关闭系统自动加的「半透明薄纱」，否则手势条区域会有一条灰底
        // 2. 导航栏分隔线透明（三键导航时去掉那条黑线）
        // 3. 刘海/挖孔区域也允许内容绘制（shortEdges）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.navigationBarDividerColor = Color.TRANSPARENT
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        Prefs.init(this)
        Cache.init(this)
        setContent { RimuApp() }
    }
}
