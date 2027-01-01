---
model: sonnet
max_turns: 30
---
# Telefondan yönetim: TV içindeki sunucu (3/7)

Amaç: Dişli > "Telefondan yönet" QR gösterir; aynı ağdaki telefon ya da PC tarayıcısı paneli açar. Bulut ve hesap yok.

## Dosyalar
- app/src/main/java/com/mygtech/mygtv/PanelSunucu.kt: yeni, `ServerSocket` ile küçük HTTP/1.1
- app/src/main/java/com/mygtech/mygtv/MainActivity.kt: dişli menüsü (grep: "Ağ ve Wi-Fi")
- app/src/main/java/com/mygtech/mygtv/Yedek.kt: QR çizimi örneği (`QRCodeWriter`)
- app/src/main/java/com/mygtech/mygtv/AramaKutusu.kt: sonuç listesi kutuyla aynı genişlik ve hizada olsun (şimdi soldan taşıyor)
- app/src/test/java/com/mygtech/mygtv/PanelSunucuTest.kt: yeni

## Yapılacak
- Sunucu yalnız menüden açılınca çalışır; 15 dk istek gelmezse, pencereden kapatılınca ya da `onDestroy`da durur. Port 8127, doluysa sonraki 5 port. Yerel ağ adresine bağlanır.
- QR: `http://IP:port/#anahtar`. Anahtar her açılışta yeni, 128 bit rastgele; panel bunu `X-Anahtar` başlığıyla yollar. `/api/*` anahtarsız 401, sabit zamanlı karşılaştırma. Parola sorulmaz.
- `Host` başlığı kendi IP:port değilse 403. CORS başlığı verilmez.
- Yollar: `/` (assets/panel/index.html), `GET/PUT /api/gunler`, `GET/PUT /api/ayarlar`. PUT, T06 ve T07 doğrulamasından geçer, hata 400 ve Türkçe mesaj. İşleyiciler eklenebilir olsun.
- Gövde en çok 256 KB (resim yolu sonra kendi sınırını verir), istek süresi 10 sn, aynı anda 4 bağlantı. Anahtar loga yazılmaz.
- Pencerede QR, adres ve "Kapat" durur; ağ yoksa açıkça söyler.

## Kabul
- Test: anahtarsız 401, yanlış Host 403, büyük gövde 413, bozuk JSON 400.

## Verify
`powershell -NoProfile -Command "$env:JAVA_HOME=(Get-ChildItem 'C:\Program Files\Android\openjdk' -Directory | Sort-Object Name | Select-Object -Last 1).FullName; .\gradlew.bat -q :app:testDebugUnitTest :app:assembleRelease"`


## Result (2027-01-01 22:36, sonnet)
Local build: 

STATUS: SUCCESS
Files changed:
- `app/src/main/java/com/mygtech/mygtv/PanelSunucu.kt` (yeni)
- `app/src/main/java/com/mygtech/mygtv/MainActivity.kt`
- `app/src/main/java/com/mygtech/mygtv/Yedek.kt` (`qr` artık `internal`)
- `app/src/main/java/com/mygtech/mygtv/AramaKutusu.kt`
- `app/src/main/assets/panel/index.html` (yeni, geçici sayfa; yönetim ekranı henüz yok)
- `app/src/test/java/com/mygtech/mygtv/PanelSunucuTest.kt` (yeni)
Build/Test: not run. İç içe `powershell` komutu reddedildi, doğrudan `.\gradlew.bat` çağrısı da onay istedi. Kod ve testler derlenmedi.
Remaining: Derleme ve testler çalıştırılmalı. QR'ın telefondan açılması, yerel adres seçimi ve arama listesinin hizası donanimda dogrulanmadi.
