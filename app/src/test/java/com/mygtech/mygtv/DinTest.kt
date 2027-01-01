package com.mygtech.mygtv

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class DinTest {
    @Before @After fun sifirla() = Din.yukle(emptyList())
    private val kutahya = City("Kütahya", "", 39.42, 29.98)
    private fun ms(s: String) = LocalDateTime.parse(s).atZone(Din.zone).toInstant().toEpochMilli()
    private fun at(s: String) = Din.at(ms(s), kutahya)

    /** Diyanet 2027 Kütahya imsakiyesi: iftar erken, imsak geç gösterilmemeli. */
    @Test fun imsakiye() {
        val table = listOf("2027-02-08 06:30 18:34", "2027-02-11 06:27 18:38", "2027-02-14 06:24 18:41", "2027-02-17 06:20 18:45", "2027-02-20 06:17 18:48", "2027-02-23 06:13 18:52",
            "2027-02-26 06:09 18:55", "2027-03-01 06:05 18:58", "2027-03-04 06:00 19:01", "2027-03-08 05:54 19:06", "2027-01-01 06:44 17:54")
        val report = StringBuilder(); var ok = true
        for (row in table) { val (day, imsak, aksam) = row.split(' '); val d = LocalDate.parse(day)
            val a = (Din.iftar(d, 39.42, 29.98) - ms("${day}T$aksam")) / 60_000; val i = (Din.imsak(d, 39.42, 29.98) - ms("${day}T$imsak")) / 60_000
            report.append("$day iftar $a imsak $i; "); if (a !in 0..2 || i !in -2..0) ok = false }
        println(report); assertTrue(report.toString(), ok)
    }
    @Test fun gunler() {
        assertEquals("Miraç Kandiliniz mübarek olsun", at("2027-01-04T20:00:00").text); assertEquals("HAYIRLI KANDİLLER", at("2027-01-05T01:00:00").mahya); assertNull(at("2027-01-05T20:00:00").mahya)
        assertEquals("Yarın Miraç Kandili", at("2027-01-03T12:00:00").text); assertEquals("Ramazan'a 3 gün", at("2027-02-05T12:00:00").text)
        assertEquals("HOŞ GELDİN RAMAZAN", at("2027-02-07T21:00:00").mahya); assertEquals("Hayırlı Ramazanlar  ·  3. gün", at("2027-02-10T12:00:00").text)
        assertEquals("KADİR GECESİ", at("2027-03-05T22:00:00").mahya); assertEquals("Ramazan Bayramınız mübarek olsun", at("2027-03-09T10:00:00").text)
        assertNull(at("2027-03-08T21:00:00").mahya); assertEquals("İYİ BAYRAMLAR", at("2027-03-09T21:00:00").mahya); assertFalse(at("2027-01-04T20:00:00").fireworks)
        assertNull(at("2027-07-20T12:00:00").text); assertEquals("Mutlu yıllar", at("2027-01-01T12:00:00").text); assertEquals("Hayırlı iftarlar", at("2027-02-10T18:50:00").text)
    }
    @Test fun geriSayim() {
        fun s(t: String) = Din.sayim(ms(t), kutahya)
        assertNull(s("2027-02-07T12:00:00")); assertNull(s("2027-01-01T12:00:00")); assertNull(Din.sayim(ms("2027-02-10T12:00:00"), null))
        assertEquals("İmsak 06:29  ·  1. gün", s("2027-02-07T21:00:00")!!.note); assertEquals("SAHURUN BİTMESİNE", s("2027-02-08T03:00:00")!!.title)
        assertEquals("İFTARA", s("2027-02-08T12:00:00")!!.title); assertTrue(s("2027-02-08T18:40:00")!!.done)
        assertEquals("İmsak 06:28  ·  2. gün", s("2027-02-08T22:00:00")!!.note); assertNull(s("2027-03-08T22:00:00")); assertNull(s("2027-03-09T12:00:00"))
        for (h in listOf("2027-02-08T03:00:00", "2027-02-08T12:00:00", "2027-02-08T22:00:00")) { val x = s(h)!!; assertTrue(h, ms(h) in x.start..x.target && x.target - x.start < 14 * 3600_000L) }
    }
    @Test fun mahyaHarfleri() { for (t in listOf("HOŞ GELDİN RAMAZAN", "ELVEDA RAMAZAN", "ON BİR AYIN SULTANI", "ORUÇ TUT SIHHAT BUL", "HAYIRLI RAMAZANLAR", "HAYIRLI KANDİLLER", "KADİR GECESİ", "İYİ BAYRAMLAR"))
        assertTrue(t, Mahya.dots(t).first.size > t.count { it != ' ' } * 14 && Mahya.dots(t).second < 115) }
}
