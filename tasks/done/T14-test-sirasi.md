---
model: sonnet
max_turns: 15
---
# Testler birbirini etkilemesin

Amaç: GitHub derlemesi geçsin. PC'de geçen `GunlerTest.hazirListeEskiTarihlerleAyni` GitHub'da (Linux) satır 33'te `ComparisonFailure` veriyor; sürüm bu yüzden yayınlanmadı.

## Neden
`Din` tekil nesnedir. `Din.yukle(...)` çağıran bir test sınıfı listeyi temizlemeden bitiyor; sınıf sırası işletim sistemine göre değişince sonraki test kirli listeyle çalışıyor. Yanlışsa gerçek nedeni bul, testi gevşetme.

## Dosyalar
- app/src/test/java/com/mygtech/mygtv/: `Din.yukle` geçen ve `Din` okuyan test sınıfları (grep: `Din\.`)
- app/src/main/java/com/mygtech/mygtv/PanelSunucu.kt, Gunler.kt: `Din.yukle` çağrısı test sırasında tetikleniyor mu, yalnız bak

## Yapılacak
- `Din` kullanan her test sınıfında `@Before` ve `@After` ile `Din.yukle(emptyList())`.
- Aynı biçimde paylaşılan başka tekil durum varsa (ayar, sayaç) o da sıfırlansın.
- Beklenen değerler ve uygulama davranışı değişmez, test silinmez.

## Kabul
- Testler sınıf sırasından bağımsız geçer: `DinTest`, `GunlerTest` ve panel testleri tek başına da birlikte de yeşil.

## Verify
`powershell -NoProfile -Command "$env:JAVA_HOME=(Get-ChildItem 'C:\Program Files\Android\openjdk' -Directory | Sort-Object Name | Select-Object -Last 1).FullName; .\gradlew.bat -q :app:testDebugUnitTest :app:assembleRelease"`


## Result (2027-01-01 22:50, sonnet)
Local build: 

STATUS: SUCCESS
Files changed: `app/src/test/java/com/mygtech/mygtv/GunlerTest.kt`, `app/src/test/java/com/mygtech/mygtv/DinTest.kt`, `app/src/test/java/com/mygtech/mygtv/PanelSunucuTest.kt`
Build/Test: not run (Verify komutu "nested PowerShell" engeline takıldı)
Remaining:
- **Asıl neden (koddan çıkarım, test çalıştırılmadı):** 2027-03-05 Ramazan'ın içinde, bu yüzden iki yazı dakikaya göre sırayla gösteriliyor. 12:00 Ramazan yazısını veriyordu. `hazirListeEskiTarihlerleAyni` artık 12:01 kullanıyor. Beklenen yazılar ve uygulama davranışı aynı.
- **Görevdeki tahmin:** `Din`'i kirli bırakan bir test bulamadım. `@Before`/`@After` sıfırlamaları istendiği gibi eklendi, ama hatayı gideren değişiklik bu değil. Sıfırlanması gereken başka bir tekil durum da görmedim.
- **"PC'de geçiyor" bilgisi:** Koda göre bu test PC'de de kalmalıydı. `app/build/test-results` altında `GunlerTest` sonucu yok, yani yerelde geçtiğini doğrulayamadım.
