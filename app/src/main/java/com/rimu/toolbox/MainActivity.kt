package com.rimu.toolbox

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.ui.RimuApp
import com.rimu.toolbox.util.AppBack

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 开启 edge-to-edge：内容画到状态栏/导航栏后面，
        // 具体留白交给 Compose 的 Scaffold / TopAppBar / NavigationBar 处理。
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        // 注册系统级返回回调；isEnabled 由 App 侧根据当前页面栈实时同步。
        // 栈见底时置为 false，系统接管 → 正常退出并带预测性返回动画。
        val cb = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                AppBack.handler()
            }
        }
        onBackPressedDispatcher.addCallback(this, cb)
        AppBack.callback = cb

        Prefs.init(this)
        setContent { RimuApp() }
    }

    override fun onDestroy() {
        AppBack.callback = null
        AppBack.handler = { false }
        super.onDestroy()
    }
}
