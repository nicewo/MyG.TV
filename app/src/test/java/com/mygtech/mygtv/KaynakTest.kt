package com.mygtech.mygtv

import org.junit.Assert.assertEquals
import org.junit.Test

class KaynakTest {
    @Test fun ozelAdVarsaOKullanilir() {
        assertEquals("PlayStation", kaynakAdi("PlayStation", "HDMI 1"))
    }

    @Test fun ozelAdYoksaGirisAdi() {
        assertEquals("HDMI 1", kaynakAdi(null, "HDMI 1"))
        assertEquals("HDMI 1", kaynakAdi("  ", "HDMI 1"))
        assertEquals("", kaynakAdi(null, null))
    }

    @Test fun bagliOlanlarUstte() {
        val liste = listOf(
            Kaynak("hw4", "HDMI 3", true),
            Kaynak("hw2", "HDMI 1", false),
            Kaynak("hw3", "HDMI 2", true),
            Kaynak("hw5", "HDMI 4", false),
        )
        assertEquals(listOf("hw3", "hw4", "hw2", "hw5"), kaynakSirasi(liste).map { it.id })
    }
}
