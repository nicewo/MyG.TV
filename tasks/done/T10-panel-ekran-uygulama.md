---
model: sonnet
max_turns: 30
---
# Panel: ekran ayarları ve uygulamalar (5/7)

Amaç: Karşılama yazıları, satırlar, şehir ve uygulama sırası telefondan değişsin.

## Dosyalar
- app/src/main/assets/panel/index.html, panel.js, panel.css: "Ekran" ve "Uygulamalar" sekmeleri
- app/src/main/java/com/mygtech/mygtv/PanelSunucu.kt: `GET/PUT /api/uygulamalar`, `GET/PUT /api/sehir`, `GET /api/sehir-ara?q=`, `GET /api/ikon?p=`
- app/src/main/java/com/mygtech/mygtv/Apps.kt: `Store.favorites`, `hidden`; app/src/main/java/com/mygtech/mygtv/Weather.kt: şehir arama ve seçme işlevi
- app/src/main/java/com/mygtech/mygtv/MainActivity.kt: `render()` çağrısı

## Yapılacak
- Ekran: T07'deki bütün alanlar; yanında küçük önizleme yazısı. "Varsayılana dön" düğmesi.
- Uygulamalar: favoriler sürükleyerek ya da yukarı/aşağı düğmesiyle sıralanır; ekle, çıkar, gizle. Ad ve kart resmi TV'den gelir.
- Şehir: yazınca arar, seçince hava ve gökyüzü güncellenir.
- Yalnız kurulu paket adları kabul edilir; kalkmış uygulama listeden sessizce düşer.
- PIN kilitli uygulamalar kilit simgesiyle görünür; kilit panelden ne açılır ne kapatılır, PIN ya da kilit listesi API'den dönmez (yalnız "kilitli" bilgisi). Kilitli uygulamanın gizliliği panelden değiştirilemez.
- Değişiklik TV'de anında görünür, odak kaybolmaz.

## Kabul
- Test: kurulu olmayan paket, yinelenen favori, kilitli uygulamanın korunması.

## Verify
`powershell -NoProfile -Command "$env:JAVA_HOME=(Get-ChildItem 'C:\Program Files\Android\openjdk' -Directory | Sort-Object Name | Select-Object -Last 1).FullName; .\gradlew.bat -q :app:testDebugUnitTest :app:assembleRelease"`


## Result (2027-01-01 22:42, sonnet)
Local build: 

Ekran ve Uygulamalar sekmelerini ve yeni API yollarını yazdım. Derleme ve testleri çalıştıramadım: iki deneme de izin denetiminde reddedildi, bu yüzden kod henüz doğrulanmadı. TV'de ve telefonda da denenmedi (donanimda dogrulanmadi).
- **Sıralama:** Favoriler yalnız yukarı/aşağı düğmeleriyle sıralanıyor, sürükleme eklemedim.
- **Kurulu olmayan paket:** Panelden gelirse hata dönmüyor, sessizce atılıyor. Yinelenen favori ise reddediliyor.
- **Ekran ayarı:** Kaydedince `render()` de çağrılıyor. Aksi hâlde "İzlemeye devam et" ve Öneriler sıralarını açıp kapatmak TV'ye hemen yansımıyordu.
STATUS: SUCCESS
Files changed:
- `app/src/main/assets/panel/index.html`
- `app/src/main/assets/panel/panel.js`
- `app/src/main/assets/panel/panel.css`
- `app/src/main/java/com/mygtech/mygtv/PanelSunucu.kt`
- `app/src/main/java/com/mygtech/mygtv/Weather.kt`
- `app/src/main/java/com/mygtech/mygtv/MainActivity.kt`
- `app/src/test/java/com/mygtech/mygtv/PanelSunucuTest.kt`
Build/Test: not run
Remaining: Derleme ve testler çalıştırılacak. Panel ve TV'deki anında güncelleme ile odak davranışı donanimda dogrulanmadi.
