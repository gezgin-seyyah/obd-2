package com.obddiag.app.livedata

/**
 * Standart (SAE J1979) Mode 01 PID'leri. Herhangi bir jenerik OBD-II
 * adaptoru, bagli ECU'nun destekledigi herhangi birini okuyabilir;
 * [SupportedPidScanner] bagli aracin gercekte hangilerini destekledigini bulur.
 */
data class PidDefinition(
    val pid: String,       // hex, orn. "0C"
    val label: String,
    val unit: String,
    val bytesNeeded: Int,
    val decode: (List<Int>) -> Double
)

object PidCatalog {
    val all: List<PidDefinition> = listOf(
        PidDefinition("04", "Motor yuku", "%", 1) { b -> b[0] * 100.0 / 255.0 },
        PidDefinition("05", "Sogutma suyu sicakligi", "C", 1) { b -> b[0] - 40.0 },
        PidDefinition("0B", "Emme manifoldu basinci", "kPa", 1) { b -> b[0].toDouble() },
        PidDefinition("0C", "Motor devri (RPM)", "rpm", 2) { b -> ((b[0] * 256) + b[1]) / 4.0 },
        PidDefinition("0D", "Arac hizi", "km/h", 1) { b -> b[0].toDouble() },
        PidDefinition("0F", "Emme havasi sicakligi", "C", 1) { b -> b[0] - 40.0 },
        PidDefinition("10", "Hava akis miktari (MAF)", "g/s", 2) { b -> ((b[0] * 256) + b[1]) / 100.0 },
        PidDefinition("11", "Gaz kelebegi pozisyonu", "%", 1) { b -> b[0] * 100.0 / 255.0 },
        PidDefinition("1F", "Motor calisma suresi", "sn", 2) { b -> (b[0] * 256 + b[1]).toDouble() },
        PidDefinition("21", "MIL acikken kat edilen mesafe", "km", 2) { b -> (b[0] * 256 + b[1]).toDouble() },
        PidDefinition("2F", "Yakit seviyesi", "%", 1) { b -> b[0] * 100.0 / 255.0 },
        PidDefinition("33", "Barometrik basinc", "kPa", 1) { b -> b[0].toDouble() },
        PidDefinition("42", "Kontrol modulu voltaji", "V", 2) { b -> ((b[0] * 256) + b[1]) / 1000.0 },
        PidDefinition("46", "Dis ortam sicakligi", "C", 1) { b -> b[0] - 40.0 },
        PidDefinition("5C", "Yag sicakligi", "C", 1) { b -> b[0] - 40.0 },
        PidDefinition("A6", "Toplam kat edilen mesafe (ECU)", "km", 4) { b ->
            ((b[0].toLong() shl 24) or (b[1].toLong() shl 16) or (b[2].toLong() shl 8) or b[3].toLong()) / 10.0
        }
        // Kapsayici degildir - baska J1979 PID'leri (O2 sensor banklari, yakit
        // trimleri, EGR vb.) ayni sekilde SAE tablosunu takip ederek eklenebilir.
    )

    fun byPid(pid: String): PidDefinition? = all.find { it.pid.equals(pid, ignoreCase = true) }
}
