package com.mygtech.mygtv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.MonthDay

class ResimlerTest {
    @get:Rule val gecici = TemporaryFolder()

    private val depo by lazy { Resimler(File(gecici.root, "resimler")) { v -> v.takeIf { String(it).startsWith("img") } } }
    private fun ekle() = depo.ekle("img".toByteArray()).id

    @Test fun siraKorunurVeDegisir() {
        val a = ekle(); val b = ekle(); val c = ekle()
        assertEquals(listOf(a, b, c), depo.liste().map { it.id })
        depo.sirala(listOf(Resim(c), Resim(a), Resim(b)))
        assertEquals(listOf(c, a, b), depo.liste().map { it.id })
        assertThrows(IllegalArgumentException::class.java) { depo.sirala(listOf(Resim(c), Resim(a))) }
        assertEquals(a, Resimler.sirada(depo.liste(), 60_000L, 1)?.id)
        assertEquals(c, Resimler.sirada(depo.liste(), 3 * 60_000L, 1)?.id)
    }

    @Test fun guneOzelSecim() {
        val a = ekle(); val b = ekle()
        depo.sirala(listOf(Resim(a), Resim(b, "05-19")))
        assertEquals(listOf(b), depo.secim(MonthDay.of(5, 19)).map { it.id })
        assertEquals(listOf(a, b), depo.secim(MonthDay.of(5, 20)).map { it.id })
        assertThrows(IllegalArgumentException::class.java) { depo.sirala(listOf(Resim(a, "13-01"), Resim(b))) }
    }

    @Test fun otuzSiniriVeResimOlmayan() {
        assertThrows(IllegalArgumentException::class.java) { depo.ekle("yazi".toByteArray()) }
        repeat(Resimler.EN_COK) { ekle() }
        assertThrows(IllegalArgumentException::class.java) { ekle() }
        assertEquals(Resimler.EN_COK, depo.liste().size)
    }

    @Test fun kotuIdReddedilir() {
        ekle()
        val disarida = gecici.newFile("gizli.webp")
        for (id in listOf("../gizli", "..\\gizli", "", "yok")) {
            assertThrows(IllegalArgumentException::class.java) { depo.dosya(id) }
            assertThrows(IllegalArgumentException::class.java) { depo.sil(id) }
        }
        assertEquals(true, disarida.exists())
    }

    @Test fun eskiResimBirKezAktarilirSilinenGeriGelmez() {
        val eski = gecici.newFile("wallpaper.webp").apply { writeText("img"); setLastModified(1_000_000) }
        val adb = gecici.newFile("adb.webp").apply { writeText("img"); setLastModified(500_000) }
        ekle()
        depo.aktar(eski, adb, 2_000_000)
        assertEquals("ilk", depo.liste().first().id)
        assertEquals(false, eski.exists())
        depo.sil("ilk")
        depo.aktar(eski, adb, 3_000_000)
        assertEquals(1, depo.liste().size)
        adb.setLastModified(4_000_000)
        depo.aktar(eski, adb, 5_000_000)
        assertEquals("adb", depo.liste().first().id)
    }
}
