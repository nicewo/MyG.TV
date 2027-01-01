package com.mygtech.mygtv

import org.junit.Assert.*
import org.junit.Test

class GuncelleyiciTest {
    @Test fun etiket() { assertEquals(42, surumCoz("build-42")); assertNull(surumCoz("v1.0")); assertNull(surumCoz("build-4x")) }
    @Test fun yerelDerlemeGuncellenmez() { assertFalse(guncellemeVarMi(109, 3)); assertTrue(guncellemeVarMi(109, 108)); assertFalse(guncellemeVarMi(108, 108)) }
    private val dk = 60_000L
    private val t = 1_000_000_000L
    @Test fun yarimSaatteBirDenetlenir() { assertFalse(denetlenmeli(t + 29 * dk, t)); assertTrue(denetlenmeli(t + 30 * dk, t)) }
    @Test fun hatadanSonraBesDakika() { assertFalse(denetlenmeli(t + 4 * dk, 0, t)); assertTrue(denetlenmeli(t + 5 * dk, 0, t)) }
    @Test fun sonraAltiSaatErteler() { assertFalse(sorulmali(t + 359 * dk, t, 110, 110)); assertTrue(sorulmali(t + 360 * dk, t, 110, 110)) }
    @Test fun ertelemedenSonraYeniSurum() { assertTrue(sorulmali(t + dk, t, 110, 111)); assertTrue(denetlenmeli(t + 30 * dk, t)) }
    @Test fun saatGeriAlinmis() { assertTrue(denetlenmeli(t - dk, t)); assertTrue(denetlenmeli(t - dk, 0, t)); assertTrue(sorulmali(t - dk, t, 110, 110)) }
    @Test fun yalnizGithub() {
        assertTrue(adresUygun("https://github.com/a/b.apk")); assertTrue(adresUygun("https://release-assets.githubusercontent.com/x"))
        listOf("http://github.com/a", "https://github.com.kotu.com/a", "https://x@github.com/a", "https://github.com:8443/a", "https://kotugithubusercontent.com/a").forEach { assertFalse(it, adresUygun(it)) }
    }
}
