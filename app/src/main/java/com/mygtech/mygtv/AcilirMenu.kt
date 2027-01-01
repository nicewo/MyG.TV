package com.mygtech.mygtv

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView

/** Kaynak menüsündeki bir HDMI girişi. */
data class Kaynak(val id: String, val ad: String, val bagli: Boolean)

/** Kullanıcının verdiği ad varsa o, yoksa girişin kendi adı. */
fun kaynakAdi(ozel: CharSequence?, ad: CharSequence?): String =
    ozel?.toString()?.takeIf { it.isNotBlank() } ?: ad?.toString().orEmpty()

/** Bağlı olanlar üstte; kendi aralarında giriş kimliği sırasında. */
fun kaynakSirasi(liste: List<Kaynak>): List<Kaynak> =
    liste.sortedWith(compareByDescending<Kaynak> { it.bagli }.thenBy { it.id })

class MenuSatiri(
    val ad: String,
    val bagli: Boolean = false,
    val kilitli: Boolean = false,
    val uzunBas: (() -> Unit)? = null,
    val sec: () -> Unit,
)

/** Düğmenin altında açılan küçük menü. Ayrı pencere olduğu için odak dışarı kaçmaz. */
class AcilirMenu(private val dugme: View, satirlar: List<MenuSatiri>) {
    private val context: Context = dugme.context
    private val liste = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(6), dp(6), dp(6), dp(6))
    }
    private val kutu = ScrollView(context).apply {
        isFocusable = false
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(0xF2101725.toInt()) }
        clipToOutline = true
        addView(liste, MATCH_PARENT, WRAP_CONTENT)
    }
    private val pencere = PopupWindow(context)

    init {
        for (satir in satirlar) liste.addView(satirGorunumu(satir), MATCH_PARENT, dugme.dp(44))
        val ilk = liste.getChildAt(0)
        val son = liste.getChildAt(liste.childCount - 1)
        for (v in listOfNotNull(ilk, son)) v.id = View.generateViewId()
        ilk?.nextFocusUpId = ilk?.id ?: View.NO_ID
        son?.nextFocusDownId = son?.id ?: View.NO_ID

        kutu.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        pencere.contentView = kutu
        pencere.width = maxOf(kutu.measuredWidth, dugme.dp(220))
        pencere.height = WRAP_CONTENT
        pencere.isFocusable = true // Geri tuşu da pencereyi kapatır
        pencere.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        pencere.animationStyle = 0
        pencere.setOnDismissListener { dugme.requestFocus() }
    }

    fun ac() {
        kutu.alpha = 0f
        pencere.showAsDropDown(dugme, 0, dugme.dp(6), Gravity.END) // sağ kenarlar hizalı, ekrandan taşmaz
        kutu.animate().alpha(1f).setDuration(150).start()
        liste.getChildAt(0)?.requestFocus()
    }

    fun kapat() = pencere.dismiss()

    private fun satirGorunumu(satir: MenuSatiri) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), 0, dp(14), 0)
        isFocusable = true
        isFocusableInTouchMode = false
        isClickable = true
        defaultFocusHighlightEnabled = false
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(Color.WHITE)
            })
        }

        fun yazi(deger: String, boyut: Float) = TextView(context).apply {
            text = deger
            textSize = boyut
            maxLines = 1
            isDuplicateParentStateEnabled = true
            setTextColor(ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()),
                intArrayOf(0xFF070A11.toInt(), 0xFFD5DEEA.toInt())))
        }

        addView(yazi(satir.ad, 14f), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        if (satir.bagli) {
            val nokta = View(context).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF3DD16B.toInt()) }
            }
            addView(nokta, LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginStart = dp(12) })
            addView(yazi("Bağlı", 11f), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(6) })
        }
        if (satir.kilitli) {
            val kilit = SimgeResmi(context, Simge.KILIT).apply {
                isDuplicateParentStateEnabled = true
                contentDescription = "Kilitli"
            }
            addView(kilit, LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginStart = dp(12) })
        }

        setOnClickListener { kapat(); satir.sec() }
        satir.uzunBas?.let { uzun -> setOnLongClickListener { kapat(); uzun(); true } }
        setOnKeyListener { _, code, event ->
            if (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) return@setOnKeyListener false
            if (event.action == KeyEvent.ACTION_DOWN) kapat()
            true
        }
    }
}
