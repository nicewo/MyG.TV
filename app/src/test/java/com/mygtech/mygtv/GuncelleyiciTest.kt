package com.mygtech.mygtv

import org.junit.Assert.*
import org.junit.Test

class GuncelleyiciTest {
    @Test fun etiket() { assertEquals(42, surumCoz("build-42")); assertNull(surumCoz("v1.0")); assertNull(surumCoz("build-4x")) }
    @Test fun yerelDerlemeGuncellenmez() { assertFalse(guncellemeVarMi(109, 3)); assertTrue(guncellemeVarMi(109, 108)); assertFalse(guncellemeVarMi(108, 108)) }
    @Test fun yalnizGithub() {
        assertTrue(adresUygun("https://github.com/a/b.apk")); assertTrue(adresUygun("https://release-assets.githubusercontent.com/x"))
        listOf("http://github.com/a", "https://github.com.kotu.com/a", "https://x@github.com/a", "https://github.com:8443/a", "https://kotugithubusercontent.com/a").forEach { assertFalse(it, adresUygun(it)) }
    }
}
