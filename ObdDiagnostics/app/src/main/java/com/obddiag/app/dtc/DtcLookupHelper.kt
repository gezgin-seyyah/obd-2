package com.obddiag.app.dtc

import android.content.Intent
import android.net.Uri

/**
 * Bir DTC icin insan tarafindan okunabilir aciklama bulur: once paketlenmis
 * yerel veritabani (hizli, cevrimdisi), listede olmayan her sey icin de
 * kullanicinin tek dokunusla acabilecegi bir arama motoru sorgusu olusturur.
 * Uygulama herhangi bir arama motorunun veya forumun icerigini kazimaz veya
 * yeniden dagitmaz - sadece tarayiciyi hazir bir sorguyla acar.
 */
class DtcLookupHelper(
    private val localDb: DtcDatabase
) {
    fun describe(code: String): String =
        localDb.describe(code) ?: "Yerel veritabaninda kayitli degil - internetten arayin."

    fun buildSearchIntent(code: String, vehicleContext: String? = null): Intent {
        val query = buildString {
            append(code)
            append(" ariza kodu anlami")
            if (!vehicleContext.isNullOrBlank()) {
                append(" ")
                append(vehicleContext) // orn. "VW Golf 1.6 TDI 2014"
            }
        }
        val uri = Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))
        return Intent(Intent.ACTION_VIEW, uri)
    }
}
