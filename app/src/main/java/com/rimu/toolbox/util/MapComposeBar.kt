package com.rimu.toolbox.util

import android.annotation.SuppressLint
import androidx.activity.ComponentActivity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathData
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlin.math.abs
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.FloatingActionButton
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.MapAlbum
import top.yukonga.miuix.kmp.icon.symbol.ZoomOut
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/**
 * 从任意 Context 解包出 ComponentActivity。
 * 必须是 ComponentActivity（而不是裸 Activity），因为它同时实现
 * LifecycleOwner / ViewModelStoreOwner / SavedStateRegistryOwner 三个接口，
 * 正好是 ComposeView 要求的三个 owner。
 */
fun Context.findActivity(): ComponentActivity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is ComponentActivity) return c
        c = c.baseContext
    }
    return null
}

/**
 * 悬浮窗顶部栏（0.2.13 闪退修复）：
 *  - 高度 30dp，无文案
 *  - 左侧 Miuix IconButton + ZoomOut 图标 = 收起
 *  - 中间 40×4dp 圆角短横条 = 小米自由小窗同款拖动柄
 *  - 右上角 Miuix IconButton + X 图标 = 关闭（与收起完全同款组件）
 *  - 轻点手柄弹菜单、拖手柄移动窗口
 *
 * ⚠️ ComposeView 必须用 Activity context。0.2.12 用 applicationContext 创建，
 * 导致打开悬浮窗直接闪退（ComposeView 官方要求宿主提供 Activity 级
 * LifecycleOwner / SavedStateRegistryOwner / ViewModelStoreOwner）。
 *
 * 这里直接复用 Activity 自己（ComponentActivity 同时实现这三个接口），
 * 不再自建 LifecycleRegistry / SavedStateRegistryController —— 那套在
 * 独立 overlay 窗口里是多此一举且容易踩时序坑。组合策略用
 * DisposeOnDetachedFromWindow，让顶栏跟 View 走而不是跟 Activity 生命周期走。
 */
class FloatingMapBar private constructor(
    activity: ComponentActivity,
    density: Float,
    onCollapse: () -> Unit,
    onClose: () -> Unit,
    onMenu: () -> Unit,
    onDrag: (Int, Int) -> Unit,
) {
    val root: FrameLayout = BarRoot(activity, density, onMenu, onDrag)

    private val composeView = ComposeView(activity).apply {
        // Activity 同时是 LifecycleOwner / ViewModelStoreOwner / SavedStateRegistryOwner
        setViewTreeLifecycleOwner(activity)
        setViewTreeViewModelStoreOwner(activity)
        setViewTreeSavedStateRegistryOwner(activity)
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { BarContent(onCollapse, onClose) }
    }

    init {
        // 0.2.14：BarRoot 自己也注入一份，三层（窗口 root / BarRoot / ComposeView）双保险
        root.setViewTreeLifecycleOwner(activity)
        root.setViewTreeViewModelStoreOwner(activity)
        root.setViewTreeSavedStateRegistryOwner(activity)
        // 0.2.15：小米自由小窗的顶部是一条半透明深色带，不再让 root 的白底
        // 在顶栏区域露出来（截图里那条突兀的白色条）。
        root.background = GradientDrawable().apply {
            setColor(Color.parseColor("#991C1F26"))
        }
        root.addView(
            composeView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
    }

    fun release() {
        // DisposeOnDetachedFromWindow 会在 removeView 时自动 dispose，无需手动解绑
        composeView.disposeComposition()
    }

    companion object {
        /**
         * 0.2.14 闪退真因修复：给 **WindowManager.addView 的那个最顶层 root**
         * 注入 Activity 级三个 owner。
         *
         * Compose 的 WindowRecomposer 绑在窗口根 View 上（不是 ComposeView 自己），
         * onAttachedToWindow 时从 findRootView() 查 ViewTreeLifecycleOwner；
         * 只给 ComposeView 设 owner 仍会抛
         * "ViewTreeLifecycleOwner not found from FrameLayout{...}"。
         * 必须在 addView 之前把 owner 也设到窗口 root。
         *
         * @return 是否注入成功；false 时调用方应强制走纯 View 顶栏。
         */
        fun injectWindowOwners(ctx: Context, windowRoot: android.view.View): Boolean {
            val act = ctx.findActivity() ?: return false
            return runCatching {
                windowRoot.setViewTreeLifecycleOwner(act)
                windowRoot.setViewTreeViewModelStoreOwner(act)
                windowRoot.setViewTreeSavedStateRegistryOwner(act)
                true
            }.getOrDefault(false)
        }

        /**
         * ownersReady=true 且能解包到 Activity → Miuix Compose 顶栏；
         * 否则一律纯 View 降级顶栏，绝不抛异常。
         * 返回 (rootView, releaseLambda)。
         */
        fun create(
            ctx: Context,
            density: Float,
            onCollapse: () -> Unit,
            onClose: () -> Unit,
            onMenu: () -> Unit,
            onDrag: (Int, Int) -> Unit,
            ownersReady: Boolean = true,
        ): Pair<FrameLayout, () -> Unit> {
            val act = if (ownersReady) ctx.findActivity() else null
            if (act != null) {
                return runCatching {
                    val bar = FloatingMapBar(act, density, onCollapse, onClose, onMenu, onDrag)
                    bar.root to { bar.release() }
                }.getOrElse {
                    fallback(ctx, density, onCollapse, onClose, onMenu, onDrag) to { }
                }
            }
            return fallback(ctx, density, onCollapse, onClose, onMenu, onDrag) to { }
        }

        /**
         * 0.2.18：收起态的「展开地图」按钮。
         * 用 Miuix 官方 FloatingActionButton（圆形，0.2.19 为 48×48）+ MapAlbum 图标，
         * 与顶栏一样走 Activity owner 的 ComposeView；拿不到 Activity 时降级纯 View。
         * 返回 (容器 FrameLayout, releaseLambda)，容器自己拦截触摸供外层拖动/点击。
         */
        fun createCollapsedHandle(
            ctx: Context,
            density: Float,
            ownersReady: Boolean,
        ): Pair<FrameLayout, () -> Unit> {
            val act = if (ownersReady) ctx.findActivity() else null
            if (act != null) {
                return runCatching {
                    val cv = ComposeView(act).apply {
                        setViewTreeLifecycleOwner(act)
                        setViewTreeViewModelStoreOwner(act)
                        setViewTreeSavedStateRegistryOwner(act)
                        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                        setContent { CollapsedMapFab() }
                    }
                    val host = object : FrameLayout(act) {
                        // 拦截全部触摸：交给外层 setOnTouchListener 统一处理
                        // 「拖动移窗 / 轻点展开」，避免被 FAB 自身的 clickable 吃掉。
                        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true
                    }
                    host.addView(
                        cv,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                        ),
                    )
                    host to { cv.disposeComposition() }
                }.getOrElse { fallbackCollapsedHandle(ctx, density) to { } }
            }
            return fallbackCollapsedHandle(ctx, density) to { }
        }

        /** 收起按钮纯 View 兜底：圆形主色底 + ◎ 近似 MapAlbum */
        private fun fallbackCollapsedHandle(ctx: Context, density: Float): FrameLayout {
            val d = density
            return object : FrameLayout(ctx) {
                init {
                    val tv = TextView(ctx).apply {
                        text = "◎"
                        textSize = 24f
                        setTextColor(android.graphics.Color.WHITE)
                        gravity = Gravity.CENTER
                        background = GradientDrawable().apply {
                            setColor(Color.parseColor("#FF3482F6"))
                            cornerRadius = 24 * d
                        }
                    }
                    addView(
                        tv,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                        ),
                    )
                }
                override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true
            }
        }

        /** 纯 View 兜底：不依赖任何 Compose owner，形态与 Miuix 顶栏一致 */
        @SuppressLint("SetTextI18n", "ClickableViewAccessibility")
        private fun fallback(
            ctx: Context,
            density: Float,
            onCollapse: () -> Unit,
            onClose: () -> Unit,
            onMenu: () -> Unit,
            onDrag: (Int, Int) -> Unit,
        ): FrameLayout {
            val d = density
            val collapse = TextView(ctx).apply {
                // 0.2.18：纯 View 降级用「⊖」近似 ZoomOut（圆圈减号）；
                // 正常路径由 MiuixIcons.Symbol.ZoomOut.toImageVector() 渲染。
                text = "⊖"
                textSize = 15f
                setTextColor(android.graphics.Color.WHITE)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#33FFFFFF"))
                    cornerRadius = 10 * d
                }
                setOnClickListener { onCollapse() }
            }
            // 小米自由小窗拖动柄：40×4dp 圆角短横条，居中
            val grip = android.view.View(ctx).apply {
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#8CFFFFFF"))
                    cornerRadius = 2 * d
                }
            }
            val row = android.widget.LinearLayout(ctx).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(collapse, android.widget.LinearLayout.LayoutParams(
                    (28 * d).toInt(), (24 * d).toInt()))
                addView(grip, android.widget.LinearLayout.LayoutParams(
                    (40 * d).toInt(), (4 * d).toInt(), 1f).apply {
                    gravity = Gravity.CENTER
                })
                val close = TextView(ctx).apply {
                    text = "✕"
                    textSize = 14f
                    setTextColor(android.graphics.Color.WHITE)
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#33FFFFFF"))
                        cornerRadius = 10 * d
                    }
                    setOnClickListener { onClose() }
                }
                addView(close, android.widget.LinearLayout.LayoutParams(
                    (28 * d).toInt(), (24 * d).toInt()))
            }
            var lastX = 0f
            var lastY = 0f
            var accum = 0f
            var dragged = false
            return object : FrameLayout(ctx) {
                // 0.2.13 编译修复：MATCH_PARENT 是 ViewGroup.LayoutParams 的 Java 静态常量，
                // Kotlin 不允许通过 FrameLayout.LayoutParams 子类简写访问，必须全限定。
                init {
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#991C1F26"))
                    }
                    addView(
                        row,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                        ),
                    )
                }
                override fun onInterceptTouchEvent(ev: MotionEvent): Boolean =
                    ev.x > 34f * d && ev.x < width - 34f * d
                override fun onTouchEvent(ev: MotionEvent): Boolean {
                    when (ev.action) {
                        MotionEvent.ACTION_DOWN -> {
                            lastX = ev.rawX; lastY = ev.rawY; accum = 0f; dragged = false
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val dx = (ev.rawX - lastX).toInt()
                            val dy = (ev.rawY - lastY).toInt()
                            lastX = ev.rawX; lastY = ev.rawY
                            accum += abs(dx) + abs(dy)
                            if (accum > 6f) { dragged = true; onDrag(dx, dy) }
                        }
                        MotionEvent.ACTION_UP -> if (!dragged) onMenu()
                    }
                    return true
                }
            }
        }
    }

    /** 两端各 34dp 放行给收起 / 关闭按钮，中间区域自己处理拖动/点击 */
    private class BarRoot(
        context: Context,
        private val density: Float,
        private val onMenu: () -> Unit,
        private val onDrag: (Int, Int) -> Unit,
    ) : FrameLayout(context) {
        // 0.2.17：栏高回到 30dp，两端各 34dp 放行给收起 / 关闭按钮
        private val collapseArea = 34f * density
        private var lastX = 0f
        private var lastY = 0f
        private var accum = 0f
        private var dragged = false

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean =
            ev.x > collapseArea && ev.x < width - collapseArea

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(ev: MotionEvent): Boolean {
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    lastX = ev.rawX; lastY = ev.rawY; accum = 0f; dragged = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - lastX).toInt()
                    val dy = (ev.rawY - lastY).toInt()
                    lastX = ev.rawX; lastY = ev.rawY
                    accum += abs(dx) + abs(dy)
                    if (accum > 6f) { dragged = true; onDrag(dx, dy) }
                }
                MotionEvent.ACTION_UP -> if (!dragged) onMenu()
            }
            return true
        }
    }
}

/**
 * 0.2.17：与 Miuix 收起按钮同款的极简「✕」矢量。
 * 用 Compose 自带 ImageVector.Builder 绘制，不依赖 miuix-icons-symbol 里
 * 未逐一验证过的常量名，避免再出现 Unresolved reference 类型的编译失败。
 */
private val CloseXVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "CloseX",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        addPath(
            pathData = PathData {
                moveTo(6f, 6f); lineTo(18f, 18f)
                moveTo(18f, 6f); lineTo(6f, 18f)
            },
            stroke = SolidColor(androidx.compose.ui.graphics.Color.White),
            strokeAlpha = 0.9f,
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
        )
    }.build()
}

/** 0.2.18：收起态圆形悬浮按钮，Miuix FAB + MapAlbum 图标 */
@Composable
private fun CollapsedMapFab() {
    MiuixTheme(colors = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        FloatingActionButton(
            // 点击由外层容器的 onTouchListener 统一处理（区分拖动 / 轻点）
            onClick = { },
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(24.dp),
            minWidth = 48.dp,
            minHeight = 48.dp,
        ) {
            Icon(
                imageVector = MiuixIcons.Symbol.MapAlbum.toImageVector(),
                contentDescription = "展开地图",
                tint = androidx.compose.ui.graphics.Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun BarContent(onCollapse: () -> Unit, onClose: () -> Unit) {
    val dark = isSystemInDarkTheme()
    MiuixTheme(colors = if (dark) darkColorScheme() else lightColorScheme()) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 0.2.17：栏高回到 30dp，收起按钮恢复 28dp 容器 / 18dp 图标
            IconButton(onClick = onCollapse, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = MiuixIcons.Symbol.ZoomOut.toImageVector(),
                    contentDescription = "收起",
                    tint = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(18.dp),
                )
            }
            // 0.2.15：小米自由小窗拖动柄 = 居中一条 40×4dp 圆角短横条，
            // 不是铺满整行的列表手柄图标。轻点弹菜单、拖动移动窗口。
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(40.dp, 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.55f)),
                )
            }
            // 0.2.17：右上角关闭按钮，与收起按钮完全同款 IconButton 组件
            IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = CloseXVector,
                    contentDescription = "关闭",
                    tint = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
