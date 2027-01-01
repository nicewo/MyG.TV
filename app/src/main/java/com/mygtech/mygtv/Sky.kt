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
class SkyState(val sun: Body, val moon: Body, val moonPhase: Double, val code: Int, val cover: Int, val wind: Float, val festive: Boolean = false, val season: Int = seasonNow(), val mahya: String? = null, val iftar: Long = 0)

fun mix(a: Int, b: Int, t: Float): Int {
    val k = t.coerceIn(0f, 1f)
    fun c(s: Int) = (((a ushr s) and 255) + (((b ushr s) and 255) - ((a ushr s) and 255)) * k).toInt() shl s
    return c(24) or c(16) or c(8) or c(0)
}
private fun ramp(v: Double, from: Double, to: Double) = ((v - from) / (to - from)).coerceIn(0.0, 1.0).toFloat().let { it * it * (3 - 2 * it) }
fun fade(c: Int, a: Float) = (c and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)

/**
 * Canlı manzara. Gökyüzü ve tepeler dakikada bir küçük bitmap'e çizilir; her karede yalnızca
 * güneş/ay, bulut, yağış gibi hareketliler eklenir (saniyede 30 kare). Çizim alanı 960x540 birimdir.
 * [panorama]: ekran koruyucuda manzara büyür ve kamera şehrin üstünde yavaşça gezer.
 */
class Sky(context: Context, private val panorama: Boolean = false) : View(context) {
    private class Scene(val sky: Bitmap, val land: Bitmap, val ground: Int)
    private companion object { const val VIEW = 640f }
    private class Cloud(var x: Float, val y: Float, val size: Float, val speed: Float, val shape: Int, val alpha: Float)
    private class Burst(val x: Float, val y: Float, val at: Long, val color: Int, val r: Float)

    /** Kişisel resim varken güneş ve ay sol üçte bire girmez. */
    var left = 0.05f
    private var state: SkyState? = null
    private var asked: SkyState? = null
    private var scene: Scene? = null
    private var old: Scene? = null
    private var faded = 0L
    private var past: SkyState? = null
    private var camera = 0f
    /** İki görünüm arasındaki geçiş süresi; hızlı gün akışında uzar. */
    var fadeMs = 1200f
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
            val built = Scene(paintSky(next), Land.paint(context.applicationContext, lightOf(next), if (panorama) 2234 else 1920), Land.groundColor(lightOf(next)))
            post { old = scene; past = state; scene = built; state = next; faded = SystemClock.uptimeMillis(); if (!running) invalidate() }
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

    private fun side(b: Body) = ((b.az / 115).coerceIn(-1.0, 1.0) * 0.5 + 0.5).toFloat().let { left + it * (0.95f - left) }
    private fun place(b: Body): PointF {
        val y = if (b.alt > 0) 262 - (b.alt / 70).coerceAtMost(1.0).pow(0.75) * (if (panorama) 215 else 180) else 262 - b.alt * 5
        return if (panorama) PointF(camera + side(b) * VIEW, max(y.toFloat(), 40f)) else PointF(side(b) * 960, max(y.toFloat(), 92f))
    }
    /** Geçiş sürerken güneş ve ay sıçramaz, kayar. */
    private fun between(a: SkyState, b: SkyState, t: Float): SkyState {
        fun move(x: Body, y: Body) = if (abs(x.az - y.az) > 180) y else Body(x.alt + (y.alt - x.alt) * t, x.az + (y.az - x.az) * t)
        return SkyState(move(a.sun, b.sun), move(a.moon, b.moon), b.moonPhase, b.code, b.cover, b.wind, b.festive, b.season, b.mahya, b.iftar)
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
            val at = side(s.sun)
            p.shader = RadialGradient(at * 480, 134f, 210f, intArrayOf(fade(0xFFFFB066.toInt(), 0.75f * warm), fade(0xFFFF7A4A.toInt(), 0.28f * warm), 0x00FF7A4A), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, 480f, 300f, p)
        }
        return b
    }

    private fun lightOf(s: SkyState) = Light(dayOf(s), 1 - ramp(s.sun.alt, -4.0, 3.0), goldOf(s), grey(s), isFog(s.code), sky(low, s, 1f), isSnow(s.code), s.season)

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
            px[y * n + x] = fade(color, ((1.03f - d) / 0.05f).coerceIn(0f, 1f) * (0.10f + 0.90f * lit))
        }
        return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    }

    // --- her kare ---

    private val edge = LinearGradient(0f, 284f, 0f, 372f, intArrayOf(0, 0x73060A12, 0xF2060A12.toInt()), floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP)
    private val roof = LinearGradient(0f, 0f, 0f, 96f, 0x6602050B, 0, Shader.TileMode.CLAMP)

    override fun onDraw(canvas: Canvas) {
        val target = state; val now = scene
        if (target == null || now == null) { canvas.drawColor(0xFF060A12.toInt()); return }
        val time = SystemClock.uptimeMillis(); val dt = if (last == 0L) 0f else min((time - last) / 1000f, 0.1f); last = time
        val k = width / (if (panorama) VIEW else 960f); canvas.save(); canvas.scale(k, k)
        if (panorama) { camera = (960 - VIEW) * (0.5f - 0.5f * cos(time % 150_000 / 150_000f * 2 * PI.toFloat())); canvas.translate(-camera, 0f) }
        val blend = ((time - faded) / fadeMs).coerceIn(0f, 1f); val before = old; val from = past
        if (blend >= 1f) { old = null; past = null }
        val s = if (from != null && blend < 1f) between(from, target, blend) else target
        fun layer(of: (Scene) -> Bitmap, x: Float, y: Float, w: Float, h: Float) {
            area.set(x, y, x + w, y + h)
            if (before != null && blend < 1f) { paint.alpha = 255; canvas.drawBitmap(of(before), null, area, paint) }
            paint.alpha = (blend * 255).toInt(); canvas.drawBitmap(of(now), null, area, paint); paint.alpha = 255
        }
        paint.colorFilter = null
        canvas.save(); canvas.clipRect(0f, 0f, 960f, 292f); if (panorama) layer({ it.sky }, camera, 0f, VIEW, 600f) else layer({ it.sky }, 0f, 0f, 960f, 600f); canvas.restore()
        val day = dayOf(s); val night = nightOf(s); val clear = 1 - (s.cover / 100f).pow(2) * 0.85f - if (isRain(s.code)) 0.35f else if (isSnow(s.code) || isFog(s.code)) 0.22f else 0f
        canvas.save(); canvas.clipRect(0f, 0f, 960f, Land.BOTTOM)
        drawStars(canvas, time, night * clear)
        drawMoon(canvas, s, day, clear)
        drawSun(canvas, s, time, clear)
        drawClouds(canvas, s, dt, day)
        if (s.festive && night > 0.4f && Ayarlar.oku(context).fisek) drawFireworks(canvas, time)
        if (isStorm(s.code)) drawLightning(canvas, time)
        if (day > 0.6f && !isRain(s.code) && !isSnow(s.code)) drawBirds(canvas, time)
        layer({ it.land }, 0f, Land.TOP, 960f, Land.BOTTOM - Land.TOP)
        drawWater(canvas, time, day, s)
        drawFlag(canvas, time, day)
        if (s.mahya != null && Ayarlar.oku(context).mahya) drawMahya(canvas, s.mahya, time, 1 - ramp(s.sun.alt, -6.0, -1.0))
        drawCannon(canvas, System.currentTimeMillis() - s.iftar)
        val dry = !isRain(s.code) && !isSnow(s.code)
        if (s.season == WINTER || s.season == AUTUMN && day < 0.5f) drawSmoke(canvas, s, time, day)
        if (dry) when (s.season) { SPRING -> drawPetals(canvas, s, time, day); AUTUMN -> drawLeaves(canvas, s, time, day); SUMMER -> if (night > 0.5f) drawFireflies(canvas, time) }
        if (isFog(s.code)) drawFog(canvas, time, day)
        if (isSnow(s.code)) drawSnow(canvas, s, time) else if (isRain(s.code)) drawRain(canvas, s, time)
        canvas.restore()
        if (!panorama) {
            paint.color = now.ground; canvas.drawRect(0f, Land.BOTTOM - 0.5f, 960f, 540f, paint); paint.color = Color.BLACK
            paint.shader = edge; canvas.drawRect(0f, 284f, 960f, 540f, paint); paint.shader = roof; canvas.drawRect(0f, 0f, 960f, 96f, paint); paint.shader = null
            // Başlığın arkası hafif koyulaşır; sis ve açık bulutta da okunur
            if (left > 0.2f) { paint.color = fade(0xFF06101E.toInt(), 0.14f + 0.16f * day); area.set(230f, 62f, 620f, 222f); canvas.drawBitmap(glow, null, area, paint) }
            // Seçili uygulamanın rengi zemine yayılır
            paint.color = fade(tint, 0.34f); area.set(-160f, 250f, 1120f, 800f); canvas.save(); canvas.clipRect(0f, 330f, 960f, 540f); canvas.drawBitmap(glow, null, area, paint); canvas.restore()
        }
        paint.color = Color.BLACK
        canvas.restore()
    }

    private fun drawFlag(c: Canvas, time: Long, day: Float) {
        val x = Land.flag.x; val y = Land.flag.y; 
        path.reset(); path.moveTo(x, y - 13); for (i in 1..6) path.lineTo(x + i * 2f, y - 13 + 0.8f * sin(time / 210f + i * 0.9f) * i / 6); for (i in 6 downTo 0) path.lineTo(x + i * 2f, y - 5 + 0.8f * sin(time / 210f + i * 0.9f) * i / 6); path.close()
        paint.color = mix(0xFFA81722.toInt(), 0xFFE30A17.toInt(), day); c.drawPath(path, paint)
        val w = 0.35f * sin(time / 210f + 2.2f); paint.color = Color.WHITE; c.drawCircle(x + 4.4f, y - 9 + w, 1.9f, paint); paint.color = mix(0xFFA81722.toInt(), 0xFFE30A17.toInt(), day); c.drawCircle(x + 5f, y - 9 + w, 1.5f, paint); paint.color = Color.WHITE; c.drawCircle(x + 7.2f, y - 9 + w, 0.75f, paint); paint.color = Color.BLACK
    }

    /** Sudaki parıltılar ve fıskiyeden düşen damlalar; resmin kendisi durur, su hareket eder. */
    private fun drawWater(c: Canvas, time: Long, day: Float, s: SkyState) {
        paint.strokeCap = Paint.Cap.ROUND; val color = mix(0xFFFFD58A.toInt(), Color.WHITE, day)
        for (g in 0..3) { var m = 0
            for (i in g until 72 step 4) { val near = drops[i * 3 + 1]; val w = 2.5f + 6 * near; val x = drops[i * 3] * 960 + 5 * sin(time / 1900f + i); val y = Land.SHORE + 6 + near * 53
                if (x > Land.x(900f) && x < Land.x(1325f) && y < Land.y(725f)) continue
                lines[m++] = x - w; lines[m++] = y; lines[m++] = x + w; lines[m++] = y }
            val a = max(0f, sin(time / 620f + g * 1.57f)); paint.color = fade(color, a * (0.20f + 0.25f * (1 - grey(s)))); paint.strokeWidth = 0.9f; c.drawLines(lines, 0, m, paint) }
        var m = 0
        for (i in 0 until 54) { val t = (drops[i * 3 + 2] + time / 1000f * (0.55f + 0.25f * drops[i * 3 + 1])) % 1f; val way = if (i % 2 == 0) 1 else -1; val k = drops[i * 3]
            if (i < 18) { points[m++] = Land.x(1111 + way * t * (12 + 38 * k)); points[m++] = Land.y(384 + 30 * (1 - k) + 96 * t * t) } // vazonun tepesi
            else { points[m++] = Land.x(1111 + way * (62 + t * (100 + 85 * k))); points[m++] = Land.y(604 - 62 * t * (1 - t) * 2 * k + 104 * t * t * t) } } // yan kavisler
        paint.color = fade(mix(0xFFBFE2FF.toInt(), Color.WHITE, day), 0.85f); paint.strokeWidth = 1.25f; c.drawPoints(points, 0, m, paint); paint.color = Color.BLACK
    }

    private var written = ""; private var bulbs = FloatArray(0)
    private val from = PointF(Land.x(868f), Land.y(292f)); private val to = PointF(Land.x(1255f), Land.y(228f))
    private fun rope(t: Float) = from.y + (to.y - from.y) * t + 5f * 4 * t * (1 - t)

    /** Minare ile kalenin burcu arasına gerilen ışıklı yazı ve yeşil kandiller. */
    private fun drawMahya(c: Canvas, text: String, time: Long, a: Float) {
        if (a < 0.03f) return
        if (written != text) { val (d, n) = Mahya.dots(text); val step = min(1.4f, (to.x - from.x - 14) / n); val x0 = (from.x + to.x - n * step) / 2
            for (i in d.indices step 2) { val x = x0 + d[i] * step; d[i] = x; d[i + 1] = rope((x - from.x) / (to.x - from.x)) + 1.2f + d[i + 1] * step }
            bulbs = d; written = text }
        paint.color = fade(0xFF8A7A5A.toInt(), 0.5f * a); paint.strokeWidth = 0.4f
        for (i in 0 until 24) { val t = i / 24f; val u = (i + 1) / 24f; c.drawLine(from.x + (to.x - from.x) * t, rope(t), from.x + (to.x - from.x) * u, rope(u), paint) }
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = fade(0xFFFFA62E.toInt(), (0.42f + 0.06f * sin(time / 700f)) * a); paint.strokeWidth = 3.4f; c.drawPoints(bulbs, paint)
        paint.color = fade(0xFFFFF0C0.toInt(), a); paint.strokeWidth = 1.35f; c.drawPoints(bulbs, paint)
        for ((px, py) in balconies) { halo(c, Land.x(px), Land.y(py), 15f, 0xFF3DFF9A.toInt(), 0.85f * a); paint.color = fade(0xFFC9FFE2.toInt(), a); paint.strokeWidth = 1.1f
            for (i in -3..3) c.drawPoint(Land.x(px + i * 6.5f), Land.y(py), paint) }
        paint.color = Color.BLACK
    }
    private val balconies = listOf(864f to 379f)

    /** İftar topu: vakit girince kaleden üç atış. */
    private fun drawCannon(c: Canvas, past: Long) {
        if (past !in 0..16_000) return
        val x = Land.x(1050f); val y = Land.y(352f)
        for (i in 0..2) { val t = (past - i * 4000) / 1000f; if (t < 0 || t > 7) continue
            if (t < 0.35f) { halo(c, x, y, 60f, 0xFFFFC15A.toInt(), 0.9f * (1 - t / 0.35f)); halo(c, x, y, 20f, Color.WHITE, 1 - t / 0.35f) }
            for (j in 0..3) halo(c, x - 3 - t * (5 + j * 2.5f), y - t * (1.5f + j * 1.6f), 5f + t * 3.4f + j * 1.5f, 0xFFE3E0DA.toInt(), 0.5f * (1 - t / 7)) }
    }

    private fun drawSmoke(c: Canvas, s: SkyState, time: Long, day: Float) {
        val color = mix(0xFF6A768C.toInt(), 0xFFEEF2F6.toInt(), day)
        for ((i, p) in Land.chimneys.withIndex()) for (j in 0..2) { val t = (time / 5200f + j / 3f + i * 0.37f) % 1f; halo(c, p.x + t * (4 + s.wind * 0.9f) + 1.5f * sin(t * 6 + i), p.y - t * 24, 2.5f + t * 7.5f, color, 0.5f * (1 - t) * min(1f, t * 6)) }
    }

    private fun drift(i: Int, time: Long, speed: Float, wind: Float): Float { val t = (drops[i * 3 + 1] + time / 1000f * speed * (0.7f + 0.6f * drops[i * 3 + 2])) % 1f
        points[0] = (drops[i * 3] * 1000 + t * (60 + wind * 9) + 16 * sin(time / 1300f + i * 1.7f)) % 1000 - 20; points[1] = 96 + t * 196; return t }

    private fun drawPetals(c: Canvas, s: SkyState, time: Long, day: Float) {
        paint.strokeCap = Paint.Cap.ROUND; paint.color = fade(mix(0xFF9C7F94.toInt(), 0xFFFFD3E0.toInt(), day), 0.92f); paint.strokeWidth = 2.1f
        for (i in 0 until 34) { drift(i, time, 0.045f, s.wind); val a = time / 500f + i; lines[i * 4] = points[0]; lines[i * 4 + 1] = points[1]; lines[i * 4 + 2] = points[0] + 2.2f * cos(a); lines[i * 4 + 3] = points[1] + 1.3f * sin(a * 1.3f) }
        c.drawLines(lines, 0, 34 * 4, paint); paint.color = Color.BLACK
    }

    private fun drawLeaves(c: Canvas, s: SkyState, time: Long, day: Float) {
        paint.strokeCap = Paint.Cap.ROUND; paint.strokeWidth = 2.7f
        for (g in 0..2) { var m = 0
            for (i in g until 36 step 3) { drift(i, time, 0.07f, s.wind); val a = time / 380f + i; lines[m++] = points[0]; lines[m++] = points[1]; lines[m++] = points[0] + 3.6f * cos(a); lines[m++] = points[1] + 2.4f * sin(a * 1.4f) }
            paint.color = mix(0xFF4A3526.toInt(), intArrayOf(0xFFE58B2C.toInt(), 0xFFC9522A.toInt(), 0xFFE6B63E.toInt())[g], 0.35f + 0.65f * day); c.drawLines(lines, 0, m, paint) }
        paint.color = Color.BLACK
    }

    private fun drawFireflies(c: Canvas, time: Long) {
        for (i in 0 until 18) { val a = max(0f, sin(time / 900f + i * 2.4f)); if (a > 0.05f) halo(c, drops[i * 3] * 960 + 14 * sin(time / 2100f + i), 246 + drops[i * 3 + 1] * 40 + 7 * sin(time / 1500f + i * 3), 4.2f, 0xFFE4FF7A.toInt(), a) }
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
        halo(c, p.x, p.y, 150f * beat, color, 0.42f * a); halo(c, p.x, p.y, 86f * beat, color, 0.60f * a)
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
            val depth = 0.6f + drops[i * 3 + 2] * 0.7f; val t = (drops[i * 3 + 1] + time / 1000f * 1.35f * depth) % 1f; val y = -20 + t * 400; val x = (drops[i * 3] * 1000 + t * slant * 5) % 1000 - 20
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
                points[m++] = (drops[i * 3] * 1000 + t * s.wind * 7 + 13 * sin(time / 1500f + i)) % 1000 - 20; points[m++] = -8 + t * 374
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
        for (i in 0..4) { val x = (if (panorama) camera - 40 else 300f) + t * 740 - abs(i - 2) * 15; val y = 128 + (i - 2) * 9 - 26 * sin(t * 3); val f = 3.6f * sin(time / 130f + i); path.reset(); path.moveTo(x - 6, y - f); path.quadTo(x - 2, y - 2, x, y); path.quadTo(x + 2, y - 2, x + 6, y - f); c.drawPath(path, paint) }
        paint.style = Paint.Style.FILL; paint.color = Color.BLACK
    }

    private val sparks = intArrayOf(0xFFFFD166.toInt(), 0xFFEF476F.toInt(), 0xFF56B1FF.toInt(), 0xFF7CF5B0.toInt(), 0xFFFF8A3D.toInt(), 0xFFC89BFF.toInt())
    private fun drawFireworks(c: Canvas, time: Long) {
        bursts.removeAll { time - it.at > 1900 }
        if (bursts.size < 4 && random.nextInt(15) == 0) bursts += Burst(if (panorama) camera + 40 + random.nextFloat() * 450 else (left + 0.05f + random.nextFloat() * (0.85f - left)) * 960, 80 + random.nextFloat() * 90, time, sparks[random.nextInt(sparks.size)], 42 + random.nextFloat() * 34)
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
