package com.mygtech.mygtv

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class AstroTest {
    private fun ms(s: String) = Instant.parse(s).toEpochMilli()
    @Test fun kisOglesi() { // Ankara'da 1 Ocak öğle yüksekliği: 90 - 39,9 - 23 = yaklaşık 27 derece
        val b = Astro.sun(ms("2027-01-01T09:52:00Z"), 39.93, 32.86)
        assertEquals(27.0, b.alt, 1.0); assertEquals(0.0, b.az, 3.0)
    }
    @Test fun sabahDoguAksamBati() {
        assertTrue(Astro.sun(ms("2027-01-01T06:00:00Z"), 39.93, 32.86).az < -30)
        assertTrue(Astro.sun(ms("2027-01-01T14:00:00Z"), 39.93, 32.86).az > 30)
        assertTrue(Astro.sun(ms("2027-01-01T21:00:00Z"), 39.93, 32.86).alt < -40)
    }
    @Test fun ayEvresi() {
        assertEquals(0.5, Astro.moonPhase(ms("2026-12-24T01:30:00Z")), 0.03)
        val yeni = Astro.moonPhase(ms("2027-01-07T20:30:00Z")); assertTrue("$yeni", yeni < 0.03 || yeni > 0.97)
    }
}
