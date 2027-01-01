---
model: sonnet
max_turns: 30
---
# Favori ve ayar yedeği

Amaç: Kaldırıp yeniden kurunca favoriler, sıra, gizlenenler ve şehir geri gelsin.

## Dosyalar
- app/src/main/java/com/mygtech/mygtv/Apps.kt: `Store` sınıfı (favorites, hidden, locked)
- app/src/main/java/com/mygtech/mygtv/Weather.kt: `WeatherSource.city`, prefs "weather"
- app/src/main/java/com/mygtech/mygtv/Yedek.kt: yeni
- app/src/main/java/com/mygtech/mygtv/MainActivity.kt: `showMenu()`
- app/src/test/java/com/mygtech/mygtv/YedekTest.kt: yeni

## Yapılacak
- TV'de ortak depolama bağlı olmayabilir; Belgeler seçicisine güvenme. Yedek kısa koddur: JSON → gzip → Base64 (URL güvenli), ekranda QR kod olarak gösterilir.
- QR için `com.google.zxing:core` güncel kararlı sürümü; başka kütüphane ekleme.
- Geri yükleme: metin kutusuna kod yapıştırma. Kod doğrulanmadan hiçbir ayar değişmez.
- PIN ve kilit listesi yedeğe GİRMEZ; pencerede yazılır.
- Uygulama menüsüne "Yedekle" ve "Geri yükle".

## Kabul
- YedekTest: gidiş-dönüş, bozuk kod reddi, PIN alanı yok.

## Verify
`powershell -NoProfile -Command "$env:JAVA_HOME=(Get-ChildItem 'C:\Program Files\Android\openjdk' -Directory | Sort-Object Name | Select-Object -Last 1).FullName; .\gradlew.bat -q :app:testDebugUnitTest :app:assembleRelease"`
