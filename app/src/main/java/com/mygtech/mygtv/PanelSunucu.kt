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
 * GET isteğinde [isle] gövde yerine `?` sonrasındaki sorguyu alır.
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
            hedef.isle(if (yontem == "GET") ilk[1].substringAfter('?', "").toByteArray() else govde)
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
): List<Yol> = listOf(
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

/** Dosyadan okumanın aksine hatalı kayıt atlanmaz, istek bütünüyle reddedilir. */
private fun gunleriCoz(metin: String): List<OzelGun> {
    val dizi = requireNotNull(runCatching { JSONArray(metin) }.getOrNull()) { "Bozuk JSON: gün listesi bekleniyor" }
    val list = (0 until dizi.length()).map { i ->
        requireNotNull(dizi.optJSONObject(i)?.let { Gunler.coz("[$it]").singleOrNull() }) { "${i + 1}. gün kaydı geçersiz" }
    }
    require(list.distinctBy { it.id }.size == list.size) { "Aynı kimlikte iki gün kaydı var" }
    return list
}

/** Gönderilmeyen alan [simdiki] değerinde kalır; türü yanlış alan reddedilir. */
private fun ayarCoz(metin: String, simdiki: Ayarlar): Ayarlar {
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
