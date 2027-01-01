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

$('yeniden').addEventListener('click', yukle);
// Yeni QR aynı sekmede açılırsa yalnız # sonrası değişir.
window.addEventListener('hashchange', () => { adrestenAl(); yukle(); });
$('g-kod').addEventListener('input', girisDene);
$('giris').addEventListener('submit', olay => { olay.preventDefault(); girisDene(); });
adrestenAl();
yukle();
