---
model: sonnet
max_turns: 30
---
# Özel günler koddan veriye (1/7)

Amaç: Özel günler cihazda saklanan, düzenlenebilen bir listeden gelsin; bugünkü davranış aynen kalsın.

## Dosyalar
- app/src/main/java/com/mygtech/mygtv/Gunler.kt: yeni; model, JSON, doğrulama, saklama
- app/src/main/java/com/mygtech/mygtv/Din.kt: `Ozel`, `ramazan`, `list`, `national()`, `soon()`, `next()`, `at()`
- app/src/test/java/com/mygtech/mygtv/GunlerTest.kt: yeni; DinTest.kt bozulmaz
- app/build.gradle.kts: `testImplementation("org.json:json:20240303")`

## Yapılacak
- `OzelGun(id, ad, tur, ay, gun, yil?, sure, yazi, mahya?, fisek, acik)`; tur: kandil, bayram, arefe, anma, ramazan, milli, aile. `yil` null ise her yıl yinelenir.
- Hazır liste Din.kt'deki tarihlerle birebir aynıdır. Dosyada (`filesDir/gunler.json`) yalnız kullanıcının eklediği, değiştirdiği, kapattığı kayıtlar durur; uygulama güncellenince hazır liste yenilenir, kullanıcınınki ezilmez.
- `Din` birleşik listeyi okur; `Din.yukle(...)` ile değişir. Test ve ekran koruyucu dosya yokken hazır listeyle çalışır.
- Bitiş yılından sonrası: Android `IslamicCalendar` (ICU, Umm al-Qura) ile önerilen tarihler üreten ayrı fonksiyon; sonuç "tahmini" işaretlidir ve kullanıcı onaylamadan ekranda GÖSTERİLMEZ. Diyanet takviminden bir gün sapabilir.
- Doğrulama: geçerli tarih (29 Şubat yalnız artık yılda görünür), ad en çok 40, yazı en çok 80, süre 1-30, en çok 200 kayıt. Bozuk dosyada hazır listeye dönülür.

## Kabul
- Test: eski tarihlerin hepsi aynı sonuç, yinelenen aile günü, kapatılan gün, bozuk JSON.

## Verify
`powershell -NoProfile -Command "$env:JAVA_HOME=(Get-ChildItem 'C:\Program Files\Android\openjdk' -Directory | Sort-Object Name | Select-Object -Last 1).FullName; .\gradlew.bat -q :app:testDebugUnitTest :app:assembleRelease"`


## Result (2027-01-01 22:33, sonnet)
Local build: 

Özel gün listesi veriye taşındı; derleme ve test komutlarına izin çıkmadı, bu yüzden çalıştırılmadı. Görev talimatına göre derleme ve testi runner yapacak.
STATUS: SUCCESS
Files changed: `app/src/main/java/com/mygtech/mygtv/Gunler.kt` (yeni), `Din.kt`, `MainActivity.kt` ve `Saver.kt` (açılışta `gunler.json` yükleme), `app/build.gradle.kts`, `app/src/test/java/com/mygtech/mygtv/GunlerTest.kt` (yeni)
Build/Test: not run (iç içe PowerShell komutu reddedildi; doğrudan `.\gradlew.bat` komutu onay istedi)
Remaining: derleme ve testler doğrulanmadı. `IslamicCalendar` ile tarih önerisi donanimda dogrulanmadi (JVM testinde sahte takvim kullanılıyor). "Sıradaki" satırı önceki gibi yalnız dini günleri gösteriyor; aile günleri orada yok.
