package com.obddiag.app.coding

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Her kodlama yazmasindan ONCE, degistirilecek DID'in mevcut (eski) degerini
 * bir JSON veri dosyasina kaydeder - boylece bir sorun oldugunda eski
 * degere geri donulebilir. Bu, hangi marka/model oldugundan BAGIMSIZ, tum
 * CodingProfile uygulamalari tarafindan ortaklasa kullanilan paylasimli bir
 * alt yapidir (bkz. SafeCodingWriter) - yani otomatik yedekleme/geri-alma
 * burada bir kez yazilir, kayitli HER arac modeli icin otomatik calisir.
 *
 * Dosya konumu: <uygulama-dahili-depolama>/coding_backups.json - sadece bu
 * uygulama erisebilir, kullanici dosyaya elle erismez (cihaz dosya
 * yoneticisinden gorulebilir ama baska bir uygulama okuyamaz).
 */
class CodingBackupStore(context: Context) {

    private val file = File(context.filesDir, "coding_backups.json")

    @Synchronized
    fun save(entry: CodingBackupEntry) {
        val all = loadAll().toMutableList()
        // Ayni (vin, ecuAddress, dataIdentifier) icin sadece EN SON yedegi
        // tutuyoruz - boylece "geri yukle" her zaman "bir onceki" degere doner.
        all.removeAll { it.matchesTarget(entry) }
        all.add(0, entry)
        writeAll(all.take(MAX_ENTRIES))
    }

    @Synchronized
    fun find(vin: String?, ecuAddress: String, dataIdentifier: String): CodingBackupEntry? =
        loadAll().firstOrNull {
            it.vin == vin && it.ecuAddress == ecuAddress && it.dataIdentifier == dataIdentifier
        }

    @Synchronized
    fun listAll(vin: String?): List<CodingBackupEntry> =
        loadAll().filter { vin == null || it.vin == vin }

    private fun loadAll(): List<CodingBackupEntry> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText())
            (0 until array.length()).mapNotNull { i ->
                runCatching { CodingBackupEntry.fromJson(array.getJSONObject(i)) }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }

    private fun writeAll(entries: List<CodingBackupEntry>) {
        val array = JSONArray()
        entries.forEach { array.put(it.toJson()) }
        file.writeText(array.toString())
    }

    companion object {
        private const val MAX_ENTRIES = 200
    }
}

/** Bir kodlama ozelliginin yazmadan ONCEKI (eski) degerinin kaydi. */
data class CodingBackupEntry(
    val vin: String?,
    val vehicleFamily: String,
    val ecuAddress: String,
    val dataIdentifier: String,
    val featureId: String,
    val featureLabel: String,
    val previousBytesHex: String,
    val timestampMs: Long
) {
    fun matchesTarget(other: CodingBackupEntry): Boolean =
        vin == other.vin && ecuAddress == other.ecuAddress && dataIdentifier == other.dataIdentifier

    fun previousBytes(): List<Int> =
        previousBytesHex.chunked(2).map { it.toInt(16) }

    fun toJson(): JSONObject = JSONObject().apply {
        put("vin", vin ?: "")
        put("vehicleFamily", vehicleFamily)
        put("ecuAddress", ecuAddress)
        put("dataIdentifier", dataIdentifier)
        put("featureId", featureId)
        put("featureLabel", featureLabel)
        put("previousBytesHex", previousBytesHex)
        put("timestampMs", timestampMs)
    }

    companion object {
        fun fromJson(json: JSONObject): CodingBackupEntry = CodingBackupEntry(
            vin = json.optString("vin", "").ifEmpty { null },
            vehicleFamily = json.optString("vehicleFamily"),
            ecuAddress = json.optString("ecuAddress"),
            dataIdentifier = json.optString("dataIdentifier"),
            featureId = json.optString("featureId"),
            featureLabel = json.optString("featureLabel"),
            previousBytesHex = json.optString("previousBytesHex"),
            timestampMs = json.optLong("timestampMs")
        )
    }
}
