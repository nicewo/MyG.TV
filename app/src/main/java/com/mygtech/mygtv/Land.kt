package com.mygtech.mygtv

import android.content.Context
import android.graphics.*
import java.util.Calendar

const val WINTER = 0; const val SPRING = 1; const val SUMMER = 2; const val AUTUMN = 3
fun seasonNow() = when (Calendar.getInstance().get(Calendar.MONTH)) { in 2..4 -> SPRING; in 5..7 -> SUMMER; in 8..10 -> AUTUMN; else -> WINTER }

/** Manzaranın ışığı: [day] gündüz, [lit] yanan lambalar, [gold] gün batımı, [grey] kapalı hava (0..1), [air] ufuk rengi. */
class Light(val day: Float, val lit: Float, val gold: Float, val grey: Float, val fog: Boolean, val air: Int, val snow: Boolean, val season: Int)

/**
 * Kütahya manzarası: konaklar, tek minareli cami, çini vazolu fıskiye, kale, dağ ve Aizanoi tapınağı.
 * Her mevsimin gündüz ve gece resmi assets/manzara içindedir; gökyüzü saydamdır, arkasında canlı gök görünür.
 * Ölçüler resmin özgün pikselinden 960x540'lık çizim alanına çevrilir.
 */
object Land {
    private const val W = 2234; private const val H = 622
    private const val K = 960f / W
    const val SHORE = 300f
    const val TOP = SHORE - 480 * K; const val BOTTOM = TOP + H * K
    fun x(px: Float) = (px + 321) * K
    fun y(py: Float) = SHORE - (680 - py) * K

    val flag = PointF(x(1255f), y(219f) + 13)
    /** Kışın ve serin akşamlarda tüten bacalar. */
    val chimneys = listOf(45f to 390f, 140f to 458f, 280f to 422f, 354f to 480f, 468f to 458f, -140f to 458f).map { PointF(x(it.first), y(it.second)) }

    private val names = arrayOf("kis", "ilkbahar", "yaz", "sonbahar")
    private var loaded = -1; private var noon: Bitmap? = null; private var dark: Bitmap? = null
    private fun load(context: Context, name: String) = context.assets.open("manzara/$name.webp").use { BitmapFactory.decodeStream(it)!! }

    @Synchronized fun paint(context: Context, l: Light, wide: Int): Bitmap {
        val season = if (l.snow) WINTER else l.season
        if (loaded != season) { noon = null; dark = null; loaded = -1; noon = load(context, names[season] + "_gunduz"); dark = load(context, names[season] + "_gece"); loaded = season }
        val b = Bitmap.createBitmap(wide, wide * H / W, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint(Paint.FILTER_BITMAP_FLAG)
        if (l.lit < 1) {
            val s = (0.42f + 0.58f * l.day) * (1 - 0.16f * l.grey); val g = l.gold * (1 - l.grey)
            val m = ColorMatrix(); m.setSaturation(1 - 0.45f * l.grey)
            m.postConcat(ColorMatrix(floatArrayOf(s * (1 + 0.10f * g), 0f, 0f, 0f, 0f, 0f, s * (1 - 0.05f * g), 0f, 0f, 0f, 0f, 0f, s * (1 - 0.22f * g), 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
            p.colorFilter = ColorMatrixColorFilter(m); c.drawBitmap(noon!!, null, Rect(0, 0, b.width, b.height), p); p.colorFilter = null
        }
        if (l.lit > 0) { p.alpha = (255 * l.lit).toInt(); c.drawBitmap(dark!!, null, Rect(0, 0, b.width, b.height), p); p.alpha = 255 }
        // Ufkun rengi manzaraya da siner
        c.drawColor(fade(l.air, if (l.fog) 0.34f else 0.05f + 0.07f * l.grey), PorterDuff.Mode.SRC_ATOP)
        return b
    }

    fun groundColor(l: Light) = mix(mix(0xFF1D4C7C.toInt(), 0xFF34495E.toInt(), l.grey), 0xFF0A1732.toInt(), 1 - l.day)
}
