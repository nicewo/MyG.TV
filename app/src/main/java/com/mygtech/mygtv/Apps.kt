package com.mygtech.mygtv

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.Drawable

const val ART_W = 480
const val ART_H = 270

class App(val pkg: String, val label: String, val intent: Intent, val art: Bitmap, val accent: Int)

/** Favori sırası ve gizlenen uygulamalar. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)

    private val defaults = listOf(
        "com.google.android.youtube.tv",
        "com.mygtech.orbit",
        "com.netflix.ninja",
        "com.disney.disneyplus",
        "com.amazon.amazonvideo.livingroom",
        "com.wbd.stream",
        "com.trt.tabii.android",
    )

    var favorites: List<String>
        get() = prefs.getString("favorites", null)?.split(',')?.filter { it.isNotEmpty() } ?: defaults
        set(value) = prefs.edit().putString("favorites", value.joinToString(",")).apply()

    /** Kilitli uygulama paketleri ve HDMI giriş kimlikleri. */
    var locked: Set<String>
        get() = prefs.getStringSet("locked", emptySet())!!.toSet()
        set(value) {
            val edit = prefs.edit().putStringSet("locked", value)
            if (value.isEmpty()) edit.remove("pin") // son kilit kalkınca PIN de silinir
            edit.apply()
        }

    var pin: String?
        get() = prefs.getString("pin", null)
        set(value) = prefs.edit().putString("pin", value).apply()

    var hidden: Set<String>
        get() = prefs.getStringSet("hidden", emptySet())!!.toSet()
        set(value) = prefs.edit().putStringSet("hidden", value).apply()
}

/** Arka planda çağrılır: paket listesi, banner'lar ve vurgu renkleri. */
fun loadApps(context: Context, cache: MutableMap<String, App>): List<App> {
    val pm = context.packageManager
    val found = LinkedHashMap<String, App>()
    for (category in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
        val query = Intent(Intent.ACTION_MAIN).addCategory(category)
        for (info in pm.queryIntentActivities(query, 0)) {
            val activity = info.activityInfo
            val pkg = activity.packageName
            if (pkg == context.packageName || pkg in found) continue
            found[pkg] = cache.getOrPut("$pkg/${activity.name}") {
                val label = info.loadLabel(pm).toString()
                val banner = activity.loadBanner(pm) ?: activity.applicationInfo.loadBanner(pm)
                val art = if (banner != null) bannerArt(banner) else iconArt(info.loadIcon(pm), label)
                val intent = Intent(Intent.ACTION_MAIN)
                    .addCategory(category)
                    .setClassName(pkg, activity.name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                App(pkg, label, intent, art, accentOf(art))
            }
        }
    }
    return found.values.sortedBy { it.label.lowercase() }
}

private fun bannerArt(banner: Drawable): Bitmap {
    val bitmap = Bitmap.createBitmap(ART_W, ART_H, Bitmap.Config.ARGB_8888)
    banner.setBounds(0, 0, ART_W, ART_H)
    banner.draw(Canvas(bitmap))
    return bitmap
}

/** Banner'ı olmayan uygulamalar için ikon + isimden kart üretir. */
private fun iconArt(icon: Drawable, label: String): Bitmap {
    val bitmap = Bitmap.createBitmap(ART_W, ART_H, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = LinearGradient(0f, 0f, ART_W.toFloat(), ART_H.toFloat(),
        0xFF26344A.toInt(), 0xFF111826.toInt(), Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, ART_W.toFloat(), ART_H.toFloat(), paint)
    paint.shader = null
    val size = 132
    icon.setBounds((ART_W - size) / 2, 38, (ART_W + size) / 2, 38 + size)
    icon.draw(canvas)
    paint.color = Color.WHITE
    paint.textSize = 38f
    paint.textAlign = Paint.Align.CENTER
    var text = label
    while (text.length > 1 && paint.measureText(text) > ART_W - 40) text = text.dropLast(2) + "…"
    canvas.drawText(text, ART_W / 2f, 228f, paint)
    return bitmap
}

/** Baskın ton: canlı pikseller renk dilimlerine ayrılır, en ağır dilimin ortalaması alınır. */
fun accentOf(art: Bitmap): Int {
    val weight = FloatArray(24)
    val red = FloatArray(24); val green = FloatArray(24); val blue = FloatArray(24)
    val hsv = FloatArray(3)
    for (x in 0 until art.width step 12) for (y in 0 until art.height step 12) {
        val c = art.getPixel(x, y)
        Color.colorToHSV(c, hsv)
        if (hsv[1] < 0.25f || hsv[2] < 0.15f) continue // gri, beyaz, siyah renk sayılmaz
        val bin = (hsv[0] / 15f).toInt() % 24
        val w = hsv[1] * hsv[2]
        weight[bin] += w
        red[bin] += Color.red(c) * w; green[bin] += Color.green(c) * w; blue[bin] += Color.blue(c) * w
    }
    var best = 0
    for (i in 1 until 24) if (weight[i] > weight[best]) best = i
    if (weight[best] < 1f) return 0xFF5A6270.toInt() // renksiz görsel: füme
    Color.colorToHSV(Color.rgb((red[best] / weight[best]).toInt(), (green[best] / weight[best]).toInt(),
        (blue[best] / weight[best]).toInt()), hsv)
    hsv[1] = hsv[1].coerceAtLeast(0.55f)
    hsv[2] = hsv[2].coerceIn(0.6f, 0.95f)
    return Color.HSVToColor(hsv)
}
