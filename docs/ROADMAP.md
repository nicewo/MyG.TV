# MYG TV yol haritası

## 0 — Cihaz analizi tamamlama

- ADB bağlantısını `device` durumuna getir.
- İstenen donanım, çözünürlük/density, paket, HOME, TV servisleri, ağ, input ve keycode verilerini salt okunur al.
- Erişim engellerini ve üretici özel davranışları raporla.

## 1 — Onay sonrası temel launcher

- Kotlin/Gradle Wrapper projesi ve Android TV uyumlu manifest.
- Uygulama listesini keşfetme ve başlatma.
- D-pad odak, açılış/geri dönüş ve BACK akışı.
- MYG TV görsel teması ve temel ana ekran.
- Normal uygulama olarak yükleme; varsayılan HOME ayarı yok.

## 2 — Kişiselleştirme ve durum

- Favoriler, sıralama ve gizleme.
- Saat/tarih ve bağlantı durumu.
- Güvenilir Settings intent'leri.
- Tercihlerin kalıcı saklanması.

## 3 — Cihazda doğrulama

- Gerçek kumandayla tüm odak yolları, uzun basma ve BACK.
- 1080p override ve 4K kullanılabilir çözünürlükte ölçü/performans.
- Uygulama açılışından dönüş, bellek baskısı ve hata durumları.
- HDMI/TV Input erişiminin mevcut ROM izinleriyle sınanması.

## 4 — İsteğe bağlı HOME testi

- Ayrı, açıkça işaretlenmiş launcher test sürümü.
- Kullanıcı Android'in varsayılan HOME seçiminde MYG TV'yi seçerse test.
- Varsayılanı geri alma yolunu dokümante et.

**Kapı:** Cihaz analizi ve öneri raporu sunulduktan sonra kullanıcı geliştirmeyi onaylayana kadar uygulama geliştirme aşaması başlamaz.

