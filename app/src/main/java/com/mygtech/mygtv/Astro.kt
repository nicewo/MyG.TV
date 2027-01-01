package com.mygtech.mygtv

import kotlin.math.*

/** Güneş ve ayın gökyüzündeki yeri (derece). [az]: güneyden batıya doğru, doğu eksi. */
class Body(val alt: Double, val az: Double)

/** Düşük hassasiyetli (yaklaşık 0,3°) astronomi; internet gerektirmez. */
object Astro {
    private const val RAD = PI / 180
    private const val TILT = RAD * 23.4397

    private class Coord(val ra: Double, val dec: Double, val dist: Double = 149598000.0)

    private fun days(ms: Long) = ms / 86_400_000.0 - 0.5 + 2440588 - 2451545
    private fun coord(l: Double, b: Double, dist: Double) = Coord(
        atan2(sin(l) * cos(TILT) - tan(b) * sin(TILT), cos(l)),
        asin(sin(b) * cos(TILT) + cos(b) * sin(TILT) * sin(l)), dist)

    private fun sunCoord(d: Double): Coord {
        val m = RAD * (357.5291 + 0.98560028 * d)
        val center = RAD * (1.9148 * sin(m) + 0.02 * sin(2 * m) + 0.0003 * sin(3 * m))
        return coord(m + center + RAD * 102.9372 + PI, 0.0, 149598000.0)
    }

    private fun moonCoord(d: Double): Coord {
        val m = RAD * (134.963 + 13.064993 * d)
        return coord(RAD * (218.316 + 13.176396 * d) + RAD * 6.289 * sin(m),
            RAD * 5.128 * sin(RAD * (93.272 + 13.229350 * d)), 385001 - 20905 * cos(m))
    }

    private fun place(d: Double, c: Coord, lat: Double, lon: Double): Body {
        val phi = RAD * lat
        val h = RAD * (280.16 + 360.9856235 * d) + RAD * lon - c.ra
        return Body(asin(sin(phi) * sin(c.dec) + cos(phi) * cos(c.dec) * cos(h)) / RAD,
            atan2(sin(h), cos(h) * sin(phi) - tan(c.dec) * cos(phi)) / RAD)
    }

    fun sun(ms: Long, lat: Double, lon: Double) = days(ms).let { place(it, sunCoord(it), lat, lon) }
    fun moon(ms: Long, lat: Double, lon: Double) = days(ms).let { place(it, moonCoord(it), lat, lon) }

    /** 0 yeni ay, 0,5 dolunay, 1 yeniden yeni ay. */
    fun moonPhase(ms: Long): Double {
        val d = days(ms); val s = sunCoord(d); val m = moonCoord(d)
        val phi = acos((sin(s.dec) * sin(m.dec) + cos(s.dec) * cos(m.dec) * cos(s.ra - m.ra)).coerceIn(-1.0, 1.0))
        val inc = atan2(s.dist * sin(phi), m.dist - s.dist * cos(phi))
        val angle = atan2(cos(s.dec) * sin(s.ra - m.ra), sin(s.dec) * cos(m.dec) - cos(s.dec) * sin(m.dec) * cos(s.ra - m.ra))
        return 0.5 + 0.5 * inc * (if (angle < 0) -1 else 1) / PI
    }
}
