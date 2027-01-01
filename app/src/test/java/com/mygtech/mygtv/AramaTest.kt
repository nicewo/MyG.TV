package com.mygtech.mygtv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AramaTest {
    private fun bul(liste: List<String>, metin: String) = eslesenler(liste, metin, { it })

    @Test fun turkceHarflerEsit() {
        assertEquals("isiguocisi", sadelestir("IŞIĞÜÖÇİŞİ"))
        assertEquals(listOf("Işık Şöleni"), bul(listOf("Işık Şöleni"), "isik solen"))
        assertEquals(listOf("Muzik"), bul(listOf("Muzik"), "MÜZİK"))
        assertEquals(listOf("Çağ"), bul(listOf("Çağ"), "cag"))
    }

    @Test fun siralamaBasKelimeIc() {
        assertEquals(listOf("TV Plus", "Puhu TV", "Atvler"), bul(listOf("Atvler", "Puhu TV", "TV Plus"), "tv"))
        assertEquals(listOf("Atv TV"), bul(listOf("Atv TV"), "tv"))
    }

    @Test fun enCokDort() {
        assertEquals(listOf("a1", "a2", "a3", "a4"), bul(listOf("a1", "a2", "a3", "a4", "a5"), "a"))
    }

    @Test fun bosMetin() {
        assertEquals(emptyList<String>(), bul(listOf("Orbit"), "  "))
        assertNull(tamEslesen(listOf("Orbit"), "", { it }))
    }

    @Test fun tamEslesme() {
        assertEquals("Işık", tamEslesen(listOf("Işık TV", "Işık"), " isik ", { it }))
        assertNull(tamEslesen(listOf("Işık TV"), "isik", { it }))
    }

    @Test fun adresKodlanir() {
        assertEquals("https://www.youtube.com/results?search_query=a+%26+b%3F%23", youtubeAdresi("a & b?#"))
        assertEquals("https://www.google.com/search?q=%C5%9Fark%C4%B1", googleAdresi("şarkı"))
    }
}
