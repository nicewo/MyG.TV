package com.mygtech.mygtv

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.LocalDateTime

class GunlerTest {
    private val dir: File = Files.createTempDirectory("gunler").toFile()
    @Before fun sifirla() = Din.yukle(emptyList())
    @After fun temizle() { Din.yukle(emptyList()); dir.deleteRecursively() }

    private fun at(s: String) = Din.at(LocalDateTime.parse(s).atZone(Din.zone).toInstant().toEpochMilli(), null)
    private val dogum = OzelGun("dogum", "Doğum günü", Tur.AILE, 3, 20, null, 1, "İyi ki doğdun", null, true)

    @Test fun hazirListeEskiTarihlerleAyni() {
        val beklenen = mapOf(
            "2027-01-04" to "Miraç Kandiliniz mübarek olsun", "2027-01-22" to "Berat Kandiliniz mübarek olsun", "2027-03-05" to "Kadir Geceniz mübarek olsun",
            "2027-03-08" to "Hayırlı arefeler, yarın bayram", "2027-03-11" to "Ramazan Bayramınız mübarek olsun", "2027-05-15" to "Hayırlı arefeler, yarın bayram",
            "2027-05-18" to "Kurban Bayramınız mübarek olsun", "2027-06-06" to "Hicri yeni yılınız mübarek olsun", "2027-06-15" to "Aşure Gününüz mübarek olsun",
            "2027-08-13" to "Mevlid Kandiliniz mübarek olsun", "2027-12-02" to "Regaib Kandiliniz mübarek olsun", "2027-12-24" to "Miraç Kandiliniz mübarek olsun",
            "2028-01-11" to "Berat Kandiliniz mübarek olsun", "2028-02-22" to "Kadir Geceniz mübarek olsun", "2028-02-25" to "Hayırlı arefeler, yarın bayram",
            "2028-02-28" to "Ramazan Bayramınız mübarek olsun", "2028-05-04" to "Hayırlı arefeler, yarın bayram", "2028-05-08" to "Kurban Bayramınız mübarek olsun",
            "2028-05-25" to "Hicri yeni yılınız mübarek olsun", "2028-06-03" to "Aşure Gününüz mübarek olsun", "2028-08-02" to "Mevlid Kandiliniz mübarek olsun",
            "2028-11-23" to "Regaib Kandiliniz mübarek olsun", "2028-12-13" to "Miraç Kandiliniz mübarek olsun",
            "2027-12-31" to "Mutlu yıllar", "2029-01-01" to "Mutlu yıllar", "2029-04-23" to "23 Nisan kutlu olsun", "2029-05-01" to "1 Mayıs kutlu olsun",
            "2029-05-19" to "19 Mayıs kutlu olsun", "2029-08-30" to "30 Ağustos kutlu olsun", "2029-10-29" to "Cumhuriyet Bayramı kutlu olsun")
        // Ramazan günlerinde yazılar dakikada bir sırayla döner; tek dakikada özel günün yazısı görünür
        beklenen.forEach { (gun, yazi) -> assertEquals(gun, yazi, at("${gun}T12:01:00").text) }
        assertEquals(listOf(LocalDate.of(2027, 2, 8), LocalDate.of(2028, 1, 28)), Din.ramazan.map { it.first })
        assertTrue(Din.hazir.all(Gunler::gecerli))
        assertEquals(Din.hazir.size, Din.hazir.map { it.id }.toSet().size)
    }

    @Test fun yasHesabi() {
        val g = dogum.copy(yazi = "{n}. yaşın kutlu olsun", bas = 1990)
        assertEquals(listOf(g), Gunler.coz(Gunler.json(listOf(g))))
        Din.yukle(listOf(g))
        assertEquals("37. yaşın kutlu olsun", at("2027-03-20T12:00:00").text)
        assertEquals("38. yaşın kutlu olsun", at("2028-03-20T12:00:00").text)
        assertFalse(Gunler.gecerli(g.copy(bas = null)))
    }

    @Test fun mahyaUymayanHarf() {
        assertEquals("ĞF", Mahya.uymayan("DOĞUM F"))
        assertFalse(Gunler.gecerli(dogum.copy(mahya = "DOĞUM")))
        assertTrue(Gunler.gecerli(dogum.copy(mahya = "NİCE YILLARA")))
    }

    @Test fun yinelenenAileGunu() {
        assertTrue(Gunler.kaydet(dir, Din.hazir + dogum))
        assertEquals(listOf(dogum), Gunler.oku(dir)) // dosyada yalnız kullanıcının kaydı
        Din.yukle(Gunler.oku(dir))
        for (y in 2027..2031) {
            assertEquals("İyi ki doğdun", at("$y-03-20T12:00:00").text)
            assertTrue(at("$y-03-20T12:00:00").fireworks)
        }
        assertEquals("Yarın Doğum günü", at("2030-03-19T12:00:00").text)
    }

    @Test fun artikGunYalnizArtikYilda() {
        Din.yukle(listOf(dogum.copy(ay = 2, gun = 29)))
        assertEquals("İyi ki doğdun", at("2032-02-29T12:00:00").text)
        assertNull(at("2031-03-01T12:00:00").text)
    }

    @Test fun kapatilanGunGorunmez() {
        val mirac = Din.hazir.first { it.id == "mirac-2027-01" }
        assertTrue(Gunler.kaydet(dir, listOf(mirac.copy(acik = false))))
        Din.yukle(Gunler.oku(dir))
        assertNull(at("2027-01-04T12:00:00").text)
        assertEquals("Berat Kandiliniz mübarek olsun", at("2027-01-22T12:00:00").text)
    }

    @Test fun bozukDosyadaHazirListe() {
        for (bozuk in listOf("{bozuk", "{}", "[1,2]", "[{\"id\":\"x\"}]")) {
            File(dir, Gunler.DOSYA).writeText(bozuk)
            assertTrue(Gunler.oku(dir).isEmpty())
        }
        Din.yukle(Gunler.oku(dir))
        assertEquals("Miraç Kandiliniz mübarek olsun", at("2027-01-04T12:00:00").text)
    }

    @Test fun dogrulama() {
        assertTrue(Gunler.gecerli(dogum))
        for (g in listOf(dogum.copy(ad = "a".repeat(41)), dogum.copy(yazi = "a".repeat(81)), dogum.copy(sure = 0), dogum.copy(sure = 31),
            dogum.copy(ay = 2, gun = 30), dogum.copy(ay = 2, gun = 29, yil = 2027))) assertFalse(Gunler.gecerli(g))
        assertFalse(Gunler.kaydet(dir, (1..201).map { dogum.copy(id = "d$it") }))
    }

    @Test fun oneriOnaysizGorunmez() {
        val oneri = Gunler.oner(2029) { hy, ha, hg -> LocalDate.of(2029, 1, 1).plusDays((hy - 1451) * 354L + (ha - 1) * 30L + hg - 1) }
        assertTrue(oneri.isNotEmpty())
        assertTrue(oneri.all { it.tahmini && !it.acik && it.yil == 2029 && Gunler.gecerli(it) })
        val g = oneri.first { it.tur == Tur.ANMA }
        val gun = "%d-%02d-%02dT12:00:00".format(g.yil, g.ay, g.gun)
        Din.yukle(listOf(g.copy(acik = true))) // tahmini kaldıkça gösterilmez
        assertFalse(at(gun).text == g.yazi)
        Din.yukle(listOf(g.copy(acik = true, tahmini = false)))
        assertEquals(g.yazi, at(gun).text)
    }
}
