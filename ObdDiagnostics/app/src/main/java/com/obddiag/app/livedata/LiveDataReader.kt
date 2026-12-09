package com.obddiag.app.livedata

import com.obddiag.app.connection.ElmProtocol
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

data class SensorReading(val definition: PidDefinition, val value: Double, val timestampMs: Long)

/**
 * Secilen PID kumesini surekli olarak sorgular ve cozumlenmis okumalari
 * yayinlar. Sadece sabit birkac deger degil, bagli ECU'nun actigi her
 * sensoru gosteren "canli pano" ekrani icin tasarlandi.
 */
class LiveDataReader(private val protocol: ElmProtocol) {

    fun poll(pids: List<PidDefinition>, intervalMs: Long = 500): Flow<SensorReading> = flow {
        while (true) {
            for (def in pids) {
                val rows = protocol.request("01${def.pid}", timeoutMs = 2000)
                val row = rows.firstOrNull()
                if (row != null && row.size > 2) {
                    val data = row.drop(2) // "41 <pid>" basligini at
                    if (data.size >= def.bytesNeeded) {
                        runCatching { def.decode(data) }.getOrNull()?.let { value ->
                            emit(SensorReading(def, value, System.currentTimeMillis()))
                        }
                    }
                }
                delay(50) // PID'ler arasinda adaptorun tamponu rahatlasin diye kisa ara
            }
            delay(intervalMs)
        }
    }
}
