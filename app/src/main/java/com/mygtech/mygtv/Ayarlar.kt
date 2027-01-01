package com.mygtech.mygtv

import android.content.Context
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Karşılama yazıları ve ekran öğelerinin ayarı. "home" tercihlerinde tek anahtarda JSON olarak durur.
 * Boş karşılama yazısı yerleşik yazı demektir. PIN ve kilitler burada tutulmaz.
 */
data class Ayarlar(
    val gece: String = "", val sabah: String = "", val gunduz: String = "", val aksam: String = "",
    val devam: Boolean = true, val oneriler: Boolean = true,
    val fisek: Boolean = true, val mahya: Boolean = true, val sayac: Boolean = true,
    val cerceve: Boolean = true, val resimDk: Int = 30,
) {
    /** [saat] (0-23) için karşılama yazısı. */
    fun karsilama(saat: Int) = when (saat) {
        in 5..10 -> sabah.ifBlank { "Günaydın" }
        in 11..17 -> gunduz.ifBlank { "İyi günler" }
        in 18..22 -> aksam.ifBlank { "İyi akşamlar" }
        else -> gece.ifBlank { "İyi geceler" }
    }

    /** Sınırları uygular. */
    fun duzelt() = copy(gece = kirp(gece), sabah = kirp(sabah), gunduz = kirp(gunduz), aksam = kirp(aksam), resimDk = resimDk.coerceIn(1, 1440))

    fun json(): String = JSONObject()
        .put("gece", gece).put("sabah", sabah).put("gunduz", gunduz).put("aksam", aksam)
        .put("devam", devam).put("oneriler", oneriler)
        .put("fisek", fisek).put("mahya", mahya).put("sayac", sayac)
        .put("cerceve", cerceve).put("resimDk", resimDk)
        .toString()

    companion object {
        private const val ANAHTAR = "ayarlar"
        private const val YAZI_SINIRI = 60

        @Volatile private var onbellek: Ayarlar? = null
        private val dinleyiciler = CopyOnWriteArrayList<(Ayarlar) -> Unit>()

        private fun kirp(s: String): String {
            val kisa = s.trim().take(YAZI_SINIRI)
            return if (kisa.isNotEmpty() && kisa.last().isHighSurrogate()) kisa.dropLast(1) else kisa
        }

        /** Eksik ya da türü yanlış alan varsayılanı alır, bilinmeyen alan yok sayılır, bozuk metin varsayılanları verir. */
        fun coz(metin: String?): Ayarlar {
            val o = runCatching { JSONObject(metin!!) }.getOrNull() ?: return Ayarlar()
            val v = Ayarlar()
            fun yazi(k: String, d: String) = o.opt(k) as? String ?: d
            fun acik(k: String, d: Boolean) = o.opt(k) as? Boolean ?: d
            return Ayarlar(
                yazi("gece", v.gece), yazi("sabah", v.sabah), yazi("gunduz", v.gunduz), yazi("aksam", v.aksam),
                acik("devam", v.devam), acik("oneriler", v.oneriler),
                acik("fisek", v.fisek), acik("mahya", v.mahya), acik("sayac", v.sayac),
                acik("cerceve", v.cerceve),
                (o.opt("resimDk") as? Number)?.toLong()?.coerceIn(1L, 1440L)?.toInt() ?: v.resimDk,
            ).duzelt()
        }

        private fun tercihler(context: Context) = context.applicationContext.getSharedPreferences("home", Context.MODE_PRIVATE)

        /** Her karede çağrılabilir; ilk okumadan sonra bellekten gelir. */
        fun oku(context: Context): Ayarlar = onbellek ?: coz(tercihler(context).getString(ANAHTAR, null)).also { onbellek = it }

        /** Ayarı değiştirmenin tek yolu. Dinleyiciler çağıran iş parçacığında haberdar edilir. */
        fun kaydet(context: Context, ayar: Ayarlar) {
            val yeni = ayar.duzelt()
            tercihler(context).edit().putString(ANAHTAR, yeni.json()).apply()
            onbellek = yeni
            dinleyiciler.forEach { it(yeni) }
        }

        fun dinle(dinleyici: (Ayarlar) -> Unit) { dinleyiciler += dinleyici }
        fun birak(dinleyici: (Ayarlar) -> Unit) { dinleyiciler -= dinleyici }
    }
}
