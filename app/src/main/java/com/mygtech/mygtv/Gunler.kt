package com.mygtech.mygtv

import android.icu.util.IslamicCalendar
import android.icu.util.TimeZone
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

enum class Tur { KANDIL, BAYRAM, AREFE, ANMA, RAMAZAN, MILLI, AILE }

/**
 * [yil] null ise her yıl yinelenir. [tahmini] olan kayıt kullanıcı onaylayana kadar ekranda görünmez.
 * [bas] doğum ya da evlilik yılıdır; [yazi] içindeki `{n}` bununla hesaplanır.
 */
data class OzelGun(
    val id: String, val ad: String, val tur: Tur, val ay: Int, val gun: Int, val yil: Int?, val sure: Int,
    val yazi: String, val mahya: String?, val fisek: Boolean, val acik: Boolean = true, val tahmini: Boolean = false,
    val bas: Int? = null,
) {
    /** Başlangıç günleri: tarihli kayıtta tek gün, yinelenende [yillar] içindekiler (29 Şubat yalnız artık yılda). */
    fun tarihler(yillar: IntRange): List<LocalDate> =
        (if (yil != null) yil..yil else yillar).mapNotNull { runCatching { LocalDate.of(it, ay, gun) }.getOrNull() }
}

/** Kullanıcının özel günleri: yalnız eklediği, değiştirdiği, kapattığı kayıtlar `gunler.json` içinde durur. */
object Gunler {
    const val DOSYA = "gunler.json"
    const val EN_COK = 200

    fun gecerli(g: OzelGun): Boolean =
        g.id.isNotBlank() && g.id.length <= 64 && g.ad.isNotBlank() && g.ad.length <= 40 && g.yazi.length <= 80 &&
            (g.mahya == null || g.mahya.length <= 40 && Mahya.uymayan(g.mahya).isEmpty()) && g.sure in 1..30 &&
            (g.bas == null && "{n}" !in g.yazi || g.bas != null && g.bas in 1900..2200) &&
            (g.yil == null || g.yil in 1900..2200) && (g.tur != Tur.RAMAZAN || g.yil != null) &&
            runCatching { LocalDate.of(g.yil ?: 2000, g.ay, g.gun) }.isSuccess // yinelenende 29 Şubat geçerli

    /** Ekran yazısı; `{n}` yerine [yil] yılında dolan yaş ya da yıl sayısı gelir. */
    fun yazi(g: OzelGun, yil: Int): String = g.bas?.let { g.yazi.replace("{n}", (yil - it).toString()) } ?: g.yazi

    /** `yil=2029` sorgusundaki yıl; yalnız hazır listenin bitişinden sonrası önerilir. */
    fun oneriYili(sorgu: String): Int {
        val ilk = Din.hazir.maxOf { it.yil ?: 0 } + 1
        val yil = sorgu.split('&').firstOrNull { it.startsWith("yil=") }?.substring(4)?.toIntOrNull()
        return requireNotNull(yil?.takeIf { it in ilk..2200 }) { "Yıl $ilk ile 2200 arasında olmalı" }
    }

    /** Hazır listenin üstüne kullanıcı kayıtları: aynı id değiştirir, yeni id eklenir. */
    fun birlesik(hazir: List<OzelGun>, kullanici: List<OzelGun>): List<OzelGun> {
        val m = LinkedHashMap<String, OzelGun>()
        hazir.forEach { m[it.id] = it }
        kullanici.filter(::gecerli).take(EN_COK).forEach { m[it.id] = it }
        return m.values.toList()
    }

    fun json(list: List<OzelGun>): String = JSONArray().also { a ->
        list.forEach { g ->
            val o = JSONObject().put("id", g.id).put("ad", g.ad).put("tur", g.tur.name.lowercase(java.util.Locale.ROOT))
                .put("ay", g.ay).put("gun", g.gun).put("sure", g.sure).put("yazi", g.yazi)
                .put("fisek", g.fisek).put("acik", g.acik).put("tahmini", g.tahmini)
            g.yil?.let { o.put("yil", it) }
            g.mahya?.let { o.put("mahya", it) }
            g.bas?.let { o.put("bas", it) }
            a.put(o)
        }
    }.toString()

    /** Bozuk metin boş liste verir (hazır liste kalır); hatalı tek kayıt atlanır. */
    fun coz(text: String): List<OzelGun> {
        val a = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            runCatching {
                val o = a.getJSONObject(i)
                OzelGun(
                    o.getString("id"), o.getString("ad"), Tur.valueOf(o.getString("tur").uppercase(java.util.Locale.ROOT)),
                    o.getInt("ay"), o.getInt("gun"), if (o.isNull("yil")) null else o.getInt("yil"), o.getInt("sure"),
                    o.getString("yazi"), if (o.isNull("mahya")) null else o.getString("mahya"), o.getBoolean("fisek"),
                    o.optBoolean("acik", true), o.optBoolean("tahmini", false), if (o.isNull("bas")) null else o.getInt("bas"),
                )
            }.getOrNull()?.takeIf(::gecerli)
        }.take(EN_COK)
    }

    fun oku(dir: File): List<OzelGun> = runCatching { coz(File(dir, DOSYA).readText()) }.getOrDefault(emptyList())

    /** [list] içinden hazır listeden farklı olanları yazar. Geçersiz veya fazla kayıtta hiçbir şey yazmaz. */
    fun kaydet(dir: File, list: List<OzelGun>, hazir: List<OzelGun> = Din.hazir): Boolean {
        val asil = hazir.associateBy { it.id }
        val fark = list.filter { it != asil[it.id] }
        if (fark.size > EN_COK || !fark.all(::gecerli)) return false
        return runCatching {
            val gecici = File(dir, "$DOSYA.tmp").apply { writeText(json(fark)) }
            Files.move(gecici.toPath(), File(dir, DOSYA).toPath(), StandardCopyOption.REPLACE_EXISTING)
        }.isSuccess
    }

    /**
     * Hazır listenin bitişinden sonrası için [yil] miladi yılına düşen dini günler. Umm al-Qura takvimiyle
     * hesaplanır, Diyanet takviminden bir gün sapabilir; hepsi `tahmini` ve kapalıdır.
     */
    fun oner(yil: Int, miladi: (hy: Int, ha: Int, hg: Int) -> LocalDate = ::ummAlQura): List<OzelGun> {
        val out = ArrayList<OzelGun>()
        fun ekle(slug: String, ad: String, tur: Tur, at: LocalDate, sure: Int, yazi: String, mahya: String?, fisek: Boolean = false) {
            if (at.year == yil) out += OzelGun("$slug-$yil-%02d".format(at.monthValue), ad, tur, at.monthValue, at.dayOfMonth, yil, sure, yazi, mahya, fisek, acik = false, tahmini = true)
        }
        fun kandil(slug: String, ad: String, at: LocalDate) = ekle(slug, "$ad Kandili", Tur.KANDIL, at, 1, "$ad Kandiliniz mübarek olsun", "HAYIRLI KANDİLLER")
        fun bayram(slug: String, ad: String, at: LocalDate, sure: Int) {
            ekle("$slug-arefe", "Arefe", Tur.AREFE, at.minusDays(1), 1, "Hayırlı arefeler, yarın bayram", null)
            ekle(slug, "$ad Bayramı", Tur.BAYRAM, at, sure, "$ad Bayramınız mübarek olsun", "İYİ BAYRAMLAR", true)
        }
        val yaklasik = (yil - 622) * 33 / 32
        for (h in yaklasik - 1..yaklasik + 2) {
            ekle("hicri-yilbasi", "Hicri Yılbaşı", Tur.ANMA, miladi(h, 1, 1), 1, "Hicri yeni yılınız mübarek olsun", null)
            ekle("asure", "Aşure Günü", Tur.ANMA, miladi(h, 1, 10), 1, "Aşure Gününüz mübarek olsun", null)
            kandil("mevlid", "Mevlid", miladi(h, 3, 11))
            kandil("regaib", "Regaib", miladi(h, 7, 1).with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY)).minusDays(1))
            kandil("mirac", "Miraç", miladi(h, 7, 26))
            kandil("berat", "Berat", miladi(h, 8, 14))
            ekle("kadir", "Kadir Gecesi", Tur.KANDIL, miladi(h, 9, 26), 1, "Kadir Geceniz mübarek olsun", "KADİR GECESİ")
            val ilk = miladi(h, 9, 1); val son = miladi(h, 10, 1)
            ekle("ramazan", "Ramazan", Tur.RAMAZAN, ilk, ChronoUnit.DAYS.between(ilk, son).toInt(), "Hayırlı Ramazanlar", null)
            bayram("ramazan-bayrami", "Ramazan", son, 3)
            bayram("kurban-bayrami", "Kurban", miladi(h, 12, 10), 4)
        }
        return out.sortedWith(compareBy({ it.ay }, { it.gun }))
    }

    /** Hicri (ay 1-12) tarihin miladi karşılığı; yalnız cihazda çalışır (android.icu). */
    private fun ummAlQura(hy: Int, ha: Int, hg: Int): LocalDate {
        val c = IslamicCalendar()
        c.calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
        c.timeZone = TimeZone.getTimeZone("UTC")
        c.clear()
        c.set(hy, ha - 1, hg, 12, 0)
        return Instant.ofEpochMilli(c.timeInMillis).atZone(ZoneOffset.UTC).toLocalDate()
    }
}
