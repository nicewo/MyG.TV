package com.mygtech.mygtv

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.FrameLayout
import android.widget.ImageView
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.MonthDay
import java.util.UUID

/** [gun] "AA-GG" biçimindedir; verilmişse o gün yalnız o güne ait resimler görünür. */
data class Resim(val id: String, val gun: String? = null)

/**
 * Aile resimleri: [klasor] altında `<id>.webp` dosyaları ve sırayı tutan `sira.json`.
 * Dosya adını burası üretir. [cevir] gelen veriyi saklanacak WebP'ye çevirir, resim değilse null döner.
 */
class Resimler(private val klasor: File, private val cevir: (ByteArray) -> ByteArray? = ::webpYap) {
    private val dizin get() = File(klasor, "sira.json")

    private fun kok() = runCatching { JSONObject(dizin.readText()) }.getOrNull() ?: JSONObject()

    fun liste(): List<Resim> = synchronized(KILIT) {
        val dizi = kok().optJSONArray("resimler") ?: JSONArray()
        (0 until dizi.length()).mapNotNull { i ->
            val o = dizi.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id")
            if (!ID.matches(id) || !File(klasor, "$id.webp").isFile) null
            else Resim(id, if (o.isNull("gun")) null else o.optString("gun"))
        }
    }

    private fun yaz(liste: List<Resim>, aktarilan: Long = kok().optLong("aktarilan")) {
        val dizi = JSONArray(liste.map { JSONObject().put("id", it.id).put("gun", it.gun ?: JSONObject.NULL) })
        klasor.mkdirs()
        val gecici = File(klasor, "sira.tmp")
        gecici.writeText(JSONObject().put("aktarilan", aktarilan).put("resimler", dizi).toString())
        Files.move(gecici.toPath(), dizin.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    fun json(): String = JSONArray(liste().map { JSONObject().put("id", it.id).put("gun", it.gun ?: JSONObject.NULL) }).toString()

    /** Yalnız listedeki bir kimlik dosyaya dönüşür; istemciden yol alınmaz. */
    fun dosya(id: String): File {
        require(liste().any { it.id == id }) { "Resim bulunamadı" }
        return File(klasor, "$id.webp")
    }

    fun ekle(veri: ByteArray): Resim = synchronized(KILIT) {
        val eski = liste()
        require(eski.size < EN_COK) { "En çok $EN_COK resim yüklenebilir" }
        val webp = requireNotNull(cevir(veri)) { "Dosya bir resim değil" }
        val resim = Resim(UUID.randomUUID().toString().replace("-", ""))
        klasor.mkdirs()
        File(klasor, "${resim.id}.webp").writeBytes(webp)
        yaz(eski + resim)
        resim
    }

    /** Sırayı ve günleri değiştirir; [yeni] var olan resimlerin tamamını birer kez içermelidir. */
    fun sirala(yeni: List<Resim>) = synchronized(KILIT) {
        require(yeni.map { it.id }.sorted() == liste().map { it.id }.sorted()) { "Resim listesi değişmiş; sayfayı yenileyin" }
        require(yeni.all { r -> r.gun == null || GUN.matches(r.gun) && runCatching { MonthDay.parse("--${r.gun}") }.isSuccess }) { "Geçersiz tarih" }
        yaz(yeni)
    }

    fun sil(id: String) = synchronized(KILIT) {
        val dosya = dosya(id)
        yaz(liste().filter { it.id != id })
        dosya.delete()
        Unit
    }

    /** O güne ayrılmış resim varsa yalnız onlar, yoksa bütün liste. */
    fun secim(bugun: MonthDay): List<Resim> {
        val hepsi = liste()
        val gun = "%02d-%02d".format(java.util.Locale.ROOT, bugun.monthValue, bugun.dayOfMonth)
        return hepsi.filter { it.gun == gun }.ifEmpty { hepsi }
    }

    /**
     * Eski `wallpaper.webp` ile adb ile bırakılan resmi listenin başına alır. Son aktarımdan yeni olan alınır;
     * böylece panelden silinen resim geri gelmez. adb resmi hep aynı yere yazılır.
     */
    fun aktar(eski: File, adb: File, simdi: Long = System.currentTimeMillis()) = synchronized(KILIT) {
        val son = kok().optLong("aktarilan")
        val kaynak = listOf(eski, adb).filter { it.canRead() && it.lastModified() > son }.maxByOrNull { it.lastModified() }
            ?: return@synchronized
        val id = if (kaynak == adb) "adb" else "ilk"
        val liste = liste()
        if (liste.size >= EN_COK && liste.none { it.id == id }) return@synchronized
        val webp = runCatching { cevir(kaynak.readBytes()) }.getOrNull()
        if (webp != null) {
            klasor.mkdirs()
            File(klasor, "$id.webp").writeBytes(webp)
        }
        val yeni = if (webp == null || liste.any { it.id == id }) liste else listOf(Resim(id)) + liste
        yaz(yeni, simdi)
        if (webp != null) eski.delete()
    }

    companion object {
        const val EN_COK = 30
        const val GOVDE_SINIRI = 6 * 1024 * 1024
        private val ID = Regex("[a-z0-9]+")
        private val GUN = Regex("\\d\\d-\\d\\d")
        private val KILIT = Any()

        fun ac(context: Context) = Resimler(File(context.filesDir, "resimler"))

        /** [dk] dakikada bir sıradaki resme geçer. */
        fun sirada(liste: List<Resim>, simdi: Long, dk: Int): Resim? =
            if (liste.isEmpty()) null else liste[((simdi / (dk * 60_000L)) % liste.size).toInt()]
    }
}

/** Önce yalnız boyut okunur; çözülen resim [en]x[boy] kutusuna sığar. Resim değilse null. */
fun resimCoz(veri: ByteArray, en: Int = 1920, boy: Int = 1080): Bitmap? {
    val secenek = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(veri, 0, veri.size, secenek)
    if (secenek.outWidth <= 0 || secenek.outHeight <= 0) return null
    var ornek = 1
    while (secenek.outWidth / (ornek * 2) >= en || secenek.outHeight / (ornek * 2) >= boy) ornek *= 2
    secenek.inJustDecodeBounds = false
    secenek.inSampleSize = ornek
    val resim = BitmapFactory.decodeByteArray(veri, 0, veri.size, secenek) ?: return null
    val oran = minOf(en.toFloat() / resim.width, boy.toFloat() / resim.height)
    if (oran >= 1f) return resim
    return Bitmap.createScaledBitmap(resim, maxOf(1, (resim.width * oran).toInt()), maxOf(1, (resim.height * oran).toInt()), true)
}

@Suppress("DEPRECATION")
private fun webp(resim: Bitmap) = ByteArrayOutputStream().also { resim.compress(Bitmap.CompressFormat.WEBP, 88, it) }.toByteArray()

private fun webpYap(veri: ByteArray): ByteArray? = resimCoz(veri)?.let(::webp)

/** Panel listesi için küçük resim. */
fun kucukResim(dosya: File): ByteArray? = resimCoz(dosya.readBytes(), 320, 180)?.let(::webp)

/** Ana ekrandaki çerçeve: yeni resim eskisinin üstünde yumuşakça belirir; bellekte en çok iki resim durur. */
class CerceveGorunumu(context: Context, private val en: Int) : FrameLayout(context) {
    fun goster(resim: Bitmap?) {
        if (resim == null) return removeAllViews()
        while (childCount > 1) removeViewAt(0)
        layoutParams = layoutParams.apply { height = en * resim.height / resim.width }
        val yeni = ImageView(context).apply { setImageBitmap(resim); scaleType = ImageView.ScaleType.CENTER_CROP; alpha = 0f }
        addView(yeni, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        yeni.animate().alpha(1f).setDuration(1200).withEndAction { while (childCount > 1) removeViewAt(0) }.start()
    }
}
