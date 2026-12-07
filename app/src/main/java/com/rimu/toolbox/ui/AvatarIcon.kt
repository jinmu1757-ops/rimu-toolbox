package com.rimu.toolbox.ui

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.concurrent.TimeUnit

/**
 * 通用远程位图加载（0.2.3）。
 * 不引入 Coil 等新依赖，复用项目已有 OkHttp + 内存 LruCache。
 * 角色图标与资讯封面共用同一个缓存。
 */
internal object BitmapLoader {
    private val cache = LruCache<String, ImageBitmap>(120)
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private fun normalize(url: String): String =
        if (url.startsWith("http://")) "https://" + url.removePrefix("http://") else url

    /** 同步查内存缓存：让刚进入组合的图片直接命中、零延迟显示 */
    fun peek(url: String): ImageBitmap? {
        if (url.isBlank() || !url.startsWith("http")) return null
        return cache.get(normalize(url))
    }

    /** 预取：在 IO 线程顺序拉取，写进同一个 LruCache，展开时直接命中 */
    fun prefetch(url: String) {
        if (url.isBlank() || !url.startsWith("http")) return
        load(url)
    }

    fun load(url: String): ImageBitmap? {
        if (url.isBlank() || !url.startsWith("http")) return null
        // App 关了明文流量，旧封面偶尔是 http://，统一升成 https
        val u = normalize(url)
        cache.get(u)?.let { return it }
        return try {
            val req = Request.Builder().url(u)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) RimuToolbox/0.2.3")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
                val img = bmp.asImageBitmap()
                cache.put(u, img)
                img
            }
        } catch (e: Exception) {
            null
        }
    }
}

/**
 * 角色头像：0.2.3 起**只用正脸图标**。
 * GenshinMeta 里存的是 Enka 的 SideIconName（UI_AvatarIcon_Side_XXX），
 * 去掉 `_Side_` 即正脸资源名 UI_AvatarIcon_XXX；
 * 按 enka.network → ambr.top → yatta.moe 依次回退，不再请求侧脸图。
 */
@Composable
fun AvatarIcon(
    iconName: String,
    name: String,
    size: Dp = 46.dp,
) {
    val front = remember(iconName) { iconName.replace("_Side_", "_") }
    val urls = remember(front) {
        listOf(
            "https://enka.network/ui/$front.png",
            "https://api.ambr.top/assets/UI/$front.png",
            "https://gi.yatta.moe/assets/UI/$front.png",
        )
    }
    var bmp by remember(front) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(front) {
        bmp = withContext(Dispatchers.IO) {
            urls.firstNotNullOfOrNull { BitmapLoader.load(it) }
        }
    }

    val shape = RoundedCornerShape(12.dp)
    Box(modifier = Modifier.size(size).clip(shape), contentAlignment = Alignment.Center) {
        if (bmp != null) {
            Image(
                bitmap = bmp!!,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(shape),
            )
        } else {
            Box(
                modifier = Modifier.size(size)
                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(name.take(1), fontSize = 18.sp, color = MiuixTheme.colorScheme.primary)
            }
        }
    }
}

/** 通用远程图片：加载成功显示图片，失败 / 无 URL 显示调用方给的占位 */
@Composable
fun RemoteImage(
    url: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    contentDescription: String? = null,
    placeholder: @Composable () -> Unit,
) {
    // 0.2.9：初始值直接查缓存。首页已预取过全部 8 张封面，
    // 展开剩下 6 条时这里立刻命中，不再"展开后才开始加载"。
    var bmp by remember(url) { mutableStateOf(BitmapLoader.peek(url)) }
    LaunchedEffect(url) {
        if (bmp == null) bmp = withContext(Dispatchers.IO) { BitmapLoader.load(url) }
    }
    if (bmp != null) {
        Image(
            bitmap = bmp!!,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier,
        )
    } else {
        placeholder()
    }
}
