package com.mygtech.mygtv

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout

/**
 * Üst çubuk arama kutusu: büyüteç ve yazı alanı tek parça. Tek odak durağı yazı alanıdır;
 * klavye yalnız OK ya da tıklamayla açılır.
 */
class AramaKutusu(context: Context, private val ara: (String) -> Unit, private val asagi: () -> Unit) :
    LinearLayout(context) {
    private val zemin = GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(0x33FFFFFF) }
    private val buyutec = Buyutec(context)
    private val yazi = EditText(context)
    private val klavye get() = context.getSystemService(InputMethodManager::class.java)

    init {
        gravity = Gravity.CENTER_VERTICAL
        background = zemin
        setPadding(dp(12), 0, dp(14), 0)
        addView(buyutec, LayoutParams(dp(20), dp(20)))
        yazi.apply {
            background = null
            setPadding(dp(8), 0, 0, 0)
            gravity = Gravity.CENTER_VERTICAL
            textSize = 13f
            hint = "Ara"
            inputType = InputType.TYPE_CLASS_TEXT
            maxLines = 1
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            showSoftInputOnFocus = false
            defaultFocusHighlightEnabled = false
            val odakli = intArrayOf(android.R.attr.state_focused)
            setTextColor(ColorStateList(arrayOf(odakli, intArrayOf()), intArrayOf(0xFF070A11.toInt(), 0xFFD5DEEA.toInt())))
            setHintTextColor(ColorStateList(arrayOf(odakli, intArrayOf()), intArrayOf(0x99070A11.toInt(), 0xFFD5DEEA.toInt())))
            setOnFocusChangeListener { _, odak ->
                zemin.setColor(if (odak) Color.WHITE else 0x33FFFFFF)
                buyutec.odak = odak
                if (!odak) klavyeyiKapat()
            }
            setOnClickListener { klavyeyiAc() }
            // İlk fare tıklaması yalnız odak verir, tıklama olayı üretmez.
            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_UP) klavyeyiAc()
                false
            }
            setOnEditorActionListener { _, action, _ ->
                if (action != EditorInfo.IME_ACTION_SEARCH) return@setOnEditorActionListener false
                gonder()
                true
            }
            setOnKeyListener { _, code, event -> tus(code, event) }
        }
        addView(yazi, LayoutParams(0, MATCH_PARENT, 1f))
        setOnClickListener { yazi.requestFocus(); klavyeyiAc() } // büyütece ya da kenara tıklama
        isFocusable = false
    }

    /** 260dp; yer darsa 160dp'ye kadar daralır. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val yer = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) dp(260)
        else MeasureSpec.getSize(widthMeasureSpec)
        super.onMeasure(MeasureSpec.makeMeasureSpec(yer.coerceIn(dp(160), dp(260)), MeasureSpec.EXACTLY), heightMeasureSpec)
    }

    /** Geri tuşu: önce klavyeyi kapatır, sonra yazıyı siler. İkisi de yoksa false. */
    fun geri(): Boolean {
        if (Build.VERSION.SDK_INT >= 30 && rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true) {
            klavyeyiKapat()
            return true
        }
        if (yazi.text.isEmpty()) return false
        yazi.text.clear()
        return true
    }

    fun bosalt() {
        yazi.text.clear()
        klavyeyiKapat()
    }

    private fun tus(code: Int, event: KeyEvent): Boolean {
        val basildi = event.action == KeyEvent.ACTION_DOWN
        val birakildi = event.action == KeyEvent.ACTION_UP && !event.isCanceled
        when (code) {
            KeyEvent.KEYCODE_DPAD_CENTER -> if (birakildi) klavyeyiAc()
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> if (birakildi) gonder()
            KeyEvent.KEYCODE_DPAD_LEFT -> if (basildi) yana(0, View.FOCUS_LEFT)
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (basildi) yana(yazi.length(), View.FOCUS_RIGHT)
            KeyEvent.KEYCODE_DPAD_DOWN -> if (basildi) asagi()
            else -> return false
        }
        return true
    }

    /** İmleç metnin ucunda değilse önce oraya gider, sonra komşu düğmeye geçilir. */
    private fun yana(uc: Int, yon: Int) {
        if (yazi.selectionStart != uc || yazi.selectionEnd != uc) yazi.setSelection(uc)
        else yazi.focusSearch(yon)?.requestFocus()
    }

    private fun gonder() {
        klavyeyiKapat()
        ara(yazi.text.toString().trim())
    }

    private fun klavyeyiAc() {
        yazi.post { klavye.showSoftInput(yazi, 0) }
    }

    private fun klavyeyiKapat() {
        klavye.hideSoftInputFromWindow(windowToken, 0)
    }

    /** Odak yazı alanındayken büyüteç de koyu çizilsin. */
    private class Buyutec(context: Context) : SimgeResmi(context, Simge.ARA) {
        var odak = false
            set(value) {
                field = value
                refreshDrawableState()
            }

        override fun onCreateDrawableState(extraSpace: Int): IntArray {
            if (!odak) return super.onCreateDrawableState(extraSpace)
            return View.mergeDrawableStates(super.onCreateDrawableState(extraSpace + 1), intArrayOf(android.R.attr.state_focused))
        }
    }
}
