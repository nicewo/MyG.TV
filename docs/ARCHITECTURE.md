# MYG TV teknik mimari önerisi

## Uygulama temeli

- Kotlin, Android SDK ve Gradle Wrapper.
- Tek `app` modülüyle başla; ekran, uygulama kataloğu, ayarlar ve platform erişimini paketlere ayır. Bağımsız modüller ölçülebilir ihtiyaç çıkınca eklenmeli.
- UI: Android TV kumanda odağına göre kurulan Jetpack Compose. Compose for TV API/bağımlılık durumu proje kurulurken doğrulanmalı; TV odak API'leri ve gerçek kumandayla davranış ayrıca sınanmalı.
- Önerilen applicationId: `com.mygtech.mygtv`.
- İlk kurulum normal Activity olarak çalışmalı. HOME intent filtresi ilk test sürümünde eklenmemeli; launcher davranışı ayrı opt-in aşamasında denenmeli.

## Katmanlar

1. **UI** — ana ekran, uygulama çekmecesi ve ayarlar; D-pad odak sırası, seçili durum ve BACK davranışı.
2. **ViewModel/state** — UI durumu, favori/sıralama/gizleme işlemleri, saat ve hata/boş durumları.
3. **Repository** — uygulama kataloğu ve kullanıcı tercihleri.
4. **Platform adapters** — PackageManager ile uygulama keşfi/başlatma, ConnectivityManager ile bağlantı, sınırlı Settings intent'leri ve ileride TV Input Framework gözlemi.

İlk sürümde favoriler ve gizleme listesi yerel Preferences DataStore ile saklanabilir. Paket görünürlüğü için Android 11+ `<queries>` üzerinden launcher intent filtreli uygulamalar sorgulansın; `QUERY_ALL_PACKAGES` yalnızca gerçek gereklilik ve dağıtım politikası değerlendirilirse düşünülmeli. Uygulama başlatma `PackageManager` launcher intent'i ile yapılmalı.

## Sistem sınırları

- Normal uygulama, HOME intent kategorisini tanımlayıp kullanıcı tarafından varsayılan seçilirse launcher olabilir. Uygulamayı yüklemek tek başına mevcut HOME uygulamasını değiştirmez; kullanıcı seçim ekranında karar verir.
- Android uygulaması, üreticiye özel ayrıcalık olmadan HOME tuşunu sistem genelinde ele geçiremez. Varsayılan HOME olduktan sonra sistem yönlendirmesi değişebilir; cihazın Android 14/TV ROM davranışı ayrıca test edilmeli.
- HDMI kaynakları standart üçüncü taraf uygulama API'siyle genellikle değiştirilemez. TV Input Framework üzerinden görünür girişleri listeleme/başlatma, üretici izinleri ve cihaz implementasyonuna bağlıdır. Vestel servisi/APK/izinleri analiz edilmeden özel API vaat edilmemeli.
- Ayarlar ekranları `Settings` intent'leriyle açılabilir; her panel/intent OEM ROM'da bulunmayabilir.
- Son kullanılan uygulamalar Android'in genel üçüncü taraf API'leriyle güvenilir ve tam geçmiş olarak alınamayabilir. MYG TV içinde başlatılan uygulamalar takip edilebilir; diğer launcher'lardan kullanım geçmişi varsayılmamalı.

## İlk sürüm sınırı

Uygulama keşfi ve açma, favoriler, sıralama/gizleme, saat/tarih, temel bağlantı göstergesi, ayarlar intent'leri, D-pad ve BACK deneyimi. HDMI, CEC, kanal/tuner yönetimi ve üretici API'leri yalnızca cihaz analizinin gösterdiği izinli yollarla sonraki adımda değerlendirilir.

