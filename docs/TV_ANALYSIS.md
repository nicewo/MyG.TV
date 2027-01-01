# Vestel Android TV cihaz analizi

Tarih: 2026-12-20

## Durum özeti

TV `TV_IP:5555` adresinde ADB ile çevrimiçi; temel shell ve salt okunur servis sorguları tamamlandı. İlk bağlantı denemesi offline/timeout olmuştu, kullanıcı TV'yi çevrimiçi yaptıktan sonra tekrar bağlanıldı.

Hiçbir TV ayarı, uygulaması, launcher seçimi, çözünürlük veya DPI değeri değiştirilmedi.

## Bağlantı ve kanıt seviyesi

| Alan | Değer | Kaynak / durum |
|---|---|---|
| ADB hedefi | `TV_IP:5555`, device | ADB devices çıktısı |
| Model metadata | product `BODRUM_Vestel`, model `Android_TV`, device `finch` | ADB cihaz listesi ve `getprop` |
| Marka | Vestel | `ro.product.manufacturer` |
| Android / SDK | Android 14 / API 34 | `getprop` |
| Fiziksel / override çözünürlük | 3840 × 2160 / 1920 × 1080 | `wm size`, display ve vendor props |
| Mantıksal yoğunluk | 320 dpi | `wm density` |
| Ağ | Ethernet, `TV_IP/24` | `dumpsys connectivity` |
| Build fingerprint | `My/BODRUM/finch:14/UKNV.260428.001/15307670:user/release-keys` | `ro.product.build.fingerprint` |
| CPU / ABI | 4× ARMv7 Cortex-A53, armeabi-v7a, 32-bit | `/proc/cpuinfo`, `getprop` |
| Görünen RAM | 1,399,312 kB (~1.4 GB) | `/proc/meminfo` |
| `/data` alanı | 4.0 GB toplam, 2.0 GB kullanım, 1.8 GB boş | `df -h` |

TV kimlik ve ekran değerleri ADB ile doğrulandı. RAM değeri işletim sisteminin raporladığı görünür kapasitedir; pazarlama/etiket RAM değeriyle aynı olduğu varsayılmamalıdır.

## Donanım ve sistem

| İstenen bilgi | Sonuç |
|---|---|
| Üretici, model, Android sürümü, SDK, fingerprint | TV shell erişimi yok; alınamadı |
| ABI, CPU modeli ve çekirdek sayısı | Alınamadı |
| RAM ve GPU/renderer | Alınamadı |
| Fiziksel/override çözünürlük, density | Kullanıcı girdisi dışında doğrulanamadı |
| HDR, Dolby Vision, Dolby Audio | Sistem özelliği, codec ve üretici servis sorguları yapılamadı |
| Dahili/depolama alanı | Alınamadı |
| Ekran ve ses formatı yetenekleri | Alınamadı |

## Paketler ve mevcut launcher

Yüklü paketler, sistem/kullanıcı ayrımı, uygulama etiketleri, başlatılabilir Activity'ler, HOME intent filtreleri ve medya uygulamalarının durumu alınamadı.

ADB online olduğunda önerilen salt okunur sorgular:

```powershell
adb devices -l
adb -s TV_IP:5555 shell getprop
adb -s TV_IP:5555 shell pm list packages -f
adb -s TV_IP:5555 shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME
adb -s TV_IP:5555 shell dumpsys package
adb -s TV_IP:5555 shell dumpsys display
adb -s TV_IP:5555 shell dumpsys input
adb -s TV_IP:5555 shell dumpsys tv_input
```

`dumpsys package` çıktısı büyük olabileceğinden rapor için gerekli kısımlar ayrıca seçilmelidir. Başlatılabilir Activity listesini almak için paket başına launcher intent sorgusu gerekir; cihazdaki API/ROM komut desteği bağlantı sağlanınca kontrol edilmelidir.

## TV servisleri, girişler ve kumanda

HDMI girişleri, TV Input Framework servisleri, tuner/kanal özellikleri, dahili kaynak/ayar uygulamaları, CEC, USB, Bluetooth, ses/görüntü servisleri, uyku ve ekran koruyucu durumu ile keycode davranışları okunamadı.

Kumanda testinde tuşları basarken `adb shell getevent -l` ve `adb shell dumpsys input` incelenebilir. `getevent` cihazdaki event düğümlerine erişim izni gerektirebilir. Android keycode değerleri standart eşlemelerden tahmin edilmemeli; TV'nin gerçek giriş olayları gözlenmelidir.

## Geliştirme bilgisayarı

| Bileşen | Bulgu |
|---|---|
| Android SDK | `C:\Program Files (x86)\Android\android-sdk` altında bulundu |
| ADB | Platform-tools içindeki ADB 1.0.41, version 37.0.1 |
| Android platformları | API 36 ve API 37 platform klasörleri mevcut |
| Build tools | 37.0.0 mevcut |
| Java | Android OpenJDK 21.0.13.1 mevcut |
| Gradle komut satırı | PATH üzerinde bulunamadı; Gradle Wrapper kullanımı önerilir |

Bu kontroller kurulum klasörlerinin varlığını doğrular; kullanılabilir Gradle projesi/derleme doğrulaması değildir.

## Sınırlamalar ve sonraki analiz adımı

Şu an en büyük engel cihazın ADB'de `offline` olmasıdır. TV'de ADB izni/onayı, geliştirici seçenekleri, ağ bağlantısı veya yeniden eşleştirme gerekebilir. Bunları kendiliğimden değiştirmedim. TV çevrimiçi olduktan sonra salt okunur sorgularla bu rapor tamamlanmalıdır.

ADB'den erişilemeyen veya üreticiye özel korunan alanlar (özellikle tuner/CEC kontrolü, özel kaynak değiştirme ve Dolby sertifikasyon ayrıntıları) erişilemedi diye açıkça işaretlenecek; tahmin eklenmeyecektir.

## ADB sonrası değerlendirme

- **Launcher:** HOME handler `com.google.android.tvlauncher/.MainActivity`; Settings fallback `com.android.tv.settings/.system.FallbackHome`.
- **Açılabilir uygulamalar:** Play Store, YouTube, YouTube Music, Netflix, Disney+, TV Browser, Google TV/Videos, MediaTek medya oynatıcı ve Vestel TV Center/Speedup. Üçüncü taraf paketleri ayrıca `com.wbd.stream`, `com.disney.disneyplus`, `com.internet.tvbrowser`, `com.google.android.videos`, `com.trt.tabii.android`.
- **TV özellikleri:** Android TV, Leanback-only ve Live TV; HDMI CEC, Ethernet, Wi-Fi, Bluetooth ve USB host özellikleri bildirilmiş.
- **TV Input:** MediaTek TV Input Framework üç HDMI hardware input (HW5/HW6/HW7) ve iki tuner input (HW0/HW1) kaydediyor. Görülebilir olmaları üçüncü taraf launcher'dan kaynak değiştirme izni olduğu anlamına gelmez; ayrı prototip testi gerekir.
- **Vestel/MediaTek servisleri:** `com.mediatek.tvinput`, `com.mediatek.tv.service`, TV remote agent ve çeşitli `tv-mtk*` HAL servisleri mevcut. Özel uygulama API'si/izinleri kanıtlanmadı; sistem servisi listesi tek başına kullanılabilir SDK garantisi vermez.
- **Grafik/medya:** OpenGL ES property `0x30002` (ES 3.2); SurfaceFlinger maksimum grafik boyutu 1920×1080 bildirilmiş. Dolayısıyla launcher'ı 1080p mantıksal alanda tasarlamak doğru; 4K fiziksel panel bilgisi arayüzün 4K framebuffer'da çizildiği anlamına gelmiyor. Dolby/HDR sertifikasyon desteği kesin olarak doğrulanamadı.
- **Kumanda:** `MStar Smart TV IR Receiver` klavye+DPAD, `MTK TV KEYPAD`, ayrıca virtual remote aygıtları görülüyor. Gerçek kumanda tuş eşlemeleri `getevent` ile tuş başına ayrıca ölçülmedi.
- **HOME:** Normal uygulama global HOME tuşunu ele geçiremez. HOME intent filtresi eklenen uygulama kullanıcı tarafından varsayılan launcher seçilebilir; ilk build standart uygulama olarak kalmalı.
- **Önerilen ürün:** Leanback/TV input ve performans sınırları nedeniyle sade Kotlin + Compose arayüzü; 1080p mantıksal ölçüler, favoriler/uygulama kataloğu/başlatma, sonra TV Input prototipi. OEM kaynak kontrolünü ancak gerçek izin testi geçerse ekle.

