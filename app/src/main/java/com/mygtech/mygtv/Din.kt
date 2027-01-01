package com.mygtech.mygtv

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Özel günler ve iftar vakti. Hazır listedeki dini tarihler Diyanet takviminden alınmıştır, hesapla bulunmaz;
 * liste 2028 sonuna kadardır, yeni yıl geldikçe uzatılır. Kandillerde tarih, gecesi yaşanan gündür.
 * Kullanıcının kayıtları [yukle] ile hazır listeye eklenir (bkz. [Gunler]).
 */
object Din {
    val zone: ZoneId = ZoneId.of("Europe/Istanbul")
    private class Olay(val gun: OzelGun, val from: LocalDate) {
        fun covers(d: LocalDate) = !d.isBefore(from) && d.isBefore(from.plusDays(gun.sure.toLong()))
    }
    class Ramazan(val first: LocalDate, val days: Int) { fun day(d: LocalDate) = (ChronoUnit.DAYS.between(first, d) + 1).toInt().takeIf { it in 1..days } }

    private fun d(y: Int, m: Int, g: Int) = LocalDate.of(y, m, g)
    // id ay bazlıdır: tarih bir gün düzeltilse de kullanıcının değişikliği aynı kayda bağlı kalır
    private fun gun(slug: String, ad: String, tur: Tur, at: LocalDate, sure: Int, yazi: String, mahya: String?, fisek: Boolean = false) =
        OzelGun("$slug-${at.year}-%02d".format(at.monthValue), ad, tur, at.monthValue, at.dayOfMonth, at.year, sure, yazi, mahya, fisek)
    private fun kandil(slug: String, name: String, at: LocalDate) = gun(slug, "$name Kandili", Tur.KANDIL, at, 1, "$name Kandiliniz mübarek olsun", "HAYIRLI KANDİLLER")
    private fun kadir(at: LocalDate) = gun("kadir", "Kadir Gecesi", Tur.KANDIL, at, 1, "Kadir Geceniz mübarek olsun", "KADİR GECESİ")
    private fun hicri(at: LocalDate) = gun("hicri-yilbasi", "Hicri Yılbaşı", Tur.ANMA, at, 1, "Hicri yeni yılınız mübarek olsun", null)
    private fun asure(at: LocalDate) = gun("asure", "Aşure Günü", Tur.ANMA, at, 1, "Aşure Gününüz mübarek olsun", null)
    private fun oruc(at: LocalDate, days: Int) = gun("ramazan", "Ramazan", Tur.RAMAZAN, at, days, "Hayırlı Ramazanlar", null)
    private fun bayram(slug: String, name: String, at: LocalDate, days: Int) = listOf(
        gun("$slug-arefe", "Arefe", Tur.AREFE, at.minusDays(1), 1, "Hayırlı arefeler, yarın bayram", null),
        gun(slug, "$name Bayramı", Tur.BAYRAM, at, days, "$name Bayramınız mübarek olsun", "İYİ BAYRAMLAR", true))
    private fun milli(id: String, ad: String, m: Int, g: Int, yazi: String) = OzelGun(id, ad, Tur.MILLI, m, g, null, 1, yazi, null, true)

    /** Uygulamayla gelen liste; güncellemede yenilenir. */
    val hazir: List<OzelGun> = listOf(
        oruc(d(2027, 2, 8), 29), oruc(d(2028, 1, 28), 29),
        kandil("mirac", "Miraç", d(2027, 1, 4)), kandil("berat", "Berat", d(2027, 1, 22)), kadir(d(2027, 3, 5)),
        hicri(d(2027, 6, 6)), asure(d(2027, 6, 15)),
        kandil("mevlid", "Mevlid", d(2027, 8, 13)), kandil("regaib", "Regaib", d(2027, 12, 2)), kandil("mirac", "Miraç", d(2027, 12, 24)),
        kandil("berat", "Berat", d(2028, 1, 11)), kadir(d(2028, 2, 22)),
        hicri(d(2028, 5, 25)), asure(d(2028, 6, 3)),
        kandil("mevlid", "Mevlid", d(2028, 8, 2)), kandil("regaib", "Regaib", d(2028, 11, 23)), kandil("mirac", "Miraç", d(2028, 12, 13)),
    ) + bayram("ramazan-bayrami", "Ramazan", d(2027, 3, 9), 3) + bayram("kurban-bayrami", "Kurban", d(2027, 5, 16), 4) +
        bayram("ramazan-bayrami", "Ramazan", d(2028, 2, 26), 3) + bayram("kurban-bayrami", "Kurban", d(2028, 5, 5), 4) + listOf(
        milli("yilbasi-gecesi", "Yılbaşı Gecesi", 12, 31, "Mutlu yıllar"), milli("yilbasi", "Yılbaşı", 1, 1, "Mutlu yıllar"),
        milli("23-nisan", "23 Nisan", 4, 23, "23 Nisan kutlu olsun"), milli("1-mayis", "1 Mayıs", 5, 1, "1 Mayıs kutlu olsun"),
        milli("19-mayis", "19 Mayıs", 5, 19, "19 Mayıs kutlu olsun"), milli("30-agustos", "30 Ağustos", 8, 30, "30 Ağustos kutlu olsun"),
        milli("29-ekim", "Cumhuriyet Bayramı", 10, 29, "Cumhuriyet Bayramı kutlu olsun"))

    @Volatile private var gunler = goster(hazir)
    @Volatile var ramazan = ramazanlar(gunler); private set

    private fun goster(list: List<OzelGun>) = list.filter { it.acik && !it.tahmini }
    private fun ramazanlar(list: List<OzelGun>) =
        list.filter { it.tur == Tur.RAMAZAN }.flatMap { g -> g.tarihler(IntRange.EMPTY).map { Ramazan(it, g.sure) } }.sortedBy { it.first }

    /** Hazır listeye [kullanici] kayıtlarını ekleyip yürürlüğe koyar; boş liste hazır listeye döndürür. */
    fun yukle(kullanici: List<OzelGun>) {
        val list = goster(Gunler.birlesik(hazir, kullanici))
        gunler = list; ramazan = ramazanlar(list)
    }

    /** [today] çevresindeki günler, başlangıç sırasıyla (Ramazan ayrı işlenir). */
    private fun olaylar(today: LocalDate) = gunler.filter { it.tur != Tur.RAMAZAN }
        .flatMap { g -> g.tarihler(today.year - 1..today.year + 1).map { Olay(g, it) } }.sortedBy { it.from }

    /** [text] karşılama yazısı, [mahya] ışıklı yazı, [fireworks] bayram akşamı havai fişeği, [iftar] bugünün iftar anı. */
    class Gun(val text: String?, val mahya: String?, val fireworks: Boolean, val iftar: Long)

    private val hm = DateTimeFormatter.ofPattern("HH:mm")
    private fun date(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    private fun clock(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).format(hm)

    /** Güneşin [alt] dereceye indiği (akşam) veya çıktığı (sabah) an. */
    private fun cross(day: LocalDate, lat: Double, lon: Double, alt: Double, evening: Boolean): Long {
        val noon = day.atTime(12, 0).atZone(ZoneId.of("UTC")).toInstant().toEpochMilli() - (lon / 15 * 3600_000).toLong()
        var a = noon; var b = noon + (if (evening) 1 else -1) * 11 * 3600_000L // a'da güneş yukarıda, b'de aşağıda
        repeat(30) { val m = (a + b) / 2; if (Astro.sun(m, lat, lon).alt > alt) a = m else b = m }
        return a
    }
    /** Diyanet akşam vakti: gün batımı + temkin. Erken göstermemek için dakika yukarı yuvarlanır. */
    fun iftar(day: LocalDate, lat: Double, lon: Double) = ceil((cross(day, lat, lon, -0.833, true) + 7 * 60_000L) / 60_000.0).toLong() * 60_000L
    /** İmsak: güneş ufkun 18 derece altında. Geç göstermemek için bir dakika pay bırakılır. */
    fun imsak(day: LocalDate, lat: Double, lon: Double) = (floor(cross(day, lat, lon, -18.0, false) / 60_000.0).toLong() - 1) * 60_000L

/** Geri sayım: [start] başladığı, [target] bittiği an. [done] vakit girdi demektir. */
    class Sayim(val title: String, val note: String, val start: Long, val target: Long, val done: Boolean = false, private val next: Sayim? = null) {
        fun at(now: Long): Sayim = if (now >= target && next != null) next else this
    }

    private fun inTurkey(c: City?) = c?.takeIf { it.lat in 35.5..42.5 && it.lon in 25.5..45.0 } // vakitler yalnız Türkiye için

    private fun toImsak(from: Long, day: LocalDate, n: Int, c: City): Sayim { val t = imsak(day, c.lat, c.lon); return Sayim("SAHURUN BİTMESİNE", "İmsak ${clock(t)}  ·  $n. gün", from, t) }

    fun sayim(now: Long, city: City?): Sayim? {
        val c = inTurkey(city) ?: return null; val today = date(now)
        val r = ramazan.firstOrNull { !today.isBefore(it.first.minusDays(1)) && today.isBefore(it.first.plusDays(it.days.toLong())) } ?: return null
        val n = r.day(today); val evening = iftar(today, c.lat, c.lon)
        if (n == null) return if (now >= evening) toImsak(evening, today.plusDays(1), 1, c) else null // ilk sahurun gecesi
        val morning = imsak(today, c.lat, c.lon)
        return when {
            now < morning -> toImsak(iftar(today.minusDays(1), c.lat, c.lon), today, n, c)
            now < evening -> Sayim("İFTARA", "İftar ${clock(evening)}  ·  $n. gün", morning, evening)
            now < evening + 30 * 60_000L -> Sayim("HAYIRLI İFTARLAR", "İftar ${clock(evening)}  ·  $n. gün", morning, evening, true)
            n < r.days -> toImsak(evening, today.plusDays(1), n + 1, c)
            else -> null // son iftardan sonra bayram gecesi
        }
    }

    fun at(now: Long, city: City?): Gun {
        val today = date(now); val hour = Instant.ofEpochMilli(now).atZone(zone).hour
        val all = olaylar(today)
        val special = all.filter { it.covers(today) }.sortedBy { it.gun.tur == Tur.MILLI } // milli yazılar sonda
        val here = inTurkey(city)
        val texts = ArrayList<String>(); var mahya: String? = null; var iftar = 0L
        val evening = if (hour < 6) today.minusDays(1) else today // gece yarısından sonra da aynı gecedir
        for (r in ramazan) {
            val day = r.day(today)
            if (day != null) {
                if (here != null) {
                    iftar = iftar(today, here.lat, here.lon)
                }
                texts += if (iftar > 0 && now in iftar until iftar + 3600_000L) "Hayırlı iftarlar" else "Hayırlı Ramazanlar  ·  $day. gün"
            } else if (today == r.first.minusDays(1) && hour >= 17) texts += "Hayırlı Ramazanlar, bu gece ilk sahur"
            val night = r.day(evening) ?: if (evening == r.first.minusDays(1)) 0 else null
            if (night != null && night < r.days) mahya = when { night <= 5 -> "HOŞ GELDİN RAMAZAN"; night >= r.days - 4 -> "ELVEDA RAMAZAN"; night % 3 == 0 -> "ON BİR AYIN SULTANI"; night % 3 == 1 -> "ORUÇ TUT SIHHAT BUL"; else -> "HAYIRLI RAMAZANLAR" }
        }
        all.firstOrNull { it.gun.mahya != null && it.covers(evening) }?.let { mahya = it.gun.mahya }
        special.forEach { if (it.gun.yazi.isNotBlank()) texts += Gunler.yazi(it.gun, it.from.year) }
        // Birden çok mesaj varsa dakikada bir sırayla görünür
        val text = if (texts.isEmpty()) soon(today, all) else texts[((now / 60_000) % texts.size).toInt()]
        return Gun(text, mahya, special.any { it.gun.fisek }, iftar)
    }

    private fun soon(today: LocalDate, all: List<Olay>): String? {
        for (r in ramazan) { val n = ChronoUnit.DAYS.between(today, r.first); if (n in 1..10) return if (n == 1L) "Yarın Ramazan başlıyor" else "Ramazan'a $n gün" }
        for (o in all) {
            val n = ChronoUnit.DAYS.between(today, o.from); val g = o.gun
            if (n == 1L && g.tur != Tur.AREFE && g.tur != Tur.MILLI) return "Yarın ${g.ad}"
            if (g.tur == Tur.BAYRAM && n in 2..7) return if (g.ad.endsWith("Bayramı")) "${g.ad}na $n gün" else "${g.ad}: $n gün"
        }
        return null
    }

    /** Hava panelindeki satır: sıradaki üç dini gün. */
    fun next(now: Long): String {
        val today = date(now); val f = DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag("tr-TR"))
        val dini = setOf(Tur.KANDIL, Tur.BAYRAM, Tur.ANMA)
        val all = olaylar(today).filter { it.gun.tur in dini }.map { it.from to it.gun.ad } + ramazan.map { it.first to "Ramazan başlangıcı" }
        return all.filter { !it.first.isBefore(today) }.sortedBy { it.first }.take(3).joinToString("   ·   ") { (at, name) -> val n = ChronoUnit.DAYS.between(today, at); "$name ${at.format(f)}" + if (n == 0L) " (bugün)" else if (n < 60) " ($n gün)" else "" }
    }
}

/** Mahya yazısının noktaları: 5x7 harfler, x sütun, y satır. Türkçe işaretler ayrıca eklenir. */
object Mahya {
    private val font = mapOf(
        'A' to "01110,10001,10001,11111,10001,10001,10001", 'B' to "11110,10001,10001,11110,10001,10001,11110", 'C' to "01110,10001,10000,10000,10000,10001,01110",
        'D' to "11110,10001,10001,10001,10001,10001,11110", 'E' to "11111,10000,10000,11110,10000,10000,11111", 'G' to "01110,10001,10000,10111,10001,10001,01110",
        'H' to "10001,10001,10001,11111,10001,10001,10001", 'I' to "111,010,010,010,010,010,111", 'K' to "10001,10010,10100,11000,10100,10010,10001",
        'L' to "10000,10000,10000,10000,10000,10000,11111", 'M' to "10001,11011,10101,10101,10001,10001,10001", 'N' to "10001,11001,10101,10011,10001,10001,10001",
        'O' to "01110,10001,10001,10001,10001,10001,01110", 'R' to "11110,10001,10001,11110,10100,10010,10001", 'S' to "01111,10000,10000,01110,00001,00001,11110",
        'T' to "11111,00100,00100,00100,00100,00100,00100", 'U' to "10001,10001,10001,10001,10001,10001,01110", 'V' to "10001,10001,10001,10001,10001,01010,00100",
        'Y' to "10001,10001,01010,00100,00100,00100,00100", 'Z' to "11111,00001,00010,00100,01000,10000,11111")
    private val base = mapOf('Ç' to 'C', 'Ş' to 'S', 'İ' to 'I', 'Ü' to 'U')

    /** Yazı tipinde bulunmayan karakterler. */
    fun uymayan(text: String): String = text.filter { it != ' ' && (base[it] ?: it) !in font }

    /** [x0, y0, x1, y1, ...] ve sütun sayısı. */
    fun dots(text: String): Pair<FloatArray, Int> {
        val out = ArrayList<Float>(); var x = 0
        for (ch in text) {
            if (ch == ' ') { x += 3; continue }
            val rows = font[base[ch] ?: ch]?.split(',') ?: continue; val w = rows[0].length
            rows.forEachIndexed { y, r -> r.forEachIndexed { i, c -> if (c == '1') { out += (x + i).toFloat(); out += y + 2f } } }
            fun dot(i: Int, y: Float) { out += (x + i).toFloat(); out += y }
            when (ch) { 'İ' -> dot(1, 0.4f); 'Ü' -> { dot(1, 0.4f); dot(3, 0.4f) }; 'Ç', 'Ş' -> dot(2, 9.6f) }
            x += w + 1
        }
        return out.toFloatArray() to (x - 1).coerceAtLeast(1)
    }
}
