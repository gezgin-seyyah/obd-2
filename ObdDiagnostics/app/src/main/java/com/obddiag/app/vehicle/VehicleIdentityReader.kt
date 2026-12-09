package com.obddiag.app.vehicle

import com.obddiag.app.connection.ElmProtocol

data class VehicleIdentity(
    val vin: String?,
    val manufacturer: String?,
    val calibrationId: String?
)

/**
 * Mode 09 (arac bilgisi servisi) uzerinden VIN ve kalibrasyon bilgisini
 * okur. Bu, OBD-II standardinin bir parcasidir ve guvenlik erisimi
 * (seed/key) GEREKTIRMEZ - DTC okuma kadar standarttir. VIN'in ilk 3
 * karakteri (WMI) markayi belirlemek icin kullanilir.
 */
class VehicleIdentityReader(private val protocol: ElmProtocol) {

    suspend fun read(): VehicleIdentity {
        val vin = readVin()
        val calibration = readCalibrationId()
        val manufacturer = vin?.takeIf { it.length >= 3 }?.let { WmiLookup.lookup(it.take(3)) }
        return VehicleIdentity(vin, manufacturer, calibration)
    }

    private suspend fun readVin(): String? {
        val rows = protocol.request("0902", timeoutMs = 6000)
        if (rows.isEmpty()) return null
        // Yanit genelde birden fazla CAN cercevesinden olusur; ELM327 bunlari
        // otomatik birlestirir. Mod/PID/sayac baytlarini atip ASCII araligindaki
        // (0x20-0x7E) baytlari birlestiriyoruz, VIN her zaman 17 karakterdir.
        val asciiBytes = rows.flatten().filter { it in 0x20..0x7E }
        val text = asciiBytes.map { it.toChar() }.joinToString("")
        return when {
            text.length >= 17 -> text.takeLast(17)
            text.isNotBlank() -> text
            else -> null
        }
    }

    private suspend fun readCalibrationId(): String? {
        val rows = protocol.request("0904", timeoutMs = 4000)
        if (rows.isEmpty()) return null
        val asciiBytes = rows.flatten().filter { it in 0x20..0x7E }
        return asciiBytes.map { it.toChar() }.joinToString("").trim().ifBlank { null }
    }
}
