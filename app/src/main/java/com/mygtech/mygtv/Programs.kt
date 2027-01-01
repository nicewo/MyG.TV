package com.mygtech.mygtv

import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import android.widget.ImageView
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Uygulamaların Android TV veritabanına yazdığı bir içerik. */
data class Program(
    val pkg: String,
    val title: String,
    val description: String,
    val image: String,
    val intentUri: String,
    val progress: Float,
    val engaged: Long,
)

class Feed(val watchNext: List<Program>, val suggestions: List<Program>)

/** Arka planda çağrılır. İzin yoksa veya sağlayıcı hata verirse boş döner. */
fun loadFeed(context: Context): Feed {
    val watchNext = query(context, "watch_next_program")
        .sortedByDescending { it.engaged }
        .take(20)
    // Tek uygulama sırayı doldurmasın: her uygulamadan sırayla birer tane.
    // TV Browser "öneri" diye yer imi yayınlıyor; içerik değil.
    val perApp = query(context, "preview_program").filter { it.pkg != "com.internet.tvbrowser" }.groupBy { it.pkg }.values.map { it.take(8) }
    val suggestions = (0 until 8).flatMap { i -> perApp.mapNotNull { it.getOrNull(i) } }.take(30)
    return Feed(watchNext, suggestions)
}

private fun query(context: Context, table: String): List<Program> = try {
    val result = ArrayList<Program>()
    context.contentResolver.query(Uri.parse("content://android.media.tv/$table"), null, null, null, null)?.use { c ->
        while (c.moveToNext()) {
            if (c.text("browsable") == "0" && table == "watch_next_program") continue // kullanıcı kaldırmış
            val title = c.text("title")
            val image = c.text("poster_art_uri").ifEmpty { c.text("thumbnail_uri") }
            val intent = c.text("intent_uri")
            if (title.isEmpty() || image.isEmpty() || intent.isEmpty()) continue
            val duration = c.text("duration_millis").toFloatOrNull() ?: 0f
            val position = c.text("last_playback_position_millis").toFloatOrNull() ?: 0f
            result += Program(
                pkg = c.text("package_name"),
                title = title,
                description = c.text("short_description").ifEmpty { c.text("episode_title") },
                image = image,
                intentUri = intent,
                progress = if (duration > 0f) (position / duration).coerceIn(0f, 1f) else 0f,
                engaged = c.text("last_engagement_time_utc_millis").toLongOrNull() ?: 0L,
            )
        }
    }
    result
} catch (e: Exception) {
    emptyList()
}

private fun Cursor.text(column: String): String {
    val index = getColumnIndex(column)
    return if (index < 0) "" else getString(index).orEmpty()
}

/**
 * Başka uygulamanın yazdığı intent yalnızca o uygulamayı açabilir;
 * başka pakete yönlendiriyorsa veya izin bayrağı taşıyorsa kullanılmaz.
 */
fun programIntent(program: Program): Intent? = try {
    val intent = Intent.parseUri(program.intentUri, Intent.URI_INTENT_SCHEME)
    if (intent.component?.packageName.let { it != null && it != program.pkg }) null
    else intent.apply {
        selector = null
        clipData = null
        setPackage(program.pkg)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
} catch (e: Exception) {
    null
}

/** Küçük, bellek sınırlı resim yükleyici. */
class Images(private val context: Context, private val maxWidth: Int = ART_W) {
    private val pool = Executors.newFixedThreadPool(2)
    private val memory = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun load(url: String, view: ImageView, done: (Bitmap) -> Unit) {
        memory.get(url)?.let { done(it); return }
        pool.execute {
            val bitmap = memory.get(url) ?: decode(url)?.also { memory.put(url, it) } ?: return@execute
            view.post { done(bitmap) }
        }
    }

    fun close() = pool.shutdownNow()

    private fun read(url: String): ByteArray? {
        val uri = Uri.parse(url)
        return when (uri.scheme) {
            "https", "http" -> (URL(url).openConnection() as HttpURLConnection).run {
                connectTimeout = 8000
                readTimeout = 8000
                useCaches = true
                try { inputStream.use { it.readBytes() } } finally { disconnect() }
            }
            "content", "android.resource" -> context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            else -> null
        }
    }

    private fun decode(url: String): Bitmap? = try {
        read(url)?.let { bytes ->
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.let {
                if (it.width <= maxWidth) it
                else Bitmap.createScaledBitmap(it, maxWidth, it.height * maxWidth / it.width, true)
            }
        }
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }
}
