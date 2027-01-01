package com.mygtech.mygtv

import java.net.URLEncoder

const val YOUTUBE_PAKETI = "com.google.android.youtube.tv"
const val ORBIT_PAKETI = "com.mygtech.orbit"

/** Karşılaştırma biçimi: büyük/küçük harf ve Türkçe işaretli harfler eşit sayılır. Cihaz dilinden bağımsız. */
fun sadelestir(metin: String): String = String(CharArray(metin.length) {
    when (val harf = metin[it]) {
        'İ', 'I', 'ı' -> 'i'
        'Ş', 'ş' -> 's'
        'Ğ', 'ğ' -> 'g'
        'Ü', 'ü' -> 'u'
        'Ö', 'ö' -> 'o'
        'Ç', 'ç' -> 'c'
        else -> harf.lowercaseChar()
    }
})

/** 0: adı onunla başlıyor, 1: bir kelimesi onunla başlıyor, 2: içinde geçiyor, null: eşleşmiyor. */
private fun derece(ad: String, aranan: String): Int? {
    var yer = ad.indexOf(aranan)
    if (yer < 0) return null
    if (yer == 0) return 0
    while (yer > 0) {
        if (!ad[yer - 1].isLetterOrDigit()) return 1
        yer = ad.indexOf(aranan, yer + 1)
    }
    return 2
}

/** En iyi eşleşenler önce; aynı derecedekiler listedeki sırasını korur. */
fun <T> eslesenler(liste: List<T>, metin: String, ad: (T) -> String, sinir: Int = 4): List<T> {
    val aranan = sadelestir(metin.trim())
    if (aranan.isEmpty()) return emptyList()
    return liste.mapNotNull { oge -> derece(sadelestir(ad(oge)), aranan)?.let { it to oge } }
        .sortedBy { it.first }
        .take(sinir)
        .map { it.second }
}

/** Adı yazılanla tam aynı olan. */
fun <T> tamEslesen(liste: List<T>, metin: String, ad: (T) -> String): T? {
    val aranan = sadelestir(metin.trim())
    if (aranan.isEmpty()) return null
    return liste.firstOrNull { sadelestir(ad(it).trim()) == aranan }
}

fun youtubeAdresi(metin: String): String = "https://www.youtube.com/results?search_query=" + kodla(metin)

fun googleAdresi(metin: String): String = "https://www.google.com/search?q=" + kodla(metin)

private fun kodla(metin: String) = URLEncoder.encode(metin, "UTF-8")
