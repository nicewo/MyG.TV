package com.mygtech.mygtv

import org.junit.Assert.assertEquals
import org.junit.Test

class AyarlarTest {
    @Test fun bosVeBozukMetinVarsayilanVerir() {
        for (metin in listOf(null, "", "   ", "{}", "bozuk", "{\"gece\":", "[1,2]"))
            assertEquals(metin, Ayarlar(), Ayarlar.coz(metin))
    }

    @Test fun eksikAlanVarsayilanBilinmeyenAlanYokSayilir() {
        assertEquals(Ayarlar(sabah = "Selam", mahya = false), Ayarlar.coz("""{"sabah":"Selam","mahya":false,"pin":"1234"}"""))
    }

    @Test fun turuYanlisAlanVarsayilanAlir() {
        assertEquals(Ayarlar(), Ayarlar.coz("""{"gece":5,"devam":"hayir","resimDk":"10","aksam":null}"""))
    }

    @Test fun sinirlarUygulanir() {
        assertEquals("a".repeat(60), Ayarlar.coz("""{"gece":"${"a".repeat(80)}"}""").gece)
        assertEquals(1, Ayarlar.coz("""{"resimDk":0}""").resimDk)
        assertEquals(1, Ayarlar.coz("""{"resimDk":-5}""").resimDk)
        assertEquals(1440, Ayarlar.coz("""{"resimDk":1441}""").resimDk)
        assertEquals(1440, Ayarlar.coz("""{"resimDk":4294967297}""").resimDk)
        assertEquals(1440, Ayarlar(resimDk = 5000).duzelt().resimDk)
    }

    @Test fun gidisDonus() {
        val ayar = Ayarlar("İyi uykular", "Hayırlı sabahlar", "Kolay gelsin", "Hoş geldin \"baba\"",
            devam = false, oneriler = false, fisek = false, mahya = false, sayac = false, cerceve = false, resimDk = 5)
        assertEquals(ayar, Ayarlar.coz(ayar.json()))
        assertEquals(Ayarlar(), Ayarlar.coz(Ayarlar().json()))
    }

    @Test fun bosYaziBugunkuKarsilamayiVerir() {
        val v = Ayarlar()
        assertEquals(listOf("İyi geceler", "Günaydın", "Günaydın", "İyi günler", "İyi günler", "İyi akşamlar", "İyi akşamlar", "İyi geceler"),
            listOf(4, 5, 10, 11, 17, 18, 22, 23).map(v::karsilama))
        assertEquals("Selam", Ayarlar(sabah = "Selam").karsilama(8))
    }
}
