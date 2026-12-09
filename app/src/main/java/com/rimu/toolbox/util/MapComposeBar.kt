package com.rimu.toolbox.util

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlin.math.abs
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.DrawerListHandle
import top.yukonga.miuix.kmp.icon.symbol.SmallWindowFold
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/**
 * 悬浮窗顶部栏（0.2.12）：
 *  - 高度 30dp，不再有「≡ 空荧酒馆 · 点我出菜单」文案
 *  - 左侧 Miuix IconButton + SmallWindowFold 图标 = 收起
 *  - 中间 Miuix Icon + DrawerListHandle 图标 = 原生拖动手柄
 *  - 点手柄（未拖动）弹菜单，拖手柄移动窗口
 *
 * 系统级 overlay 只能承载 View，所以用一个 ComposeView 嵌 Miuix 组件；
 * View 层负责 rawX/rawY 拖动（避免窗口移动导致局部坐标跳变）。
 */
class FloatingMapBar(
    app: Context,
    density: Float,
    onCollapse: () -> Unit,
    onMenu: () -> Unit,
    onDrag: (Int, Int) -> Unit,
) {
    private val owner = MapBarLifecycleOwner()
    // 声明成 FrameLayout：BarRoot 是文件级 private，public 属性不能直接暴露它
    val root: FrameLayout = BarRoot(app, density, onMenu, onDrag)

    private val composeView = ComposeView(app).apply {
        // 0.2.12 编译修复：新版 androidx 已删除 ViewTree*Owner 静态类，
        // 只保留 Kotlin 扩展函数（ComposeView 官方文档亦如此要求）。
        setViewTreeLifecycleOwner(owner)
        setViewTreeViewModelStoreOwner(owner)
        setViewTreeSavedStateRegistryOwner(owner)
        setContent {
            BarContent(onCollapse)
        }
    }

    init {
        root.addView(
            composeView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
    }

    fun release() {
        owner.destroy()
    }

    /** 独立窗口没有 Activity，需自己提供 Compose 所需的三个 owner */
    private class MapBarLifecycleOwner :
        LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry

        private val store = ViewModelStore()
        override val viewModelStore: ViewModelStore get() = store

        private val controller = SavedStateRegistryController.create(this)
        override val savedStateRegistry get() = controller.savedStateRegistry

        init {
            controller.performRestore(null)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        fun destroy() {
            registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            store.clear()
        }
    }

    /** 左侧 34dp 不拦截，交给 ComposeView 的收起 IconButton；其余区域自己处理拖动/点击 */
    private class BarRoot(
        context: Context,
        private val density: Float,
        private val onMenu: () -> Unit,
        private val onDrag: (Int, Int) -> Unit,
    ) : FrameLayout(context) {
        private val collapseArea = 34f * density
        private var lastX = 0f
        private var lastY = 0f
        private var accum = 0f
        private var dragged = false

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = ev.x > collapseArea

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(ev: MotionEvent): Boolean {
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    lastX = ev.rawX
                    lastY = ev.rawY
                    accum = 0f
                    dragged = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - lastX).toInt()
                    val dy = (ev.rawY - lastY).toInt()
                    lastX = ev.rawX
                    lastY = ev.rawY
                    accum += abs(dx) + abs(dy)
                    if (accum > 6f) {
                        dragged = true
                        onDrag(dx, dy)
                    }
                }
                MotionEvent.ACTION_UP -> if (!dragged) onMenu()
            }
            return true
        }
    }
}

@Composable
private fun BarContent(onCollapse: () -> Unit) {
    val dark = isSystemInDarkTheme()
    MiuixTheme(colors = if (dark) darkColorScheme() else lightColorScheme()) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 收起：Miuix 原生 IconButton + 图标，无文字
            IconButton(onClick = onCollapse, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = MiuixIcons.Symbol.SmallWindowFold.toImageVector(),
                    contentDescription = "收起",
                    tint = MiuixTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
            }
            // 拖动手柄：Miuix 原生 Icon + DrawerListHandle 图标
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = MiuixIcons.Symbol.DrawerListHandle.toImageVector(),
                    contentDescription = "拖动手柄",
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(22.dp),
                )
            }
            // 右侧等宽占位，让手柄真正居中
            Spacer(Modifier.size(28.dp))
        }
    }
}
