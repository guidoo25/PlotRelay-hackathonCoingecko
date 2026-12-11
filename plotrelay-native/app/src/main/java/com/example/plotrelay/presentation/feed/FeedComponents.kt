package com.example.plotrelay

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private val avatarBitmapCache = LruCache<String, ImageBitmap>(64)

internal suspend fun decodeAvatarBitmap(source: String): ImageBitmap? {
    val trimmed = source.trim()
    if (trimmed.isBlank()) return null
    avatarBitmapCache.get(trimmed)?.let { return it }
    val decoded = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = when {
                trimmed.startsWith("data:image/") -> {
                    val comma = trimmed.indexOf(',')
                    if (comma < 0) return@runCatching null
                    Base64.decode(trimmed.substring(comma + 1), Base64.DEFAULT)
                }
                trimmed.startsWith("https://") || trimmed.startsWith("http://") -> {
                    val conn = (URL(trimmed).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 5000
                        readTimeout = 5000
                    }
                    try {
                        if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                        conn.inputStream.use { it.readBytes() }
                    } finally {
                        conn.disconnect()
                    }
                }
                else -> null
            } ?: return@runCatching null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
    if (decoded != null) avatarBitmapCache.put(trimmed, decoded)
    return decoded
}

@Composable
internal fun Avatar(
    name: String,
    size: Int = 38,
    index: Int = 0,
    avatarUrl: String? = null,
) {
    val cleanUrl = avatarUrl?.takeIf { it.isNotBlank() && it != "null" }
    val bitmap by produceState<ImageBitmap?>(initialValue = cleanUrl?.let { avatarBitmapCache.get(it) }, cleanUrl) {
        value = if (cleanUrl == null) null else decodeAvatarBitmap(cleanUrl)
    }
    val color = listOf(Color(0xFFC2D8BE), Color(0xFFDDD0F4), Color(0xFFFFDAB3))[index % 3]
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size.dp).clip(CircleShape),
        )
    } else {
        Box(
            Modifier.size(size.dp).background(color, CircleShape).padding(3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                name.filter { it.isLetter() }.take(2).uppercase(),
                fontSize = (size * .30).sp,
                color = Ink,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
internal fun panelTitle(post: JSONObject): String =
    if (post.has("demoTitleResource")) tr(post.getInt("demoTitleResource"))
    else post.optString("title")
