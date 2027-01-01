package com.mygtech.mygtv

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class PanelSunucuTest {
    private var ayar = Ayarlar(sabah = "Merhaba")
    private var gunler = emptyList<OzelGun>()
    private val adres = InetAddress.getByName("127.0.0.1")
    private val oneri = OzelGun("mirac-2029-12", "Miraç Kandili", Tur.KANDIL, 12, 3, 2029, 1, "Miraç Kandiliniz mübarek olsun", null, false, acik = false, tahmini = true)
    private val yollar = panelYollari({ "panel".toByteArray() }, { gunler }, { gunler = it; true }, { ayar }, { ayar = it }, { listOf(oneri) })
    @Volatile private var yenilenenKod: String? = null
    private val sunucu = PanelSunucu(adres, yollar, portlar = 0..0, kodDegisti = { yenilenenKod = it })

    @Before @After fun sifirla() = Din.yukle(emptyList())
    @After fun kapat() = sunucu.close()

    private fun istek(
        yontem: String, yol: String, govde: String = "", anahtar: String? = sunucu.anahtar,
        host: String = "127.0.0.1:${sunucu.port}", uzunluk: Int = govde.toByteArray().size, port: Int = sunucu.port,
    ): String = Socket(adres, port).use { s ->
        val x = anahtar?.let { "X-Anahtar: $it\r\n" } ?: ""
        s.soTimeout = 5000
        s.getOutputStream().write("$yontem $yol HTTP/1.1\r\nHost: $host\r\n${x}Content-Length: $uzunluk\r\n\r\n$govde".toByteArray())
        s.getInputStream().readBytes().toString(Charsets.UTF_8)
    }

    private fun kod(yanit: String) = yanit.substringAfter(' ').take(3).toInt()

    /** "a" kurulu, "k" kurulu, kilitli ve gizli; "eski" kaldırılmış. */
    private fun uygulamaSunucusu(test: (gonder: (String, String) -> String, favoriler: () -> List<String>, gizli: () -> Set<String>) -> Unit) {
        var favoriler = listOf("eski", "a")
        var gizli = setOf("k")
        val kaynak = UygulamaKaynagi(
            oku = { UygulamaDurumu(listOf(Uygulama("a", "A"), Uygulama("k", "K")), favoriler, gizli, setOf("k")) },
            yaz = { f, g -> favoriler = f; gizli = g },
            ikon = { null },
        )
        val yollar = panelYollari({ ByteArray(0) }, { gunler }, { true }, { ayar }, {}, uygulamalar = kaynak)
        PanelSunucu(adres, yollar, portlar = 0..0).use { s ->
            test(
                { yontem, govde ->
                    istek(yontem, "/api/uygulamalar", govde, anahtar = s.anahtar, host = "127.0.0.1:${s.port}", port = s.port)
                },
                { favoriler }, { gizli },
            )
        }
    }

    @Test fun kuruluOlmayanPaketYazilmaz() = uygulamaSunucusu { gonder, favoriler, gizli ->
        assertFalse(gonder("GET", "").contains("eski"))
        assertEquals(200, kod(gonder("PUT", """{"favoriler":["yok","k","a"],"gizli":["yok","a"]}""")))
        assertEquals(listOf("k", "a"), favoriler())
        assertEquals(setOf("a", "k"), gizli())
    }

    @Test fun yinelenenFavoriReddedilir() = uygulamaSunucusu { gonder, favoriler, _ ->
        assertEquals(400, kod(gonder("PUT", """{"favoriler":["a","a"]}""")))
        assertEquals(listOf("eski", "a"), favoriler())
    }

    @Test fun kilitliUygulamaKorunur() = uygulamaSunucusu { gonder, _, gizli ->
        assertEquals(200, kod(gonder("PUT", """{"gizli":[],"kilitli":[]}""")))
        assertEquals(setOf("k"), gizli())
        val yanit = gonder("GET", "")
        assertTrue(yanit.contains("\"kilitli\":true"))
        assertFalse(yanit.contains("pin"))
    }

    @Test fun oneriOnaylaninciGorunur() {
        val yanit = istek("GET", "/api/oneri?yil=2029")
        assertEquals(200, kod(yanit))
        assertEquals(listOf(oneri), Gunler.coz(yanit.substringAfter("\r\n\r\n")))
        assertTrue(gunler.isEmpty()) // öneri istemek kayıt oluşturmaz
        assertEquals(400, kod(istek("GET", "/api/oneri?yil=2028")))
        assertEquals(400, kod(istek("GET", "/api/oneri")))
        val onayli = oneri.copy(acik = true, tahmini = false)
        assertEquals(200, kod(istek("PUT", "/api/gunler", Gunler.json(listOf(onayli)))))
        assertEquals(listOf(onayli), gunler)
        val an = java.time.LocalDateTime.parse("2029-12-03T12:00:00").atZone(Din.zone).toInstant().toEpochMilli()
        try {
            Din.yukle(listOf(oneri))
            assertEquals(null, Din.at(an, null).text)
            Din.yukle(gunler)
            assertEquals(oneri.yazi, Din.at(an, null).text)
        } finally {
            Din.yukle(emptyList())
        }
    }

    private fun giris(kod: String) = istek("POST", "/api/giris", """{"kod":"$kod"}""", anahtar = null)

    private fun yanlisKod() = if (sunucu.kod == "000000") "111111" else "000000"

    @Test fun dogruKodAnahtariVerir() {
        assertTrue(sunucu.kod.matches(Regex("\\d{6}")))
        val yanit = giris(sunucu.kod.chunked(3).joinToString(" "))
        assertEquals(200, kod(yanit))
        assertTrue(yanit.contains(sunucu.anahtar))
        assertEquals(403, kod(istek("POST", "/api/giris", """{"kod":"${sunucu.kod}"}""", host = "ornek.com")))
    }

    @Test fun yanlisKodAnahtarVermez() {
        val yanit = giris(yanlisKod())
        assertEquals(403, kod(yanit))
        assertFalse(yanit.contains(sunucu.anahtar))
        assertEquals(400, kod(istek("POST", "/api/giris", "{bozuk", anahtar = null)))
    }

    @Test fun besYanlistaKodYenilenir() {
        val eski = sunucu.kod
        repeat(4) { assertEquals(403, kod(giris(yanlisKod()))) }
        assertEquals(eski, sunucu.kod)
        assertTrue(giris(yanlisKod()).contains("Kod değişti"))
        assertFalse(eski == sunucu.kod)
        assertEquals(sunucu.kod, yenilenenKod)
        assertEquals(403, kod(giris(eski)))
        assertEquals(200, kod(giris(sunucu.kod)))
    }

    @Test fun kapanincaAnahtarGecersiz() {
        sunucu.close()
        assertTrue(runCatching { istek("GET", "/api/ayarlar") }.isFailure)
        PanelSunucu(adres, yollar, portlar = 0..0).use {
            val yanit = istek("GET", "/api/ayarlar", host = "127.0.0.1:${it.port}", port = it.port)
            assertEquals(401, kod(yanit))
        }
    }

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
