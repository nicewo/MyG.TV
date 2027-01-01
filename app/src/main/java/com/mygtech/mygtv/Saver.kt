package com.mygtech.mygtv

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import java.text.SimpleDateFormat
import java.time.MonthDay
import java.util.Date
import java.util.Locale

/** Sistem ekran koruyucusu; gösteriyi [Stage] yapar. */
class Saver : DreamService() {
    private var stage: Stage? = null
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false // herhangi bir tuş kapatır
        isFullscreen = true
        isScreenBright = true
        Din.yukle(Gunler.oku(filesDir))
        stage = Stage(this).also { setContentView(it) }
    }
    override fun onDreamingStarted() { super.onDreamingStarted(); stage?.start(0) }
    override fun onDreamingStopped() { stage?.stop(); stage = null; super.onDreamingStopped() }
}

/**
 * Beş bölüm döner: canlı Kütahya panoraması, çini saat, bir güne sığan 24 saat,
 * aile resimli çini tabak (resim varsa) ve dört mevsim. İzleme geçmişi gösterilmez.
 */
class Stage(context: Context) : FrameLayout(context) {
    private val ui = Handler(Looper.getMainLooper())
    private val sky = Sky(context, panorama = true)
    private val cini = Cini(context).apply { alpha = 0f; visibility = View.GONE }
    private val big = text(82f, Color.WHITE, "sans-serif-light")
    private val small = text(19f, 0xF2FFFFFF.toInt(), "sans-serif-medium")
    private val note = text(15f, 0xFFFFE0A8.toInt(), "sans-serif-medium")
    private val words = LinearLayout(context)
    private val weather = WeatherSource(context.applicationContext)
    private val sayac = SayacView(context) { weather.city }
    private val resimler = Resimler.ac(context.applicationContext)
    private var resimNo = 0
    private val tr = Locale.forLanguageTag("tr-TR")
    private val hm = SimpleDateFormat("HH:mm", tr)
    private val date = SimpleDateFormat("d MMMM EEEE", tr)
    private var act = 0
    private var live = true
    private var ended = false

    private val minute = object : Runnable { override fun run() { if (live) showNow(); ui.postDelayed(this, 1000 * (60 - System.currentTimeMillis() / 1000 % 60)) } }

    init {
        setBackgroundColor(Color.BLACK)
        addView(sky, MATCH_PARENT, MATCH_PARENT); addView(cini, MATCH_PARENT, MATCH_PARENT)
        words.orientation = LinearLayout.VERTICAL
        words.addView(big, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)) // yazı uzayınca kesilmesin
        for (v in listOf(small, note)) words.addView(v, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(8) })
        addView(words, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { setMargins(dp(56), dp(44), 0, 0) })
        addView(sayac, LayoutParams(WRAP_CONTENT, WRAP_CONTENT, android.view.Gravity.TOP or android.view.Gravity.END).apply { setMargins(0, dp(40), dp(56), 0) })
    }

    private fun text(size: Float, color: Int, font: String) = TextView(context).apply {
        textSize = size; setTextColor(color); typeface = Typeface.create(font, Typeface.NORMAL); includeFontPadding = false; setShadowLayer(14f, 0f, 3f, 0x99000000.toInt())
    }

    fun start(first: Int) {
        sky.run(true); minute.run()
        weather.refresh { ui.post { if (live && !ended) showNow() } }
        play(first)
    }

    fun stop() { ended = true; ui.removeCallbacksAndMessages(null); sky.run(false); cini.stop(); weather.close() }

    private fun showNow() {
        val now = Date(); val w = weather.now; val city = weather.city?.name
        big.text = hm.format(now); small.text = date.format(now)
        note.text = listOfNotNull(Din.at(now.time, weather.city).text, city, w?.let { "${it.temp}°  ${weatherName(it.code, it.day)}" }).joinToString("   ·   ")
        // Aynı yerde duran yazı panelde iz bırakmasın
        words.translationX = (0..sky.dp(22)).random().toFloat(); words.translationY = (0..sky.dp(12)).random().toFloat()
        sayac.translationX = -words.translationX; sayac.translationY = words.translationY
        sky.show(liveSky(weather))
    }

    private fun play(index: Int) {
        act = index % 5
        when (act) {
            0 -> { panorama(); live = true; sky.fadeMs = 2500f; showNow(); next(120_000) }
            1 -> { plate(null); next(75_000) }
            2 -> { panorama(); day() }
            3 -> {
                val picture = picture()
                if (picture == null) play(4) else { plate(picture); live = true; showNow(); next(60_000) }
            }
            4 -> { panorama(); seasons() }
        }
    }

    /** Her turda listedeki sıradaki resim. */
    private fun picture() = runCatching {
        resimler.aktar(File(context.filesDir, "wallpaper.webp"), File("/data/local/tmp/mygtv-resim.webp"))
        val liste = resimler.secim(MonthDay.now())
        if (liste.isEmpty()) null else resimCoz(resimler.dosya(liste[resimNo++ % liste.size].id).readBytes(), 960, 540)
    }.getOrNull()

    private fun next(after: Long) { ui.postDelayed({ play(act + 1) }, after) }

    private fun panorama() {
        sky.run(true); cini.animate().alpha(0f).setDuration(1500).withEndAction { cini.visibility = View.GONE; cini.stop() }.start()
        words.animate().alpha(1f).setDuration(1200).start()
    }

    private fun plate(image: android.graphics.Bitmap?) {
        cini.visibility = View.VISIBLE; cini.start(image)
        cini.animate().alpha(1f).setDuration(1500).withEndAction { if (!ended) sky.run(false) }.start()
        words.animate().alpha(if (image == null) 0f else 1f).setDuration(1200).start()
    }

    /** Bugünün gökyüzü hızlı akar: yarım saatlik adımlarla güneş doğar, batar, ışıklar yanar. */
    private fun day() {
        live = false; sky.fadeMs = 1500f; val start = System.currentTimeMillis(); val season = seasonNow()
        for (i in 0..36) ui.postDelayed({
            val time = start + i * 40 * 60_000L; val real = liveSky(weather, time)
            big.text = hm.format(Date(time)); small.text = "24 saat, bir dakikada"; note.text = ""
            sky.show(SkyState(real.sun, real.moon, real.moonPhase, 1, 24, 10f, false, season))
        }, i * 1500L)
        next(37 * 1500L)
    }

    /** Aynı şehir, dört mevsim. */
    private fun seasons() {
        live = false; sky.fadeMs = 2600f
        val list = listOf(Triple("İlkbahar", SPRING, 1), Triple("Yaz", SUMMER, 0), Triple("Sonbahar", AUTUMN, 2), Triple("Kış", WINTER, 73))
        list.forEachIndexed { i, (name, season, code) -> ui.postDelayed({
            big.text = name; small.text = "Kütahya'da dört mevsim"; note.text = ""
            sky.show(SkyState(Body(doubleArrayOf(30.0, 52.0, 15.0, 20.0)[i], doubleArrayOf(-35.0, 10.0, 45.0, 20.0)[i]), Body(-30.0, 0.0), 0.5, code, intArrayOf(25, 8, 40, 75)[i], 12f, false, season))
        }, i * 13_000L) }
        next(52_000)
    }
}
