package com.mygtech.mygtv

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.View
import java.util.Calendar
import java.util.Locale
import kotlin.math.*

private const val COBALT = 0xFF16429C.toInt()
private const val NAVY = 0xFF0C2460.toInt()
private const val SEA = 0xFF1E9FAE.toInt()
private const val CORAL = 0xFFD63A2A.toInt()
private const val GREEN = 0xFF2F8A5B.toInt()
private const val GLAZE = 0xFFFBF8EF.toInt()

/**
 * Kütahya çinisi tabak, aynı zamanda saat: dıştaki 60 lale saniye, iç halkadaki 60 nokta dakika, 12 büyük
 * yaprak saattir. Açılışta desen ortadan dışa doğru çiçek açar. [picture] verilirse ortada aile resmi durur.
 */
class Cini(context: Context) : View(context) {
    private var picture: Bitmap? = null
    private var started = 0L
    private var running = false
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val area = RectF()
    private val clock = Calendar.getInstance()
    private val face = Typeface.create("sans-serif-light", Typeface.NORMAL)
    private var photo: BitmapShader? = null
    private val move = Matrix()

    /** Desen parçaları bir kez çizilir; her karede yalnız döndürülüp yerleştirilir. Kök noktası alt orta. */
    private class Piece(val w: Float, val h: Float, draw: Canvas.(Paint) -> Unit) {
        val image: Bitmap = Bitmap.createBitmap((w * 2.6f).toInt(), (h * 2.6f).toInt(), Bitmap.Config.ARGB_8888).also { b ->
            Canvas(b).apply { scale(2.6f, 2.6f); translate(w / 2, h) }.draw(Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }) }
    }
    private fun leafPath(w: Float, h: Float, base: Float = 0f) = Path().apply { moveTo(0f, -base); cubicTo(-w * 0.9f, -base - h * 0.22f, -w * 0.62f, -base - h * 0.70f, 0f, -base - h); cubicTo(w * 0.62f, -base - h * 0.70f, w * 0.9f, -base - h * 0.22f, 0f, -base); close() }
    private fun Canvas.ink(path: Path, fill: Int, line: Int, width: Float, q: Paint) { q.style = Paint.Style.FILL; q.color = fill; drawPath(path, q); q.style = Paint.Style.STROKE; q.strokeWidth = width; q.color = line; drawPath(path, q); q.style = Paint.Style.FILL }

    private fun petal(main: Int, core: Int) = Piece(62f, 98f) { q ->
        ink(leafPath(36f, 92f, 2f), main, NAVY, 1.6f, q); ink(leafPath(25f, 70f, 9f), GLAZE, NAVY, 0.9f, q); ink(leafPath(17f, 52f, 14f), core, NAVY, 0.9f, q); ink(leafPath(8f, 30f, 20f), main, NAVY, 0.7f, q)
        q.color = GLAZE; for (i in 0..4) drawCircle(0f, -26f - i * 4.6f, 1.2f, q)
        for (s in intArrayOf(-1, 1)) for (i in 0..3) { q.color = if (i % 2 == 0) core else main; drawCircle(s * (16.5f - i * 2.1f), -34f - i * 11f, 1.5f, q) }
    }
    private val hourOn = petal(CORAL, SEA); private val hourOff = petal(COBALT, 0xFF8FC6DD.toInt())
    private val carnation = Piece(46f, 78f) { q ->
        q.style = Paint.Style.STROKE; q.color = GREEN; q.strokeWidth = 2f; drawLine(0f, -1f, 0f, -42f, q); q.style = Paint.Style.FILL
        for (s in intArrayOf(-1, 1)) ink(Path().apply { moveTo(0f, -12f); cubicTo(s * 9f, -15f, s * 15f, -25f, s * 13f, -37f); cubicTo(s * 7f, -31f, s * 2f, -24f, 0f, -12f); close() }, GREEN, NAVY, 0.8f, q)
        val fan = Path().apply { moveTo(0f, -38f); lineTo(-20f, -60f); for (i in 0..8) { val a = (-150 + i * 15) * PI.toFloat() / 180; val b = a + 7.5f * PI.toFloat() / 180; lineTo(23f * cos(a), -49f + 23f * sin(a)); lineTo(17f * cos(b), -49f + 17f * sin(b)) }; lineTo(20f, -60f); close() }
        ink(fan, SEA, NAVY, 1.2f, q); q.style = Paint.Style.STROKE; q.color = GLAZE; q.strokeWidth = 1.2f; for (i in -2..2) drawLine(0f, -44f, i * 6.5f, -62f + abs(i) * 1.5f, q); q.style = Paint.Style.FILL
        ink(leafPath(8f, 14f, 36f), GREEN, NAVY, 0.9f, q); q.color = CORAL; drawCircle(0f, -49f, 2.4f, q)
    }
    private fun tulip(main: Int, line: Int, stem: Int) = Piece(16f, 27f) { q ->
        q.style = Paint.Style.STROKE; q.color = stem; q.strokeWidth = 1.3f; drawLine(0f, 0f, 0f, -9f, q); q.style = Paint.Style.FILL
        ink(Path().apply { moveTo(0f, -7f); cubicTo(-8f, -9f, -6f, -18f, -6.5f, -25f); cubicTo(-3.5f, -21f, -2.5f, -19f, -2f, -17f); lineTo(0f, -26f); lineTo(2f, -17f); cubicTo(2.5f, -19f, 3.5f, -21f, 6.5f, -25f); cubicTo(6f, -18f, 8f, -9f, 0f, -7f); close() }, main, line, 0.9f, q)
    }
    private val secondOn = tulip(CORAL, NAVY, GREEN); private val secondOff = tulip(0xFFDCE8F1.toInt(), 0xFF8AA9CF.toInt(), 0xFFA9C4D8.toInt())
    private val cloudBand = Piece(50f, 20f) { q -> q.style = Paint.Style.STROKE; q.color = COBALT; q.strokeWidth = 2.1f
        drawPath(Path().apply { moveTo(-24f, -3f); cubicTo(-16f, -20f, -4f, -18f, 0f, -6f); cubicTo(4f, -18f, 16f, -20f, 24f, -3f) }, q); q.style = Paint.Style.FILL; q.color = CORAL; drawCircle(0f, -12.5f, 2.2f, q); q.color = SEA; drawCircle(-13f, -5f, 1.8f, q); drawCircle(13f, -5f, 1.8f, q) }

    /** Duvardaki sekiz köşeli yıldız karolar. */
    private val wall = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b); val q = Paint(Paint.ANTI_ALIAS_FLAG); c.drawColor(0xFF071634.toInt())
        for (x in 0..1) for (y in 0..1) { c.save(); c.translate(x * 192f, y * 192f); q.style = Paint.Style.STROKE; q.strokeWidth = 2f; q.color = 0xFF12305F.toInt(); for (i in 0..7) { c.drawArc(-58f, -58f, 58f, 58f, i * 45f, 30f, false, q); c.rotate(45f); c.drawPath(leafPath(17f, 52f, 12f), q) }; c.restore() }
        q.style = Paint.Style.FILL; q.color = 0xFF0B2148.toInt(); c.save(); c.translate(96f, 96f); c.drawRect(-46f, -46f, 46f, 46f, q); c.rotate(45f); c.drawRect(-46f, -46f, 46f, 46f, q)
        q.color = 0xFF15396E.toInt(); for (i in 0..7) { c.rotate(45f); c.drawPath(leafPath(13f, 36f, 6f), q) }; q.color = 0xFF1B5A6E.toInt(); c.drawCircle(0f, 0f, 7f, q); c.restore()
    }
    private val wallShader = BitmapShader(wall, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    private val plate = RadialGradient(-70f, -90f, 360f, intArrayOf(0xFFFFFEFA.toInt(), GLAZE, 0xFFDAD3C0.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
    private val shade = RadialGradient(0f, 0f, 300f, intArrayOf(0xCC000000.toInt(), 0xCC000000.toInt(), 0), floatArrayOf(0f, 0.80f, 1f), Shader.TileMode.CLAMP)
    private val disc = RadialGradient(-20f, -30f, 110f, 0xFF2457BF.toInt(), 0xFF0E2C74.toInt(), Shader.TileMode.CLAMP)
    private val vignette = RadialGradient(480f, 270f, 620f, intArrayOf(0, 0x66020714, 0xE6020714.toInt()), floatArrayOf(0.25f, 0.6f, 1f), Shader.TileMode.CLAMP)
    private val shine = LinearGradient(-70f, 0f, 70f, 0f, intArrayOf(0, 0x3DFFFFFF, 0), null, Shader.TileMode.CLAMP)

    private val frame = object : Runnable { override fun run() { if (running) { invalidate(); postDelayed(this, 33) } } }
    fun start(image: Bitmap?) {
        picture = image; photo = image?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        started = SystemClock.uptimeMillis(); if (!running) { running = true; post(frame) }
    }
    fun stop() { running = false; removeCallbacks(frame) }
    override fun onDetachedFromWindow() { stop(); super.onDetachedFromWindow() }

    private fun bloom(t: Float): Float { val k = t.coerceIn(0f, 1f) - 1; return 1 + 2.1f * k * k * k + 1.1f * k * k } // hafifçe taşıp oturur
    private fun ring(c: Canvas, piece: (Int) -> Piece, n: Int, r: Float, turn: Float, t: Float, step: Float, size: Float = 1f) {
        for (i in 0 until n) { val k = bloom((t - i * step) / 0.7f) * size; if (t - i * step <= 0) continue
            val s = piece(i); c.save(); c.rotate(turn + i * 360f / n); c.translate(0f, -r); c.scale(k, k); area.set(-s.w / 2, -s.h, s.w / 2, 0f); c.drawBitmap(s.image, null, area, p); c.restore() }
    }
    private fun line(c: Canvas, r: Float, w: Float, color: Int, t: Float) { if (t <= 0) return; p.style = Paint.Style.STROKE; p.strokeWidth = w; p.color = color; area.set(-r, -r, r, r); c.drawArc(area, -90f, 360 * t.coerceAtMost(1f), false, p); p.style = Paint.Style.FILL; p.color = Color.BLACK }

    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis(); val t = (now - started) / 1000f; clock.timeInMillis = System.currentTimeMillis()
        val h = clock.get(Calendar.HOUR_OF_DAY); val m = clock.get(Calendar.MINUTE); val s = clock.get(Calendar.SECOND); val hour = if (h % 12 == 0) 12 else h % 12
        val k = height / 540f; c.save(); c.scale(k, k)
        c.save(); val slide = now / 90f % 192; c.translate(-slide, -slide * 0.5f); p.shader = wallShader; c.drawRect(0f, 0f, 1160f, 740f, p); p.shader = null; c.restore()
        p.shader = vignette; c.drawRect(0f, 0f, 961f, 540f, p); p.shader = null
        // Tabak çok yavaş gezinir, panelde iz bırakmaz
        val image = photo; c.translate((if (image == null) 480f else 600f) + 14 * sin(now / 17000f), 270f + 5 * sin(now / 23000f))
        c.save(); c.translate(0f, 12f); p.shader = shade; c.drawCircle(0f, 0f, 300f, p); p.shader = null; c.restore()
        p.shader = plate; c.drawCircle(0f, 0f, 252f, p); p.shader = null
        line(c, 245f, 12f, COBALT, t / 1.6f); line(c, 236f, 2.2f, CORAL, (t - 0.5f) / 1.6f); line(c, 249.5f, 1.4f, 0xFFBFD6E8.toInt(), t / 1.6f)
        ring(c, { if (it <= s) secondOn else secondOff }, 60, 205f, 0f, t - 2.6f, 0.022f)
        line(c, 202f, 1.5f, COBALT, (t - 2f) / 1.4f); line(c, 199f, 0.8f, SEA, (t - 2f) / 1.4f)
        if (image == null) {
            ring(c, { cloudBand }, 24, 179f, now / 420f % 360, t - 1.9f, 0.03f, 0.92f)
            ring(c, { carnation }, 12, 95f, 15f, t - 1.3f, 0.06f, 1.02f)
            ring(c, { if (it in 1..hour || hour == 12) hourOn else hourOff }, 12, 86f, 0f, t - 0.7f, 0.07f)
            for (i in 0 until 60) { if (t < 0.9f + i * 0.02f) break; val a = i * 6f * PI.toFloat() / 180; p.color = if (i in 1..m) CORAL else 0xFF9FB9DA.toInt(); c.drawCircle(83.5f * sin(a), -83.5f * cos(a), if (i % 5 == 0) 2.6f else 1.8f, p) }
            val g = bloom(t / 0.8f); c.save(); c.scale(g, g); p.shader = disc; c.drawCircle(0f, 0f, 76f, p); p.shader = null; line(c, 73f, 1.6f, GLAZE, 1f); line(c, 69.5f, 0.8f, 0xFF7FB6DB.toInt(), 1f)
            p.color = Color.WHITE; p.textAlign = Paint.Align.CENTER; p.typeface = face; p.textSize = 46f; c.drawText(String.format(Locale.ROOT, "%02d:%02d", h, m), 0f, 13f, p)
            p.textSize = 11.5f; p.color = 0xFFCFE2F5.toInt(); c.drawText(android.text.format.DateFormat.format("d MMMM EEEE", clock).toString(), 0f, 33f, p); c.restore()
        } else {
            ring(c, { if (it % 2 == 0) hourOn else hourOff }, 24, 153f, 0f, t - 1f, 0.04f, 0.47f); ring(c, { carnation }, 24, 153f, 7.5f, t - 1.5f, 0.04f, 0.42f)
            val g = bloom(t / 0.9f); c.save(); c.scale(g, g); val b = picture!!; val f = 300f / min(b.width, b.height); move.setScale(f, f); move.postTranslate(-b.width * f / 2, -b.height * f / 2); image.setLocalMatrix(move)
            p.shader = image; c.drawCircle(0f, 0f, 147f, p); p.shader = null; line(c, 149f, 5f, COBALT, 1f); line(c, 145.5f, 1.6f, GLAZE, 1f); c.restore()
        }
        // Sır parlaması tabağın üstünden geçer
        val pass = (now - started) % 9000 / 2200f; if (t > 5 && pass < 1) { c.save(); c.clipPath(round); c.rotate(24f); c.translate(-330 + pass * 660, 0f); p.shader = shine; c.drawRect(-70f, -330f, 70f, 330f, p); p.shader = null; c.restore() }
        c.restore()
    }
    private val round = Path().apply { addCircle(0f, 0f, 251f, Path.Direction.CW) }
}
