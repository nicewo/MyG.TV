---
model: sonnet
max_turns: 30
---
# Panel: aile resimleri (6/7)

Amaç: Resimler telefondan yüklensin, çerçevede sırayla değişsin. adb gerekmesin.

## Dosyalar
- app/src/main/java/com/mygtech/mygtv/Resimler.kt: yeni; saklama, sıra, küçük resim
- app/src/main/java/com/mygtech/mygtv/MainActivity.kt: `personalPicture()` (302) ve kullanıldığı yer (262)
- app/src/main/java/com/mygtech/mygtv/Saver.kt: `picture` (49)
- app/src/main/java/com/mygtech/mygtv/PanelSunucu.kt: `GET /api/resimler`, `POST /api/resim`, `PUT /api/resim-sira`, `DELETE /api/resim?id=`
- app/src/main/assets/panel/: "Resimler" sekmesi

## Yapılacak
- Tarayıcı resmi göndermeden önce 16:9 kırptırır (sürükle, yakınlaştır) ve en çok 1920x1080 JPEG/WebP yapar; konum gibi EXIF bilgisi böylece silinir.
- TV gövdeyi en çok 6 MB kabul eder, önce boyutunu okur (`inJustDecodeBounds`), çözüp kendisi yeniden WebP kaydeder. Resim olmayan dosya reddedilir. En çok 30 resim.
- `filesDir/resimler/` altında durur; dosya adını TV üretir, istemciden yol alınmaz. Var olan `wallpaper.webp` ilk resim olarak taşınır, adb yolu çalışmaya devam eder.
- Çerçeve T07'deki süreyle yumuşak geçişle değişir; zemin rengi yeni resme göre yenilenir. Ekran koruyucu aynı listeyi kullanır. Bellekte en çok iki büyük resim durur.
- Resme isteğe bağlı ay-gün verilir; o gün yalnız o resim(ler) görünür.
- Silmeden önce sayfa sorar. Resim yoksa bugünkü boş davranış.

## Kabul
- Test: sıra, güne özel seçim, 30 sınırı, kötü id (`../`).

## Verify
`powershell -NoProfile -Command "$env:JAVA_HOME=(Get-ChildItem 'C:\Program Files\Android\openjdk' -Directory | Sort-Object Name | Select-Object -Last 1).FullName; .\gradlew.bat -q :app:testDebugUnitTest :app:assembleRelease"`
