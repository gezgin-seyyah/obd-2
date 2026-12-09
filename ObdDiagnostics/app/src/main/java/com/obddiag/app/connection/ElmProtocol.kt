package com.obddiag.app.connection

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Pratikte tum tuketici OBD-II adaptorlerinin konustugu ELM327 AT-komut
 * dilini konusur - gercek ELM327 cipleri, STN11xx (OBDLink sinifi) cipler
 * ve onlarca marka altinda satilan jenerik klonlar dahil - cunku hepsi ayni
 * yazilim ekosistemiyle (Torque, ScanMaster vb.) uyumlu kalmak zorunda.
 */
class ElmProtocol(private val connection: ObdConnection) {

    data class AdapterInfo(
        val rawId: String,
        val looksLikeStn: Boolean,
        val voltage: String?
    )

    // Seri bir hatta ayni anda sadece bir komut gidebilir.
    private val commandLock = Mutex()

    suspend fun initialize(): AdapterInfo = commandLock.withLock {
        sendLocked("ATZ", 2000)   // reset
        sendLocked("ATE0", 1000)  // yankiyi kapat
        sendLocked("ATL0", 1000)  // linefeed kapat
        sendLocked("ATS0", 1000)  // bosluklari kapat
        sendLocked("ATH0", 1000)  // basliklari kapat - basit bayt ayristirma icin
        val id = sendLocked("ATI", 1500)
        val stnProbe = sendLocked("STI", 1000) // sadece STN cipinde calisir, duzde ELM327'de zararsiz
        sendLocked("ATSP0", 1500) // protokolu otomatik sec
        val voltage = sendLocked("ATRV", 1500)
        AdapterInfo(
            rawId = id.trim(),
            looksLikeStn = stnProbe.contains("STN", ignoreCase = true) || id.contains("STN", ignoreCase = true),
            voltage = voltage.trim().ifBlank { null }
        )
    }

    /** Ham bir AT veya OBD komutu gonderir; adaptorun ham metin yanitini (prompt haric) dondurur. */
    suspend fun sendRaw(command: String, timeoutMs: Long = 4000): String =
        commandLock.withLock { sendLocked(command, timeoutMs) }

    private suspend fun sendLocked(command: String, timeoutMs: Long): String {
        connection.write("$command\r".toByteArray(Charsets.US_ASCII))
        return connection.readUntilPrompt(timeoutMs)
    }

    /** Bir Mode/PID istegi gonderir (orn. "0100") ve her yanit satirinin veri baytlarini dondurur. */
    suspend fun request(modeAndPid: String, timeoutMs: Long = 5000): List<List<Int>> {
        val raw = sendRaw(modeAndPid, timeoutMs)
        return raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filterNot {
                it.contains("NO DATA", true) || it.contains("SEARCHING", true) ||
                it.contains("UNABLE", true) || it.contains("ERROR", true) || it.contains("STOPPED", true)
            }
            .mapNotNull(::parseHexBytes)
            .toList()
    }

    private fun parseHexBytes(line: String): List<Int>? {
        val cleaned = line.replace(Regex("[^0-9A-Fa-f]"), "")
        if (cleaned.length < 2 || cleaned.length % 2 != 0) return null
        return cleaned.chunked(2).map { it.toInt(16) }
    }
}
