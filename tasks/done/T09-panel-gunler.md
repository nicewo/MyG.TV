---
model: sonnet
max_turns: 30
---
# Panel sayfası ve özel günler (4/7)

Amaç: Telefonda rahat kullanılan panel; özel gün ekle, değiştir, kapat.

## Dosyalar
- app/src/main/assets/panel/index.html, panel.css, panel.js: yeni; çerçeve ve dış bağlantı yok
- app/src/main/java/com/mygtech/mygtv/PanelSunucu.kt: yalnız bu üç dosyanın sunulması
- app/src/main/java/com/mygtech/mygtv/Gunler.kt: öneri fonksiyonunu API'ye açma (`GET /api/oneri?yil=`)

## Yapılacak
- Tasarım: koyu antrasit zemin, mavi #1E90FF, turuncu #FF7A1A; önce telefon (360px), PC'de iki sütun. Sekmeler: Özel günler, Ekran, Uygulamalar, Resimler, Yedek. Bu parçada ilk sekme dolu, diğerleri "yakında" değil, gizli.
- Liste sıradaki günden başlar: ad, tarih, kaç gün kaldığı, açık/kapalı anahtarı. Hazır günler işaretli; değiştirileni "Hazır hâline döndür" geri alır.
- Form: ad, tarih, "her yıl", süre, ekrandaki yazı, minare ışık yazısı, havai fişek. Doğum günü ve evlilik yıldönümü için hazır şablon; yaş/yıl sayısı yazıya `{n}` ile girer.
- Mahya yazısında yalnız `Mahya` yazı tipindeki harfler kabul edilir, uymayanı söyler.
- Listede olmayan yıllar için "Tarihleri öner": sonuç "tahmini, Diyanet takviminden kontrol et" uyarısıyla gelir, tek tek onaylanır.
- Kaydedince TV anında güncellenir, sayfada "TV'ye kaydedildi" çıkar. Bağlantı koparsa veri kaybolmaz, "TV'den QR'ı yeniden aç" der.
- Kullanıcı metni her yerde `textContent` ile yazılır.

## Kabul
- `{n}` hesabı ve öneri onayı birim testli.

## Verify
`powershell -NoProfile -Command "$env:JAVA_HOME=(Get-ChildItem 'C:\Program Files\Android\openjdk' -Directory | Sort-Object Name | Select-Object -Last 1).FullName; .\gradlew.bat -q :app:testDebugUnitTest :app:assembleRelease"`


## Result (2027-01-01 22:39, sonnet)
Local build: 

Panelin "Özel günler" sekmesi yazıldı. Derleme ve testler izin gerektirdiği için çalıştırılamadı; panel tarayıcıda ve TV'de de denenmedi (donanimda dogrulanmadi).
Görevdeki dosya listesinin dışına çıktığım yerler:
- **`{n}` hesabı:** kayda doğum ya da evlilik yılını tutan `bas` alanı eklendi. Yazıya yerleştirme için `Din.kt` değişti.
- **Dosya sunumu:** panel dosyalarının okunması için `MainActivity.kt` içinde bir satır değişti.
- **Yeni API yolu:** "Hazır hâline döndür" için `GET /api/hazir` eklendi.
- **Mahya harfleri:** panelde uyarı veriliyor, TV tarafında da uymayan kayıt reddediliyor. `Ğ`, `Ö`, `F`, `J`, `P` ve rakamlar yazı tipinde yok.
STATUS: SUCCESS
Files changed: app/src/main/assets/panel/index.html, panel.css, panel.js; PanelSunucu.kt, Gunler.kt, Din.kt, MainActivity.kt; PanelSunucuTest.kt, GunlerTest.kt
Build/Test: not run
Remaining: derleme/test çalıştırılmalı; panel telefonda ve TV'de denenmedi (donanimda dogrulanmadi); kullanıcının eklediği günü silme yok, yalnız kapatılabiliyor (görevde istenmemişti)
