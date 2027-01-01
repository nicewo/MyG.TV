package com.mygtech.mygtv

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.View
import java.util.Random
import java.util.concurrent.Executors
import kotlin.math.*

/** Gökyüzünün çizilecek anı. Gösteri modunda elle de kurulur. */
class SkyState(val sun: Body, val moon: Body, val moonPhase: Double, val code: Int, val cover: Int, val wind: Float, val festive: Boolean = false)

private fun mix(a: Int, b: Int, t: Float): Int {
    val k = t.coerceIn(0f, 1f)
    fun c(s: Int) = (((a ushr s) and 255) + (((b ushr s) and 255) - ((a ushr s) and 255)) * k).toInt() shl s
    return c(24) or c(16) or c(8) or c(0)
}
private fun ramp(v: Double, from: Double, to: Double) = ((v - from) / (to - from)).coerceIn(0.0, 1.0).toFloat().let { it * it * (3 - 2 * it) }
private fun fade(c: Int, a: Float) = (c and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)

/**
 * Canlı manzara. Gökyüzü ve tepeler dakikada bir küçük bitmap'e çizilir; her karede yalnızca
 * güneş/ay, bulut, yağış gibi hareketliler eklenir (saniyede 30 kare). Çizim alanı 960x540 birimdir.
 */
class Sky(context: Context) : View(context) {
    private class Scene(val sky: Bitmap, val land: Bitmap)
    private class Cloud(var x: Float, val y: Float, val size: Float, val speed: Float, val shape: Int, val alpha: Float)
    private class Burst(val x: Float, val y: Float, val at: Long, val color: Int, val r: Float)

    /** Kişisel resim varken güneş ve ay sol üçte bire girmez. */
    var left = 0.05f
    private var state: SkyState? = null
    private var asked: SkyState? = null
    private var scene: Scene? = null
    private var old: Scene? = null
    private var faded = 0L
    private var running = false
    private var last = 0L
    private val builder = Executors.newSingleThreadExecutor()
    private val random = Random(7)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val area = RectF()
    private val path = Path()

    private val glow = Bitmap.createBitmap(128, 128, Bitmap.Config.ALPHA_8).also {
        Canvas(it).drawRect(0f, 0f, 128f, 128f, Paint().apply {
            shader = RadialGradient(64f, 64f, 64f, intArrayOf(Color.BLACK, 0x8C000000.toInt(), 0x30000000, 0), floatArrayOf(0f, 0.25f, 0.55f, 1f), Shader.TileMode.CLAMP) })
    }
    private val rays = Bitmap.createBitmap(256, 256, Bitmap.Config.ALPHA_8).also { b ->
        val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(128f, 128f, 128f, intArrayOf(0x66000000, 0x22000000, 0), floatArrayOf(0.15f, 0.5f, 1f), Shader.TileMode.CLAMP)
        for (i in 0 until 14) { c.save(); c.rotate(i * 360f / 14, 128f, 128f); val s = if (i % 2 == 0) 10f else 5f
            c.drawPath(Path().apply { moveTo(128f, 128f); lineTo(128 - s, 0f); lineTo(128 + s, 0f); close() }, p); c.restore() }
    }
    private val shapes = List(3) { cloudShape(Random(20L + it)) }
    private val stars = List(3) { FloatArray(110) { i -> if (i % 2 == 0) random.nextFloat() * 960 else 70 + random.nextFloat() * random.nextFloat() * 195 } }
    private val drops = FloatArray(110 * 3) { random.nextFloat() }
    private val lines = FloatArray(110 * 4)
    private val points = FloatArray(110 * 2)
    private val clouds = ArrayList<Cloud>()
    private val bursts = ArrayList<Burst>()
    private var moon: Bitmap? = null
    private var tint = 0xFF3D6FA8.toInt()
    private var tinting: ValueAnimator? = null
    private var flash = 0L
    private var nextFlash = 0L
    private var bolt = Path()
    private var shoot = 0L
    private var birds = 0L

    private val frame = object : Runnable {
        override fun run() { if (running) { invalidate(); postDelayed(this, 33) } }
    }

    fun run(on: Boolean) {
        if (running == on) return
        running = on; last = 0; removeCallbacks(frame)
        if (on) post(frame)
    }

    override fun onDetachedFromWindow() { run(false); builder.shutdown(); super.onDetachedFromWindow() }

    fun tint(target: Int) {
        tinting?.cancel()
        tinting = ValueAnimator.ofObject(ArgbEvaluator(), tint, target).apply { duration = 450; addUpdateListener { tint = it.animatedValue as Int }; start() }
    }

    fun show(next: SkyState) {
        val before = asked; asked = next // state arka plandan geç gelir, karşılaştırma son istekle yapılır
        if (before == null || abs(before.moonPhase - next.moonPhase) > 0.004) moon = moonBitmap(next.moonPhase)
        if (before == null || before.code != next.code || abs(before.cover - next.cover) > 8) seedClouds(next)
        if (builder.isShutdown) return
        builder.execute {
            val built = Scene(paintSky(next), paintLand(next))
            post { old = scene; scene = built; state = next; faded = SystemClock.uptimeMillis(); if (!running) invalidate() }
        }
    }

    private fun seedClouds(s: SkyState) {
        clouds.clear()
        val cover = if (isRain(s.code) || isSnow(s.code)) max(s.cover, 75) else s.cover
        for (i in 0 until (if (isFog(s.code)) 3 else (cover * 0.13f).roundToInt())) {
            val depth = random.nextFloat()
            clouds += Cloud(random.nextFloat() * 1300 - 200, 62 + depth * 130 + random.nextFloat() * 24, 0.75f + depth * 1.15f, 0.35f + depth * 0.9f, i % 3, 0.55f + depth * 0.4f)
        }
        clouds.sortBy { it.size }
    }

    private fun place(b: Body): PointF {
        val side = ((b.az / 115).coerceIn(-1.0, 1.0) * 0.5 + 0.5).toFloat()
        val y = if (b.alt > 0) 262 - (b.alt / 70).coerceAtMost(1.0).pow(0.75) * 180 else 262 - b.alt * 5
        return PointF((left + side * (0.95f - left)) * 960, max(y.toFloat(), 92f))
    }

    // --- dakikada bir çizilen katmanlar ---

    private val keys = doubleArrayOf(-16.0, -8.0, -3.0, 1.0, 8.0, 25.0, 60.0)
    private val top = intArrayOf(0xFF040814.toInt(), 0xFF0A1236.toInt(), 0xFF182560.toInt(), 0xFF27468A.toInt(), 0xFF23609F.toInt(), 0xFF155CA8.toInt(), 0xFF1258A6.toInt())
    private val middle = intArrayOf(0xFF091331.toInt(), 0xFF202B62.toInt(), 0xFF5D4A86.toInt(), 0xFFA8708C.toInt(), 0xFF6A9DC8.toInt(), 0xFF3C88CC.toInt(), 0xFF3584CE.toInt())
    private val low = intArrayOf(0xFF142343.toInt(), 0xFF4B3F70.toInt(), 0xFFDB7358.toInt(), 0xFFFF9C55.toInt(), 0xFFF2C78F.toInt(), 0xFF8FC3E8.toInt(), 0xFF86BFEA.toInt())
    private fun shade(list: IntArray, alt: Double): Int {
        if (alt <= keys[0]) return list[0]
        for (i in 1 until keys.size) if (alt < keys[i]) return mix(list[i - 1], list[i], ((alt - keys[i - 1]) / (keys[i] - keys[i - 1])).toFloat())
        return list.last()
    }
    private fun dayOf(s: SkyState) = ramp(s.sun.alt, -7.0, 9.0)
    private fun nightOf(s: SkyState) = 1 - ramp(s.sun.alt, -13.0, -3.0)
    private fun goldOf(s: SkyState) = ramp(s.sun.alt, -7.0, 0.0) * (1 - ramp(s.sun.alt, 4.0, 14.0))
    private fun grey(s: SkyState): Float = when { isStorm(s.code) -> 0.9f; isRain(s.code) || isSnow(s.code) -> 0.72f; isFog(s.code) -> 0.7f; else -> (s.cover / 100f).pow(2) * 0.6f }
    private fun sky(list: IntArray, s: SkyState, lift: Float): Int {
        val dull = mix(0xFF0C121D.toInt(), if (isStorm(s.code)) 0xFF3A4555.toInt() else 0xFF74859A.toInt(), dayOf(s) * lift + (1 - dayOf(s)) * 0.10f * lift)
        return mix(shade(list, s.sun.alt), dull, grey(s))
    }

    private fun paintSky(s: SkyState): Bitmap {
        val b = Bitmap.createBitmap(480, 300, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint(Paint.DITHER_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, 150f, intArrayOf(sky(top, s, 0.7f), sky(middle, s, 0.9f), sky(low, s, 1.1f)), floatArrayOf(0f, 0.58f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 480f, 300f, p)
        // Ufukta, güneşin olduğu yanda sıcak ışık
        val warm = goldOf(s) * (1 - grey(s))
        if (warm > 0.02f) {
            val at = place(s.sun)
            p.shader = RadialGradient(at.x / 2, 134f, 210f, intArrayOf(fade(0xFFFFB066.toInt(), 0.75f * warm), fade(0xFFFF7A4A.toInt(), 0.28f * warm), 0x00FF7A4A), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, 480f, 300f, p)
        }
        return b
    }

    private fun paintLand(s: SkyState): Bitmap {
        val b = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        val day = dayOf(s); val night = nightOf(s); val air = sky(low, s, 1f); val r = Random(42)
        val ground = mix(0xFF070C17.toInt(), 0xFF1F4A3E.toInt(), day)
        val white = mix(0xFF50617F.toInt(), 0xFFDDE8F2.toInt(), day)
        fun ridge(seed: Int, base: Float, amp: Float, x: Float): Float {
            val k = seed * 1.7f
            return base - amp * (0.5f + 0.28f * sin(x * 0.0085f + k) + 0.16f * sin(x * 0.021f + k * 2.3f) + 0.07f * sin(x * 0.057f + k * 3.1f))
        }
        fun layer(seed: Int, base: Float, amp: Float, haze: Float) {
            val shape = Path().apply { moveTo(0f, 540f); var x = 0f; while (x <= 964) { lineTo(x, ridge(seed, base, amp, x)); x += 4 }; lineTo(964f, 540f); close() }
            val color = mix(ground, air, haze)
            p.shader = LinearGradient(0f, base - amp, 0f, base + 26, if (isSnow(s.code)) mix(color, white, 0.8f) else mix(color, Color.WHITE, 0.05f * day), color, Shader.TileMode.CLAMP)
            c.drawPath(shape, p); p.shader = null
        }
        layer(1, 262f, 78f, 0.58f); layer(2, 272f, 46f, 0.34f); layer(3, 282f, 24f, 0.13f)
        // Küçük köy: evler ve çamlar; gece pencereler yanar
        val dark = mix(mix(ground, air, 0.10f), Color.BLACK, 0.35f)
        for (i in 0 until 46) {
            val x = 20 + r.nextFloat() * 920; val y = ridge(3, 282f, 24f, x) + 2
            if (i % 3 != 0) {
                val h = 7 + r.nextFloat() * 8; p.color = if (isSnow(s.code) && i % 2 == 0) mix(dark, white, 0.45f) else dark
                c.drawPath(Path().apply { moveTo(x, y - h); lineTo(x - h * 0.34f, y); lineTo(x + h * 0.34f, y); close() }, p)
            } else {
                val w = 8 + r.nextFloat() * 6; val h = 5 + r.nextFloat() * 3
                p.color = dark; c.drawRect(x, y - h, x + w, y + 2, p)
                p.color = if (isSnow(s.code)) white else mix(dark, 0xFF7A3B2E.toInt(), 0.5f * day)
                c.drawPath(Path().apply { moveTo(x - 1.5f, y - h); lineTo(x + w / 2, y - h - 4.5f); lineTo(x + w + 1.5f, y - h); close() }, p)
                val lit = 1 - ramp(s.sun.alt, -4.0, 3.0)
                if (lit > 0.05f) {
                    p.color = fade(0xFFFFC766.toInt(), lit); c.drawRect(x + 1.8f, y - h + 1.5f, x + 3.8f, y - h + 3.7f, p); if (w > 10) c.drawRect(x + w - 4, y - h + 1.5f, x + w - 2, y - h + 3.7f, p)
                    p.shader = RadialGradient(x + w / 2, y - h / 2, 13f, fade(0xFFFFB84D.toInt(), 0.30f * lit), 0x00FFB84D, Shader.TileMode.CLAMP); c.drawCircle(x + w / 2, y - h / 2, 13f, p); p.shader = null
                }
            }
        }
        // Kartların altındaki zemin koyulaşır, yazılar her havada okunur
        p.shader = LinearGradient(0f, 276f, 0f, 400f, intArrayOf(0, 0xB3060A12.toInt(), 0xF2060A12.toInt()), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 276f, 960f, 540f, p)
        // Üst çubuk için hafif gölge
        p.shader = LinearGradient(0f, 0f, 0f, 96f, fade(0xFF02050B.toInt(), 0.30f + 0.18f * day - 0.1f * night), 0, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 960f, 96f, p)
        return b
    }

    private fun cloudShape(r: Random): Bitmap {
        val b = Bitmap.createBitmap(256, 112, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until 22) {
            val t = r.nextFloat(); val x = 42 + t * 172; val size = 17 + 27 * sin(t * PI.toFloat()) * (0.6f + 0.4f * r.nextFloat()); val y = 74 - size * 0.55f * r.nextFloat()
            p.shader = RadialGradient(x, y, size, intArrayOf(0xB3FFFFFF.toInt(), 0x66FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP); c.drawCircle(x, y, size, p)
        }
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        p.shader = LinearGradient(0f, 42f, 0f, 104f, 0x00405068, 0x8C3C4C64.toInt(), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, 256f, 112f, p)
        return b
    }

    private fun moonBitmap(phase: Double): Bitmap {
        val n = 112; val px = IntArray(n * n); val r = n / 2f - 2
        val spots = arrayOf(floatArrayOf(-0.35f, -0.3f, 0.3f), floatArrayOf(0.2f, -0.45f, 0.2f), floatArrayOf(0.1f, 0.15f, 0.26f), floatArrayOf(-0.45f, 0.3f, 0.17f), floatArrayOf(0.5f, 0.1f, 0.15f), floatArrayOf(0.15f, 0.6f, 0.13f))
        for (y in 0 until n) for (x in 0 until n) {
            val u = (x - n / 2f + 0.5f) / r; val v = (y - n / 2f + 0.5f) / r; val d = hypot(u, v); if (d > 1.03f) continue
            val edge = cos(2 * PI * phase).toFloat() * sqrt(max(0f, 1 - v * v))
            val lit = (((if (phase < 0.5) u - edge else -u - edge) + 0.05f) / 0.10f).coerceIn(0f, 1f)
            var tone = 1f; for (s in spots) tone -= 0.17f * (1 - (hypot(u - s[0], v - s[1]) / s[2]).pow(3)).coerceAtLeast(0f)
            val color = mix(0xFF1B2640.toInt(), mix(0xFF9C937F.toInt(), 0xFFFFF6E0.toInt(), tone), lit)
            px[y * n + x] = fade(color, ((1.03f - d) / 0.05f).coerceIn(0f, 1f) * (0.35f + 0.65f * lit))
        }
        return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    }

    // --- her kare ---

    override fun onDraw(canvas: Canvas) {
        val s = state; val now = scene
        if (s == null || now == null) { canvas.drawColor(0xFF060A12.toInt()); return }
        val time = SystemClock.uptimeMillis(); val dt = if (last == 0L) 0f else min((time - last) / 1000f, 0.1f); last = time
        val k = width / 960f; canvas.save(); canvas.scale(k, k)
        val blend = ((time - faded) / 1200f).coerceIn(0f, 1f); val before = old
        if (blend >= 1f) old = null
        fun layer(of: (Scene) -> Bitmap, from: Float, to: Float, h: Float) {
            canvas.save(); canvas.clipRect(0f, from, 960f, to); area.set(0f, 0f, 960f, h)
            if (before != null && blend < 1f) { paint.alpha = 255; canvas.drawBitmap(of(before), null, area, paint) }
            paint.alpha = (blend * 255).toInt(); canvas.drawBitmap(of(now), null, area, paint); paint.alpha = 255; canvas.restore()
        }
        paint.colorFilter = null
        layer({ it.sky }, 0f, 292f, 600f) // altını tepeler tamamen örter
        val day = dayOf(s); val night = nightOf(s); val clear = 1 - (s.cover / 100f).pow(2) * 0.85f - if (isRain(s.code)) 0.35f else if (isSnow(s.code) || isFog(s.code)) 0.22f else 0f
        canvas.save(); canvas.clipRect(0f, 0f, 960f, 300f)
        drawStars(canvas, time, night * clear)
        drawMoon(canvas, s, day, clear)
        drawSun(canvas, s, time, clear)
        drawClouds(canvas, s, dt, day)
        if (s.festive && night > 0.4f) drawFireworks(canvas, time)
        if (isStorm(s.code)) drawLightning(canvas, time)
        if (day > 0.6f && !isRain(s.code) && !isSnow(s.code)) drawBirds(canvas, time)
        canvas.restore()
        layer({ it.land }, 0f, 96f, 540f); layer({ it.land }, 180f, 540f, 540f)
        canvas.save(); canvas.clipRect(0f, 0f, 960f, 300f)
        if (isFog(s.code)) drawFog(canvas, time, day)
        if (isSnow(s.code)) drawSnow(canvas, s, time) else if (isRain(s.code)) drawRain(canvas, s, time)
        canvas.restore()
        // Başlığın arkası hafif koyulaşır; sis ve açık bulutta da okunur
        if (left > 0.2f) { paint.color = fade(0xFF06101E.toInt(), 0.14f + 0.16f * day); area.set(150f, 64f, 750f, 282f); canvas.drawBitmap(glow, null, area, paint) }
        // Seçili uygulamanın rengi zemine yayılır
        paint.color = fade(tint, 0.34f); area.set(-160f, 250f, 1120f, 800f); canvas.save(); canvas.clipRect(0f, 284f, 960f, 540f); canvas.drawBitmap(glow, null, area, paint); canvas.restore(); paint.color = Color.BLACK
        canvas.restore()
    }

    private fun halo(c: Canvas, x: Float, y: Float, r: Float, color: Int, a: Float) { paint.color = fade(color, a); area.set(x - r, y - r, x + r, y + r); c.drawBitmap(glow, null, area, paint); paint.color = Color.BLACK }

    private fun drawStars(c: Canvas, time: Long, a: Float) {
        if (a < 0.03f) return
        paint.strokeCap = Paint.Cap.ROUND
        for (i in 0..2) { paint.color = fade(if (i == 1) 0xFFBFD4FF.toInt() else Color.WHITE, a * (0.62f + 0.33f * sin(time / (900f + i * 370) + i * 2))); paint.strokeWidth = 1f + i * 0.55f; c.drawPoints(stars[i], paint) }
        if (time > shoot + 1000) { if (shoot == 0L || time > shoot + 14_000) shoot = time + 2000 + random.nextInt(18_000) }
        val t = (time - shoot) / 800f
        if (t in 0f..1f) { val x = 420 + (shoot % 400) + t * 190; val y = 60 + (shoot % 50) + t * 62; paint.color = fade(Color.WHITE, a * sin(t * PI.toFloat())); paint.strokeWidth = 1.6f; c.drawLine(x - 46 * t, y - 15 * t, x, y, paint) }
        paint.color = Color.BLACK
    }

    private fun drawMoon(c: Canvas, s: SkyState, day: Float, clear: Float) {
        if (s.moon.alt < -4) return
        val m = moon ?: return; val p = place(s.moon); val a = (1 - 0.68f * day) * (0.06f + 0.94f * clear); val full = (1 - abs(s.moonPhase - 0.5) * 2).toFloat()
        halo(c, p.x, p.y, 74f + 40 * full, 0xFFBFD0F5.toInt(), (0.14f + 0.30f * full) * a * (1 - day))
        paint.alpha = (a.coerceIn(0f, 1f) * 255).toInt(); area.set(p.x - 23, p.y - 23, p.x + 23, p.y + 23); c.drawBitmap(m, null, area, paint); paint.alpha = 255
    }

    private fun drawSun(c: Canvas, s: SkyState, time: Long, clear: Float) {
        if (s.sun.alt < -5) return
        val p = place(s.sun); val a = (0.04f + 0.96f * clear).coerceIn(0f, 1f); if (a < 0.2f) return; val warm = 1 - ramp(s.sun.alt, 1.0, 16.0)
        val color = mix(0xFFFFF3C4.toInt(), 0xFFFF9A4A.toInt(), warm); val beat = 1 + 0.03f * sin(time / 1400f)
        halo(c, p.x, p.y, 190f * beat, color, 0.42f * a); halo(c, p.x, p.y, 86f * beat, color, 0.60f * a)
        c.save(); c.rotate(time / 220f % 360, p.x, p.y); paint.color = fade(color, 0.60f * a); area.set(p.x - 128, p.y - 128, p.x + 128, p.y + 128); c.drawBitmap(rays, null, area, paint); c.restore()
        paint.color = fade(mix(0xFFFFFBEA.toInt(), 0xFFFFC07A.toInt(), warm), a); c.drawCircle(p.x, p.y, 23f, paint); paint.color = Color.BLACK
    }

    private fun drawClouds(c: Canvas, s: SkyState, dt: Float, day: Float) {
        var color = mix(0xFF2B3751.toInt(), 0xFFF4F8FF.toInt(), day); color = mix(color, 0xFFFFA884.toInt(), goldOf(s) * 0.55f)
        if (isRain(s.code) || isSnow(s.code)) color = mix(color, mix(0xFF1D2637.toInt(), if (isStorm(s.code)) 0xFF566275.toInt() else 0xFF9DABBC.toInt(), day), 0.8f)
        paint.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.MULTIPLY)
        for (cl in clouds) {
            cl.x += (3.5f + s.wind * 0.45f) * cl.speed * dt; val w = 256 * cl.size; if (cl.x > 980) cl.x = -w - 20
            paint.alpha = (cl.alpha * 255).toInt(); area.set(cl.x, cl.y - 40 * cl.size, cl.x + w, cl.y + 72 * cl.size); c.drawBitmap(shapes[cl.shape], null, area, paint)
        }
        paint.colorFilter = null; paint.alpha = 255
    }

    private fun drawRain(c: Canvas, s: SkyState, time: Long) {
        val n = when (s.code) { 51, 53, 56, 61, 66, 80 -> 55; 65, 82, 95, 96, 99 -> 110; else -> 82 }; val slant = (s.wind * 0.5f).coerceAtMost(20f)
        for (i in 0 until n) {
            val depth = 0.6f + drops[i * 3 + 2] * 0.7f; val t = (drops[i * 3 + 1] + time / 1000f * 1.35f * depth) % 1f; val y = -20 + t * 330; val x = (drops[i * 3] * 1000 + t * slant * 5) % 1000 - 20
            lines[i * 4] = x; lines[i * 4 + 1] = y; lines[i * 4 + 2] = x + slant * 0.35f * depth; lines[i * 4 + 3] = y + 21 * depth
        }
        paint.color = 0x96CFE2F7.toInt(); paint.strokeWidth = 1.3f; c.drawLines(lines, 0, n * 4, paint); paint.color = Color.BLACK
    }

    private fun drawSnow(c: Canvas, s: SkyState, time: Long) {
        val n = if (s.code == 71 || s.code == 77) 84 else 110; paint.strokeCap = Paint.Cap.ROUND
        for (g in 0..2) {
            var m = 0
            for (i in g until n step 3) {
                val t = (drops[i * 3 + 1] + time / 1000f * (0.055f + 0.035f * g) * (0.8f + 0.4f * drops[i * 3 + 2])) % 1f
                points[m++] = (drops[i * 3] * 1000 + t * s.wind * 7 + 13 * sin(time / 1500f + i)) % 1000 - 20; points[m++] = -8 + t * 312
            }
            paint.color = fade(Color.WHITE, 0.55f + 0.18f * g); paint.strokeWidth = 2.2f + g * 1.7f; c.drawPoints(points, 0, m, paint)
        }
        paint.color = Color.BLACK
    }

    private fun drawFog(c: Canvas, time: Long, day: Float) {
        val color = mix(0xFF46536A.toInt(), 0xFFD5DEE8.toInt(), day)
        for (i in 0..4) { val x = 480 + 300 * sin(time / (9000f + i * 2300) + i * 1.9f); val y = 150f + i * 30; paint.color = fade(color, 0.42f); area.set(x - 620, y - 62, x + 620, y + 62); c.drawBitmap(glow, null, area, paint) }
        paint.color = Color.BLACK
    }

    private fun drawLightning(c: Canvas, time: Long) {
        if (nextFlash == 0L || time > nextFlash) {
            if (nextFlash != 0L) { flash = time; var x = 380 + random.nextFloat() * 500; var y = 92f; bolt.reset(); bolt.moveTo(x, y); while (y < 250) { x += random.nextFloat() * 34 - 17; y += 12 + random.nextFloat() * 16; bolt.lineTo(x, y) } }
            nextFlash = time + 3500 + random.nextInt(7000)
        }
        val t = (time - flash) / 420f; if (flash == 0L || t > 1) return
        val a = (1 - t) * (if (t in 0.25f..0.4f) 0.3f else 1f); paint.color = fade(0xFFDCE6FF.toInt(), 0.24f * a); c.drawRect(0f, 0f, 960f, 300f, paint)
        paint.style = Paint.Style.STROKE; paint.color = fade(0xFF9DB8FF.toInt(), 0.5f * a); paint.strokeWidth = 6f; c.drawPath(bolt, paint); paint.color = fade(Color.WHITE, a); paint.strokeWidth = 2f; c.drawPath(bolt, paint)
        paint.style = Paint.Style.FILL; paint.color = Color.BLACK
    }

    private fun drawBirds(c: Canvas, time: Long) {
        if (time > birds + 26_000) birds = time + if (birds == 0L) 3000 else random.nextInt(12_000)
        val t = (time - birds) / 24_000f; if (t !in 0f..1f) return
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.5f; paint.color = 0xA61A2433.toInt()
        for (i in 0..4) { val x = 300 + t * 740 - abs(i - 2) * 15; val y = 128 + (i - 2) * 9 - 26 * sin(t * 3); val f = 3.6f * sin(time / 130f + i); path.reset(); path.moveTo(x - 6, y - f); path.quadTo(x - 2, y - 2, x, y); path.quadTo(x + 2, y - 2, x + 6, y - f); c.drawPath(path, paint) }
        paint.style = Paint.Style.FILL; paint.color = Color.BLACK
    }

    private val sparks = intArrayOf(0xFFFFD166.toInt(), 0xFFEF476F.toInt(), 0xFF56B1FF.toInt(), 0xFF7CF5B0.toInt(), 0xFFFF8A3D.toInt(), 0xFFC89BFF.toInt())
    private fun drawFireworks(c: Canvas, time: Long) {
        bursts.removeAll { time - it.at > 1900 }
        if (bursts.size < 4 && random.nextInt(15) == 0) bursts += Burst((left + 0.05f + random.nextFloat() * (0.85f - left)) * 960, 92 + random.nextFloat() * 95, time, sparks[random.nextInt(sparks.size)], 42 + random.nextFloat() * 34)
        paint.strokeCap = Paint.Cap.ROUND
        for (b in bursts) {
            val t = (time - b.at) / 1900f; val a = (1 - t * t); if (t < 0.25f) halo(c, b.x, b.y, 60f, b.color, 0.5f * (1 - t * 4))
            for (ring in 0..2) { // dış halka ve ardından gelen kuyruk
                val e = (t - ring * 0.03f).coerceAtLeast(0f); val r = b.r * (1 - exp(-4.5f * e)) * (1 - ring * 0.06f)
                for (i in 0 until 26) { val w = i * 2 * PI.toFloat() / 26; val far = if (i % 2 == 0) 1f else 0.62f; points[i * 2] = b.x + cos(w) * r * far; points[i * 2 + 1] = b.y + sin(w) * r * far + 34 * e * e }
                paint.color = fade(if (ring == 0) mix(b.color, Color.WHITE, 0.35f) else b.color, a * (1 - ring * 0.32f)); paint.strokeWidth = 3.6f - ring * 0.8f; c.drawPoints(points, 0, 52, paint)
            }
        }
        paint.color = Color.BLACK
    }
}
