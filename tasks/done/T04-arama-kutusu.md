---
model: sonnet
max_turns: 22
---
# Üst çubukta arama kutusu (1/2)

Amaç: Büyüteç ve yazı alanı tek parça arama kutusu olsun. Sağdaki sıra: arama kutusu, Kaynak, Dişli, saat.

## Dosyalar
- app/src/main/java/com/mygtech/mygtv/AramaKutusu.kt: yeni
- app/src/main/java/com/mygtech/mygtv/MainActivity.kt: `buildTopBar()` (grep: `Simge.ARA`, `sourceButton`), `onBackPressed`, `open`
- app/src/main/java/com/mygtech/mygtv/Ui.kt: `SimgeDugme`, `SimgeResmi`, `Simge.ARA` (yalnız kullan)

## Yapılacak
- Kutu: 36dp yükseklik, 260dp genişlik, tam yuvarlak; solda büyüteç, sağında "Ara" ipuçlu tek satır `EditText`. Renkler `SimgeDugme` ile aynı: normalde yarı saydam, odakta beyaz zemin ve koyu yazı. Büyüteç ayrı odak almaz, kutu tek odak durağıdır.
- Dar ekranda taşarsa kutu 160dp'ye kadar daralır; hava düğmesi, ağ yazısı ve saat kırpılmaz. HDMI yokken de düzen bozulmaz.
- Kutuya gelince klavye AÇILMAZ (`showSoftInputOnFocus=false`); OK ya da fare tıklaması açar. Telefon kumandasından gelen tuş ve yazı doğrudan kutuya girer.
- Klavye kapalıyken sol/sağ komşu düğmeye geçer; yazı varsa imleç önce metnin ucuna gider. Aşağı her zaman kartlara iner.
- Klavyedeki Ara (`IME_ACTION_SEARCH`) ve Enter: yazı varsa `ara(metin)`, boşsa bugünkü `android.search.action.GLOBAL_SEARCH`.
- `ara(metin)` şimdilik aynı intent'i `SearchManager.QUERY` ile açar; sonraki parça değiştirecek.
- Geri: klavye açıksa kapatır, sonra yazıyı siler, sonra bugünkü davranış. Başka uygulamadan dönünce kutu boşalır.

## Kabul
- Ayrı büyüteç düğmesi kalmaz; açılışta odak yine ilk karttadır.

## Verify
`powershell -NoProfile -Command "$env:JAVA_HOME=(Get-ChildItem 'C:\Program Files\Android\openjdk' -Directory | Sort-Object Name | Select-Object -Last 1).FullName; .\gradlew.bat -q :app:testDebugUnitTest :app:assembleRelease"`


## Result (2027-01-01 22:05, sonnet)
Local build: 

Kodu yazdım; build'i çalıştırmayı denedim ama izin verilmedi, bu yüzden raporu derlenmemiş olarak veriyorum.
STATUS: SUCCESS
Files changed: `app/src/main/java/com/mygtech/mygtv/AramaKutusu.kt` (yeni), `app/src/main/java/com/mygtech/mygtv/MainActivity.kt`
Build/Test: not run (Verify komutu iç içe PowerShell olduğu için reddedildi, doğrudan `gradlew` çağrısı da onay istedi)
Remaining: Klavyenin yalnız OK/tıklamayla açılması, telefon kumandasından yazı girişi, geri tuşu sırası ve dar ekran/HDMI'sız düzen donanimda dogrulanmadi. Proje eski tip `.csproj` kullanmadığı için dosya kaydı gerekmedi.
