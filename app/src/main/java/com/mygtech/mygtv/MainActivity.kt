package com.mygtech.mygtv

import android.app.Activity
import android.app.AlertDialog
import android.app.SearchManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.text.TextUtils
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.http.HttpResponseCache
import java.io.File
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import java.time.MonthDay
import java.util.Calendar
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

private const val EDGE = 48
private const val READ_LISTINGS = "android.permission.READ_TV_LISTINGS"
private const val MUTED = 0xE0DCE5F0.toInt()

class MainActivity : Activity() {
    private val store by lazy { Store(this) }
    private val worker = Executors.newSingleThreadExecutor()
    private val cache = HashMap<String, App>() // yalnızca worker iş parçacığında
    private var apps = emptyList<App>()
    private var feed = Feed(emptyList(), emptyList())
    private var shown: Card? = null
    private var pending: Card? = null
    private val images by lazy { Images(applicationContext) }

    private lateinit var sky: Sky
    private lateinit var chip: WeatherChip
    private lateinit var heroGreet: TextView
    private lateinit var sayac: SayacView
    private val weather by lazy { WeatherSource(applicationContext) }
    private val ui = Handler(Looper.getMainLooper())
    private var demoLeft = 0
    private val resimler by lazy { Resimler.ac(applicationContext) }
    private lateinit var cerceve: CerceveGorunumu
    private var resimVar = false
    private var gosterilen: String? = null // yalnızca worker iş parçacığında
    private val minute = object : Runnable {
        override fun run() {
            if (demoLeft == 0) refreshSky()
            resmiGuncelle()
            Guncelleyici.denetle(this@MainActivity) { stage == null && hasWindowFocus() }
            ui.postDelayed(this, 60_000)
        }
    }
    private lateinit var heroTitle: TextView
    private lateinit var heroArt: ImageView
    private lateinit var network: TextView
    private lateinit var sourceButton: SimgeDugme
    private lateinit var searchBox: AramaKutusu
    private var menu: AcilirMenu? = null
    private lateinit var sonuclar: AramaSonuclari
    private lateinit var heroInfo: TextView
    private lateinit var shelves: Shelves
    private lateinit var favoritesRow: LinearLayout
    private lateinit var watchRow: LinearLayout
    private lateinit var suggestRow: LinearLayout
    private lateinit var allRow: LinearLayout

    private val updateHero = Runnable { pending?.let(::showHero) }

    private val packages = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            worker.execute { cache.keys.removeAll { it.startsWith(intent.data?.schemeSpecificPart + "/") } }
            reload()
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(n: Network, caps: NetworkCapabilities) {
            val name = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                else -> "Bağlı"
            }
            runOnUiThread { network.text = "●  $name"; network.setTextColor(0xFF5FE0A8.toInt()) }
        }

        override fun onLost(n: Network) {
            runOnUiThread { network.text = "●  Bağlantı yok"; network.setTextColor(0xFFFF8A4C.toInt()) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Din.yukle(Gunler.oku(filesDir))
        HttpResponseCache.install(File(cacheDir, "http"), 20L * 1024 * 1024)
        window.setBackgroundDrawable(null) // Gökyüzü tüm ekranı boyuyor; çift çizim olmasın.
        setContentView(buildScreen())
        sonuclar = AramaSonuclari(this, searchBox)
        addContentView(sonuclar, android.view.ViewGroup.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        window.decorView.viewTreeObserver.addOnGlobalFocusChangeListener(::aramaOdagi)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        registerReceiver(packages, filter)
        if (checkSelfPermission(READ_LISTINGS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(READ_LISTINGS), 1)
        }
        network.text = "●  Bağlantı yok"
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(networkCallback)
        Ayarlar.dinle(settingsChanged)
        reload()
    }

    /** Bir uygulamadan dönünce "devam et" sırası güncellensin. */
    override fun onResume() {
        super.onResume()
        searchBox.bosalt()
        sourceButton.visibility = if (hdmiInputs().isEmpty()) View.GONE else View.VISIBLE
        reloadFeed()
        sky.run(true)
        ui.removeCallbacks(minute); minute.run()
    }

    /** Üstte başka uygulama varken gökyüzü durur, işlemci boşa çalışmaz. */
    override fun onPause() {
        closeMenu(); sonuclar.kapat(); closeStage(); sky.run(false); ui.removeCallbacks(minute)
        super.onPause()
    }

    /** Saat, güneş/ay konumu ve hava durumunu gökyüzüne işler. */
    private fun refreshSky() {
        weather.refresh { runOnUiThread { if (!isDestroyed && demoLeft == 0) applySky() } }
        applySky()
    }

    private fun applySky() {
        if (demoLeft > 0) return
        val city = weather.city; val w = weather.now
        sky.show(liveSky(weather))
        chip.show(w, city?.name)
        heroGreet.text = Din.at(System.currentTimeMillis(), city).text ?: Ayarlar.oku(this).karsilama(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
    }

    private var frameChanged: (Boolean) -> Unit = {}

    /** Ayar değişince yeniden başlatmadan uygular; havai fişek, mahya ve sayaç çizilirken okunur. */
    private val settingsChanged: (Ayarlar) -> Unit = { ayar ->
        runOnUiThread {
            if (!isDestroyed) {
                frameChanged(ayar.cerceve)
                resmiGuncelle()
                applySky()
                reloadFeed()
            }
        }
    }

    private fun weatherClicked() {
        val w = weather.now; val city = weather.city
        if (w == null || city == null) askCity(this, weather, ::refreshSky)
        else showForecast(this, w, city.name, { askCity(this, weather, ::refreshSky) }, { demo(0) }, { openStage(0) })
    }

    private var stage: Stage? = null

    /** Ekran koruyucuyu beklemeden gösterir; herhangi bir tuş kapatır. */
    private fun openStage(first: Int) {
        closeStage(); sky.run(false)
        stage = Stage(this).also { addContentView(it, android.view.ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)); it.start(first) }
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun closeStage(): Boolean {
        val open = stage ?: return false
        stage = null; open.stop(); (open.parent as? android.view.ViewGroup)?.removeView(open)
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); sky.run(true)
        return true
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (stage == null) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_UP) closeStage()
        return true
    }

    /** Gökyüzünün bütün hâllerini sırayla gösterir. */
    private fun demo(step: Int) {
        val scenes = listOf(
            Triple("Gün doğumu", doubleArrayOf(3.0, -62.0), intArrayOf(1, 25)), Triple("Güneşli", doubleArrayOf(48.0, 28.0), intArrayOf(0, 8)),
            Triple("Parçalı bulutlu", doubleArrayOf(36.0, 48.0), intArrayOf(2, 55)), Triple("Yağmurlu", doubleArrayOf(28.0, -20.0), intArrayOf(63, 95)),
            Triple("Fırtına", doubleArrayOf(-3.0, 70.0), intArrayOf(95, 100)), Triple("Karlı", doubleArrayOf(22.0, 20.0), intArrayOf(73, 90)),
            Triple("Sisli", doubleArrayOf(12.0, -45.0), intArrayOf(45, 80)), Triple("Gün batımı", doubleArrayOf(1.0, 60.0), intArrayOf(2, 40)),
            Triple("Dolunay", doubleArrayOf(-35.0, 90.0), intArrayOf(0, 5)), Triple("Karlı gece", doubleArrayOf(-30.0, 90.0), intArrayOf(71, 70)),
            Triple("İlkbahar", doubleArrayOf(34.0, 30.0), intArrayOf(1, 22)), Triple("Yaz akşamı", doubleArrayOf(-20.0, 90.0), intArrayOf(0, 5)),
            Triple("Sonbahar", doubleArrayOf(16.0, 52.0), intArrayOf(2, 35)), Triple("Kış", doubleArrayOf(24.0, 24.0), intArrayOf(75, 80)),
            Triple("Kutlama gecesi", doubleArrayOf(-40.0, 90.0), intArrayOf(0, 5)), Triple("Ramazan", doubleArrayOf(-5.0, 75.0), intArrayOf(1, 15)), Triple("Sahur", doubleArrayOf(-26.0, 90.0), intArrayOf(0, 5)), Triple("Kandil gecesi", doubleArrayOf(-30.0, 90.0), intArrayOf(0, 5)))
        ui.removeCallbacksAndMessages("demo")
        if (step >= scenes.size) { demoLeft = 0; sayac.fake = null; shown?.let { shown = null; showHero(it) }; applySky(); return }
        demoLeft = scenes.size - step
        val (name, sun, air) = scenes[step]; val now = System.currentTimeMillis()
        sky.show(SkyState(Body(sun[0], sun[1]), Body(if (sun[0] < -10) 42.0 else -20.0, 25.0), 0.47, air[0], air[1], 14f, name == "Kutlama gecesi",
            when (name) { "İlkbahar" -> SPRING; "Yaz akşamı", "Güneşli" -> SUMMER; "Sonbahar" -> AUTUMN; "Kış", "Karlı", "Karlı gece" -> WINTER; else -> seasonNow() }, mahya = when (name) { "Ramazan" -> "HOŞ GELDİN RAMAZAN"; "Sahur" -> "ORUÇ TUT SIHHAT BUL"; "Kandil gecesi" -> "HAYIRLI KANDİLLER"; else -> null },
            iftar = if (name == "Ramazan") now + 8000 else 0))
        sayac.covered = false
        sayac.fake = when (name) {
            "Ramazan" -> Din.Sayim("İFTARA", "İftar 18:34  ·  1. gün", now - 12 * 3600_000L, now + 8000, next = Din.Sayim("HAYIRLI İFTARLAR", "İftar 18:34  ·  1. gün", 0, 1, true))
            "Sahur" -> Din.Sayim("SAHURUN BİTMESİNE", "İmsak 06:29  ·  2. gün", now - 11 * 3600_000L, now + 42 * 60_000L + 17_000); else -> null }
        heroGreet.text = "Gökyüzü gösterisi"; heroTitle.text = name; heroInfo.text = "${step + 1} / ${scenes.size}"
        ui.postAtTime({ demo(step + 1) }, "demo", android.os.SystemClock.uptimeMillis() + if (name == "Ramazan") 20_000 else 7000)
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) = reloadFeed()

    override fun onDestroy() {
        Ayarlar.birak(settingsChanged)
        panel?.close()
        closeMenu()
        images.close()
        weather.close()
        ui.removeCallbacksAndMessages(null)
        unregisterReceiver(packages)
        getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(networkCallback)
        worker.shutdown()
        super.onDestroy()
    }

    /** HOME tuşu: başa dön. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (demoLeft > 0) demo(99)
        closeStage()
        searchBox.bosalt()
        intent.getIntExtra("koruyucu", -1).takeIf { it in 0..4 }?.let { ui.postDelayed({ openStage(it) }, 300); return }
        intent.getIntExtra("gosteri", -1).takeIf { it >= 0 }?.let { demo(it); return }
        focusFirst()
    }

    @Deprecated("Ana ekranda geri tuşu bir yere gitmez")
    override fun onBackPressed() {
        if (sonuclar.hasFocus()) searchBox.odaklan() else if (!searchBox.geri()) focusFirst()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val card = currentFocus as? AppCard
        if (keyCode == KeyEvent.KEYCODE_MENU && card != null) {
            showMenu(card)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun buildScreen(): View {
        val root = FrameLayout(this)
        sky = Sky(this)
        val screen = resources.displayMetrics
        root.addView(sky, MATCH_PARENT, MATCH_PARENT)
        // Aile resimleri sol üste yerleşir: APK dışında durur, güncellemede kaybolmaz.
        val width = root.dp(258)
        cerceve = CerceveGorunumu(this, width).apply {
            roundClip(18); elevation = dp(10).toFloat(); visibility = View.GONE
            foreground = GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setStroke(dp(2), 0x66FFFFFF) }
            root.addView(this, FrameLayout.LayoutParams(width, width * 9 / 16).apply { leftMargin = root.dp(EDGE); topMargin = root.dp(92) })
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL // kayan sıralar üst alana taşmasın diye kırpılır
        }
        root.addView(column, MATCH_PARENT, MATCH_PARENT)
        sayac = SayacView(this) { weather.city }
        root.addView(sayac, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.END).apply { topMargin = root.dp(78); rightMargin = root.dp(EDGE) })

        column.addView(buildTopBar(), LinearLayout.LayoutParams(MATCH_PARENT, root.dp(76)))
        val hero = buildHero()
        column.addView(hero, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        val left = hero.paddingLeft; val top = hero.paddingTop; val right = hero.paddingRight; val bottom = hero.paddingBottom
        val titleSize = heroTitle.textSize
        frameChanged = { ayarAcik ->
            val on = ayarAcik && resimVar
            cerceve.visibility = if (on) View.VISIBLE else View.GONE
            sky.left = if (on) 0.38f else 0.05f
            // Sol üçte bir resme ait: başlık resim ile önizleme kutusu arasına gelir.
            if (on) {
                hero.setPadding(root.dp(EDGE + 258 + 28), 0, root.dp(EDGE), 0)
                heroTitle.textSize = 26f
            } else {
                hero.setPadding(left, top, right, bottom)
                heroTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, titleSize)
            }
        }
        shelves = Shelves(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        favoritesRow = addRow(list, "Favoriler")
        watchRow = addRow(list, "İzlemeye devam et")
        suggestRow = addRow(list, "Öneriler")
        allRow = addRow(list, "Tüm uygulamalar")
        list.addView(View(this), MATCH_PARENT, root.dp(150)) // son sıra da üste gelebilsin
        shelves.addView(list, MATCH_PARENT, WRAP_CONTENT)
        column.addView(shelves, LinearLayout.LayoutParams(MATCH_PARENT, root.dp(262)))
        return root
    }

    /** Sırası gelen resmi çerçeveye koyar; değişmediyse dokunmaz. Yerel derlemede liste boşsa assets resmi kullanılır. */
    private fun resmiGuncelle() {
        if (isDestroyed) return
        worker.execute {
            // adb ile bırakılan resim de listeye girer; bazı TV'lerde ortak depolama bağlı değildir.
            runCatching { resimler.aktar(File(filesDir, "wallpaper.webp"), File("/data/local/tmp/mygtv-resim.webp")) }
            val sirada = Resimler.sirada(resimler.secim(MonthDay.now()), System.currentTimeMillis(), Ayarlar.oku(this).resimDk)
            val dosya = sirada?.let { runCatching { resimler.dosya(it.id) }.getOrNull() }
            val anahtar = dosya?.let { "${it.name}:${it.lastModified()}" } ?: ""
            if (anahtar == gosterilen) return@execute
            gosterilen = anahtar
            val resim = runCatching {
                resimCoz(if (dosya != null) dosya.readBytes() else assets.open("wallpaper.webp").use { it.readBytes() }, 960, 540)
            }.getOrNull()
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                cerceve.goster(resim)
                resim?.let { sky.tint(accentOf(it)) }
                resimVar = resim != null
                frameChanged(Ayarlar.oku(this).cerceve)
            }
        }
    }

    private fun buildTopBar(): View {
        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(EDGE), dp(14), dp(EDGE), 0)
        }
        bar.addView(text("MYG", 22f, Color.WHITE, bold = true).apply { letterSpacing = 0.12f })
        bar.addView(text(" TV", 22f, 0xFF56B1FF.toInt()).apply { letterSpacing = 0.12f })
        network = text("", 12f, MUTED).apply { setPadding(dp(18), 0, 0, 0) }
        bar.addView(network)
        chip = WeatherChip(this, ::weatherClicked)
        chip.id = View.generateViewId()
        chip.nextFocusLeftId = chip.id // en soldaki düğmeden "sol" aşağıdaki kartlara atlamasın
        bar.addView(chip, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = bar.dp(16) })
        // Kalan boşluğun tamamı kutunun yeri: dar ekranda kutu daralır, öbürleri kırpılmaz.
        searchBox = AramaKutusu(this, ::ara, { if (!sonuclar.odaklan()) focusFirst() }, ::sonuclariGoster)
        val searchSlot = FrameLayout(this)
        searchSlot.addView(searchBox, FrameLayout.LayoutParams(WRAP_CONTENT, bar.dp(36), Gravity.END))
        bar.addView(searchSlot, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = bar.dp(12); marginEnd = bar.dp(8) })

        fun dugme(simge: Simge, label: String, action: (View) -> Unit): SimgeDugme {
            lateinit var button: SimgeDugme
            button = SimgeDugme(this, simge, label) { action(button) }
            button.id = View.generateViewId()
            bar.addView(button, LinearLayout.LayoutParams(bar.dp(36), bar.dp(36)).apply { marginEnd = bar.dp(8) })
            return button
        }

        sourceButton = dugme(Simge.KAYNAK, "Kaynaklar") { openMenu(it, sourceRows()) }
        sourceButton.visibility = if (hdmiInputs().isEmpty()) View.GONE else View.VISIBLE
        dugme(Simge.AYARLAR, "Ayarlar") {
            openMenu(it, listOf(
                MenuSatiri("Tüm ayarlar") { open(Intent(Settings.ACTION_SETTINGS)) },
                MenuSatiri("Ağ ve Wi-Fi") { open(Intent(Settings.ACTION_WIFI_SETTINGS)) },
                MenuSatiri("Telefondan yönet") { telefondanYonet() },
                MenuSatiri("Güncelleme denetle · 1.0.${Guncelleyici.kurulu(this)}") { Guncelleyici.denetle(this, true) },
            ))
        }

        val clock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
            setPadding(dp(14), 0, 0, 0)
        }
        clock.addView(clock("HH:mm", 28f, Color.WHITE))
        clock.addView(clock("d MMMM EEEE", 12f, MUTED))
        bar.addView(clock)
        return bar
    }

    private var panel: PanelSunucu? = null

    /** Paneli sunan sunucuyu açar ve QR'ını gösterir; pencere kapanınca sunucu durur. */
    private fun telefondanYonet() {
        panel?.close()
        val pencere = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Telefondan yönet").setPositiveButton("Kapat", null).create()
        val adres = PanelSunucu.yerelAdres()
        val kodYazisi = TextView(this)
        fun koduYaz(kod: String) { kodYazisi.text = "Kod: ${kod.chunked(3).joinToString(" ")}" }
        val sunucu = adres?.let {
            runCatching {
                PanelSunucu(
                    it, yollar(), { runOnUiThread { pencere.dismiss() } },
                    kodDegisti = { yeni -> runOnUiThread { koduYaz(yeni) } },
                )
            }.getOrNull()
        }
        if (sunucu == null) {
            pencere.setMessage(
                if (adres == null) "Yerel ağ bağlantısı yok. TV'yi Wi-Fi ya da Ethernet ile ağa bağlayıp yeniden deneyin."
                else "Sunucu başlatılamadı. Biraz sonra yeniden deneyin.",
            )
        } else {
            panel = sunucu
            val kutu = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(16), dp(12), dp(16), 0)
                addView(ImageView(context).apply { setImageBitmap(qr(sunucu.url, dp(200))) }, LinearLayout.LayoutParams(dp(200), dp(200)))
                addView(TextView(context).apply {
                    text = sunucu.gorunenAdres.removePrefix("http://")
                    textSize = 32f
                    gravity = Gravity.CENTER
                    setPadding(0, dp(8), 0, 0)
                })
                koduYaz(sunucu.kod)
                addView(kodYazisi.apply {
                    textSize = 32f
                    gravity = Gravity.CENTER
                })
                addView(TextView(context).apply {
                    text = "Aynı ağdaki telefon ya da bilgisayarın tarayıcısına yaz"
                    textSize = 24f
                    gravity = Gravity.CENTER
                })
            }
            pencere.setView(kutu)
            pencere.setOnDismissListener { sunucu.close() }
        }
        pencere.show()
    }

    /** Sunucu iş parçacığından çağrılır; kayıt ve ekran güncellemesi ana iş parçacığında yapılır. */
    private fun yollar() = panelYollari(
        dosya = { ad -> assets.open("panel/$ad").use { it.readBytes() } },
        gunlerOku = { Gunler.birlesik(Din.hazir, Gunler.oku(filesDir)) },
        gunlerYaz = { liste ->
            anaIsParcaciginda {
                Gunler.kaydet(filesDir, liste).also { oldu -> if (oldu) { Din.yukle(Gunler.oku(filesDir)); applySky() } }
            }
        },
        ayarOku = { Ayarlar.oku(this) },
        // render: kapatılan ya da açılan sıralar içerik değişmese de hemen güncellenir.
        ayarYaz = { ayar -> anaIsParcaciginda { Ayarlar.kaydet(this, ayar); render() } },
        uygulamalar = UygulamaKaynagi(
            oku = {
                anaIsParcaciginda {
                    UygulamaDurumu(apps.map { Uygulama(it.pkg, it.label) }, store.favorites, store.hidden, store.locked)
                }
            },
            yaz = { favoriler, gizli -> anaIsParcaciginda { store.favorites = favoriler; store.hidden = gizli; render() } },
            ikon = { paket ->
                anaIsParcaciginda { apps.firstOrNull { it.pkg == paket }?.art }?.let { resim ->
                    java.io.ByteArrayOutputStream().also { resim.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
                }
            },
        ),
        resimler = ResimKaynagi(resimler, ::kucukResim) { runOnUiThread { resmiGuncelle() } },
        sehir = SehirKaynagi(
            simdiki = { anaIsParcaciginda { weather.city } },
            ara = weather::ara,
            sec = { secilen -> anaIsParcaciginda { weather.city = secilen; refreshSky() } },
        ),
    )

    private fun <T> anaIsParcaciginda(islem: () -> T): T {
        val gorev = FutureTask(Callable { islem() })
        runOnUiThread(gorev)
        return gorev.get(5, TimeUnit.SECONDS)
    }

    /** Klavyede Ara: adı tam tutan uygulama, yoksa YouTube, o da yoksa sistem araması. Aranan metin saklanmaz. */
    private fun ara(metin: String) {
        sonuclar.kapat()
        if (metin.isEmpty()) return open(sistemAramasi(metin))
        val app = tamEslesen(aranabilir(), metin) { it.label }
        if (app != null) return guard(app.pkg) { open(app.intent) }
        val youtube = youtubeAramasi(metin)
        if (acilabilir(youtube)) guard(YOUTUBE_PAKETI) { open(youtube) } else open(sistemAramasi(metin))
    }

    /** Boş metin sistem aramasını olduğu gibi açar. */
    private fun sistemAramasi(metin: String) = Intent("android.search.action.GLOBAL_SEARCH").apply {
        if (metin.isNotEmpty()) putExtra(SearchManager.QUERY, metin)
    }

    private fun youtubeAramasi(metin: String) =
        Intent(Intent.ACTION_VIEW, Uri.parse(youtubeAdresi(metin))).setPackage(YOUTUBE_PAKETI)

    private fun orbitAramasi(metin: String) =
        Intent(Intent.ACTION_VIEW, Uri.parse(googleAdresi(metin))).setPackage(ORBIT_PAKETI)

    private fun acilabilir(intent: Intent) = intent.resolveActivity(packageManager) != null

    private fun aranabilir(): List<App> {
        val hidden = store.hidden
        return apps.filter { it.pkg !in hidden && acilabilir(it.intent) }
    }

    private fun sonuclariGoster(metin: String) {
        if (metin.isEmpty()) return sonuclar.kapat()
        val satirlar = eslesenler(aranabilir(), metin, { it.label })
            .map { app -> MenuSatiri(app.label) { guard(app.pkg) { open(app.intent) } } }
            .toMutableList()
        fun ekle(ad: String, intent: Intent, kilit: String?) {
            if (!acilabilir(intent)) return
            satirlar += MenuSatiri(ad) { if (kilit == null) open(intent) else guard(kilit) { open(intent) } }
        }
        ekle("YouTube'da ara", youtubeAramasi(metin), YOUTUBE_PAKETI)
        ekle("Orbit'te ara", orbitAramasi(metin), ORBIT_PAKETI)
        ekle("Tüm TV'de ara", sistemAramasi(metin), null)
        sonuclar.goster(satirlar)
    }

    /** Liste, odak kutudan ve kendisinden çıkınca kapanır; kutuya dönünce yeniden açılır. */
    private fun aramaOdagi(eski: View?, yeni: View?) {
        if (yeni == null || icinde(yeni, sonuclar)) return
        if (!icinde(yeni, searchBox)) sonuclar.kapat()
        else if (!icinde(eski, searchBox) && !icinde(eski, sonuclar)) sonuclariGoster(searchBox.metin)
    }

    private fun icinde(view: View?, grup: View): Boolean =
        generateSequence(view) { it.parent as? View }.any { it === grup }

    private fun buildHero(): View {
        val hero = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(EDGE), 0, dp(EDGE), 0)
        }
        val words = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, dp(32), 0)
        }
        heroTitle = text("", 34f, Color.WHITE, bold = true).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        heroInfo = text("", 14f, Color.WHITE).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        heroGreet = text("", 14f, 0xFFFFD79A.toInt(), bold = true).apply { setPadding(0, 0, 0, dp(4)); maxLines = 1 }
        for (v in listOf(heroGreet, heroTitle, heroInfo)) v.setShadowLayer(12f, 0f, 2f, 0xE6000000.toInt())
        words.translationY = -hero.dp(36).toFloat() // yazı çatıların üstünde, gökyüzünde durur
        words.addView(heroGreet)
        words.addView(heroTitle)
        words.addView(heroInfo)
        hero.addView(words, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        heroArt = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            roundClip(16)
        }
        hero.addView(heroArt, LinearLayout.LayoutParams(hero.dp(300), hero.dp(169)))
        return hero
    }

    private fun addRow(parent: LinearLayout, title: String): LinearLayout {
        val section = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
        }
        section.addView(text(title, 15f, Color.WHITE, bold = true).apply {
            setShadowLayer(10f, 0f, 1f, 0xFF000000.toInt())
            setPadding(dp(EDGE), dp(4), 0, 0)
        })
        val row = Row(this)
        val cards = LinearLayout(this).apply {
            clipChildren = false
            clipToPadding = false
        }
        row.setPadding(row.dp(EDGE), row.dp(10), row.dp(EDGE), row.dp(10))
        row.addView(cards, WRAP_CONTENT, WRAP_CONTENT)
        section.addView(row, MATCH_PARENT, WRAP_CONTENT)
        parent.addView(section, MATCH_PARENT, WRAP_CONTENT)
        return cards
    }

    private fun sectionOf(cards: LinearLayout) = cards.parent.parent as View

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        setShadowLayer(6f, 0f, 2f, 0x99000000.toInt())
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun clock(pattern: String, size: Float, color: Int) = TextClock(this).apply {
        format24Hour = pattern
        format12Hour = pattern
        textSize = size
        setTextColor(color)
        setShadowLayer(6f, 0f, 2f, 0x99000000.toInt())
    }

    private fun hdmiInputs(): List<TvInputInfo> =
        getSystemService(TvInputManager::class.java)?.tvInputList
            ?.filter { it.type == TvInputInfo.TYPE_HDMI && it.parentId == null }
            ?.sortedBy { it.id }
            .orEmpty()

    /** Adlar ve bağlantı durumu menü her açıldığında yeniden okunur. */
    private fun sourceRows(): List<MenuSatiri> {
        val manager = getSystemService(TvInputManager::class.java)
        val sources = hdmiInputs().map { input ->
            val state = runCatching { manager?.getInputState(input.id) }.getOrNull()
            val name = kaynakAdi(input.loadCustomLabel(this), input.loadLabel(this))
            Kaynak(input.id, name, state == TvInputManager.INPUT_STATE_CONNECTED)
        }
        return kaynakSirasi(sources).map { source ->
            MenuSatiri(source.ad, source.bagli, source.id in store.locked, { lockMenu(source.ad, source.id) }) {
                guard(source.id) {
                    open(Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(source.id)))
                }
            }
        }
    }

    private fun openMenu(anchor: View, rows: List<MenuSatiri>) {
        closeMenu()
        if (rows.isNotEmpty()) menu = AcilirMenu(anchor, rows).also { it.ac() }
    }

    private fun closeMenu() {
        menu?.kapat()
        menu = null
    }

    private fun reload() {
        worker.execute {
            val loaded = loadApps(applicationContext, cache)
            runOnUiThread { if (!isDestroyed) { apps = loaded; render() } }
        }
    }

    private fun reloadFeed() {
        if (worker.isShutdown) return
        worker.execute {
            val loaded = loadFeed(applicationContext)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                val changed = loaded.watchNext != feed.watchNext || loaded.suggestions != feed.suggestions
                feed = loaded
                if (changed && apps.isNotEmpty()) renderFeed()
            }
        }
    }

    private fun render(focusPkg: String? = null, inFavorites: Boolean = true) {
        val focused = currentFocus as? Card
        val wanted = focusPkg ?: focused?.key
        val wantedRow = when {
            focusPkg != null -> if (inFavorites) favoritesRow else allRow
            else -> focused?.parent as? LinearLayout
        }
        val hidden = store.hidden
        val visible = apps.filter { it.pkg !in hidden }
        val byPkg = visible.associateBy { it.pkg }

        fill(favoritesRow, store.favorites.mapNotNull { byPkg[it] })
        fill(allRow, visible)
        renderFeed()

        if (wanted == null) {
            if ((currentFocus !is Pill && currentFocus !is SimgeDugme && currentFocus !is EditText && !sonuclar.hasFocus()) || shown == null) focusFirst()
        } else {
            (wantedRow?.let { find(it, wanted) } ?: find(allRow, wanted))?.requestFocus() ?: focusFirst()
        }
    }

    /** Gizlenen veya kaldırılmış uygulamaların içerikleri gösterilmez. */
    private fun renderFeed() {
        val focused = currentFocus as? ProgramCard
        val row = focused?.parent as? LinearLayout
        val visible = apps.map { it.pkg }.toSet() - store.hidden
        val ayar = Ayarlar.oku(this)
        fillPrograms(watchRow, if (ayar.devam) feed.watchNext.filter { it.pkg in visible } else emptyList())
        fillPrograms(suggestRow, if (ayar.oneriler) feed.suggestions.filter { it.pkg in visible } else emptyList())
        if (focused != null && row != null) find(row, focused.key)?.requestFocus() ?: focusFirst()
    }

    private fun fill(row: LinearLayout, items: List<App>) {
        row.removeAllViews()
        sectionOf(row).visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
        for (app in items) {
            val card = AppCard(this, app, ::onCardFocus)
            card.setOnClickListener { guard(app.pkg) { open(app.intent) } }
            card.setOnLongClickListener { showMenu(card); true }
            add(row, card)
        }
    }

    private fun fillPrograms(row: LinearLayout, items: List<Program>) {
        row.removeAllViews()
        sectionOf(row).visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
        for (program in items) {
            val card = ProgramCard(this, program, ::onCardFocus)
            card.setOnClickListener {
                guard(program.pkg) {
                    val intent = programIntent(program)
                    if (intent != null) open(intent)
                    else apps.firstOrNull { it.pkg == program.pkg }?.let { open(it.intent) }
                }
            }
            add(row, card)
            images.load(program.image, card) { bitmap ->
                card.art = bitmap
                if (card === shown) { shown = null; showHero(card) }
            }
        }
    }

    private fun add(row: LinearLayout, card: Card) {
        row.addView(card, LinearLayout.LayoutParams(row.dp(144), row.dp(81)).apply { marginEnd = row.dp(16) })
    }

    private fun find(row: LinearLayout, key: String): Card? =
        (0 until row.childCount).map { row.getChildAt(it) as Card }.firstOrNull { it.key == key }

    private fun focusFirst() {
        val row = if (favoritesRow.childCount > 0) favoritesRow else allRow
        (row.parent as Row).scrollTo(0, 0)
        shelves.scrollTo(0, 0)
        row.getChildAt(0)?.requestFocus()
    }

    /** Odaktaki sıra üste gelir; hızlı gezinirken büyük görsel her adımda değişmez. */
    private fun onCardFocus(card: Card) {
        shelves.smoothScrollTo(0, sectionOf(card.parent as LinearLayout).top)
        pending = card
        heroArt.removeCallbacks(updateHero)
        heroArt.postDelayed(updateHero, if (shown == null) 0 else 110)
    }

    private fun showHero(card: Card) {
        if (shown === card) return
        if (demoLeft > 0) demo(99)
        shown = card
        when (card) {
            is AppCard -> {
                heroTitle.text = card.app.label
                val lock = if (card.app.pkg in store.locked) "Kilitli  ·  " else ""
                heroInfo.text = lock + "OK: aç  ·  basılı tut: menü"
                sky.tint(card.app.accent)
            }
            is ProgramCard -> {
                val source = apps.firstOrNull { it.pkg == card.program.pkg }
                heroTitle.text = card.program.title
                heroInfo.text = listOf(source?.label.orEmpty(), card.program.description)
                    .filter { it.isNotEmpty() }.joinToString("  ·  ")
                card.art?.let { sky.tint(accentOf(it)) }
            }
        }
        // Uygulamada manzara açık kalır; büyük görsel yalnız film ve video kartlarında çıkar
        heroArt.animate().cancel(); sayac.covered = card !is AppCard
        if (card is AppCard) { heroArt.animate().alpha(0f).translationX(heroArt.dp(24).toFloat()).setDuration(220).start(); return }
        heroArt.setImageBitmap(card.art)
        heroArt.alpha = 0f
        heroArt.translationX = heroArt.dp(24).toFloat()
        heroArt.animate().alpha(1f).translationX(0f).setDuration(220).start()
    }

    private fun showMenu(card: AppCard) {
        val app = card.app
        val inFavorites = card.parent === favoritesRow
        val favorites = store.favorites.toMutableList()
        val actions = mutableListOf<Pair<String, () -> Unit>>()

        if (app.pkg in favorites) {
            actions += "Favorilerden çıkar" to { store.favorites = favorites - app.pkg }
            if (inFavorites) {
                actions += "Sola taşı" to { move(app.pkg, -1) }
                actions += "Sağa taşı" to { move(app.pkg, 1) }
            }
        } else {
            actions += "Favorilere ekle" to { store.favorites = favorites + app.pkg }
        }
        val locked = app.pkg in store.locked
        actions += (if (locked) "Kilidi kaldır" else "PIN ile kilitle") to { toggleLock(app.pkg) }
        actions += "Gizle" to { store.hidden = store.hidden + app.pkg }
        if (store.hidden.isNotEmpty()) actions += "Gizlenenleri geri getir" to { store.hidden = emptySet() }
        actions += "Uygulama bilgisi" to {
            guard(app.pkg) {
                open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.pkg, null)))
            }
        }

        actions += "Yedekle" to { showBackup(this, store, weather) }
        actions += "Geri yükle" to { askRestore(this, store, weather) { render(); refreshSky() } }

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(app.label)
            .setItems(actions.map { it.first }.toTypedArray()) { _, which ->
                actions[which].second()
                render(app.pkg, inFavorites)
            }
            .show()
    }

    /** Kilitliyse önce PIN sorar. */
    private fun guard(key: String, action: () -> Unit) {
        if (key !in store.locked) return action()
        askPin(this, "PIN girin") { if (it == store.pin) action() else toast("PIN yanlış") }
    }

    private fun toggleLock(key: String) {
        if (key in store.locked) {
            guard(key) { store.locked = store.locked - key; refreshHero(); toast("Kilit kaldırıldı") }
        } else if (store.pin == null) {
            askPin(this, "Yeni PIN belirleyin") { first ->
                askPin(this, "PIN'i tekrar girin") { second ->
                    if (first != second) toast("PIN'ler uyuşmadı")
                    else { store.pin = first; store.locked = store.locked + key; refreshHero(); toast("Kilitlendi") }
                }
            }
        } else {
            store.locked = store.locked + key
            refreshHero()
            toast("Kilitlendi")
        }
    }

    private fun refreshHero() {
        val card = shown ?: return
        shown = null
        showHero(card)
    }

    private fun lockMenu(label: String, key: String) {
        val item = if (key in store.locked) "Kilidi kaldır" else "PIN ile kilitle"
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(label)
            .setItems(arrayOf(item)) { _, _ -> toggleLock(key) }
            .show()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    /** Yalnızca ekranda görünen favoriler arasında yer değiştirir. */
    private fun move(pkg: String, step: Int) {
        val favorites = store.favorites.toMutableList()
        val visible = (0 until favoritesRow.childCount).map { (favoritesRow.getChildAt(it) as AppCard).app.pkg }
        val other = visible.getOrNull(visible.indexOf(pkg) + step) ?: return
        val a = favorites.indexOf(pkg)
        val b = favorites.indexOf(other)
        favorites[a] = other
        favorites[b] = pkg
        store.favorites = favorites
    }

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            toast("Açılamadı")
        }
    }
}
