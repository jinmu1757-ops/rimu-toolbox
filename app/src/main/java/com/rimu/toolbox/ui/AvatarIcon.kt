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
import java.util.concurrent.TimeUnit
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 角色图标加载（0.2.2）。
 *
 * 不引入 Coil 等新依赖，直接复用项目已有的 OkHttp：
 * 按 enka.network → ambr.top → yatta.moe 顺序回退下载 PNG，
 * 内存 LruCache 缓存，失败时显示角色名首字占位。
 */
private object AvatarIconLoader {
    private val cache = LruCache<String, ImageBitmap>(120)
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    /** SideIconName 形如 UI_AvatarIcon_Side_Ayaka */
    private fun urls(icon: String): List<String> {
        val front = icon.replace("_Side_", "_")
        return listOf(
            "https://enka.network/ui/$icon.png",
            "https://api.ambr.top/assets/UI/$icon.png",
            "https://gi.yatta.moe/assets/UI/$icon.png",
            "https://enka.network/ui/$front.png",
            "https://api.ambr.top/assets/UI/$front.png",
        )
    }

    fun load(icon: String): ImageBitmap? {
        if (icon.isBlank()) return null
        cache.get(icon)?.let { return it }
        for (u in urls(icon)) {
            try {
                val req = Request.Builder().url(u)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) RimuToolbox/0.2.2")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val bytes = resp.body?.bytes() ?: return@use
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@use
                    val img = bmp.asImageBitmap()
                    cache.put(icon, img)
                    return img
                }
            } catch (e: Exception) {
                // 换下一个 CDN
            }
        }
        return null
    }
}

@Composable
fun AvatarIcon(
    iconName: String,
    name: String,
    size: Dp = 46.dp,
) {
    var bmp by remember(iconName) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(iconName) {
        bmp = withContext(Dispatchers.IO) { AvatarIconLoader.load(iconName) }
    }

    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier.size(size).clip(shape),
        contentAlignment = Alignment.Center,
    ) {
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
                Text(
                    name.take(1),
                    fontSize = 18.sp,
                    color = MiuixTheme.colorScheme.primary,
                )
            }
        }
    }
}
