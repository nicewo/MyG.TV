package com.mygtech.mygtv

import android.animation.ValueAnimator
import android.animation.ArgbEvaluator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.ScrollView
import android.view.KeyEvent
import android.widget.TextView
import android.graphics.Rect

fun View.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

fun View.roundClip(radiusDp: Int) {
    outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) =
            outline.setRoundRect(0, 0, view.width, view.height, dp(radiusDp).toFloat())
    }
    clipToOutline = true
}

/**
 * Odaktaki uygulamanın rengine bürünen arka plan. Işık lekesi tek bir küçük
 * alfa bitmap'i; renk geçişinde yalnızca boya rengi değişir.
 */
class Backdrop(context: Context) : View(context) {
    private val glow: Bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ALPHA_8).also {
        val paint = Paint()
        paint.shader = RadialGradient(64f, 64f, 64f,
            intArrayOf(Color.BLACK, 0x66000000, Color.TRANSPARENT),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        Canvas(it).drawRect(0f, 0f, 128f, 128f, paint)
    }
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val area = RectF()
    private var color = 0xFF3D6FA8.toInt()
    private var animator: ValueAnimator? = null

    fun tint(target: Int) {
        animator?.cancel()
        animator = ValueAnimator.ofObject(ArgbEvaluator(), color, target).apply {
            duration = 450
            addUpdateListener { color = it.animatedValue as Int; invalidate() }
            start()
        }
    }

    private fun shade(level: Float) = Color.rgb(
        (Color.red(color) * level).toInt() + 4,
        (Color.green(color) * level).toInt() + 5,
        (Color.blue(color) * level).toInt() + 7,
    )

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        // Çok koyu zemin; sağ üstteki önizlemenin çevresi bir ton daha aydınlık.
        canvas.drawColor(shade(0.11f))
        paint.color = shade(0.32f)
        area.set(w * 0.15f, -h * 0.95f, w * 1.45f, h * 1.15f)
        canvas.drawBitmap(glow, null, area, paint)
    }
}

/** Kart: odaklanınca büyür, öne çıkar ve beyaz çerçeve alır. */
open class Card(context: Context, val key: String, onFocus: (Card) -> Unit) : ImageView(context) {
    var art: Bitmap? = null
        set(value) {
            field = value
            setImageBitmap(value)
        }

    init {
        scaleType = ScaleType.CENTER_CROP
        setBackgroundColor(0xFF172131.toInt())
        isFocusable = true
        isClickable = true
        defaultFocusHighlightEnabled = false
        roundClip(10)
        foreground = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setStroke(dp(3), Color.WHITE)
            })
        }
        setOnFocusChangeListener { _, focused ->
            val scale = if (focused) 1.14f else 1f
            animate().scaleX(scale).scaleY(scale).translationZ(if (focused) dp(14).toFloat() else 0f)
                .setDuration(160).start()
            if (focused) onFocus(this)
        }
    }
}

class AppCard(context: Context, val app: App, onFocus: (Card) -> Unit) : Card(context, app.pkg, onFocus) {
    init {
        art = app.art
        contentDescription = app.label
    }
}

/** İçerik kartı; yarım kalmışsa altında ilerleme çizgisi gösterir. */
class ProgramCard(context: Context, val program: Program, onFocus: (Card) -> Unit) :
    Card(context, program.pkg + program.intentUri, onFocus) {
    private val paint = Paint()

    init {
        contentDescription = program.title
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (program.progress <= 0f) return
        val top = (height - dp(5)).toFloat()
        paint.color = 0x99000000.toInt()
        canvas.drawRect(0f, top, width.toFloat(), height.toFloat(), paint)
        paint.color = 0xFF56B1FF.toInt()
        canvas.drawRect(0f, top, width * program.progress, height.toFloat(), paint)
    }
}

/**
 * Sıraların dikey listesi. Kaydırmayı ekran kendisi yapar (odaktaki sıra üste
 * gelir); tuşlar standart odak gezinmesine bırakılır.
 */
class Shelves(context: Context) : ScrollView(context) {
    init {
        isVerticalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        isFocusable = false
    }

    override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect) = 0
    override fun executeKeyEvent(event: KeyEvent) = false
}

/** Üst çubuk düğmesi. */
class Pill(context: Context, label: String, action: () -> Unit) : TextView(context) {
    init {
        text = label
        textSize = 13f
        setTextColor(android.content.res.ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()),
            intArrayOf(0xFF070A11.toInt(), 0xFFD5DEEA.toInt())))
        setPadding(dp(14), dp(7), dp(14), dp(7))
        isFocusable = true
        isClickable = true
        defaultFocusHighlightEnabled = false
        fun shape(fill: Int) = GradientDrawable().apply { cornerRadius = dp(20).toFloat(); setColor(fill) }
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), shape(Color.WHITE))
            addState(intArrayOf(), shape(0x1AFFFFFF))
        }
        setOnClickListener { action() }
    }
}

/** Odaktaki kartı kenara yapıştırmadan kaydıran yatay sıra. */
class Row(context: Context) : HorizontalScrollView(context) {
    init {
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        clipChildren = false
        clipToPadding = false
        isFocusable = false
    }

    override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect): Int {
        val child = getChildAt(0) ?: return 0
        val margin = dp(56)
        val max = (child.width + paddingLeft + paddingRight - width).coerceAtLeast(0)
        val target = when {
            rect.left - margin < scrollX -> rect.left - margin
            rect.right + margin > scrollX + width -> rect.right + margin - width
            else -> scrollX
        }
        return target.coerceIn(0, max) - scrollX
    }
}
