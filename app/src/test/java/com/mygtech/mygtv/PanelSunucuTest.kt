package com.mygtech.mygtv

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class PanelSunucuTest {
    private var ayar = Ayarlar(sabah = "Merhaba")
    private var gunler = emptyList<OzelGun>()
    private val adres = InetAddress.getByName("127.0.0.1")
    private val yollar = panelYollari({ "panel".toByteArray() }, { gunler }, { gunler = it; true }, { ayar }, { ayar = it })
    private val sunucu = PanelSunucu(adres, yollar, portlar = 0..0)

    @After fun kapat() = sunucu.close()

    private fun istek(
        yontem: String, yol: String, govde: String = "", anahtar: String? = sunucu.anahtar,
        host: String = "127.0.0.1:${sunucu.port}", uzunluk: Int = govde.toByteArray().size,
    ): String = Socket(adres, sunucu.port).use { s ->
        val x = anahtar?.let { "X-Anahtar: $it\r\n" } ?: ""
        s.soTimeout = 5000
        s.getOutputStream().write("$yontem $yol HTTP/1.1\r\nHost: $host\r\n${x}Content-Length: $uzunluk\r\n\r\n$govde".toByteArray())
        s.getInputStream().readBytes().toString(Charsets.UTF_8)
    }

    private fun kod(yanit: String) = yanit.substringAfter(' ').take(3).toInt()

    @Test fun anahtarsiz401() {
        assertEquals(401, kod(istek("GET", "/api/ayarlar", anahtar = null)))
        assertEquals(401, kod(istek("GET", "/api/gunler", anahtar = "0".repeat(32))))
        assertEquals(200, kod(istek("GET", "/", anahtar = null)))
    }

    @Test fun yanlisHost403() {
        assertEquals(403, kod(istek("GET", "/api/ayarlar", host = "ornek.com:${sunucu.port}")))
        assertEquals(403, kod(istek("GET", "/", host = "127.0.0.1")))
    }

    @Test fun buyukGovde413() =
        assertEquals(413, kod(istek("PUT", "/api/ayarlar", "x".repeat(1000), uzunluk = PanelSunucu.GOVDE_SINIRI + 1)))

    @Test fun bozukJson400() {
        assertEquals(400, kod(istek("PUT", "/api/ayarlar", "{bozuk")))
        assertEquals(400, kod(istek("PUT", "/api/gunler", "[{bozuk")))
        assertEquals(400, kod(istek("PUT", "/api/gunler", """[{"id":"a"}]""")))
        assertEquals(400, kod(istek("PUT", "/api/ayarlar", """{"devam":"evet"}""")))
        assertEquals("Merhaba", ayar.sabah)
    }

    @Test fun gecerliAyarVeGunKaydedilir() {
        val yanit = istek("PUT", "/api/ayarlar", """{"devam":false}""")
        assertEquals(200, kod(yanit))
        assertFalse(yanit.contains("Access-Control"))
        assertFalse(ayar.devam)
        assertEquals("Merhaba", ayar.sabah)
        val gun = OzelGun("d", "Doğum günü", Tur.AILE, 3, 4, null, 1, "Kutlu olsun", null, false)
        assertEquals(200, kod(istek("PUT", "/api/gunler", Gunler.json(listOf(gun)))))
        assertEquals(listOf(gun), gunler)
    }

    @Test fun anahtarHerSunucudaYeniVePortDoluysaSonraki() {
        PanelSunucu(adres, yollar, portlar = sunucu.port..sunucu.port + 5).use {
            assertTrue(it.port > sunucu.port)
            assertTrue(it.anahtar != sunucu.anahtar)
            assertEquals(32, it.anahtar.length)
        }
    }

    @Test fun istekGelmezseDurur() {
        val durdu = CountDownLatch(1)
        PanelSunucu(adres, yollar, { durdu.countDown() }, 0..0, bostaMs = 100).use {
            assertTrue(durdu.await(5, TimeUnit.SECONDS))
        }
    }
}
