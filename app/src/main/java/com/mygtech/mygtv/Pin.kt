package com.mygtech.mygtv

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.view.Gravity
import android.view.KeyEvent
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView

/** Kumandayla 4 haneli PIN girişi (ekrandaki tuşlar veya rakam tuşları). */
fun askPin(activity: Activity, title: String, done: (String) -> Unit) {
    var pin = ""
    val box = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(24), dp(8), dp(24), dp(20))
    }
    val dots = TextView(activity).apply {
        textSize = 30f
        letterSpacing = 0.4f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
    }
    val keys = GridLayout(activity).apply { columnCount = 3 }
    box.addView(dots)
    box.addView(keys, LinearLayout.LayoutParams(-2, -2))
    val dialog = AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
        .setTitle(title).setView(box).create()

    fun show() { dots.text = "●".repeat(pin.length) + "○".repeat(4 - pin.length) }
    fun type(digit: Int) {
        if (pin.length >= 4) return
        pin += digit
        show()
        if (pin.length == 4) {
            dialog.dismiss()
            done(pin)
        }
    }
    fun key(label: String, action: () -> Unit) = Pill(activity, label, action).also {
        it.textSize = 18f
        it.gravity = Gravity.CENTER
        keys.addView(it, GridLayout.LayoutParams().apply {
            width = keys.dp(72)
            setMargins(keys.dp(4), keys.dp(4), keys.dp(4), keys.dp(4))
        })
    }

    val first = (1..9).map { n -> key("$n") { type(n) } }.first()
    key("Sil") { pin = pin.dropLast(1); show() }
    key("0") { type(0) }
    dialog.setOnKeyListener { _, code, event ->
        val digit = code - KeyEvent.KEYCODE_0
        if (digit !in 0..9) return@setOnKeyListener false
        if (event.action == KeyEvent.ACTION_UP) type(digit)
        true
    }
    show()
    dialog.show()
    first.requestFocus()
}
