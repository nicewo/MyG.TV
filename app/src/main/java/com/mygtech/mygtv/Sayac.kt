package com.mygtech.mygtv

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.view.View
import kotlin.math.*

/** Ramazan'da iftara ve sahurun bitmesine saniyeli geri sayım. Ramazan dışında hiç görünmez. */
class SayacView(context: Context, private val city: () -> City?) : View(context) {
    private val ui = Handler(Looper.getMainLooper())
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL); private val light = Typeface.create("sans-serif-light", Typeface.NORMAL)
    private var now: Din.Sayim? = null
    /** Gösteri sahnesi kendi sayımını verir. */
    var fake: Din.Sayim? = null; set(v) { field = v; refresh() }
    /** Büyük film görseli açılınca yerini ona bırakır. */
    var covered = false; set(v) { field = v; refresh() }
    private val tick = object : Runnable { override fun run() { refresh(); ui.postDelayed(this, 1000 - System.currentTimeMillis() % 1000) } }

    init { visibility = INVISIBLE }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); tick.run() }
    override fun onDetachedFromWindow() { ui.removeCallbacks(tick); super.onDetachedFromWindow() }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(dp(206), dp(74))

    private fun refresh() {
        now = fake?.at(System.currentTimeMillis()) ?: Din.sayim(System.currentTimeMillis(), city())
        val want = if (now == null || covered || !Ayarlar.oku(context).sayac) INVISIBLE else VISIBLE
        if (visibility != want) visibility = want
        if (want == VISIBLE) invalidate()
    }

    override fun onDraw(c: Canvas) {
        val s = now ?: return; val time = System.currentTimeMillis(); val k = resources.displayMetrics.density; c.scale(k, k)
        val rest = s.target - time; val gold = 0xFFFFD08A.toInt(); val near = !s.done && rest < 10 * 60_000L
        p.style = Paint.Style.FILL; p.color = if (near || s.done) 0xD9301C08.toInt() else 0xC40A1426.toInt(); c.drawRoundRect(1f, 1f, 205f, 73f, 16f, 16f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1f; p.color = if (near || s.done) 0xB3FFC466.toInt() else 0x40FFFFFF; c.drawRoundRect(1f, 1f, 205f, 73f, 16f, 16f, p); p.style = Paint.Style.FILL
        // Hilal
        c.saveLayer(8f, 10f, 48f, 62f, null); p.color = gold; c.drawCircle(27f, 33f, 13f, p); p.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR); c.drawCircle(32.5f, 30f, 10.8f, p); p.xfermode = null; c.restore()
        fun write(t: String, x: Float, y: Float, size: Float, color: Int, face: Typeface) { p.typeface = face; p.textSize = size; p.color = color; c.drawText(t, x, y, p) }
        write(s.title, 52f, 18f, 10.5f, gold, medium)
        if (s.done) write("Allah kabul etsin", 52f, 41f, 17f, Color.WHITE, medium)
        else { val t = max(0L, (rest + 999) / 1000); p.fontFeatureSettings = "tnum"; write("%02d:%02d:%02d".format(t / 3600, t / 60 % 60, t % 60), 51f, 45f, 29f, Color.WHITE, light); p.fontFeatureSettings = null }
        write(s.note, 52f, 59f, 10.5f, 0xE6DCE5F0.toInt(), medium)
        val done = if (s.done) 1f else ((time - s.start).toFloat() / (s.target - s.start)).coerceIn(0f, 1f)
        p.color = 0x33FFFFFF; c.drawRoundRect(16f, 65f, 190f, 67.5f, 1.2f, 1.2f, p); p.color = gold; c.drawRoundRect(16f, 65f, 16f + 174f * done, 67.5f, 1.2f, 1.2f, p)
        p.color = Color.WHITE; c.drawCircle(16f + 174f * done, 66.2f, 2.6f, p)
    }
}
