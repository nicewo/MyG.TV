package com.mygtech.mygtv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test fun noPinOrLockFields() {
        val json = sample.json()
        assertFalse("pin" in json)
        assertFalse("locked" in json)
    }
}
