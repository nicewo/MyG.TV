package com.mygtech.mygtv

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class YedekTest {
    private val sample = Yedek(
        listOf("com.netflix.ninja", "com.google.android.youtube.tv", "com.mygtech.orbit"),
        setOf("com.trt.tabii.android"),
        City("Kütahya \"merkez\" \\", "", 39.4242, 29.9833),
    )

    @Test fun roundTrip() {
        val back = Yedek.decode(sample.encode())!!
        assertEquals(sample.favorites, back.favorites)
        assertEquals(sample.hidden, back.hidden)
        assertEquals(sample.city!!.name, back.city!!.name)
        assertEquals(sample.city!!.lat, back.city!!.lat, 0.0)
        assertEquals(sample.city!!.lon, back.city!!.lon, 0.0)
    }

    @Test fun roundTripEmptyWithoutCity() {
        val empty = Yedek(emptyList(), emptySet(), null)
        assertEquals(empty, Yedek.decode(empty.encode()))
    }

    @Test fun pastedWhitespaceIgnored() {
        val code = sample.encode()
        assertEquals(sample.favorites, Yedek.decode("  " + code.chunked(20).joinToString("\n") + "\n")!!.favorites)
    }

    @Test fun brokenCodeRejected() {
        val code = sample.encode()
        assertNull(Yedek.decode(""))
        assertNull(Yedek.decode("bozuk kod!"))
        assertNull(Yedek.decode(code.dropLast(6)))
        assertNull(Yedek.decode(code.substring(4)))
        assertNull(Yedek.decode(Yedek.pack("{\"v\":2,\"favorites\":[],\"hidden\":[]}")))
        assertNull(Yedek.decode(Yedek.pack("{\"v\":1,\"favorites\":[]}")))
        assertNull(Yedek.decode(Yedek.pack("{\"v\":1,\"favorites\":[5],\"hidden\":[]}")))
        assertNull(Yedek.decode(Yedek.pack(sample.json() + "x")))
    }

    private val gun = OzelGun("d1", "Doğum günü", Tur.entries.first(), 3, 5, null, 1, "Kutlu olsun", null, true)

    /** Panel yollarının yazdığı her şey [yazilan] listesine düşer. */
    private val yazilan = mutableListOf<String>()

    private fun yol(yontem: String, ad: String) = panelYollari(
        dosya = { ByteArray(0) },
        gunlerOku = { listOf(gun) },
        gunlerYaz = { yazilan.add("gunler"); true },
        ayarOku = { Ayarlar() },
        ayarYaz = { yazilan.add("ayarlar") },
        uygulamalar = UygulamaKaynagi(
            oku = { UygulamaDurumu(emptyList(), sample.favorites, sample.hidden, setOf("kilitli.uygulama")) },
            yaz = { _, _ -> yazilan.add("uygulamalar") },
            ikon = { null },
        ),
        sehir = SehirKaynagi(simdiki = { sample.city }, ara = { emptyList() }, sec = { yazilan.add("sehir") }),
    ).first { it.yontem == yontem && it.yol == ad }

    private fun indir() = yol("GET", "/api/yedek").isle(ByteArray(0)).govde.toString(Charsets.UTF_8)

    @Test fun version1Read() {
        for (metin in listOf(sample.encode(), sample.json())) {
            val y = Yedek.oku(metin)
            assertEquals(sample.favorites, y.favorites)
            assertEquals(sample.hidden, y.hidden)
            assertNull(y.gunler)
            assertNull(y.ayarlar)
        }
    }

    @Test fun version2RoundTrip() {
        val y = Yedek.oku(indir())
        assertEquals(sample.favorites, y.favorites)
        assertEquals(sample.hidden, y.hidden)
        assertEquals(sample.city!!.name, y.city!!.name)
        assertEquals(listOf(gun), y.gunler)
        assertEquals(Ayarlar(), y.ayarlar)
        yol("POST", "/api/yedek").isle(indir().toByteArray())
        assertEquals(listOf("gunler", "ayarlar", "uygulamalar", "sehir"), yazilan)
    }

    @Test fun halfBrokenFileWritesNothing() {
        val dosya = indir()
        val bozuklar = listOf(
            JSONObject(dosya).apply { getJSONArray("gunler").put(JSONObject().put("id", "x")) },
            JSONObject(dosya).apply { getJSONObject("ayarlar").put("fisek", "evet") },
            JSONObject(dosya).apply { getJSONArray("hidden").put(5) },
            JSONObject(dosya).apply { getJSONObject("city").put("lat", 200) },
        )
        for (bozuk in bozuklar) {
            assertThrows(IllegalArgumentException::class.java) { yol("POST", "/api/yedek").isle(bozuk.toString().toByteArray()) }
        }
        assertEquals(emptyList<String>(), yazilan)
    }

    @Test fun fileHasNoPinOrLockList() {
        val dosya = indir()
        assertEquals(setOf("v", "favorites", "hidden", "city", "gunler", "ayarlar"), JSONObject(dosya).keys().asSequence().toSet())
        assertFalse("kilitli.uygulama" in dosya)
        assertFalse("\"pin" in dosya)
    }

    @Test fun noPinOrLockFields() {
        val json = sample.json()
        assertFalse("pin" in json)
        assertFalse("locked" in json)
    }
}
