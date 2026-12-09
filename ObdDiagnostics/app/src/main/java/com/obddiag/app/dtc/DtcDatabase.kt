package com.obddiag.app.dtc

import android.content.Context
import org.json.JSONObject

/**
 * En yaygin jenerik (P0xxx) kodlar icin paketlenmis cevrimdisi referans -
 * boylece aciklama bir ag istegi beklemeden aninda gorunur. Kapsayici
 * degildir - markaya ozel kodlar (P1xxx ve otesi) ve daha nadir kodlar
 * [DtcLookupHelper]'in internet aramasina duser.
 */
class DtcDatabase private constructor(private val entries: Map<String, String>) {

    fun describe(code: String): String? = entries[code.uppercase()]

    companion object {
        fun loadFromAssets(context: Context): DtcDatabase {
            val json = context.assets.open("dtc_codes.json").bufferedReader().use { it.readText() }
            val obj = JSONObject(json)
            val map = mutableMapOf<String, String>()
            obj.keys().forEach { key -> map[key] = obj.getString(key) }
            return DtcDatabase(map)
        }
    }
}
