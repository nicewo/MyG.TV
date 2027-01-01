package com.mygtech.mygtv

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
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
            addState(intArrayOf(), shape(0x33FFFFFF))
        }
        setOnClickListener { action() }
    }
}

enum class Simge { KAYNAK, ARA, AYARLAR, KILIT }

/** Canvas ile çizilen simge (24 birimlik ızgara); odakta koyu, değilse açık renk. */
open class SimgeResmi(context: Context, private val simge: Simge) : View(context) {
    /** Simgenin görünüm genişliğine oranı. */
    protected open val oran = 1f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val yol = Path()

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        paint.color = if (android.R.attr.state_focused in drawableState) 0xFF070A11.toInt() else 0xFFD5DEEA.toInt()
        paint.strokeWidth = 2f
        val kenar = minOf(width, height) * oran
        canvas.save()
        canvas.translate((width - kenar) / 2, (height - kenar) / 2)
        canvas.scale(kenar / 24f, kenar / 24f)
        yol.reset()
        when (simge) {
            Simge.KAYNAK -> { // ekran ve içine giren ok
                yol.moveTo(8f, 8f); yol.lineTo(8f, 5f); yol.lineTo(21f, 5f)
                yol.lineTo(21f, 19f); yol.lineTo(8f, 19f); yol.lineTo(8f, 16f)
                yol.moveTo(2f, 12f); yol.lineTo(15f, 12f)
                yol.moveTo(11f, 8f); yol.lineTo(15f, 12f); yol.lineTo(11f, 16f)
            }
            Simge.ARA -> {
                yol.addCircle(10f, 10f, 6.5f, Path.Direction.CW)
                yol.moveTo(15f, 15f); yol.lineTo(21f, 21f)
            }
            Simge.AYARLAR -> {
                yol.addCircle(12f, 12f, 6f, Path.Direction.CW)
                yol.addCircle(12f, 12f, 2.2f, Path.Direction.CW)
                paint.strokeWidth = 3f
                for (i in 0 until 8) {
                    canvas.drawLine(12f, 2.5f, 12f, 5f, paint)
                    canvas.rotate(45f, 12f, 12f)
                }
                paint.strokeWidth = 2f
            }
            Simge.KILIT -> {
                yol.addRoundRect(5f, 10f, 19f, 21f, 2f, 2f, Path.Direction.CW)
                yol.moveTo(8f, 10f); yol.lineTo(8f, 7f)
                yol.arcTo(8f, 3f, 16f, 11f, 180f, 180f, false)
                yol.lineTo(16f, 10f)
            }
        }
        canvas.drawPath(yol, paint)
        canvas.restore()
    }
}

/** Üst çubuktaki 36dp yuvarlak simge düğmesi; renkleri [Pill] ile aynı. */
class SimgeDugme(context: Context, simge: Simge, label: String, action: () -> Unit) : SimgeResmi(context, simge) {
    override val oran get() = 0.55f

    init {
        contentDescription = label
        isFocusable = true
        isClickable = true
        defaultFocusHighlightEnabled = false
        fun shape(fill: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(fill) }
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), shape(Color.WHITE))
            addState(intArrayOf(), shape(0x33FFFFFF))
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
