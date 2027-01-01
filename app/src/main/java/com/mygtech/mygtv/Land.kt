package com.mygtech.mygtv

import android.graphics.*
import java.util.Calendar
import java.util.Random
import kotlin.math.*

const val WINTER = 0; const val SPRING = 1; const val SUMMER = 2; const val AUTUMN = 3
fun seasonNow() = when (Calendar.getInstance().get(Calendar.MONTH)) { in 2..4 -> SPRING; in 5..7 -> SUMMER; in 8..10 -> AUTUMN; else -> WINTER }

/** Çizimin ışığı: [day] gündüz, [lit] yanan pencere (0..1), [air] ufuk rengi. */
class Light(val day: Float, val lit: Float, val air: Int, val snow: Boolean, val season: Int)

/**
 * Kütahya'dan esinlenen manzara: karlı dağ, tepede kale, Germiyan konakları, tek minareli Ulu Cami,
 * çini vazo ve Aizanoi tapınağı. Yalnız y = 150..300 şeridi çizilir; her şey koddur, resim dosyası yoktur.
 */
object Land {
    const val TOP = 150f; const val BOTTOM = 300f
    private class House(val x: Float, val w: Float, val tall: Float, val plaster: Int, val roof: Int, val seed: Long)
    private class Tree(val x: Float, val size: Float, val kind: Int, val front: Boolean)

    private val plasters = intArrayOf(0xFFF3EBDD.toInt(), 0xFFE9C98C.toInt(), 0xFF9FC3D8.toInt(), 0xFFDB9C8B.toInt(), 0xFFF7F3EA.toInt(), 0xFFC9D4B2.toInt(), 0xFFEFD9B8.toInt())
    private val back = houses(11, 24f, 900f, 262f); private val front = houses(23, 12f, 940f, 0f)
    private val trees = Random(5).let { r -> List(64) { Tree(8 + r.nextFloat() * 944, 0.75f + r.nextFloat() * 0.6f, r.nextInt(3), r.nextInt(5) < 2) } }
    /** Kışın ve serin akşamlarda tüten bacalar. */
    val chimneys: List<PointF> = front.filterIndexed { i, _ -> i % 3 == 1 }.map { PointF(it.x + it.w * 0.72f, ground(it.x) + 5 - it.tall - 7) }
    val flag = PointF(690f, hill(690f) - 19)

    private fun houses(seed: Long, from: Float, to: Float, skip: Float): List<House> {
        val r = Random(seed); val list = ArrayList<House>(); var x = from
        while (x < to) {
            val w = 15 + r.nextFloat() * 9
            if (skip > 0 || (x + w < 436 || x > 512) && (x + w < 728 || x > 764)) list += House(x, w, 16 + r.nextFloat() * 5, plasters[r.nextInt(plasters.size)], if (r.nextInt(3) == 0) 0xFF9E4A34.toInt() else 0xFFB85A3E.toInt(), r.nextLong())
            x += w + 1.5f + if (r.nextInt(3) == 0) 8 + r.nextFloat() * 16 else r.nextFloat() * 3
        }
        return list
    }

    fun ground(x: Float) = 268 + 3 * sin(x * 0.013f)
    private fun hill(x: Float): Float { val u = (x - 640) / 88; return 250 - 60 * min(1f, 1.35f * exp(-u * u)) - 1.5f * sin(x * 0.07f) }
    private fun middle(x: Float) = 256 - 13 * (0.5f + 0.5f * sin(x * 0.011f + 2)) - 4 * sin(x * 0.031f)
    private fun far(x: Float) = 242 - 52 * (0.5f + 0.5f * sin(x * 0.0068f + 4.4f)) - 9 * abs(sin(x * 0.029f)) - 4 * abs(sin(x * 0.083f + 1))

    fun paint(light: Light, scale: Float): Bitmap {
        val b = Bitmap.createBitmap((960 * scale).toInt(), ((BOTTOM - TOP) * scale).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.scale(scale, scale); c.translate(0f, -TOP)
        Painter(c, light).all()
        return b
    }

    fun groundColor(l: Light) = Painter(Canvas(), l).soil(0.05f)

    private class Painter(val c: Canvas, val l: Light) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        val white = tone(0xFFEFF5FB.toInt(), 0f)
        /** Nesne rengini günün ışığına ve uzaklığa uydurur. */
        fun tone(color: Int, haze: Float) = mix(mix(0xFF080D19.toInt(), color, 0.13f + 0.80f * l.day), l.air, haze * (0.35f + 0.65f * l.day) + 0.06f)
        fun soil(haze: Float) = tone(if (l.snow) 0xFFDDE7F0.toInt() else intArrayOf(0xFF66705F.toInt(), 0xFF4F8A48.toInt(), 0xFF74853F.toInt(), 0xFF8A6A3A.toInt())[l.season], haze)

        fun shape(y: (Float) -> Float, top: Int, bottom: Int, from: Float, to: Float) {
            val s = Path().apply { moveTo(0f, 301f); var x = 0f; while (x <= 962) { lineTo(x, y(x)); x += 2 }; lineTo(962f, 301f); close() }
            p.shader = LinearGradient(0f, from, 0f, to, top, bottom, Shader.TileMode.CLAMP); c.drawPath(s, p); p.shader = null
        }
        fun box(x: Float, y: Float, w: Float, h: Float, color: Int) { p.color = color; c.drawRect(x, y, x + w, y + h, p) }
        fun poly(color: Int, vararg v: Float) { p.color = color; c.drawPath(Path().apply { moveTo(v[0], v[1]); for (i in 2 until v.size step 2) lineTo(v[i], v[i + 1]); close() }, p) }
        fun glow(x: Float, y: Float, r: Float, a: Float) { if (a < 0.02f) return; p.shader = RadialGradient(x, y, r, fade(0xFFFFB04D.toInt(), a), 0x00FFB04D, Shader.TileMode.CLAMP); c.drawCircle(x, y, r, p); p.shader = null }

        fun all() {
            val cap = if (l.snow) 1f else floatArrayOf(0.85f, 0.45f, 0f, 0.15f)[l.season]
            val rock = tone(0xFF5B6E86.toInt(), 0.62f)
            shape(::far, mix(rock, mix(white, l.air, 0.25f), cap), rock, 182f, 212f)
            shape(::hill, soil(0.34f), soil(0.26f), 190f, 262f)
            castle()
            shape(::middle, soil(0.22f), soil(0.16f), 238f, 268f)
            temple()
            for (t in trees) if (!t.front && abs(t.x - 870) > 30) tree(t, middle(t.x) + 3, 0.8f, 0.2f)
            for (h in back) house(h, 264f + 1.5f * sin(h.x), 0.16f)
            mosque()
            shape(::ground, soil(0.08f), soil(0.03f), 264f, 286f)
            for (h in front) house(h, ground(h.x) + 5, 0.03f)
            for (t in trees) if (t.front && (t.x < 440 || t.x > 508) && abs(t.x - 746) > 20) tree(t, ground(t.x) + 9, 1.15f, 0.02f)
            vase()
            for (i in 0 until 9) { val x = 60f + i * 105; if (abs(x - 746) > 24) { box(x, ground(x) + 1, 0.9f, 11f, tone(0xFF2A2F38.toInt(), 0f)); p.color = mix(tone(0xFFD8D2C0.toInt(), 0f), 0xFFFFE2A0.toInt(), l.lit); c.drawCircle(x + 0.45f, ground(x) + 0.5f, 1.5f, p); glow(x, ground(x) + 2, 15f, 0.42f * l.lit) } }
        }

        /** Kütahya Kalesi: tepeyi saran sık yuvarlak kuleler, iç kale ve tepedeki yuvarlak lokanta. */
        fun castle() {
            val stone = mix(tone(0xFFC9AE82.toInt(), 0.16f), 0xFFE0944A.toInt(), 0.52f * l.lit); val dark = mix(stone, 0xFF1A1420.toInt(), 0.42f)
            glow(640f, 212f, 61f, 0.42f * l.lit)
            fun tower(x: Float, y: Float, w: Float, h: Float) {
                p.shader = LinearGradient(x - w / 2, 0f, x + w / 2, 0f, intArrayOf(mix(stone, Color.WHITE, 0.16f), stone, dark), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
                c.drawRect(x - w / 2, y - h, x + w / 2, y + 5, p); c.drawRect(x - w / 2 - 0.5f, y - h, x + w / 2 + 0.5f, y - h + 1.6f, p)
                for (i in 0..2) c.drawRect(x - w / 2 + i * w * 0.38f, y - h - 1.4f, x - w / 2 + i * w * 0.38f + w * 0.24f, y - h, p)
                p.shader = null; if (l.snow) box(x - w / 2, y - h - 0.5f, w, 0.9f, white)
            }
            fun ring(from: Float, to: Float, step: Float, lift: Float, h: Float) {
                var x = from
                while (x < to) { val y = hill(x) - lift; val n = hill(x + step) - lift
                    poly(dark, x, y - h * 0.66f, x + step, n - h * 0.66f, x + step, n + 6, x, y + 6)
                    for (i in 0 until 4) box(x + i * step / 4, mix2(y, n, i / 4f) - h * 0.66f - 1.1f, step / 8, 1.3f, dark); x += step }
                x = from; var i = 0; while (x <= to + 0.1f) { tower(x, hill(x) - lift, 6.6f, h + if (i % 3 == 0) 2.5f else 0f); x += step; i++ }
            }
            ring(614f, 669f, 11f, 9f, 12f)
            box(651f, hill(654f) - 29, 6f, 12f, stone); box(645.5f, hill(654f) - 32, 17f, 4f, mix(mix(stone, Color.WHITE, 0.25f), 0xFFFFD98A.toInt(), 0.8f * l.lit)); poly(tone(0xFF8B4A3A.toInt(), 0.1f), 644.5f, hill(654f) - 32, 654f, hill(654f) - 36.5f, 663.5f, hill(654f) - 32)
            ring(580f, 701f, 11f, 0f, 13f)
        }
        fun mix2(a: Float, b: Float, t: Float) = a + (b - a) * t

        /** Aizanoi Zeus Tapınağı: ayakta kalan sütunlar ve yarım alınlık. */
        fun temple() {
            val y = middle(870f) + 3; val m = mix(tone(0xFFE3D7BF.toInt(), 0.12f), 0xFFE8A55C.toInt(), 0.42f * l.lit); val d = mix(m, 0xFF1A1420.toInt(), 0.35f)
            glow(870f, y - 10, 40f, 0.3f * l.lit)
            box(843f, y - 2, 54f, 4f, d); box(845f, y - 4, 50f, 2f, m)
            for (i in 0..7) { val x = 847f + i * 6.3f; val h = if (i == 6) 11f else 18f; p.shader = LinearGradient(x, 0f, x + 2.6f, 0f, mix(m, Color.WHITE, 0.2f), d, Shader.TileMode.CLAMP); c.drawRect(x, y - 4 - h, x + 2.6f, y - 4, p); p.shader = null; if (i != 6) box(x - 0.6f, y - 23.2f, 3.8f, 1.3f, m) }
            box(846f, y - 26.4f, 36f, 3.2f, m); poly(m, 846f, y - 26.4f, 864f, y - 33.5f, 872f, y - 30f, 877f, y - 26.4f); box(890f, y - 26.4f, 5f, 3.2f, m)
        }

        /** Germiyan Sokağı konağı: dar taş kat, üstte çıkmalı cumba, geniş saçak. */
        fun house(h: House, y: Float, haze: Float) {
            val r = Random(h.seed); val wall = tone(h.plaster, haze); val wood = tone(0xFF5A3B28.toInt(), haze); val roof = if (l.snow) mix(white, l.air, haze) else tone(h.roof, haze)
            val low = h.tall * 0.42f; val x = h.x; val w = h.w
            box(x + 1.4f, y - low, w - 2.8f, low + 2, mix(wall, tone(0xFF8C8374.toInt(), haze), 0.55f)); box(x + w * 0.42f, y - low * 0.72f, 2.8f, low * 0.72f + 1, wood)
            box(x, y - h.tall, w, h.tall - low, wall); box(x, y - low - 0.5f, w, 0.9f, wood); box(x, y - h.tall, 0.7f, h.tall - low, wood); box(x + w - 0.7f, y - h.tall, 0.7f, h.tall - low, wood)
            poly(roof, x - 2.4f, y - h.tall + 0.4f, x + w * 0.24f, y - h.tall - 5.6f, x + w * 0.76f, y - h.tall - 5.6f, x + w + 2.4f, y - h.tall + 0.4f); box(x - 2.4f, y - h.tall, w + 4.8f, 0.8f, mix(roof, Color.BLACK, 0.35f))
            box(x + w * 0.70f, y - h.tall - 8f, 2f, 4.2f, tone(0xFF9A6B55.toInt(), haze))
            val n = if (w > 19) 4 else 3; val lamp = r.nextFloat() < 0.78f
            for (i in 0 until n) { val a = x + w * (i + 0.5f) / n - 1.1f; val t = y - h.tall + 2.1f; val on = lamp && r.nextFloat() < 0.8f
                box(a - 0.5f, t - 0.5f, 3.2f, h.tall - low - 3.2f, tone(Color.WHITE, haze)); box(a, t, 2.2f, h.tall - low - 4.2f, if (on) mix(tone(0xFF3C4A5E.toInt(), haze), 0xFFFFCB6B.toInt(), l.lit) else tone(0xFF36435A.toInt(), haze)) }
            if (lamp) glow(x + w / 2, y - h.tall * 0.68f, w * 0.95f, 0.24f * l.lit)
        }

        /** Ulu Cami: geniş gövde, kubbeler ve tek minare. */
        fun mosque() {
            val y = 274f; val s = mix(tone(0xFFE6DCC8.toInt(), 0.08f), 0xFFFFC98A.toInt(), 0.34f * l.lit); val d = mix(s, 0xFF1C1824.toInt(), 0.26f); val lead = if (l.snow) white else tone(0xFF7D8C9A.toInt(), 0.08f)
            fun dome(x: Float, b: Float, r: Float) { p.shader = RadialGradient(x - r * 0.4f, b - r * 0.7f, r * 1.7f, mix(lead, Color.WHITE, 0.3f), mix(lead, Color.BLACK, 0.3f), Shader.TileMode.CLAMP); c.drawArc(x - r, b - r, x + r, b + r, 180f, 180f, true, p); p.shader = null; box(x - 0.35f, b - r - 3, 0.7f, 3f, tone(0xFFE0B54A.toInt(), 0f)) }
            glow(474f, y - 20, 62f, 0.26f * l.lit)
            dome(456f, y - 17, 7.5f); dome(487f, y - 17, 7.5f); box(460f, y - 21, 23f, 5f, d); dome(471.5f, y - 21, 11.5f)
            box(446f, y - 17, 51f, 19f, s); box(446f, y - 17, 51f, 1.2f, d)
            for (i in 0..5) { val x = 449.5f + i * 8; p.color = mix(tone(0xFF43536A.toInt(), 0f), 0xFFFFD27A.toInt(), l.lit); c.drawPath(Path().apply { addRoundRect(x, y - 13, x + 3.8f, y - 5, 1.9f, 1.9f, Path.Direction.CW) }, p) }
            val m = 503f; p.shader = LinearGradient(m - 2, 0f, m + 2, 0f, mix(s, Color.WHITE, 0.2f), d, Shader.TileMode.CLAMP)
            c.drawRect(m - 2.6f, y - 14, m + 2.6f, y + 2, p); c.drawRect(m - 1.7f, y - 47, m + 1.7f, y - 14, p); c.drawRect(m - 3.1f, y - 38, m + 3.1f, y - 35.6f, p); p.shader = null
            poly(lead, m - 2.3f, y - 47, m, y - 58, m + 2.3f, y - 47); box(m - 0.3f, y - 61, 0.6f, 3.2f, tone(0xFFE0B54A.toInt(), 0f)); glow(m, y - 37, 13f, 0.42f * l.lit)
        }

        /** Şehrin simgesi çini vazo ve havuzu. */
        fun vase() {
            val x = 746f; val y = ground(746f) + 7; val glaze = mix(tone(0xFFF8F6EF.toInt(), 0f), 0xFFFFF0D0.toInt(), 0.5f * l.lit); val blue = tone(0xFF1747A6.toInt(), 0f).let { mix(it, 0xFF1747A6.toInt(), 0.6f * l.lit) }; val red = mix(tone(0xFFD0382B.toInt(), 0f), 0xFFD0382B.toInt(), 0.6f * l.lit); val sea = mix(tone(0xFF1FA3B0.toInt(), 0f), 0xFF1FA3B0.toInt(), 0.6f * l.lit)
            glow(x, y - 12, 34f, 0.36f * l.lit); p.color = tone(0xFFB8B2A4.toInt(), 0f); c.drawOval(x - 18, y - 2.4f, x + 18, y + 4.2f, p); p.color = if (l.snow) white else sea; c.drawOval(x - 15.5f, y - 1.6f, x + 15.5f, y + 3.2f, p); box(x - 4.5f, y - 3, 9f, 4f, tone(0xFFD6CFBE.toInt(), 0f))
            val v = Path().apply { moveTo(x - 3.6f, y - 3); cubicTo(x - 5, y - 7, x - 11.5f, y - 11, x - 9.6f, y - 18); cubicTo(x - 8.4f, y - 22.5f, x - 3, y - 23.5f, x - 2.8f, y - 27); lineTo(x - 4.8f, y - 31); lineTo(x + 4.8f, y - 31); lineTo(x + 2.8f, y - 27); cubicTo(x + 3, y - 23.5f, x + 8.4f, y - 22.5f, x + 9.6f, y - 18); cubicTo(x + 11.5f, y - 11, x + 5, y - 7, x + 3.6f, y - 3); close() }
            p.color = glaze; c.drawPath(v, p); c.save(); c.clipPath(v)
            box(x - 12, y - 6.4f, 24f, 1.6f, blue); box(x - 12, y - 23.6f, 24f, 1.4f, blue); box(x - 12, y - 31, 24f, 1.6f, blue); box(x - 12, y - 8.6f, 24f, 0.8f, sea)
            for (k in -1..1) { val u = x + k * 7.4f; p.color = blue; for (a in 0..5) c.drawCircle(u + 2.1f * cos(a * PI.toFloat() / 3), y - 15 + 2.1f * sin(a * PI.toFloat() / 3), 1.25f, p); p.color = red; c.drawCircle(u, y - 15, 1.35f, p); p.color = sea; c.drawCircle(u + 3.7f, y - 19.5f, 0.9f, p); c.drawCircle(u + 3.7f, y - 11, 0.9f, p) }
            p.shader = LinearGradient(x - 10, 0f, x + 10, 0f, intArrayOf(0x40FFFFFF, 0, 0x50101828), floatArrayOf(0.1f, 0.45f, 1f), Shader.TileMode.CLAMP); c.drawRect(x - 12, y - 31, x + 12, y, p); p.shader = null; c.restore()
        }

        fun tree(t: Tree, y: Float, k: Float, haze: Float) {
            val s = t.size * k; val x = t.x
            if (t.kind == 0) { // çam dört mevsim yeşil
                val g = tone(0xFF2C5A41.toInt(), haze); for (i in 0..2) poly(if (l.snow) mix(g, white, 0.62f - i * 0.12f) else mix(g, Color.WHITE, 0.04f * i), x, y - (18 - i * 4.2f) * s, x - (2.6f + i * 1.3f) * s, y - (10.5f - i * 4) * s, x + (2.6f + i * 1.3f) * s, y - (10.5f - i * 4) * s)
                box(x - 0.5f * s, y - 2.6f * s, s, 3.4f * s, tone(0xFF4A3526.toInt(), haze)); return
            }
            val trunk = tone(0xFF5C4431.toInt(), haze); p.color = trunk; p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
            fun twig(a: Float, b: Float, e: Float, f: Float, w: Float) { p.strokeWidth = w * s; c.drawLine(x + a * s, y - b * s, x + e * s, y - f * s, p) }
            twig(0f, -1f, 0f, 7f, 1.2f)
            if (l.season == WINTER || l.snow) { if (l.snow) p.color = mix(trunk, white, 0.5f); twig(0f, 5f, -4f, 11f, 0.7f); twig(0f, 6f, 4f, 11.5f, 0.7f); twig(0f, 7f, 0.5f, 14f, 0.7f); twig(-2f, 8f, -2.2f, 13f, 0.45f); twig(2f, 8.6f, 2.6f, 13.4f, 0.45f); p.style = Paint.Style.FILL; return }
            p.style = Paint.Style.FILL
            val leaf = when (l.season) { SPRING -> intArrayOf(0xFFF7B3CC.toInt(), 0xFFFFE3EC.toInt(), 0xFF93C96E.toInt()); SUMMER -> intArrayOf(0xFF4C8C3B.toInt(), 0xFF639E43.toInt(), 0xFF3C7736.toInt()); else -> intArrayOf(0xFFE58B2C.toInt(), 0xFFC9522A.toInt(), 0xFFE6B63E.toInt()) }[(t.kind + (x * 7).toInt()) % 3]
            val o = tone(leaf, haze); p.color = mix(o, Color.BLACK, 0.22f); c.drawCircle(x, y - 9 * s, 5.2f * s, p); p.color = o; c.drawCircle(x - 3 * s, y - 10 * s, 3.9f * s, p); c.drawCircle(x + 2.9f * s, y - 10.4f * s, 3.9f * s, p); p.color = mix(o, Color.WHITE, 0.2f * l.day + 0.04f); c.drawCircle(x - 0.8f * s, y - 13 * s, 3.9f * s, p)
        }
    }
}
