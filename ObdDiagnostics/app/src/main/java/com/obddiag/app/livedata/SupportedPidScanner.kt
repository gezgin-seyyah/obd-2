package com.obddiag.app.livedata

import com.obddiag.app.connection.ElmProtocol

/**
 * Mode 01'in 00/20/40/60... PID'lerinin her biri, bir sonraki 32 PID'den
 * hangilerinin bagli ECU tarafindan gercekten desteklendigini gosteren 4
 * baytlik bir bit maskesi dondurur. Bu sayede canli-veri ekrani aracin
 * desteklemedigi bir PID'i hic sormaz.
 */
class SupportedPidScanner(private val protocol: ElmProtocol) {

    suspend fun scanSupportedPids(): Set<String> {
        val supported = mutableSetOf<String>()
        var base = 0x00
        while (true) {
            val rows = protocol.request("01%02X".format(base))
            val row = rows.firstOrNull() ?: break
            // Yanit: 41 <pid> <4 bayt maske>; "41 xx" basligini atiyoruz.
            val maskBytes = row.drop(2)
            if (maskBytes.size < 4) break
            var bitmask = 0L
            for (byte in maskBytes.take(4)) bitmask = (bitmask shl 8) or byte.toLong()
            var supportsNextBlock = false
            for (bit in 0 until 32) {
                val pidNumber = base + bit + 1
                val isSupported = (bitmask shr (31 - bit)) and 1L == 1L
                if (isSupported) {
                    supported.add("%02X".format(pidNumber))
                    if (bit == 31) supportsNextBlock = true // bit 31 = bir sonraki blok destekleniyor
                }
            }
            if (!supportsNextBlock) break
            base += 0x20
            if (base > 0xE0) break // guvenlik siniri
        }
        return supported
    }
}
