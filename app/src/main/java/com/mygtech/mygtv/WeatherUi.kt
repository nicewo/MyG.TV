package com.mygtech.mygtv

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.graphics.*
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Hava durumunun küçük çizimi; 24 birimlik kare içinde. */
class WeatherIcon(context: Context) : View(context) {
    var code = 0; var day = true
    fun set(c: Int, d: Boolean) { code = c; day = d; invalidate() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    override fun onDraw(c: Canvas) {
        c.scale(width / 24f, height / 24f)
        val small = code == 2; val covered = code >= 3
        if (!covered) if (day) sun(c, if (small) 9f else 12f, if (small) 9f else 12f, if (small) 3.6f else 5f) else moon(c, if (small) 9.5f else 12f, if (small) 8.5f else 12f, if (small) 5f else 7.5f)
        if (code == 1) cloud(c, 15f, 17.5f, 0.55f, 0xE6FFFFFF.toInt())
        if (small) cloud(c, 13.5f, 15f, 0.9f, Color.WHITE)
        if (covered) { if (code == 3) cloud(c, 15.5f, 9.5f, 0.65f, 0xFF8FA0B5.toInt()); cloud(c, 12f, if (code == 3) 13.5f else 10f, 1f, if (isStorm(code)) 0xFF9FAEC2.toInt() else 0xFFE9F0F8.toInt()) }
        when {
            isFog(code) -> { p.color = 0xFFB9C6D6.toInt(); p.strokeWidth = 1.5f; for (i in 0..1) c.drawLine(5f + i * 2, 17.5f + i * 3, 19f - i, 17.5f + i * 3, p) }
            isStorm(code) -> { p.color = 0xFFFFC94D.toInt(); c.drawPath(Path().apply { moveTo(13f, 13.5f); lineTo(9f, 18.7f); lineTo(12f, 18.7f); lineTo(10.6f, 23f); lineTo(15.4f, 17f); lineTo(12.4f, 17f); close() }, p) }
            isSnow(code) -> { p.color = Color.WHITE; for (i in 0..2) c.drawCircle(7.5f + i * 4.5f, if (i == 1) 21.3f else 18.3f, 1.25f, p) }
            isRain(code) -> { p.color = 0xFF62B5FF.toInt(); p.strokeWidth = 1.7f; for (i in 0..2) c.drawLine(8.4f + i * 4.3f, 16.8f, 7f + i * 4.3f, 21f, p) }
        }
    }
    private fun sun(c: Canvas, x: Float, y: Float, r: Float) { p.color = 0xFFFFC94D.toInt(); c.drawCircle(x, y, r, p); p.strokeWidth = r * 0.3f
        for (i in 0..7) { c.save(); c.rotate(i * 45f, x, y); c.drawLine(x, y - r * 1.45f, x, y - r * 1.85f, p); c.restore() } }
    private fun moon(c: Canvas, x: Float, y: Float, r: Float) { p.color = 0xFFFFEDB8.toInt()
        val a = Path().apply { addCircle(x, y, r, Path.Direction.CW) }; a.op(Path().apply { addCircle(x + r * 0.5f, y - r * 0.28f, r * 0.85f, Path.Direction.CW) }, Path.Op.DIFFERENCE); c.drawPath(a, p) }
    private fun cloud(c: Canvas, x: Float, y: Float, s: Float, color: Int) { p.color = color
        c.drawCircle(x - 4.3f * s, y + 0.6f * s, 3.4f * s, p); c.drawCircle(x, y - 2f * s, 4.8f * s, p); c.drawCircle(x + 4.8f * s, y + 0.5f * s, 3.5f * s, p); c.drawRoundRect(x - 7.6f * s, y, x + 8.2f * s, y + 4f * s, 3.8f * s, 3.8f * s, p) }
}

private fun glass(radius: Float, fill: Int, line: Int) = GradientDrawable().apply { cornerRadius = radius; setColor(fill); setStroke(2, line) }
private fun Context.label(value: String, size: Float, color: Int = Color.WHITE, medium: Boolean = false) = TextView(this).apply {
    text = value; textSize = size; setTextColor(color); maxLines = 1; includeFontPadding = false
    if (medium) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
}

/** Üst çubuktaki hava kutusu: çizim, sıcaklık, durum ve şehir. */
class WeatherChip(context: Context, action: () -> Unit) : LinearLayout(context) {
    private val icon = WeatherIcon(context)
    private val temp = context.label("", 21f, medium = true)
    private val line1 = context.label("Hava durumu", 12f, medium = true)
    private val line2 = context.label("Şehir seç", 11f, 0xCCFFFFFF.toInt())

    init {
        gravity = Gravity.CENTER_VERTICAL; isFocusable = true; isClickable = true; defaultFocusHighlightEnabled = false
        setPadding(dp(10), dp(5), dp(14), dp(5))
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), glass(dp(22).toFloat(), 0x4DFFFFFF, Color.WHITE)); addState(intArrayOf(), glass(dp(22).toFloat(), 0x1FFFFFFF, 0x26FFFFFF)) }
        addView(icon, LayoutParams(dp(30), dp(30)))
        addView(temp, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(6); marginEnd = dp(9) })
        addView(LinearLayout(context).apply { orientation = VERTICAL; addView(line1); addView(line2, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(3) }) })
        setOnClickListener { action() }; temp.visibility = GONE; icon.set(2, true)
    }

    fun show(w: Weather?, city: String?) {
        temp.visibility = if (w == null) GONE else VISIBLE
        line1.text = if (w == null) "Hava durumu" else weatherName(w.code, w.day)
        line2.text = city ?: "Şehir seç"
        if (w != null) { temp.text = "${w.temp}°"; icon.set(w.code, w.day) }
        contentDescription = "${line1.text} ${temp.text} ${line2.text}"
    }
}

/** Saatlik ve günlük tahmin. */
fun showForecast(a: Activity, w: Weather, city: String, change: () -> Unit, demo: () -> Unit, saver: () -> Unit) {
    val tr = Locale.forLanguageTag("tr-TR"); val clock = SimpleDateFormat("HH:mm", tr); val dayName = SimpleDateFormat("EEEE", tr); val now = System.currentTimeMillis()
    val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(28), dp(22), dp(28), dp(18)); background = glass(dp(22).toFloat(), 0xF70B1424.toInt(), 0x33FFFFFF) }
    fun row(top: Int) = LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL }.also { box.addView(it, LinearLayout.LayoutParams(-1, WRAP_CONTENT).apply { topMargin = box.dp(top) }) }
    val head = row(0)
    head.addView(WeatherIcon(a).apply { set(w.code, w.day) }, LinearLayout.LayoutParams(box.dp(58), box.dp(58)))
    head.addView(a.label("${w.temp}°", 46f, medium = true), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = box.dp(12); marginEnd = box.dp(18) })
    val muted = 0xFFA9B8CB.toInt(); val today = w.days.firstOrNull()
    head.addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL
        addView(a.label("${weatherName(w.code, w.day)}  ·  $city", 18f, medium = true))
        addView(a.label("Hissedilen ${w.feels}°   Rüzgâr ${w.wind.toInt()} km/s" + (today?.let { "   Gün doğumu ${clock.format(Date(it.rise))}   batımı ${clock.format(Date(it.set))}" } ?: ""), 12.5f, muted), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = box.dp(8) }) })
    fun cells(row: LinearLayout, title: String, code: Int, day: Boolean, value: String) = row.addView(LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        val wrap = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)
        addView(a.label(title, 12f, muted), LinearLayout.LayoutParams(wrap)); addView(WeatherIcon(a).apply { set(code, day) }, LinearLayout.LayoutParams(box.dp(32), box.dp(32)).apply { topMargin = box.dp(5); bottomMargin = box.dp(5) }); addView(a.label(value, 14f, medium = true), LinearLayout.LayoutParams(wrap))
    }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
    val hours = row(18); w.hours.filter { it.time > now }.filterIndexed { i, _ -> i % 2 == 0 }.take(8).forEach { cells(hours, clock.format(Date(it.time)), it.code, it.day, "${it.temp}°") }
    box.addView(View(a).apply { setBackgroundColor(0x26FFFFFF) }, LinearLayout.LayoutParams(-1, 1).apply { topMargin = box.dp(14) })
    val days = row(14); w.days.forEachIndexed { i, d -> cells(days, if (i == 0) "Bugün" else dayName.format(Date(d.time)), d.code, true, "${d.max}°  ${d.min}°") }
    val din = row(14); din.addView(a.label("Sıradaki:  ${Din.next(now)}", 12.5f, 0xFFFFD79A.toInt()))
    val dialog = Dialog(a, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
    val end = row(16)
    end.addView(Pill(a, "Şehri değiştir") { dialog.dismiss(); change() }); end.addView(Pill(a, "Gökyüzü gösterisi") { dialog.dismiss(); demo() }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = box.dp(8) })
    end.addView(Pill(a, "Ekran koruyucuyu göster") { dialog.dismiss(); saver() }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = box.dp(8) })
    end.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f)); end.addView(a.label("Veri: Open-Meteo.com", 10f, 0x80FFFFFF.toInt()))
    dialog.setContentView(box); dialog.window?.apply { setBackgroundDrawable(ColorDrawable(0)); setLayout(box.dp(700), WRAP_CONTENT); setDimAmount(0.35f); addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND) }
    dialog.show()
}

/** Şehir adını sorar, bulunanlardan seçtirir. */
fun askCity(a: Activity, source: WeatherSource, done: () -> Unit) {
    val input = EditText(a).apply { hint = "Örnek: Ankara"; setSingleLine(); imeOptions = EditorInfo.IME_ACTION_SEARCH; setPadding(dp(24), dp(16), dp(24), dp(16)) }
    val theme = android.R.style.Theme_DeviceDefault_Dialog_Alert
    lateinit var dialog: AlertDialog
    fun find() {
        val name = input.text.toString().trim(); if (name.length < 2) return
        source.search(name) { list -> a.runOnUiThread {
            if (a.isDestroyed) return@runOnUiThread
            if (list.isEmpty()) { Toast.makeText(a, "Şehir bulunamadı", Toast.LENGTH_SHORT).show(); return@runOnUiThread }
            dialog.dismiss()
            AlertDialog.Builder(a, theme).setTitle("Hangisi?").setItems(list.map { "${it.name}  ·  ${it.detail}" }.toTypedArray()) { _, i -> source.city = list[i]; done() }.show()
        } }
    }
    input.setOnEditorActionListener { _, _, _ -> find(); true }
    dialog = AlertDialog.Builder(a, theme).setTitle("Hangi şehrin havası?").setView(input).setPositiveButton("Ara", null).setNegativeButton("Vazgeç", null).create()
    dialog.show(); dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { find() }
}
