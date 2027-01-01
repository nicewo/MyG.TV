---
model: sonnet
max_turns: 20
---
# Panele adres yazarak giriş: TV'deki kısa kod

Amaç: QR okutmadan, PC tarayıcısına TV'de yazan adresi girerek panel açılsın. Uzun anahtar elle yazdırılmaz.

## Dosyalar
- app/src/main/java/com/mygtech/mygtv/PanelSunucu.kt: anahtar denetimi, yeni yol `POST /api/giris`
- app/src/main/java/com/mygtech/mygtv/MainActivity.kt: "Telefondan yönet" penceresi
- app/src/main/assets/panel/index.html, panel.js, panel.css: giriş ekranı
- app/src/test/java/com/mygtech/mygtv/PanelSunucuTest.kt

## Yapılacak
- TV penceresi: QR, altında büyük yazıyla kısa adres (`192.168.1.128:8127`, anahtarsız), altında "Kod: 482 915". Üç metreden okunur, yazı en az 24sp. Not: "Aynı ağdaki telefon ya da bilgisayarın tarayıcısına yaz".
- QR değişmez: anahtar içinde, kod sorulmaz.
- Adreste anahtar yoksa sayfa tek alan gösterir: 6 haneli kod, sayısal klavye, boşluk kabul edilir, 6. hanede kendisi gönderir.
- `POST /api/giris {"kod":"482915"}`: doğruysa anahtarı döndürür. Kod her açılışta `SecureRandom` ile yenilenir, anahtarla birlikte ölür.
- Toplam 5 yanlışta kod yenilenir ve TV'de yenisi görünür, sayfa "Kod değişti, TV'ye bak" der. Host denetimi bu yolda da geçerlidir.
- Sayfa anahtarı `sessionStorage`da tutar ve adres çubuğundan siler (`history.replaceState`); sayfa yenilenince yeniden kod istemez. 401 gelirse giriş ekranına döner.

## Kabul
- Test: doğru kod, yanlış kod, 5 yanlıştan sonra eski kodun geçersizliği, kapanınca anahtarın geçersizliği.

## Verify
`powershell -NoProfile -Command "$env:JAVA_HOME=(Get-ChildItem 'C:\Program Files\Android\openjdk' -Directory | Sort-Object Name | Select-Object -Last 1).FullName; .\gradlew.bat -q :app:testDebugUnitTest :app:assembleRelease"`
