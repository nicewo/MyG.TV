---
model: sonnet
max_turns: 25
---
# Panel: yedek ve belge (7/7)

Amaç: Bütün panel içeriği tek dosyayla yedeklensin, belge güncellensin.

## Dosyalar
- app/src/main/java/com/mygtech/mygtv/Yedek.kt: `Yedek` (sürüm 1 okunmaya devam eder)
- app/src/main/java/com/mygtech/mygtv/PanelSunucu.kt: `GET/POST /api/yedek`
- app/src/main/assets/panel/: "Yedek" sekmesi
- app/src/test/java/com/mygtech/mygtv/YedekTest.kt
- README.md: "Arka plan resmi" bölümü ve özellikler

## Yapılacak
- İndirilen dosya `myg-tv-yedek.json`: özel günler, ekran ayarları, favoriler, gizliler, şehir. PIN, kilit listesi ve panel anahtarı dosyada YOKTUR. Resimler dahil değildir, sayfa bunu söyler.
- Geri yüklerken önce ne değişeceği özetlenir (kaç gün, kaç favori), onaydan sonra hepsi doğrulanıp birlikte yazılır; biri geçersizse hiçbiri yazılmaz.
- Eski QR yedeği (sürüm 1) TV'de ve panelde açılır.
- README: "Telefondan yönet" nasıl açılır, aynı ağ gerekir, 15 dakikada kapanır, trafik yerel ağda şifresizdir. adb ile resim ikinci yol olarak kısaca kalır.

## Kabul
- Test: sürüm 1 okuma, sürüm 2 gidiş dönüş, yarısı bozuk dosyada hiçbir şeyin değişmemesi, PIN'in dosyada olmaması.

## Verify
`powershell -NoProfile -Command "$env:JAVA_HOME=(Get-ChildItem 'C:\Program Files\Android\openjdk' -Directory | Sort-Object Name | Select-Object -Last 1).FullName; .\gradlew.bat -q :app:testDebugUnitTest :app:assembleRelease"`
