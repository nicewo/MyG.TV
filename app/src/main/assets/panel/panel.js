'use strict';

const KOPTU = "Bağlantı koptu. TV'de \"Telefondan yönet\"i yeniden aç.";
const ANAHTAR = 'myg-anahtar';
const HARFLER = 'ABCDEGHIKLMNORSTUVYZÇŞİÜ '; // Mahya yazı tipi (Din.kt)
const TASLAK = 'myg-taslak';
const $ = id => document.getElementById(id);

let liste = [];
let hazir = new Map();
let oneriler = [];
let temel = null; // formda düzenlenen kayıt
let mesgul = false;

function ogesi(tur, metin, sinif) {
  const e = document.createElement(tur);
  if (metin !== undefined) e.textContent = metin;
  if (sinif) e.className = sinif;
  return e;
}

function dugme(metin, tikla) {
  const b = ogesi('button', metin);
  b.type = 'button';
  b.addEventListener('click', tikla);
  return b;
}

function durum(metin, hata) {
  const p = $('durum');
  p.textContent = metin;
  p.className = hata ? 'hata' : '';
  p.hidden = !metin;
}

let anahtar = '';
try { anahtar = sessionStorage.getItem(ANAHTAR) || ''; } catch (e) { /* depolama kapalı */ }

function anahtarYaz(yeni) {
  anahtar = yeni;
  try { sessionStorage.setItem(ANAHTAR, yeni); } catch (e) { /* depolama kapalı */ }
}

/* QR'daki anahtar saklanır ve adres çubuğundan silinir. */
function adrestenAl() {
  if (!location.hash.slice(1)) return;
  anahtarYaz(location.hash.slice(1));
  history.replaceState(null, '', location.pathname);
}

function girisGoster() {
  anahtarYaz('');
  durum('');
  $('icerik').hidden = true;
  $('yeniden').hidden = true;
  $('giris').hidden = false;
  $('g-kod').focus();
}

async function api(yontem, yol, govde) {
  const iptal = new AbortController();
  const sure = setTimeout(() => iptal.abort(), 8000);
  let yanit, veri;
  try {
    yanit = await fetch(yol, { method: yontem, body: govde, signal: iptal.signal, headers: { 'X-Anahtar': anahtar } });
    veri = await yanit.json();
  } catch (e) {
    throw new Error(KOPTU);
  } finally {
    clearTimeout(sure);
  }
  if (yanit.status === 401) {
    girisGoster();
    throw new Error("TV'deki kodu yazın.");
  }
  if (!yanit.ok) throw new Error(veri.hata || 'İşlem yapılamadı');
  return veri;
}

/* Tarihler saat dilimi kaymasın diye UTC gün olarak hesaplanır. */
function gunu(y, ay, gun) {
  const t = new Date(Date.UTC(y, ay - 1, gun));
  return t.getUTCMonth() === ay - 1 ? t : null;
}

function bugun() {
  const t = new Date();
  return gunu(t.getFullYear(), t.getMonth() + 1, t.getDate());
}

/* Süren ya da sıradaki başlangıç; geçmiş tek seferlik kayıtta null. */
function sonraki(g) {
  const simdi = bugun().getTime();
  const yil = new Date(simdi).getUTCFullYear();
  const yillar = g.yil ? [g.yil] : Array.from({ length: 10 }, (_, i) => yil - 1 + i);
  for (const y of yillar) {
    const t = gunu(y, g.ay, g.gun);
    if (t && t.getTime() + (g.sure - 1) * 86400000 >= simdi) return t;
  }
  return null;
}

const tarihMetni = t => t.toLocaleDateString('tr-TR', { day: 'numeric', month: 'long', year: 'numeric', weekday: 'short', timeZone: 'UTC' });

function kalan(t) {
  if (!t) return 'geçti';
  const n = Math.round((t - bugun()) / 86400000);
  return n < 0 ? 'sürüyor' : n === 0 ? 'bugün' : n === 1 ? 'yarın' : n + ' gün kaldı';
}

const ozet = g => JSON.stringify([g.ad, g.tur, g.ay, g.gun, g.yil ?? null, g.sure, g.yazi, g.mahya ?? null, g.fisek, g.acik, g.tahmini, g.bas ?? null]);
const yerine = g => liste.some(x => x.id === g.id) ? liste.map(x => x.id === g.id ? g : x) : liste.concat(g);

/* Yalnız TV kabul ederse liste değişir. */
async function kaydet(yeni) {
  if (mesgul) return false;
  mesgul = true;
  durum('Kaydediliyor…');
  try {
    liste = await api('PUT', '/api/gunler', JSON.stringify(yeni));
    durum("TV'ye kaydedildi");
    return true;
  } catch (e) {
    durum(e.message, true);
    return false;
  } finally {
    mesgul = false;
    ciz();
  }
}

function satir(g, t) {
  const li = ogesi('li', undefined, 'kart' + (g.acik ? '' : ' kapali'));
  const ust = ogesi('div', undefined, 'ust');
  const ad = ogesi('div');
  ad.append(ogesi('strong', g.ad));
  const asil = hazir.get(g.id);
  const degisti = asil && ozet(asil) !== ozet(g);
  if (asil) ad.append(ogesi('span', degisti ? 'Hazır · değiştirildi' : 'Hazır', 'etiket'));
  if (g.tahmini) ad.append(ogesi('span', 'Tahmini', 'etiket'));

  const anahtar = ogesi('input', undefined, 'anahtar');
  anahtar.type = 'checkbox';
  anahtar.checked = g.acik && !g.tahmini;
  anahtar.setAttribute('aria-label', g.ad + ' açık');
  anahtar.addEventListener('change', async () => {
    const acik = anahtar.checked;
    if (!await kaydet(yerine({ ...g, acik, tahmini: acik ? false : g.tahmini }))) ciz();
  });
  ust.append(ad, anahtar);

  const dugmeler = ogesi('div', undefined, 'dugmeler');
  dugmeler.append(dugme('Düzenle', () => formAc(g, 'Günü değiştir')));
  if (degisti) dugmeler.append(dugme('Hazır hâline döndür', () => kaydet(yerine(asil))));

  const tarih = t || gunu(g.yil, g.ay, g.gun);
  li.append(ust, ogesi('div', tarihMetni(tarih) + ' · ' + kalan(t), 'alt'), dugmeler);
  return li;
}

function ciz() {
  const sirali = liste.map(g => [g, sonraki(g)])
    .filter(([g, t]) => t || !hazir.has(g.id)) // geçmiş hazır günler gösterilmez
    .sort(([, a], [, b]) => (a ? a.getTime() : Infinity) - (b ? b.getTime() : Infinity));
  $('liste').replaceChildren(...sirali.map(([g, t]) => satir(g, t)));
  oneriCiz();
}

function oneriCiz() {
  $('oneri-uyari').hidden = !oneriler.length;
  $('oneriler').replaceChildren(...oneriler.map(o => {
    const li = ogesi('li');
    li.append(ogesi('strong', o.ad), ogesi('div', tarihMetni(gunu(o.yil, o.ay, o.gun)) + ' · ' + o.sure + ' gün', 'alt'));
    if (liste.some(g => g.id === o.id)) li.append(ogesi('span', 'Listede', 'etiket'));
    else li.append(dugme('Onayla', () => kaydet(yerine({ ...o, acik: true, tahmini: false }))));
    return li;
  }));
}

const iki = n => String(n).padStart(2, '0');

function formDegerleri() {
  return {
    ad: $('f-ad').value, tarih: $('f-tarih').value, heryil: $('f-heryil').checked, sure: $('f-sure').value,
    yazi: $('f-yazi').value, mahya: $('f-mahya').value, fisek: $('f-fisek').checked,
  };
}

function formDoldur(kayit, baslik, d) {
  temel = kayit;
  $('form-baslik').textContent = baslik;
  for (const ad of ['ad', 'tarih', 'sure', 'yazi', 'mahya']) $('f-' + ad).value = d[ad];
  $('f-heryil').checked = d.heryil;
  $('f-fisek').checked = d.fisek;
  $('form-hata').textContent = '';
  mahyaDenetle();
  $('form').hidden = false;
}

function formAc(g, baslik, tarihAdi) {
  let tarih = '';
  if (g.ay) {
    const t = sonraki(g);
    let y = g.yil || g.bas || (t ? t.getUTCFullYear() : bugun().getUTCFullYear());
    if (!gunu(y, g.ay, g.gun)) y = 2028; // 29 Şubat
    tarih = y + '-' + iki(g.ay) + '-' + iki(g.gun);
  }
  $('tarih-adi').textContent = tarihAdi || 'Tarih';
  formDoldur(g, baslik, { ad: g.ad, tarih, heryil: !g.yil, sure: g.sure, yazi: g.yazi, mahya: g.mahya || '', fisek: g.fisek });
  $('form').scrollIntoView({ behavior: 'smooth' });
}

function yeniGun(ek, baslik, tarihAdi) {
  const id = 'k-' + Date.now().toString(36) + Math.floor(Math.random() * 1296).toString(36);
  formAc({ id, ad: '', tur: 'aile', sure: 1, yazi: '', mahya: null, fisek: false, acik: true, tahmini: false, ...ek }, baslik, tarihAdi);
}

function mahyaDenetle() {
  const uymayan = [...new Set($('f-mahya').value.toLocaleUpperCase('tr-TR'))].filter(h => !HARFLER.includes(h));
  $('mahya-hata').textContent = uymayan.length ? 'Işık yazısında kullanılamayan karakter: ' + uymayan.join(' ') : '';
  return !uymayan.length;
}

function taslakSil() {
  try { localStorage.removeItem(TASLAK); } catch (e) { /* depolama kapalı */ }
}

function formKapat() {
  temel = null;
  $('form').hidden = true;
  taslakSil();
}

/* Formdan kayıt üretir; hata varsa metin döner. */
function formKaydi() {
  const d = formDegerleri();
  const ad = d.ad.trim();
  const yazi = d.yazi.trim();
  const mahya = d.mahya.trim().toLocaleUpperCase('tr-TR');
  const sure = Number(d.sure);
  const [y, ay, gun] = d.tarih.split('-').map(Number);
  if (!ad) return 'Ad yazın.';
  if (!d.tarih || y < 1900 || y > 2200) return 'Tarih seçin.';
  if (!Number.isInteger(sure) || sure < 1 || sure > 30) return 'Süre 1 ile 30 gün arasında olmalı.';
  if (!mahyaDenetle()) return $('mahya-hata').textContent;
  const sayili = yazi.includes('{n}');
  if (sayili && !d.heryil) return '{n} için "Her yıl" açık olmalı.';
  if (sayili && y > bugun().getUTCFullYear()) return '{n} için tarihe doğum ya da evlilik yılını yazın.';
  if (temel.tur === 'ramazan' && d.heryil) return 'Ramazan her yıl aynı tarihte olmaz; "Her yıl" kapalı olmalı.';
  const g = { ...temel, ad, ay, gun, sure, yazi, fisek: d.fisek, tahmini: false, acik: temel.tahmini ? true : temel.acik };
  delete g.yil;
  delete g.mahya;
  delete g.bas;
  if (mahya) g.mahya = mahya;
  if (!d.heryil) g.yil = y;
  else if (sayili || temel.bas) g.bas = y;
  return g;
}

$('form').addEventListener('input', () => {
  mahyaDenetle();
  try {
    localStorage.setItem(TASLAK, JSON.stringify({ temel, baslik: $('form-baslik').textContent, tarihAdi: $('tarih-adi').textContent, d: formDegerleri() }));
  } catch (e) { /* depolama kapalı */ }
});

$('form').addEventListener('submit', async olay => {
  olay.preventDefault();
  const g = formKaydi();
  $('form-hata').textContent = typeof g === 'string' ? g : '';
  if (typeof g !== 'string' && await kaydet(yerine(g))) formKapat();
});

$('vazgec').addEventListener('click', formKapat);
$('yeni').addEventListener('click', () => yeniGun({}, 'Yeni gün'));
$('dogum').addEventListener('click', () => yeniGun(
  { ad: 'Doğum günü', yazi: 'İyi ki doğdun! {n}. yaşın kutlu olsun', mahya: 'NİCE YILLARA', fisek: true }, 'Doğum günü', 'Doğum tarihi'));
$('evlilik').addEventListener('click', () => yeniGun(
  { ad: 'Evlilik yıldönümü', yazi: '{n}. evlilik yıl dönümümüz kutlu olsun', mahya: 'NİCE YILLARA', fisek: true }, 'Evlilik yıldönümü', 'Evlilik tarihi'));

$('oner').addEventListener('click', async () => {
  $('oner').disabled = true;
  try {
    oneriler = await api('GET', '/api/oneri?yil=' + encodeURIComponent($('oneri-yil').value));
    durum('');
  } catch (e) {
    durum(e.message, true);
  }
  $('oner').disabled = false;
  oneriCiz();
});

async function girisDene() {
  const kod = $('g-kod').value.replace(/\s/g, '');
  if (!/^\d{6}$/.test(kod) || $('g-kod').readOnly) return;
  $('g-kod').readOnly = true;
  $('g-hata').textContent = '';
  try {
    anahtarYaz((await api('POST', '/api/giris', JSON.stringify({ kod }))).anahtar);
    $('giris').hidden = true;
    yukle();
  } catch (e) {
    $('g-hata').textContent = e.message;
  }
  $('g-kod').value = '';
  $('g-kod').readOnly = false;
}

async function yukle() {
  if (!anahtar) return girisGoster();
  $('giris').hidden = true;
  $('yeniden').hidden = true;
  durum('Yükleniyor…');
  try {
    const [gunler, asil] = await Promise.all([api('GET', '/api/gunler'), api('GET', '/api/hazir')]);
    liste = gunler;
    hazir = new Map(asil.map(g => [g.id, g]));
    $('oneri-yil').value = Math.max(...asil.map(g => g.yil || 0)) + 1;
  } catch (e) {
    durum(e.message, true);
    $('yeniden').hidden = !anahtar;
    return;
  }
  durum('');
  $('icerik').hidden = false;
  ciz();
  sekmeYukle();
  try {
    const t = JSON.parse(localStorage.getItem(TASLAK));
    if (t) {
      $('tarih-adi').textContent = t.tarihAdi;
      formDoldur(t.temel, t.baslik, t.d);
    }
  } catch (e) {
    taslakSil();
  }
}

/* Sekmeler: Ekran ve Uygulamalar her açılışta TV'den yeniden okunur. */
let sekme = 'gunler';

async function sekmeYukle() {
  try {
    if (sekme === 'ekran') {
      const [ayar, sehir] = await Promise.all([api('GET', '/api/ayarlar'), api('GET', '/api/sehir')]);
      ayarDoldur(ayar);
      sehirYaz(sehir.ad);
    } else if (sekme === 'uygulamalar') {
      uygulamaCiz(await api('GET', '/api/uygulamalar'));
    } else if (sekme === 'resimler') {
      fotoCiz(await api('GET', '/api/resimler'));
    }
  } catch (e) {
    durum(e.message, true);
  }
}

for (const b of document.querySelectorAll('nav [data-sekme]')) {
  b.addEventListener('click', () => {
    sekme = b.dataset.sekme;
    for (const d of document.querySelectorAll('nav [data-sekme]')) d.classList.toggle('secili', d === b);
    for (const ad of ['gunler', 'ekran', 'uygulamalar', 'resimler', 'yedek']) $(ad).hidden = ad !== sekme;
    durum('');
    if (!$('icerik').hidden) sekmeYukle();
  });
}

/* Yedek: önce özet gösterilir, onaydan sonra aynı metin geri yüklenir. */
let yedekMetni = '';

function yedekKapat() {
  yedekMetni = '';
  $('y-onay').hidden = true;
}

$('y-indir').addEventListener('click', async () => {
  try {
    const veri = await api('GET', '/api/yedek');
    const a = ogesi('a');
    a.href = URL.createObjectURL(new Blob([JSON.stringify(veri)], { type: 'application/json' }));
    a.download = 'myg-tv-yedek.json';
    document.body.append(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(a.href), 10000);
    durum('');
  } catch (e) {
    durum(e.message, true);
  }
});

$('y-dosya').addEventListener('change', () => { $('y-kod').value = ''; yedekKapat(); });
$('y-kod').addEventListener('input', () => { $('y-dosya').value = ''; yedekKapat(); });
$('y-vazgec').addEventListener('click', yedekKapat);

$('y-incele').addEventListener('click', async () => {
  yedekKapat();
  const dosya = $('y-dosya').files[0];
  try {
    const metin = dosya ? await dosya.text() : $('y-kod').value.trim();
    if (!metin) return durum('Dosya seçin ya da kodu yapıştırın', true);
    const o = await api('POST', '/api/yedek-ozet', metin);
    const parcalar = [`${o.favori} favori`, `${o.gizli} gizli uygulama`];
    if (o.gun !== null) parcalar.unshift(`${o.gun} özel gün kaydı`);
    if (o.ayarlar) parcalar.push('ekran ayarları');
    if (o.sehir) parcalar.push(`şehir: ${o.sehir}`);
    $('y-ozet').textContent = `TV'deki şunlar yedektekiyle değiştirilecek: ${parcalar.join(', ')}.`;
    yedekMetni = metin;
    $('y-onay').hidden = false;
    durum('');
  } catch (e) {
    durum(e.message, true);
  }
});

$('y-yukle').addEventListener('click', async () => {
  const metin = yedekMetni;
  yedekKapat();
  try {
    await api('POST', '/api/yedek', metin);
    await yukle();
    durum('Geri yüklendi');
  } catch (e) {
    durum(e.message, true);
  }
});

/* Ekran */
const SELAMLAR = { sabah: 'Günaydın', gunduz: 'İyi günler', aksam: 'İyi akşamlar', gece: 'İyi geceler' };
const ANAHTARLAR = ['devam', 'oneriler', 'fisek', 'mahya', 'sayac', 'cerceve'];
const VARSAYILAN = { sabah: '', gunduz: '', aksam: '', gece: '', devam: true, oneriler: true, fisek: true, mahya: true, sayac: true, cerceve: true, resimDk: 30 };

function onizle() {
  for (const [ad, yazi] of Object.entries(SELAMLAR)) $('o-' + ad).textContent = "TV'de: " + ($('a-' + ad).value.trim() || yazi);
  $('o-resimDk').textContent = 'Resim ' + ($('a-resimDk').value || VARSAYILAN.resimDk) + ' dakikada bir değişir.';
}

function ayarDoldur(a) {
  for (const ad of [...Object.keys(SELAMLAR), 'resimDk']) $('a-' + ad).value = a[ad];
  for (const ad of ANAHTARLAR) $('a-' + ad).checked = a[ad];
  onizle();
}

async function ayarKaydet(ayar) {
  durum('Kaydediliyor…');
  try {
    ayarDoldur(await api('PUT', '/api/ayarlar', JSON.stringify(ayar)));
    durum("TV'ye kaydedildi");
  } catch (e) {
    durum(e.message, true);
  }
}

$('ayar-form').addEventListener('input', onizle);
$('ayar-form').addEventListener('submit', olay => {
  olay.preventDefault();
  const resimDk = Number($('a-resimDk').value);
  if (!Number.isInteger(resimDk) || resimDk < 1 || resimDk > 1440) return durum('Süre 1 ile 1440 dakika arasında olmalı.', true);
  const ayar = { resimDk };
  for (const ad of Object.keys(SELAMLAR)) ayar[ad] = $('a-' + ad).value;
  for (const ad of ANAHTARLAR) ayar[ad] = $('a-' + ad).checked;
  ayarKaydet(ayar);
});
$('varsayilan').addEventListener('click', () => ayarKaydet(VARSAYILAN));

/* Şehir */
let aramaSuresi = 0;
let aramaNo = 0;

function sehirYaz(ad) {
  $('sehir-simdi').textContent = ad ? 'Seçili şehir: ' + ad : 'Şehir seçilmedi.';
}

async function sehirSec(s) {
  try {
    sehirYaz((await api('PUT', '/api/sehir', JSON.stringify(s))).ad);
    $('sehir-ara').value = '';
    $('sehirler').replaceChildren();
    durum("TV'ye kaydedildi");
  } catch (e) {
    durum(e.message, true);
  }
}

$('sehir-ara').addEventListener('input', () => {
  clearTimeout(aramaSuresi);
  const no = ++aramaNo;
  const q = $('sehir-ara').value.trim();
  if (q.length < 2) return $('sehirler').replaceChildren();
  aramaSuresi = setTimeout(async () => {
    try {
      const sonuc = await api('GET', '/api/sehir-ara?q=' + encodeURIComponent(q));
      if (no !== aramaNo) return; // daha yeni bir arama var
      durum('');
      $('sehirler').replaceChildren(...(sonuc.length
        ? sonuc.map(s => dugme(s.ad + (s.ayrinti ? ' · ' + s.ayrinti : ''), () => sehirSec(s)))
        : [ogesi('span', 'Bulunamadı')]));
    } catch (e) {
      if (no === aramaNo) durum(e.message, true);
    }
  }, 500);
});

/* Uygulamalar */
const resimler = new Map(); // paket -> blob adresi sözü
let resimSirasi = Promise.resolve();

/* <img> başlık gönderemez; resimler fetch ile, TV'nin bağlantı sınırı yüzünden tek tek alınır. */
function resimAl(paket) {
  if (!resimler.has(paket)) {
    const soz = resimSirasi.then(async () => {
      const yanit = await fetch('/api/ikon?p=' + encodeURIComponent(paket), { headers: { 'X-Anahtar': anahtar }, signal: AbortSignal.timeout?.(8000) });
      if (!yanit.ok) throw new Error('resim yok');
      return URL.createObjectURL(await yanit.blob());
    });
    resimSirasi = soz.catch(() => { resimler.delete(paket); });
    resimler.set(paket, soz);
  }
  return resimler.get(paket);
}

async function uygulamaKaydet(degisen) {
  if (mesgul) return;
  mesgul = true;
  durum('Kaydediliyor…');
  try {
    uygulamaCiz(await api('PUT', '/api/uygulamalar', JSON.stringify(degisen)));
    durum("TV'ye kaydedildi");
  } catch (e) {
    durum(e.message, true);
  } finally {
    mesgul = false;
  }
}

function uygulamaSatiri(u, dugmeler) {
  const li = ogesi('li', undefined, 'uygulama');
  const img = ogesi('img');
  img.alt = '';
  resimAl(u.paket).then(adres => { img.src = adres; }, () => {});
  const ad = ogesi('strong', (u.kilitli ? '🔒 ' : '') + u.ad);
  if (u.kilitli) ad.append(ogesi('span', 'Kilitli', 'etiket'));
  if (u.gizli) ad.append(ogesi('span', 'Gizli', 'etiket'));
  li.append(img, ad, ...dugmeler);
  return li;
}

function uygulamaCiz({ uygulamalar, favoriler }) {
  const paketle = new Map(uygulamalar.map(u => [u.paket, u]));
  const gizli = uygulamalar.filter(u => u.gizli).map(u => u.paket);
  const tasi = (i, yon) => {
    const yeni = favoriler.slice();
    [yeni[i], yeni[i + yon]] = [yeni[i + yon], yeni[i]];
    uygulamaKaydet({ favoriler: yeni });
  };
  const cikar = p => uygulamaKaydet({ favoriler: favoriler.filter(x => x !== p) });

  $('favoriler').replaceChildren(...favoriler.map((p, i) => {
    const yukari = dugme('↑', () => tasi(i, -1));
    yukari.setAttribute('aria-label', 'Yukarı taşı');
    yukari.disabled = i === 0;
    const asagi = dugme('↓', () => tasi(i, 1));
    asagi.setAttribute('aria-label', 'Aşağı taşı');
    asagi.disabled = i === favoriler.length - 1;
    return uygulamaSatiri(paketle.get(p), [yukari, asagi, dugme('Çıkar', () => cikar(p))]);
  }));

  $('tumu').replaceChildren(...uygulamalar.map(u => {
    const favori = favoriler.includes(u.paket)
      ? dugme('Favorilerden çıkar', () => cikar(u.paket))
      : dugme('Favorilere ekle', () => uygulamaKaydet({ favoriler: favoriler.concat(u.paket) }));
    const gizle = dugme(u.gizli ? 'Göster' : 'Gizle', () => uygulamaKaydet(
      { gizli: u.gizli ? gizli.filter(x => x !== u.paket) : gizli.concat(u.paket) }));
    gizle.disabled = u.kilitli;
    return uygulamaSatiri(u, [favori, gizle]);
  }));
}

/* Resimler */
const AYLAR = ['Ocak', 'Şubat', 'Mart', 'Nisan', 'Mayıs', 'Haziran', 'Temmuz', 'Ağustos', 'Eylül', 'Ekim', 'Kasım', 'Aralık'];
const kucukler = new Map(); // id -> blob adresi sözü

function fotoKucuk(id) {
  if (!kucukler.has(id)) {
    const soz = resimSirasi.then(async () => {
      const yanit = await fetch('/api/resim?id=' + encodeURIComponent(id), { headers: { 'X-Anahtar': anahtar }, signal: AbortSignal.timeout?.(8000) });
      if (!yanit.ok) throw new Error('resim yok');
      return URL.createObjectURL(await yanit.blob());
    });
    resimSirasi = soz.catch(() => { kucukler.delete(id); });
    kucukler.set(id, soz);
  }
  return kucukler.get(id);
}

async function fotoIslem(yontem, yol, govde) {
  if (mesgul) return false;
  mesgul = true;
  durum('Kaydediliyor…');
  try {
    fotoCiz(await api(yontem, yol, govde));
    durum("TV'ye kaydedildi");
    return true;
  } catch (e) {
    durum(e.message, true);
    return false;
  } finally {
    mesgul = false;
  }
}

function secim(ad, ilk, secenekler, deger) {
  const s = ogesi('select');
  s.setAttribute('aria-label', ad);
  s.append(new Option(ilk, ''), ...secenekler.map((metin, i) => new Option(metin, String(i + 1).padStart(2, '0'))));
  s.value = deger;
  return s;
}

function fotoCiz(resimListesi) {
  const sirala = yeni => fotoIslem('PUT', '/api/resim-sira', JSON.stringify(yeni));
  $('r-liste').replaceChildren(...resimListesi.map((r, i) => {
    const li = ogesi('li', undefined, 'uygulama');
    const img = ogesi('img');
    img.alt = 'Resim ' + (i + 1);
    fotoKucuk(r.id).then(adres => { img.src = adres; }, () => {});
    const tasi = (metin, ad, yon) => {
      const b = dugme(metin, () => {
        const yeni = resimListesi.slice();
        [yeni[i], yeni[i + yon]] = [yeni[i + yon], yeni[i]];
        sirala(yeni);
      });
      b.setAttribute('aria-label', ad);
      b.disabled = !resimListesi[i + yon];
      return b;
    };
    const [ay, gun] = r.gun ? r.gun.split('-') : ['', ''];
    const gunSec = secim('Gün', 'Gün', Array.from({ length: 31 }, (_, n) => String(n + 1)), gun);
    const aySec = secim('Ay', 'Ay', AYLAR, ay);
    const tarih = () => {
      if (!gunSec.value !== !aySec.value) return; // ikisi de seçilmeli ya da ikisi de boş olmalı
      const yeniGunu = gunSec.value ? aySec.value + '-' + gunSec.value : null;
      sirala(resimListesi.map(x => (x.id === r.id ? { id: x.id, gun: yeniGunu } : x)));
    };
    gunSec.addEventListener('change', tarih);
    aySec.addEventListener('change', tarih);
    const sil = dugme('Sil', () => {
      if (confirm('Bu resim silinsin mi?')) fotoIslem('DELETE', '/api/resim?id=' + encodeURIComponent(r.id));
    });
    li.append(img, gunSec, aySec, tasi('↑', 'Yukarı taşı', -1), tasi('↓', 'Aşağı taşı', 1), sil);
    return li;
  }));
}

/* 16:9 kırpma: tuvalden yeniden üretilen dosyada konum gibi EXIF bilgisi kalmaz. */
let foto = null; // seçilen resim
let kayma = { x: 0, y: 0 }; // kırpılan alanın merkezi (resim pikseli)
let tutulan = null;

function kirpim() {
  const yakin = Number($('r-yakin').value);
  const en = Math.min(foto.naturalWidth, foto.naturalHeight * 16 / 9) / yakin;
  const boy = en * 9 / 16;
  kayma.x = Math.min(Math.max(kayma.x, en / 2), foto.naturalWidth - en / 2);
  kayma.y = Math.min(Math.max(kayma.y, boy / 2), foto.naturalHeight - boy / 2);
  return [kayma.x - en / 2, kayma.y - boy / 2, en, boy];
}

function fotoCizKirpim() {
  const t = $('r-tuval');
  t.getContext('2d').drawImage(foto, ...kirpim(), 0, 0, t.width, t.height);
}

function kirpmaKapat() {
  foto = null;
  $('kirpma').hidden = true;
  $('r-dosya').value = '';
}

$('r-dosya').addEventListener('change', () => {
  const dosya = $('r-dosya').files[0];
  if (!dosya) return;
  const adres = URL.createObjectURL(dosya);
  const img = new Image();
  img.onload = () => {
    URL.revokeObjectURL(adres);
    foto = img;
    kayma = { x: img.naturalWidth / 2, y: img.naturalHeight / 2 };
    $('r-yakin').value = 1;
    $('kirpma').hidden = false;
    durum('');
    fotoCizKirpim();
  };
  img.onerror = () => {
    URL.revokeObjectURL(adres);
    kirpmaKapat();
    durum('Dosya bir resim değil.', true);
  };
  img.src = adres;
});
$('r-yakin').addEventListener('input', () => { if (foto) fotoCizKirpim(); });
$('r-tuval').addEventListener('pointerdown', o => { tutulan = { x: o.clientX, y: o.clientY }; $('r-tuval').setPointerCapture(o.pointerId); });
$('r-tuval').addEventListener('pointerup', () => { tutulan = null; });
$('r-tuval').addEventListener('pointercancel', () => { tutulan = null; });
$('r-tuval').addEventListener('pointermove', o => {
  if (!tutulan || !foto) return;
  const oran = kirpim()[2] / $('r-tuval').clientWidth;
  kayma.x -= (o.clientX - tutulan.x) * oran;
  kayma.y -= (o.clientY - tutulan.y) * oran;
  tutulan = { x: o.clientX, y: o.clientY };
  fotoCizKirpim();
});
$('r-vazgec').addEventListener('click', kirpmaKapat);
$('r-yukle').addEventListener('click', () => {
  if (!foto) return;
  const alan = kirpim();
  const t = document.createElement('canvas');
  t.width = Math.max(1, Math.round(Math.min(1920, alan[2])));
  t.height = Math.max(1, Math.round(t.width * 9 / 16));
  t.getContext('2d').drawImage(foto, ...alan, 0, 0, t.width, t.height);
  t.toBlob(async veri => {
    if (!veri) return durum('Resim hazırlanamadı.', true);
    if (await fotoIslem('POST', '/api/resim', veri)) kirpmaKapat();
  }, 'image/jpeg', 0.88);
});

$('yeniden').addEventListener('click', yukle);
// Yeni QR aynı sekmede açılırsa yalnız # sonrası değişir.
window.addEventListener('hashchange', () => { adrestenAl(); yukle(); });
$('g-kod').addEventListener('input', girisDene);
$('giris').addEventListener('submit', olay => { olay.preventDefault(); girisDene(); });
adrestenAl();
yukle();
