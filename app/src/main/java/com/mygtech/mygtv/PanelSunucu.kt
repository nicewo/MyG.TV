package com.mygtech.mygtv

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

private const val JSON_TURU = "application/json; charset=utf-8"

class Yanit(val kod: Int, val govde: ByteArray, val tur: String = JSON_TURU) {
    companion object {
        fun json(metin: String, kod: Int = 200) = Yanit(kod, metin.toByteArray())
        fun hata(kod: Int, mesaj: String) = json(JSONObject().put("hata", mesaj).toString(), kod)
    }
}

/**
 * Bir istek işleyicisi. [sinir] gövdenin en büyük boyutudur; [isle] IllegalArgumentException atarsa 400 döner.
 * GET ve DELETE isteğinde [isle] gövde yerine `?` sonrasındaki sorguyu alır.
 */
class Yol(val yontem: String, val yol: String, val sinir: Int = PanelSunucu.GOVDE_SINIRI, val isle: (ByteArray) -> Yanit)

/**
 * Yerel ağdaki tarayıcıya paneli sunan küçük HTTP/1.1 sunucusu. Her bağlantı tek istek taşır.
 * `/api/` yolları `X-Anahtar` başlığı ister; tek istisna, TV'deki [kod] karşılığında anahtarı veren
 * `POST /api/giris`. Anahtar, kod ve istekler loga yazılmaz.
 */
class PanelSunucu(
    private val adres: InetAddress,
    yollar: List<Yol>,
    private val durdu: () -> Unit = {},
    portlar: IntRange = PORT..PORT + 5,
    private val bostaMs: Long = 15 * 60_000L,
    private val istekMs: Long = 10_000L,
    /** Çok sayıda yanlış denemede kod yenilenince sunucu iş parçacığından çağrılır. */
    private val kodDegisti: (String) -> Unit = {},
) : Closeable {
    private val rastgele = SecureRandom()

    /** Her sunucuda yeni, 128 bit. */
    val anahtar: String = ByteArray(16).also(rastgele::nextBytes).joinToString("") { "%02x".format(it) }

    /** TV'de gösterilen 6 haneli giriş kodu. */
    @Volatile var kod: String = yeniKod()
        private set
    private var yanlis = 0
    private val kodKilidi = Any()
    private val yollar = yollar + Yol("POST", GIRIS_YOLU, GIRIS_SINIRI, ::girisYap)

    private val soket: ServerSocket = bagla(portlar)
    val port: Int = soket.localPort
    private val ev = "${adres.hostAddress}:$port"

    /** QR'daki adres; anahtar `#` sonrasında olduğu için istekle gitmez. */
    val url = "http://$ev/#$anahtar"
    val gorunenAdres = "http://$ev"

    private val zamanlayici = Executors.newSingleThreadScheduledExecutor()
    private val isciler = Executors.newCachedThreadPool()
    private val yer = Semaphore(EN_COK_BAGLANTI)
    private val acik = ConcurrentHashMap.newKeySet<Socket>()
    @Volatile private var sonIstek = System.nanoTime()
    @Volatile private var kapali = false

    init {
        val aralik = (bostaMs / 4).coerceIn(10L, 10_000L)
        zamanlayici.scheduleWithFixedDelay({
            if (System.nanoTime() - sonIstek >= TimeUnit.MILLISECONDS.toNanos(bostaMs)) close()
        }, aralik, aralik, TimeUnit.MILLISECONDS)
        thread(isDaemon = true, name = "panel") { dinle() }
    }

    private fun bagla(portlar: IntRange): ServerSocket {
        var son: IOException? = null
        for (p in portlar) {
            val s = ServerSocket()
            try {
                s.reuseAddress = true
                s.bind(InetSocketAddress(adres, p))
                return s
            } catch (e: IOException) {
                s.close(); son = e
            }
        }
        throw son ?: IOException("Boş port yok")
    }

    private fun dinle() {
        while (!kapali) {
            val s = try { soket.accept() } catch (e: IOException) { break }
            if (!yer.tryAcquire()) { runCatching { s.close() }; continue }
            acik += s
            try {
                val sure = zamanlayici.schedule({ runCatching { s.close() } }, istekMs, TimeUnit.MILLISECONDS)
                isciler.execute {
                    try {
                        s.use(::karsila)
                    } catch (e: Exception) {
                        // Kopan ya da süresi dolan bağlantı; yapılacak bir şey yok.
                    } finally {
                        sure.cancel(false); acik -= s; yer.release()
                    }
                }
            } catch (e: Exception) { // sunucu tam bu sırada kapandı
                runCatching { s.close() }
            }
        }
        close()
    }

    private fun karsila(s: Socket) {
        s.soTimeout = istekMs.toInt()
        val giris = s.getInputStream().buffered()
        val yanit = isle(giris)
        val bas = "HTTP/1.1 ${yanit.kod} ${durumAdi(yanit.kod)}\r\nContent-Type: ${yanit.tur}\r\n" +
            "Content-Length: ${yanit.govde.size}\r\nConnection: close\r\nCache-Control: no-store\r\n" +
            "X-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\n\r\n"
        s.getOutputStream().apply { write(bas.toByteArray()); write(yanit.govde); flush() }
        // Okunmamış gövde varken kapatmak yanıtı düşürebilir; kalanı tüket (istek süresiyle sınırlı).
        s.shutdownOutput()
        val cop = ByteArray(8192)
        while (giris.read(cop) >= 0) Unit
    }

    private fun isle(giris: InputStream): Yanit {
        val satirlar = basliklariOku(giris) ?: return Yanit.hata(400, "Geçersiz istek")
        val ilk = satirlar.first().split(' ')
        if (ilk.size != 3 || !ilk[2].startsWith("HTTP/1.")) return Yanit.hata(400, "Geçersiz istek")
        val basliklar = HashMap<String, String>()
        for (satir in satirlar.drop(1)) {
            val iki = satir.indexOf(':')
            if (iki <= 0) return Yanit.hata(400, "Geçersiz istek")
            val ad = satir.substring(0, iki).lowercase(java.util.Locale.ROOT)
            if (basliklar.put(ad, satir.substring(iki + 1).trim()) != null) return Yanit.hata(400, "Yinelenen başlık")
        }
        // DNS yeniden bağlama: yalnız kendi adresimizle gelen istek kabul edilir.
        if (basliklar["host"] != ev) return Yanit.hata(403, "Erişim reddedildi")
        val yontem = ilk[0]
        val yol = ilk[1].substringBefore('?')
        if (yol.startsWith("/api/") && yol != GIRIS_YOLU && !MessageDigest.isEqual(anahtar.toByteArray(), (basliklar["x-anahtar"] ?: "").toByteArray()))
            return Yanit.hata(401, "Anahtar geçersiz; QR kodu yeniden okutun")
        val ayniYol = yollar.filter { it.yol == yol }
        if (ayniYol.isEmpty()) return Yanit.hata(404, "Bulunamadı")
        val hedef = ayniYol.firstOrNull { it.yontem == yontem } ?: return Yanit.hata(405, "Yöntem desteklenmiyor")
        sonIstek = System.nanoTime()
        if ("transfer-encoding" in basliklar) return Yanit.hata(411, "Content-Length gerekli")
        val uzunluk = basliklar["content-length"]?.let { it.toLongOrNull() ?: return Yanit.hata(400, "Geçersiz istek") } ?: 0L
        if (uzunluk < 0) return Yanit.hata(400, "Geçersiz istek")
        if (uzunluk > hedef.sinir) return Yanit.hata(413, "Gönderilen veri çok büyük")
        val govde = ByteArray(uzunluk.toInt())
        var okunan = 0
        while (okunan < govde.size) {
            val n = giris.read(govde, okunan, govde.size - okunan)
            if (n < 0) return Yanit.hata(400, "Eksik gövde")
            okunan += n
        }
        return try {
            hedef.isle(if (yontem == "GET" || yontem == "DELETE")ilk[1].substringAfter('?', "").toByteArray() else govde)
        } catch (e: IllegalArgumentException) {
            Yanit.hata(400, e.message ?: "Geçersiz veri")
        } catch (e: Exception) {
            Yanit.hata(500, "İşlem yapılamadı")
        }
    }

    private fun yeniKod() = "%06d".format(java.util.Locale.ROOT, rastgele.nextInt(1_000_000))

    private fun girisYap(govde: ByteArray): Yanit {
        val gelen = requireNotNull(runCatching { JSONObject(govde.toString(Charsets.UTF_8)).getString("kod") }.getOrNull()) {
            "Bozuk JSON: kod bekleniyor"
        }.filterNot(Char::isWhitespace)
        return synchronized(kodKilidi) {
            if (MessageDigest.isEqual(kod.toByteArray(), gelen.toByteArray())) {
                Yanit.json(JSONObject().put("anahtar", anahtar).toString())
            } else if (++yanlis < EN_COK_YANLIS) {
                Yanit.hata(403, "Kod yanlış")
            } else {
                yanlis = 0
                val eski = kod
                while (kod == eski) kod = yeniKod()
                kodDegisti(kod)
                Yanit.hata(403, "Kod değişti, TV'ye bak")
            }
        }
    }

    /** Boş satıra kadar okur; bağlantı koparsa ya da başlıklar 8 KB'ı aşarsa null. */
    private fun basliklariOku(giris: InputStream): List<String>? {
        val tampon = ByteArrayOutputStream()
        var son = 0
        while (son != 0x0D0A0D0A) {
            val b = giris.read()
            if (b < 0 || tampon.size() >= BASLIK_SINIRI) return null
            tampon.write(b)
            son = (son shl 8) or b
        }
        return tampon.toString("ISO-8859-1").dropLast(4).split("\r\n")
    }

    @Synchronized
    override fun close() {
        if (kapali) return
        kapali = true
        runCatching { soket.close() }
        acik.forEach { runCatching { it.close() } }
        zamanlayici.shutdownNow()
        isciler.shutdown()
        durdu()
    }

    private fun durumAdi(kod: Int) = when (kod) {
        200 -> "OK"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        403 -> "Forbidden"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        411 -> "Length Required"
        413 -> "Payload Too Large"
        else -> "Internal Server Error"
    }

    companion object {
        const val PORT = 8127
        const val GOVDE_SINIRI = 256 * 1024
        private const val BASLIK_SINIRI = 8 * 1024
        private const val EN_COK_BAGLANTI = 4
        private const val GIRIS_YOLU = "/api/giris"
        private const val GIRIS_SINIRI = 256
        private const val EN_COK_YANLIS = 5

        /** Yerel ağdaki IPv4 adresi (önce Ethernet, sonra Wi-Fi); yoksa null. VPN ve mobil arayüzler sayılmaz. */
        fun yerelAdres(): InetAddress? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { a -> a.isUp && !a.isLoopback && listOf("tun", "ppp", "rmnet").none(a.name::startsWith) }
                .sortedBy { if (it.name.startsWith("eth")) 0 else if (it.name.startsWith("wlan")) 1 else 2 }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
        }.getOrNull()
    }
}

class Uygulama(val paket: String, val ad: String)

/** [kurulu] TV'de açılabilen uygulamalardır. [kilitli] kümesi panele yalnız uygulama başına bilgi olarak gider. */
class UygulamaDurumu(val kurulu: List<Uygulama>, val favoriler: List<String>, val gizli: Set<String>, val kilitli: Set<String>)

class UygulamaKaynagi(
    val oku: () -> UygulamaDurumu,
    val yaz: (favoriler: List<String>, gizli: Set<String>) -> Unit,
    /** PNG kart resmi; paket kurulu değilse null. */
    val ikon: (String) -> ByteArray?,
)

class SehirKaynagi(val simdiki: () -> City?, val ara: (String) -> List<City>, val sec: (City) -> Unit)

/**
 * Panel dosyaları ve `/api/` yolları. [dosya] `panel/` altındaki dosyayı okur;
 * [gunlerYaz] kayıtlar sınırı aşarsa ya da yazılamazsa false döner.
 */
fun panelYollari(
    dosya: (String) -> ByteArray,
    gunlerOku: () -> List<OzelGun>,
    gunlerYaz: (List<OzelGun>) -> Boolean,
    ayarOku: () -> Ayarlar,
    ayarYaz: (Ayarlar) -> Unit,
    oner: (Int) -> List<OzelGun> = { Gunler.oner(it) },
    uygulamalar: UygulamaKaynagi? = null,
    sehir: SehirKaynagi? = null,
    resimler: ResimKaynagi? = null,
): List<Yol> = (if (uygulamalar == null || sehir == null) emptyList() else yedekYollari(gunlerOku, gunlerYaz, ayarOku, ayarYaz, uygulamalar, sehir)) +
    uygulamalar?.let(::uygulamaYollari).orEmpty() + sehir?.let(::sehirYollari).orEmpty() + resimler?.let(::resimYollari).orEmpty() + listOf(
    Yol("GET", "/") { Yanit(200, dosya("index.html"), "text/html; charset=utf-8") },
    Yol("GET", "/panel.css") { Yanit(200, dosya("panel.css"), "text/css; charset=utf-8") },
    Yol("GET", "/panel.js") { Yanit(200, dosya("panel.js"), "text/javascript; charset=utf-8") },
    Yol("GET", "/api/hazir") { Yanit.json(Gunler.json(Din.hazir)) },
    Yol("GET", "/api/oneri") { Yanit.json(Gunler.json(oner(Gunler.oneriYili(it.toString(Charsets.UTF_8))))) },
    Yol("GET", "/api/gunler") { Yanit.json(Gunler.json(gunlerOku())) },
    Yol("PUT", "/api/gunler") {
        require(gunlerYaz(gunleriCoz(it.toString(Charsets.UTF_8)))) { "Günler kaydedilemedi: en çok ${Gunler.EN_COK} değişiklik olabilir" }
        Yanit.json(Gunler.json(gunlerOku()))
    },
    Yol("GET", "/api/ayarlar") { Yanit.json(ayarOku().json()) },
    Yol("PUT", "/api/ayarlar") {
        ayarYaz(ayarCoz(it.toString(Charsets.UTF_8), ayarOku()))
        Yanit.json(ayarOku().json())
    },
)

/**
 * Yedek indirme, özet ve geri yükleme. Dosyanın tamamı doğrulanmadan hiçbir şey yazılmaz;
 * yazılamama olasılığı olan günler ilk yazılır.
 */
private fun yedekYollari(
    gunlerOku: () -> List<OzelGun>,
    gunlerYaz: (List<OzelGun>) -> Boolean,
    ayarOku: () -> Ayarlar,
    ayarYaz: (Ayarlar) -> Unit,
    uygulamalar: UygulamaKaynagi,
    sehir: SehirKaynagi,
) = listOf(
    Yol("GET", "/api/yedek") {
        val d = uygulamalar.oku()
        val hazir = Din.hazir.associateBy { it.id }
        Yanit.json(Yedek(d.favoriler, d.gizli, sehir.simdiki(), gunlerOku().filter { it != hazir[it.id] }, ayarOku()).dosya())
    },
    Yol("POST", "/api/yedek-ozet") {
        val y = Yedek.oku(it.toString(Charsets.UTF_8))
        Yanit.json(
            JSONObject().put("gun", y.gunler?.size ?: JSONObject.NULL).put("favori", y.favorites.size).put("gizli", y.hidden.size)
                .put("ayarlar", y.ayarlar != null).put("sehir", y.city?.name ?: "").toString(),
        )
    },
    Yol("POST", "/api/yedek") {
        val y = Yedek.oku(it.toString(Charsets.UTF_8))
        y.gunler?.let { g -> require(gunlerYaz(g)) { "Günler kaydedilemedi, hiçbir şey değişmedi" } }
        y.ayarlar?.let(ayarYaz)
        // Kilitli uygulamanın gizliliği TV'deki hâlinde kalır.
        val d = uygulamalar.oku()
        uygulamalar.yaz(y.favorites, (y.hidden - d.kilitli) + (d.gizli intersect d.kilitli))
        y.city?.let(sehir.sec)
        Yanit.json("{}")
    },
)

/** [kucuk] dosyadan panel için küçük resim üretir; [degisti] liste değişince sunucu iş parçacığından çağrılır. */
class ResimKaynagi(val depo: Resimler, val kucuk: (java.io.File) -> ByteArray?, val degisti: () -> Unit = {})

private fun resimYollari(k: ResimKaynagi): List<Yol> {
    fun liste(): Yanit {
        k.degisti()
        return Yanit.json(k.depo.json())
    }
    return listOf(
        Yol("GET", "/api/resimler") { Yanit.json(k.depo.json()) },
        Yol("GET", "/api/resim") { k.kucuk(k.depo.dosya(sorgu(it, "id")))?.let { r -> Yanit(200, r, "image/webp") } ?: Yanit.hata(404, "Bulunamadı") },
        Yol("POST", "/api/resim", Resimler.GOVDE_SINIRI) { k.depo.ekle(it); liste() },
        Yol("DELETE", "/api/resim") { k.depo.sil(sorgu(it, "id")); liste() },
        Yol("PUT", "/api/resim-sira") {
            val yeni = requireNotNull(runCatching {
                val dizi = JSONArray(it.toString(Charsets.UTF_8))
                (0 until dizi.length()).map { i ->
                    val o = dizi.getJSONObject(i)
                    Resim(o.getString("id"), if (o.isNull("gun")) null else o.getString("gun"))
                }
            }.getOrNull()) { "Bozuk JSON: resim listesi bekleniyor" }
            k.depo.sirala(yeni)
            liste()
        },
    )
}

private fun uygulamaYollari(k: UygulamaKaynagi) = listOf(
    Yol("GET", "/api/uygulamalar") { Yanit.json(uygulamaJson(k.oku())) },
    Yol("PUT", "/api/uygulamalar") {
        uygulamaKaydet(it.toString(Charsets.UTF_8), k)
        Yanit.json(uygulamaJson(k.oku()))
    },
    Yol("GET", "/api/ikon") { k.ikon(sorgu(it, "p"))?.let { png -> Yanit(200, png, "image/png") } ?: Yanit.hata(404, "Bulunamadı") },
)

/** Kalkmış uygulamalar favorilerden düşer. */
private fun uygulamaJson(d: UygulamaDurumu): String {
    val kurulu = d.kurulu.mapTo(HashSet()) { it.paket }
    val liste = JSONArray(d.kurulu.map {
        JSONObject().put("paket", it.paket).put("ad", it.ad).put("gizli", it.paket in d.gizli).put("kilitli", it.paket in d.kilitli)
    })
    return JSONObject().put("uygulamalar", liste).put("favoriler", JSONArray(d.favoriler.filter { it in kurulu })).toString()
}

/** Kurulu olmayan paket yazılmaz; kilitli uygulamanın gizliliği TV'deki hâlinde kalır. */
private fun uygulamaKaydet(metin: String, k: UygulamaKaynagi) {
    val gelen = requireNotNull(runCatching { JSONObject(metin) }.getOrNull()) { "Bozuk JSON: uygulama listesi bekleniyor" }
    fun paketler(ad: String): List<String>? {
        if (!gelen.has(ad)) return null
        val dizi = requireNotNull(gelen.optJSONArray(ad)) { "'$ad' alanının türü yanlış" }
        return (0 until dizi.length()).map { requireNotNull(dizi.get(it) as? String) { "'$ad' alanının türü yanlış" } }
    }
    val favoriler = paketler("favoriler")
    val gizli = paketler("gizli")
    require(favoriler == null || favoriler.distinct().size == favoriler.size) { "Aynı uygulama favorilerde iki kez var" }
    val d = k.oku()
    val kurulu = d.kurulu.mapTo(HashSet()) { it.paket }
    val degisebilir = kurulu - d.kilitli
    k.yaz(
        (favoriler ?: d.favoriler).filter { it in kurulu },
        if (gizli == null) d.gizli else gizli.filterTo(HashSet()) { it in degisebilir } + (d.gizli - degisebilir),
    )
}

private fun sehirYollari(k: SehirKaynagi) = listOf(
    Yol("GET", "/api/sehir") { Yanit.json(JSONObject().put("ad", k.simdiki()?.name ?: "").toString()) },
    Yol("PUT", "/api/sehir") {
        val sehir = sehirCoz(it.toString(Charsets.UTF_8))
        k.sec(sehir)
        Yanit.json(JSONObject().put("ad", sehir.name).toString())
    },
    Yol("GET", "/api/sehir-ara") {
        val aranan = sorgu(it, "q").trim()
        require(aranan.length in 2..80) { "En az 2 harf yazın" }
        Yanit.json(JSONArray(k.ara(aranan).map { c ->
            JSONObject().put("ad", c.name).put("ayrinti", c.detail).put("enlem", c.lat).put("boylam", c.lon)
        }).toString())
    },
)

private fun sehirCoz(metin: String): City {
    val o = runCatching { JSONObject(metin) }.getOrNull()
    val ad = (o?.opt("ad") as? String)?.trim().orEmpty()
    val enlem = (o?.opt("enlem") as? Number)?.toDouble() ?: Double.NaN
    val boylam = (o?.opt("boylam") as? Number)?.toDouble() ?: Double.NaN
    require(ad.length in 1..80 && enlem in -90.0..90.0 && boylam in -180.0..180.0) { "Geçersiz şehir" }
    return City(ad, "", enlem, boylam)
}

/** GET sorgusundaki [ad] değeri; yoksa boş. Bozuk kaçış dizisi 400 döndürür. */
private fun sorgu(ham: ByteArray, ad: String): String = ham.toString(Charsets.UTF_8).split('&')
    .firstOrNull { it.startsWith("$ad=") }?.let { URLDecoder.decode(it.substringAfter('='), "UTF-8") }.orEmpty()

/** Dosyadan okumanın aksine hatalı kayıt atlanmaz, istek bütünüyle reddedilir. */
internal fun gunleriCoz(metin: String): List<OzelGun> {
    val dizi = requireNotNull(runCatching { JSONArray(metin) }.getOrNull()) { "Bozuk JSON: gün listesi bekleniyor" }
    val list = (0 until dizi.length()).map { i ->
        requireNotNull(dizi.optJSONObject(i)?.let { Gunler.coz("[$it]").singleOrNull() }) { "${i + 1}. gün kaydı geçersiz" }
    }
    require(list.distinctBy { it.id }.size == list.size) { "Aynı kimlikte iki gün kaydı var" }
    return list
}

/** Gönderilmeyen alan [simdiki] değerinde kalır; türü yanlış alan reddedilir. */
internal fun ayarCoz(metin: String, simdiki: Ayarlar): Ayarlar {
    val gelen = requireNotNull(runCatching { JSONObject(metin) }.getOrNull()) { "Bozuk JSON: ayar nesnesi bekleniyor" }
    val sonuc = JSONObject(simdiki.json())
    for (ad in gelen.keys()) {
        val eski = sonuc.opt(ad) ?: continue
        val yeni = gelen.get(ad)
        val uygun = when (eski) {
            is String -> yeni is String
            is Boolean -> yeni is Boolean
            else -> yeni is Number
        }
        require(uygun) { "'$ad' alanının türü yanlış" }
        sonuc.put(ad, yeni)
    }
    return Ayarlar.coz(sonuc.toString())
}
