---
model: sonnet
max_turns: 25
---
# Sabit ekran değerleri ayar olsun (2/7)

Amaç: Karşılama yazıları ve ekran öğeleri tek ayar nesnesinden gelsin.

## Dosyalar
- app/src/main/java/com/mygtech/mygtv/Ayarlar.kt: yeni
- app/src/main/java/com/mygtech/mygtv/MainActivity.kt: `heroGreet.text` (161 civarı), satırlar (`addRow`), `onResume`
- app/src/main/java/com/mygtech/mygtv/Saver.kt, app/src/main/java/com/mygtech/mygtv/Sky.kt: yalnız havai fişek ve mahya anahtarının okunduğu yer (grep: `fireworks`, `mahya`)
- app/src/test/java/com/mygtech/mygtv/AyarlarTest.kt: yeni

## Yapılacak
- `Ayarlar` JSON olarak "home" tercihlerinde tek anahtarda durur, eksik alan varsayılanı alır, bilinmeyen alan yok sayılır.
- Alanlar: gece/sabah/gündüz/akşam karşılama yazıları (boşsa bugünküler), "İzlemeye devam et" ve "Öneriler" satırı açık/kapalı, havai fişek, mahya, iftar sayacı açık/kapalı, resim çerçevesi açık/kapalı, resim değişme süresi (dk, varsayılan 30).
- Varsayılanlarla ekran bugünküyle birebir aynıdır.
- Değişiklik için tek yol: `Ayarlar.kaydet(...)` ve dinleyici; launcher açıkken yeniden başlatmadan uygulanır.
- Yazılar en çok 60 karakter, süre 1-1440. PIN ve kilitler bu nesnede yoktur.

## Kabul
- Test: boş, eksik, bozuk JSON; sınırlar; gidiş dönüş.

## Verify
`powershell -NoProfile -Command "$env:JAVA_HOME=(Get-ChildItem 'C:\Program Files\Android\openjdk' -Directory | Sort-Object Name | Select-Object -Last 1).FullName; .\gradlew.bat -q :app:testDebugUnitTest :app:assembleRelease"`
