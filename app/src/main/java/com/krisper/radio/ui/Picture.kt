package com.krisper.radio.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import com.krisper.radio.Http
import com.krisper.radio.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.URI

/** Image from the web, kept in the cache, or from a file; without one the initials on a color. */
@Composable
fun Picture(url: String, name: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    var image by remember(url) { mutableStateOf(Images.ready(url)) }
    LaunchedEffect(url) {
        if (image == null && url.isNotEmpty()) image = withContext(Dispatchers.IO) { Images.load(context, url) }
    }
    val bitmap = image
    if (bitmap != null) {
        // Logos are often transparent and made for a light background.
        Image(bitmap, contentDescription = null, modifier.background(Color.White), contentScale = ContentScale.Fit)
        return
    }
    val hue = (name.hashCode() and 0xffff) % 360f
    BoxWithConstraints(modifier.background(Color.hsv(hue, 0.55f, 0.45f)), contentAlignment = Alignment.Center) {
        val size = with(LocalDensity.current) { (maxWidth * 0.36f).toSp() }
        Text(initials(name), color = Color.White, fontSize = size, lineHeight = size, fontWeight = FontWeight.SemiBold)
    }
}

internal fun initials(name: String): String =
    name.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "?" }

private object Images {
    private const val MAX_PX = 600
    private val memory = object : LruCache<String, ImageBitmap>(48 shl 20) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun ready(url: String): ImageBitmap? = if (url.isEmpty()) null else memory.get(url)

    /** Null for anything that is not a readable image (SVG included). Blocking. */
    fun load(context: Context, url: String): ImageBitmap? {
        val file = if (url.startsWith("file:")) File(URI(url)) else File(context.cacheDir, "images/${Updater.sha256(url.toByteArray())}")
        try {
            if (!file.exists()) {
                val body = Http.get(url, timeoutMs = 10_000).expectOk().body
                file.parentFile?.mkdirs()
                file.writeBytes(body)
            }
        } catch (_: IOException) {
            return null
        } catch (_: IllegalArgumentException) {
            // The directory is edited by hand: broken addresses do occur.
            return null
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val scale = BitmapFactory.Options().apply {
            inSampleSize = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / inSampleSize > MAX_PX * 2) inSampleSize *= 2
        }
        return BitmapFactory.decodeFile(file.path, scale)?.asImageBitmap()?.also { memory.put(url, it) }
    }
}
