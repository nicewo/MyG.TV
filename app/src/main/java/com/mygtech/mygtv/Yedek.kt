package com.mygtech.mygtv

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.Color
import android.view.Gravity
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

private const val MAX_BYTES = 64 * 1024

/** Yedeğe giren ayarlar. PIN ve kilit listesi bilerek yoktur. */
data class Yedek(val favorites: List<String>, val hidden: Set<String>, val city: City?) {
    /** JSON → gzip → URL güvenli Base64. org.json birim testlerinde çalışmadığı için JSON elle yazılır. */
    fun encode(): String = pack(json())

    fun json(): String {
        val place = city?.let { ",\"city\":{\"name\":${quote(it.name)},\"lat\":${it.lat},\"lon\":${it.lon}}" }.orEmpty()
        return "{\"v\":1,\"favorites\":${array(favorites)},\"hidden\":${array(hidden)}$place}"
    }

    companion object {
        fun pack(text: String): String {
            val bytes = ByteArrayOutputStream()
            GZIPOutputStream(bytes).use { it.write(text.toByteArray()) }
            return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray())
        }

        /** Kod bozuk, eksik ya da tanınmayan biçimdeyse null döner. */
        fun decode(code: String): Yedek? = runCatching {
            val packed = Base64.getUrlDecoder().decode(code.filterNot { it.isWhitespace() })
            val out = ByteArrayOutputStream()
            GZIPInputStream(packed.inputStream()).use { input ->
                val buffer = ByteArray(4096)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    require(out.size() <= MAX_BYTES)
                }
            }
            val root = Json(out.toString("UTF-8")).document() as Map<*, *>
            require(root["v"] == 1.0)
            fun list(key: String) = (root[key] as List<*>).map { (it as String).also { s -> require(s.isNotEmpty() && ',' !in s) } }
            val city = root["city"]?.let {
                val c = it as Map<*, *>
                val lat = c["lat"] as Double
                val lon = c["lon"] as Double
                require(lat in -90.0..90.0 && lon in -180.0..180.0)
                City(c["name"] as String, "", lat, lon)
            }
            Yedek(list("favorites"), list("hidden").toSet(), city)
        }.getOrNull()

        private fun array(items: Collection<String>) = items.joinToString(",", "[", "]") { quote(it) }

        private fun quote(s: String) = buildString {
            append('"')
            for (ch in s) when {
                ch == '"' || ch == '\\' -> append('\\').append(ch)
                ch < ' ' -> append("\\u%04x".format(ch.code))
                else -> append(ch)
            }
            append('"')
        }
    }
}

/** Yalnız [Yedek.json] çıktısını okuyacak kadar JSON: nesne, dizi, metin, sayı. Hata olursa fırlatır. */
private class Json(private val text: String) {
    private var at = 0
    private var depth = 0

    fun document(): Any = value().also { require(at == text.length) }

    private fun value(): Any {
        require(++depth <= 4)
        val result: Any = when (text[at]) {
            '{' -> LinkedHashMap<String, Any>().also { map ->
                items('}') { val key = string(); expect(':'); map[key] = value() }
            }
            '[' -> ArrayList<Any>().also { list -> items(']') { list += value() } }
            '"' -> string()
            else -> {
                val start = at
                while (at < text.length && text[at] in "+-.0123456789eE") at++
                text.substring(start, at).toDouble()
            }
        }
        depth--
        return result
    }

    private fun items(end: Char, item: () -> Unit) {
        at++
        if (text[at] == end) { at++; return }
        while (true) {
            item()
            if (text[at] == end) { at++; return }
            expect(',')
        }
    }

    private fun expect(ch: Char) { require(text[at++] == ch) }

    private fun string(): String {
        expect('"')
        val out = StringBuilder()
        while (true) {
            val ch = text[at++]
            if (ch == '"') return out.toString()
            if (ch != '\\') { out.append(ch); continue }
            val next = text[at++]
            if (next == 'u') { out.append(text.substring(at, at + 4).toInt(16).toChar()); at += 4 }
            else { require(next == '"' || next == '\\'); out.append(next) }
        }
    }
}

private const val THEME = android.R.style.Theme_DeviceDefault_Dialog_Alert
private const val NOTE = "PIN ve kilit listesi yedeğe girmez."

internal fun qr(text: String, size: Int): Bitmap {
    val bits = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 4))
    val pixels = IntArray(size * size) { if (bits[it % size, it / size]) Color.BLACK else Color.WHITE }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}

/** Yedek kodunu QR olarak gösterir. */
fun showBackup(a: Activity, store: Store, weather: WeatherSource) {
    val density = a.resources.displayMetrics.density
    val size = (320 * density).toInt()
    val image = runCatching { qr(Yedek(store.favorites, store.hidden, weather.city).encode(), size) }.getOrNull()
        ?: return Toast.makeText(a, "Yedek QR koda sığmadı", Toast.LENGTH_SHORT).show()
    val box = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        val pad = (16 * density).toInt()
        setPadding(pad, pad, pad, 0)
        addView(ImageView(a).apply { setImageBitmap(image) }, LinearLayout.LayoutParams(size, size))
        addView(TextView(a).apply { text = NOTE; gravity = Gravity.CENTER; setPadding(0, pad, 0, 0) })
    }
    AlertDialog.Builder(a, THEME).setTitle("Yedekle").setView(box).setPositiveButton("Tamam", null).show()
}

/** Yapıştırılan kodu doğrular; geçerli değilse hiçbir ayar değişmez. */
fun askRestore(a: Activity, store: Store, weather: WeatherSource, done: () -> Unit) {
    val input = EditText(a).apply {
        hint = "Yedek kodunu yapıştırın"; setSingleLine()
        val pad = (20 * a.resources.displayMetrics.density).toInt()
        setPadding(pad, pad, pad, pad)
    }
    val dialog = AlertDialog.Builder(a, THEME).setTitle("Geri yükle").setMessage(NOTE).setView(input)
        .setPositiveButton("Geri yükle", null).setNegativeButton("Vazgeç", null).create()
    dialog.show()
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        val backup = Yedek.decode(input.text.toString())
        if (backup == null) {
            Toast.makeText(a, "Kod geçersiz", Toast.LENGTH_SHORT).show()
            return@setOnClickListener
        }
        store.favorites = backup.favorites
        store.hidden = backup.hidden
        backup.city?.let { weather.city = it }
        dialog.dismiss()
        Toast.makeText(a, "Geri yüklendi", Toast.LENGTH_SHORT).show()
        done()
    }
}
