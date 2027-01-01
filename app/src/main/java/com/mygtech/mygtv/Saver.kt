package com.mygtech.mygtv

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.service.dreams.DreamService
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import java.util.concurrent.Executors

private const val SLIDE_MS = 14_000L

/**
 * Ekran koruyucu: öneri görselleri yavaşça yaklaşıp birbirine geçer, altta büyük saat.
 * İzleme geçmişi ve kilitli/gizli uygulamaların içerikleri burada gösterilmez.
 */
class Saver : DreamService() {
    private val worker = Executors.newSingleThreadExecutor()
    private var images: Images? = null
    private var slides = emptyList<Program>()
    private var index = 0
    private lateinit var back: ImageView
    private lateinit var front: ImageView
    private lateinit var caption: TextView
    private lateinit var info: View
    private val next = Runnable { advance() }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false // herhangi bir tuş kapatır
        isFullscreen = true
        isScreenBright = true

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        back = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        front = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        root.addView(back, MATCH_PARENT, MATCH_PARENT)
        root.addView(front, MATCH_PARENT, MATCH_PARENT)
        root.addView(View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                intArrayOf(0xE6000000.toInt(), 0x33000000, 0x00000000))
        }, MATCH_PARENT, MATCH_PARENT)

        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(clock("HH:mm", 84f, Color.WHITE))
        column.addView(clock("d MMMM EEEE", 18f, 0xFFD5DEEA.toInt()))
        caption = TextView(this).apply {
            textSize = 14f
            maxLines = 1
            setTextColor(0xFF9DAABD.toInt())
            setPadding(0, root.dp(8), 0, 0)
        }
        column.addView(caption)
        info = column
        root.addView(column, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.START)
            .apply { setMargins(root.dp(56), 0, 0, root.dp(40)) })
        setContentView(root)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        images = Images(applicationContext, maxWidth = 1280)
        worker.execute {
            val store = Store(applicationContext)
            val blocked = store.hidden + store.locked
            val loaded = loadFeed(applicationContext).suggestions.filter { it.pkg !in blocked }.shuffled()
            front.post { slides = loaded; advance() }
        }
    }

    override fun onDreamingStopped() {
        front.removeCallbacks(next)
        images?.close()
        images = null
        super.onDreamingStopped()
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    private fun advance() {
        // Aynı yerde duran yazı panelde iz bırakmasın.
        info.translationX = (0..front.dp(24)).random().toFloat()
        info.translationY = -(0..front.dp(16)).random().toFloat()
        if (slides.isEmpty()) return
        val program = slides[index++ % slides.size]
        front.postDelayed(next, SLIDE_MS)
        images?.load(program.image, front) { bitmap ->
            back.setImageDrawable(front.drawable)
            back.scaleX = front.scaleX
            back.scaleY = front.scaleY
            front.animate().cancel()
            front.setImageBitmap(bitmap)
            front.alpha = 0f
            front.scaleX = 1f
            front.scaleY = 1f
            front.animate().alpha(1f).setDuration(1200).withEndAction {
                front.animate().scaleX(1.08f).scaleY(1.08f).setDuration(SLIDE_MS - 1200).start()
            }.start()
            caption.text = program.title
        }
    }

    private fun clock(pattern: String, size: Float, color: Int) = TextClock(this).apply {
        format24Hour = pattern
        format12Hour = pattern
        textSize = size
        setTextColor(color)
    }
}
