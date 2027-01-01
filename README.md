# MYG TV

Vestel Android TV (Android 14) için kumanda odaklı, hafif launcher. Saf Kotlin + Android View, harici kütüphane yok.

## Özellikler
- Canlı gökyüzü: güneş ve ay gerçek konumunda ve evresinde, hava durumuna göre bulut, yağmur, kar, sis, şimşek; gece köyün ışıkları yanar, kutlama gecelerinde havai fişek
- Manzara Kütahya'dan esinlenir: kale, Germiyan konakları, Ulu Cami, çini vazo, Aizanoi; dört mevsim değişir (çiçek, ateş böceği, yaprak, kar, tüten baca)
- Hava kutusu: sıcaklık ve durum; OK ile saatlik/günlük tahmin, şehir seçimi ve "Gökyüzü gösterisi" (veri: Open-Meteo.com, konum izni yok)
- Odaktaki uygulamanın rengine bürünen arka plan ve büyük önizleme
- Favoriler + tüm uygulamalar; basılı tut (veya MENU): favori ekle/çıkar, sırala, gizle, uygulama bilgisi
- "İzlemeye devam et" ve "Öneriler" sıraları (uygulamaların Android TV veritabanına yazdıkları)
- Zemin, seçili görselin baskın renginin koyu tonunu alır
- Ekran koruyucu: canlı panorama, çini saat (laleler saniye, noktalar dakika, yapraklar saat), 24 saatlik hızlı gün, aile resimli çini tabak, dört mevsim; hava panelinden hemen gösterilebilir
- Arama: yazarken kutunun altında eşleşen uygulamalar (en çok 4; Türkçe harf farkı gözetilmez) ile "YouTube'da ara", "Orbit'te ara", "Tüm TV'de ara" satırları. Klavyede Ara: adı tam tutan uygulama, yoksa YouTube, o da yoksa sistem araması. Aranan metin saklanmaz
- PIN kilidi (uygulama: menüden; HDMI girişi: kaynak menüsünde basılı tut)
- Üst çubukta simgeler: Kaynak (HDMI girişleri, bağlı olanlar üstte), Ara, Dişli (tüm ayarlar, ağ ve Wi-Fi, güncelleme denetle · kurulu sürüm); saat/tarih
- Telefondan yönet: özel günler, ekran ayarları, şehir, uygulamalar, resimler ve yedek tarayıcıdan düzenlenir

## Telefondan yönet
TV'de menüden "Telefondan yönet"i açın; QR kodu okutun ya da ekrandaki adresi aynı ağdaki telefonun/bilgisayarın tarayıcısına yazıp 6 haneli kodu girin. İstek gelmezse 15 dakikada kendiliğinden kapanır. Trafik yerel ağda **şifresizdir**; yalnız güvendiğiniz ağda kullanın.

"Yedek" sekmesi `myg-tv-yedek.json` indirir (özel günler, ekran ayarları, favoriler, gizlenenler, şehir). PIN, kilit listesi, panel anahtarı ve resimler dosyada yoktur. Geri yüklemeden önce özet gösterilir; dosyada geçersiz bir kayıt varsa hiçbir şey değişmez. TV'deki QR yedek kodu da burada açılır.

## Derleme ve kurulum
```
./gradlew :app:assembleRelease
adb connect TV_IP:5555
adb install -r app/build/outputs/apk/release/app-release.apk
```
`main`'e gönderilen her değişiklik GitHub Actions'ta derlenip imzalanır ve Release olarak yayınlanır; uygulama yeni sürümü kendisi sorar. Yerel derleme debug anahtarıyla imzalanır, Release sürümünün üstüne kurulamaz.

İlk açılışta TV listeleri iznini onaylayın (veya `adb shell pm grant com.mygtech.mygtv android.permission.READ_TV_LISTINGS`).

## Varsayılan launcher yapma
```
adb shell pm disable-user --user 0 com.google.android.tvlauncher
adb shell cmd package set-home-activity com.mygtech.mygtv/.MainActivity
```
**Stok launcher'a dönüş** (MYG TV'yi kaldırmadan önce de bunu çalıştırın):
```
adb shell pm enable com.google.android.tvlauncher
```

## Arka plan resmi
Resimler "Telefondan yönet" → "Resimler" sekmesinden eklenir. İkinci yol olarak adb: `adb push wallpaper.webp /data/local/tmp/mygtv-resim.webp` ve `adb shell chmod 644 /data/local/tmp/mygtv-resim.webp` (16:9), sonra uygulamayı yeniden açın. Güncellemede kaybolmaz. Sol üstte ekranın üçte biri boyutunda, kenarları zemine karışarak görünür. Dosya yoksa renkli arka plan kullanılır.

## Ekran koruyucu
```
adb shell settings put secure screensaver_components com.mygtech.mygtv/.Saver
adb shell settings put system screen_off_timeout 300000
```
Eski hâline dönüş: `com.google.android.backdrop/.Backdrop` ve `7200000`.

## PIN kilidi
Yalnızca launcher içinden açışı engeller; kumandadaki uygulama tuşları, sesli arama ve Ayarlar kilidi atlar.
PIN unutulursa: `adb shell pm clear com.mygtech.mygtv` (favoriler de sıfırlanır).

`docs/` altındaki dosyalar ilk analiz döneminden kalmadır (Compose planı artık geçerli değil).
