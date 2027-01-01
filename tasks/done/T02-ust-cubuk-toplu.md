---
model: sonnet
max_turns: 25
---
# Üst çubuk sadeleşsin: kaynak menüsü ve dişli

Amaç: HDMI, Ağ ve Ayarlar yazıları yerine üç simge dursun: Kaynak, Ara, Dişli.

## Dosyalar
- app/src/main/java/com/mygtech/mygtv/MainActivity.kt: `buildTopBar()` (290-340), `hdmiInputs()` (408), `guard`, `lockMenu`, `open` (yalnız kullan)
- app/src/main/java/com/mygtech/mygtv/Ui.kt: `Pill` yanına `SimgeDugme`
- app/src/main/java/com/mygtech/mygtv/AcilirMenu.kt: yeni
- README.md: satır 14-15

## Yapılacak
- `SimgeDugme`: 36dp yuvarlak, renkler `Pill` ile aynı (odakta beyaz zemin, koyu simge). Simgeler Canvas ile çizilir: kaynak (ekran + içine giren ok), büyüteç, dişli. `contentDescription`: "Kaynaklar", "Ara", "Ayarlar".
- `AcilirMenu`: düğmenin hemen altında açılan `PopupWindow`; koyu, köşesi 14dp, en az 220dp, satır 44dp, 150 ms'de belirir, ekran dışına taşmaz. İlk satır odakta; yukarı/aşağı gezer, OK seçer, Geri ya da sağ/sol kapatır. Kapanınca odak düğmeye döner. Odak menüden kaçmaz.
- Kaynak menüsü: HDMI girişleri her açılışta yeniden okunur. Ad: `loadCustomLabel`, yoksa `loadLabel`. `getInputState` CONNECTED ise yeşil nokta ve "Bağlı"; bilinmiyorsa bir şey yazma. Bağlı olanlar üstte.
- Seçince bugünkü gibi `guard(input.id)` + passthrough intent; basılı tutunca `lockMenu(ad, input.id)`. PIN kilidi aynen korunur, kilitli satırda kilit simgesi olur.
- Dişli menüsü: "Tüm ayarlar" (ilk sıra), "Ağ ve Wi-Fi".
- HDMI girişi yoksa kaynak düğmesi görünmez. Ara, hava düğmesi, ağ yazısı ve saat yerinde kalır; sol kenar odak kuralı (`nextFocusLeftId`) bozulmaz.
- `onPause`/`onDestroy` açık menüyü kapatır.

## Kabul
- Üst çubukta "HDMI", "Ağ", "Ayarlar" yazılı düğme kalmaz.
- Sıralama ve ad seçimi saf fonksiyon, birim testli.

## Verify
`powershell -NoProfile -Command "$env:JAVA_HOME=(Get-ChildItem 'C:\Program Files\Android\openjdk' -Directory | Sort-Object Name | Select-Object -Last 1).FullName; .\gradlew.bat -q :app:testDebugUnitTest :app:assembleRelease"`


## Result (2027-01-01 21:50, sonnet)
Local build: 

Derleme komutuna izin verilmedi, tekrar denemiyorum. Kod yazıldı; derleme ve testi runner yapacak.
Gerçek TV'de denenmedi (donanimda dogrulanmadi): menünün açılışı, odak gezinmesi, satırda basılı tutma ve HDMI "Bağlı" durumu.
STATUS: SUCCESS
Files changed: `app/src/main/java/com/mygtech/mygtv/AcilirMenu.kt` (yeni), `app/src/main/java/com/mygtech/mygtv/Ui.kt`, `app/src/main/java/com/mygtech/mygtv/MainActivity.kt`, `app/src/test/java/com/mygtech/mygtv/KaynakTest.kt` (yeni), `README.md`
Build/Test: not run (Verify komutu ve doğrudan `gradlew` çağrısı izin almadı)
Remaining: derleme ve birim testleri çalıştırılmadı; TV üzerinde donanimda dogrulanmadi
