package com.obddiag.app.history

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Car Scanner tarzi bir "baglanti gecmisi" kaydi: her OBD baglantisi bir
 * "oturum" (session) olarak, baglanti ANINDAKI ve baglanti KAPANIRKENKI
 * ariza kodu (DTC) listeleriyle birlikte kaydedilir. Ayrica o oturumda
 * yapilan her kodlama islemi (onceki/sonraki deger, sonuc) ayri bir kayit
 * olarak tutulur.
 *
 * ONEMLI - BU, KODLAMA YEDEKLEME SISTEMININ YERINI ALMAZ: coding/
 * CodingBackupStore.kt, "geri yukleme" icin SADECE EN SON degeri tutan
 * AYRI bir depodur ve bu dosyadan tamamen bagimsiz calismaya devam eder.
 * Buradaki gunluk sadece EK bir kayit/gecmis katmanidir; coding
 * islemlerinin yedekleme/geri-alma davranisini hic etkilemez - gecmis
 * kaydi her zaman backup/rollback TAMAMLANDIKTAN SONRA, ayri ve
 * "best effort" (basarisiz olursa sessizce yutulan) bir adim olarak
 * yapilir (bkz. coding/SafeCodingWriter.kt).
 *
 * Dosya konumu: <uygulama-dahili-depolama>/diagnostic_history.json
 */
class HistoryStore(context: Context) {

    private val file = File(context.filesDir, "diagnostic_history.json")

    @Synchronized
    fun startSession(
        vin: String?,
        manufacturer: String?,
        adapterId: String?,
        dtcBefore: List<DtcSnapshotEntry>
    ): String {
        val id = "s${System.currentTimeMillis()}"
        val data = loadAll()
        data.sessions.add(
            0,
            HistorySession(
                id = id,
                startTimestampMs = System.currentTimeMillis(),
                endTimestampMs = null,
                vin = vin,
                manufacturer = manufacturer,
                adapterId = adapterId,
                dtcBefore = dtcBefore,
                dtcAfter = null
            )
        )
        while (data.sessions.size > MAX_SESSIONS) data.sessions.removeAt(data.sessions.size - 1)
        writeAll(data)
        return id
    }

    @Synchronized
    fun endSession(sessionId: String, dtcAfter: List<DtcSnapshotEntry>) {
        val data = loadAll()
        val idx = data.sessions.indexOfFirst { it.id == sessionId }
        if (idx >= 0) {
            data.sessions[idx] = data.sessions[idx].copy(
                endTimestampMs = System.currentTimeMillis(),
                dtcAfter = dtcAfter
            )
            writeAll(data)
        }
    }

    @Synchronized
    fun logCodingEvent(entry: CodingEventEntry) {
        val data = loadAll()
        data.codingEvents.add(0, entry)
        while (data.codingEvents.size > MAX_EVENTS) data.codingEvents.removeAt(data.codingEvents.size - 1)
        writeAll(data)
    }

    @Synchronized
    fun listSessions(vin: String?): List<HistorySession> =
        loadAll().sessions.filter { vin == null || it.vin == vin }

    @Synchronized
    fun listCodingEvents(sessionId: String?): List<CodingEventEntry> =
        loadAll().codingEvents.filter { sessionId == null || it.sessionId == sessionId }

    private fun loadAll(): HistoryData {
        if (!file.exists()) return HistoryData(mutableListOf(), mutableListOf())
        return runCatching {
            val root = JSONObject(file.readText())
            val sessionsArray = root.optJSONArray("sessions") ?: JSONArray()
            val eventsArray = root.optJSONArray("codingEvents") ?: JSONArray()
            val sessions = (0 until sessionsArray.length()).mapNotNull {
                runCatching { HistorySession.fromJson(sessionsArray.getJSONObject(it)) }.getOrNull()
            }.toMutableList()
            val events = (0 until eventsArray.length()).mapNotNull {
                runCatching { CodingEventEntry.fromJson(eventsArray.getJSONObject(it)) }.getOrNull()
            }.toMutableList()
            HistoryData(sessions, events)
        }.getOrDefault(HistoryData(mutableListOf(), mutableListOf()))
    }

    private fun writeAll(data: HistoryData) {
        val root = JSONObject()
        val sessionsArray = JSONArray()
        data.sessions.forEach { sessionsArray.put(it.toJson()) }
        val eventsArray = JSONArray()
        data.codingEvents.forEach { eventsArray.put(it.toJson()) }
        root.put("sessions", sessionsArray)
        root.put("codingEvents", eventsArray)
        file.writeText(root.toString())
    }

    private data class HistoryData(
        val sessions: MutableList<HistorySession>,
        val codingEvents: MutableList<CodingEventEntry>
    )

    companion object {
        private const val MAX_SESSIONS = 100
        private const val MAX_EVENTS = 500
    }
}

/** Bir OBD baglanti oturumu: baglanti aninda ve kapanirken ariza kodu durumu. */
data class HistorySession(
    val id: String,
    val startTimestampMs: Long,
    val endTimestampMs: Long?,
    val vin: String?,
    val manufacturer: String?,
    val adapterId: String?,
    val dtcBefore: List<DtcSnapshotEntry>,
    val dtcAfter: List<DtcSnapshotEntry>?
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("startTimestampMs", startTimestampMs)
        put("endTimestampMs", endTimestampMs ?: JSONObject.NULL)
        put("vin", vin ?: "")
        put("manufacturer", manufacturer ?: "")
        put("adapterId", adapterId ?: "")
        put("dtcBefore", JSONArray().apply { dtcBefore.forEach { put(it.toJson()) } })
        put(
            "dtcAfter",
            dtcAfter?.let { list -> JSONArray().apply { list.forEach { put(it.toJson()) } } } ?: JSONObject.NULL
        )
    }

    companion object {
        fun fromJson(json: JSONObject): HistorySession {
            val beforeArray = json.optJSONArray("dtcBefore") ?: JSONArray()
            val before = (0 until beforeArray.length()).mapNotNull {
                runCatching { DtcSnapshotEntry.fromJson(beforeArray.getJSONObject(it)) }.getOrNull()
            }
            val afterArray = json.optJSONArray("dtcAfter")
            val after = afterArray?.let { arr ->
                (0 until arr.length()).mapNotNull {
                    runCatching { DtcSnapshotEntry.fromJson(arr.getJSONObject(it)) }.getOrNull()
                }
            }
            return HistorySession(
                id = json.optString("id"),
                startTimestampMs = json.optLong("startTimestampMs"),
                endTimestampMs = if (json.isNull("endTimestampMs")) null else json.optLong("endTimestampMs"),
                vin = json.optString("vin", "").ifEmpty { null },
                manufacturer = json.optString("manufacturer", "").ifEmpty { null },
                adapterId = json.optString("adapterId", "").ifEmpty { null },
                dtcBefore = before,
                dtcAfter = after
            )
        }
    }
}

data class DtcSnapshotEntry(val code: String, val status: String) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("code", code)
        put("status", status)
    }

    companion object {
        fun fromJson(json: JSONObject): DtcSnapshotEntry =
            DtcSnapshotEntry(code = json.optString("code"), status = json.optString("status"))
    }
}

/** Tek bir kodlama isleminin gecmisi: onceki/sonraki deger ve sonuc. */
data class CodingEventEntry(
    val sessionId: String,
    val timestampMs: Long,
    val vehicleFamily: String,
    val featureId: String,
    val featureLabel: String,
    val ecuAddress: String,
    val dataIdentifier: String,
    val previousBytesHex: String,
    val newBytesHex: String,
    val result: String,
    val message: String?
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("sessionId", sessionId)
        put("timestampMs", timestampMs)
        put("vehicleFamily", vehicleFamily)
        put("featureId", featureId)
        put("featureLabel", featureLabel)
        put("ecuAddress", ecuAddress)
        put("dataIdentifier", dataIdentifier)
        put("previousBytesHex", previousBytesHex)
        put("newBytesHex", newBytesHex)
        put("result", result)
        put("message", message ?: "")
    }

    companion object {
        fun fromJson(json: JSONObject): CodingEventEntry = CodingEventEntry(
            sessionId = json.optString("sessionId"),
            timestampMs = json.optLong("timestampMs"),
            vehicleFamily = json.optString("vehicleFamily"),
            featureId = json.optString("featureId"),
            featureLabel = json.optString("featureLabel"),
            ecuAddress = json.optString("ecuAddress"),
            dataIdentifier = json.optString("dataIdentifier"),
            previousBytesHex = json.optString("previousBytesHex"),
            newBytesHex = json.optString("newBytesHex"),
            result = json.optString("result"),
            message = json.optString("message", "").ifEmpty { null }
        )
    }
}
