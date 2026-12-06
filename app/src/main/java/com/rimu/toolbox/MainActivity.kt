package com.rimu.toolbox

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.rimu.toolbox.data.Cache
import com.rimu.toolbox.data.Prefs
import com.rimu.toolbox.ui.RimuApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // edge-to-edge：内容画到状态栏/导航栏后面，
        // 留白交给各页面自己的 Scaffold / TopAppBar / NavigationBar 处理。
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        Prefs.init(this)
        Cache.init(this)
        setContent { RimuApp() }
    }
}
