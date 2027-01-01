package com.mygtech.mygtv

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.text.TextUtils
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Color
import android.graphics.Typeface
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
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors

private const val EDGE = 48
private const val READ_LISTINGS = "android.permission.READ_TV_LISTINGS"
private const val MUTED = 0xFF9DAABD.toInt()

class MainActivity : Activity() {
    private val store by lazy { Store(this) }
    private val worker = Executors.newSingleThreadExecutor()
    private val cache = HashMap<String, App>() // yalnızca worker iş parçacığında
    private var apps = emptyList<App>()
    private var feed = Feed(emptyList(), emptyList())
    private var shown: Card? = null
    private var pending: Card? = null
    private val images by lazy { Images(applicationContext) }

    private lateinit var backdrop: Backdrop
    private lateinit var heroTitle: TextView
    private lateinit var heroArt: ImageView
    private lateinit var network: TextView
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
        HttpResponseCache.install(File(cacheDir, "http"), 20L * 1024 * 1024)
        window.setBackgroundDrawable(null) // Backdrop tüm ekranı boyuyor; çift çizim olmasın.
        setContentView(buildScreen())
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
        reload()
    }

    /** Bir uygulamadan dönünce "devam et" sırası güncellensin. */
    override fun onResume() {
        super.onResume()
        reloadFeed()
        Guncelleyici.denetle(this)
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) = reloadFeed()

    override fun onDestroy() {
        images.close()
        unregisterReceiver(packages)
        getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(networkCallback)
        worker.shutdown()
        super.onDestroy()
    }

    /** HOME tuşu: başa dön. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        focusFirst()
    }

    @Deprecated("Ana ekranda geri tuşu bir yere gitmez")
    override fun onBackPressed() = focusFirst()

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
        backdrop = Backdrop(this)
        // Yumuşak ışık lekeleri çeyrek çözünürlükte çizilip GPU'da büyütülür.
        val screen = resources.displayMetrics
        backdrop.pivotX = 0f
        backdrop.pivotY = 0f
        backdrop.scaleX = 4f
        backdrop.scaleY = 4f
        backdrop.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        root.addView(backdrop, screen.widthPixels / 4, screen.heightPixels / 4)
        // Kişisel resim sol üste yerleşir: APK dışında durur, güncellemede kaybolmaz. Yerel derlemede assets da olur.
        val picture = BitmapFactory.decodeFile(personalPicture().path)
            ?: runCatching { assets.open("wallpaper.webp").use(BitmapFactory::decodeStream) }.getOrNull()
        if (picture != null) {
            val width = screen.widthPixels / 3
            val height = width * picture.height / picture.width
            root.addView(ImageView(this).apply { setImageBitmap(feather(picture, width, height)) },
                FrameLayout.LayoutParams(width, height).apply { topMargin = root.dp(78) })
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL // kayan sıralar üst alana taşmasın diye kırpılır
        }
        root.addView(column, MATCH_PARENT, MATCH_PARENT)

        column.addView(buildTopBar(), LinearLayout.LayoutParams(MATCH_PARENT, root.dp(76)))
        val hero = buildHero()
        column.addView(hero, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        if (picture != null) {
            // Sol üçte bir resme ait: başlık resim ile önizleme kutusu arasına gelir.
            hero.setPadding(screen.widthPixels / 3 + root.dp(16), 0, root.dp(EDGE), 0)
            heroTitle.textSize = 26f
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

    /** adb ile bırakılan resmi bir kez uygulamanın kendi alanına alır; bazı TV'lerde ortak depolama bağlı değildir. */
    private fun personalPicture(): File {
        val kept = File(filesDir, "wallpaper.webp")
        val dropped = File("/data/local/tmp/mygtv-resim.webp")
        runCatching { if (dropped.canRead() && dropped.lastModified() > kept.lastModified()) dropped.copyTo(kept, overwrite = true) }
        return kept
    }

    /** Resmi küçültür ve dört kenarını saydama doğru eritir. */
    private fun feather(source: Bitmap, width: Int, height: Int): Bitmap {
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawBitmap(source, null, Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
        val paint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
        fun fade(x1: Float, y1: Float, share: Float) {
            paint.shader = LinearGradient(0f, 0f, x1, y1, intArrayOf(0, Color.BLACK, Color.BLACK, 0),
                floatArrayOf(0f, share, 1f - share, 1f), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
        fade(width.toFloat(), 0f, 0.16f)
        fade(0f, height.toFloat(), 0.20f)
        return result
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
        bar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))

        var first = true
        fun pill(label: String, action: () -> Unit): Pill {
            val button = Pill(this, label, action)
            button.id = View.generateViewId()
            // İlk düğmeden "sol" aşağıdaki kartlara atlamasın.
            if (first) button.nextFocusLeftId = button.id
            first = false
            bar.addView(button, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = bar.dp(8) })
            return button
        }

        for (input in hdmiInputs()) {
            val label = input.loadLabel(this).toString()
            val button = pill(label) {
                guard(input.id) {
                    open(Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(input.id)))
                }
            }
            button.setOnLongClickListener { lockMenu(label, input.id); true }
        }
        pill("Ara") { open(Intent("android.search.action.GLOBAL_SEARCH")) }
        pill("Ağ") { open(Intent(Settings.ACTION_WIFI_SETTINGS)) }
        pill("Ayarlar") { open(Intent(Settings.ACTION_SETTINGS)) }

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
        heroInfo = text("", 14f, MUTED).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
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
        section.addView(text(title, 15f, 0xFFD5DEEA.toInt(), bold = true).apply {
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
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun clock(pattern: String, size: Float, color: Int) = TextClock(this).apply {
        format24Hour = pattern
        format12Hour = pattern
        textSize = size
        setTextColor(color)
    }

    private fun hdmiInputs(): List<TvInputInfo> =
        getSystemService(TvInputManager::class.java)?.tvInputList
            ?.filter { it.type == TvInputInfo.TYPE_HDMI && it.parentId == null }
            ?.sortedBy { it.id }
            .orEmpty()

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
            if (currentFocus !is Pill || shown == null) focusFirst()
        } else {
            (wantedRow?.let { find(it, wanted) } ?: find(allRow, wanted))?.requestFocus() ?: focusFirst()
        }
    }

    /** Gizlenen veya kaldırılmış uygulamaların içerikleri gösterilmez. */
    private fun renderFeed() {
        val focused = currentFocus as? ProgramCard
        val row = focused?.parent as? LinearLayout
        val visible = apps.map { it.pkg }.toSet() - store.hidden
        fillPrograms(watchRow, feed.watchNext.filter { it.pkg in visible })
        fillPrograms(suggestRow, feed.suggestions.filter { it.pkg in visible })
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
        shown = card
        when (card) {
            is AppCard -> {
                heroTitle.text = card.app.label
                val lock = if (card.app.pkg in store.locked) "Kilitli  ·  " else ""
                heroInfo.text = lock + "OK: aç  ·  basılı tut: menü"
                backdrop.tint(card.app.accent)
            }
            is ProgramCard -> {
                val source = apps.firstOrNull { it.pkg == card.program.pkg }
                heroTitle.text = card.program.title
                heroInfo.text = listOf(source?.label.orEmpty(), card.program.description)
                    .filter { it.isNotEmpty() }.joinToString("  ·  ")
                card.art?.let { backdrop.tint(accentOf(it)) }
            }
        }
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
