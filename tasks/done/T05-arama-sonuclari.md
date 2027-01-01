---
model: sonnet
max_turns: 25
---
# Arama sonuçları kutunun altında (2/2)

Amaç: Yazarken uygulamalar çıksın, aynı yazı YouTube'da ya da Orbit'te aranabilsin.

## Dosyalar
- app/src/main/java/com/mygtech/mygtv/Arama.kt: yeni, saf fonksiyonlar
- app/src/main/java/com/mygtech/mygtv/AramaKutusu.kt: T04'te eklendi, `ara(metin)`
- app/src/main/java/com/mygtech/mygtv/AcilirMenu.kt: satır görünümü örnek alınır
- app/src/main/java/com/mygtech/mygtv/MainActivity.kt: `apps`, `guard`, `open`, kart açma işlevi
- app/src/main/AndroidManifest.xml: gerekirse `queries`
- app/src/test/java/com/mygtech/mygtv/AramaTest.kt: yeni
- README.md: arama

## Yapılacak
- Yazı değişince kutunun altında, kutu genişliğinde (en az 280dp) liste açılır. Liste odağı çalmaz, yazmaya devam edilir; aşağı ilk satıra iner, ilk satırda yukarı ve Geri kutuya döner.
- Satırlar: en çok 4 eşleşen uygulama, sonra "YouTube'da ara", "Orbit'te ara", "Tüm TV'de ara". Kurulu olmayan ya da intent'i açılamayan satır gösterilmez.
- Eşleşme: Türkçe büyük/küçük harf, ş-s ı-i ğ-g ü-u ö-o ç-c eşit; adı onunla başlayan önce, sonra kelime başı, sonra içinde geçen.
- Uygulama açılışı kartla aynı yoldan: PIN kilidi (`guard`) korunur.
- YouTube (`com.google.android.youtube.tv`) ve Orbit (`com.mygtech.orbit`): `ACTION_VIEW`, paket belirtilerek; YouTube results adresi ve Google arama adresi, metin URL kodlanır.
- Klavyede Ara: adı tam eşleşen uygulama varsa onu, yoksa YouTube'da arar; o da yoksa sistem araması.
- Aranan metin kaydedilmez, loga yazılmaz. Liste `onPause`ta kapanır.

## Kabul
- Test: Türkçe harf eşleşmesi, sıralama, 4 sınırı, adres kodlama, boş metin.

## Verify
`powershell -NoProfile -Command "$env:JAVA_HOME=(Get-ChildItem 'C:\Program Files\Android\openjdk' -Directory | Sort-Object Name | Select-Object -Last 1).FullName; .\gradlew.bat -q :app:testDebugUnitTest :app:assembleRelease"`


## Result (2027-01-01 22:07, sonnet)
Local build: 

Yazarken arama kutusunun altında sonuç listesi açılıyor; kodu yazdım ama derleme ve testleri çalıştıramadım. Verify komutu "nested PowerShell" gerekçesiyle reddedildi, doğrudan `gradlew` çağrısı da onay istedi. Kumanda ve klavye davranışı donanimda dogrulanmadi.
STATUS: SUCCESS
Files changed: `app/src/main/java/com/mygtech/mygtv/Arama.kt` (yeni), `app/src/main/java/com/mygtech/mygtv/AramaKutusu.kt`, `app/src/main/java/com/mygtech/mygtv/MainActivity.kt`, `app/src/main/AndroidManifest.xml`, `app/src/test/java/com/mygtech/mygtv/AramaTest.kt` (yeni), `README.md`
Build/Test: not run
Remaining: Derleme ve testler runner'da doğrulanmalı. Odak geçişleri, klavye açıkken listenin görünümü ve YouTube/Orbit intent'leri donanimda dogrulanmadi.
