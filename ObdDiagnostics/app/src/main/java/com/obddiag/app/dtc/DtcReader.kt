package com.obddiag.app.dtc

import com.obddiag.app.connection.ElmProtocol

/**
 * Standart OBD-II servisleri uzerinden arac ariza kodlarini (DTC) okur ve
 * siler. Mode 03 = kayitli (onaylanmis) kodlar, Mode 07 = bekleyen kodlar,
 * Mode 0A = kalici kodlar (Mode 04 ile silinemez), Mode 04 = tum kodlari
 * sil ve ariza lambasini (MIL) kapat.
 */
class DtcReader(private val protocol: ElmProtocol) {

    suspend fun readStored(): List<DtcCode> = readCodes("03", DtcStatus.STORED)
    suspend fun readPending(): List<DtcCode> = readCodes("07", DtcStatus.PENDING)
    suspend fun readPermanent(): List<DtcCode> = readCodes("0A", DtcStatus.PERMANENT)

    /** Mode 04: kayitli/bekleyen kodlari ve MIL'i temizler. Kalici kodlari silmez. */
    suspend fun clearCodes() {
        protocol.sendRaw("04", 5000)
    }

    private suspend fun readCodes(mode: String, status: DtcStatus): List<DtcCode> {
        val rows = protocol.request(mode)
        val codes = mutableListOf<String>()
        for (row in rows) {
            val bytes = stripHeader(row, mode)
            var i = 0
            while (i + 1 < bytes.size) {
                val b1 = bytes[i]
                val b2 = bytes[i + 1]
                if (b1 == 0 && b2 == 0) { i += 2; continue } // dolgu baytlari
                decodeDtc(b1, b2)?.let(codes::add)
                i += 2
            }
        }
        return codes.distinct().map { DtcCode(it, null, status) }
    }

    private fun stripHeader(bytes: List<Int>, mode: String): List<Int> {
        val expectedResponseByte = (mode.toInt(16) + 0x40) and 0xFF
        val idx = bytes.indexOfFirst { it == expectedResponseByte }
        return if (idx >= 0) bytes.drop(idx + 1) else bytes
    }

    private fun decodeDtc(b1: Int, b2: Int): String? {
        if (b1 == 0 && b2 == 0) return null
        val letter = when ((b1 shr 6) and 0x03) {
            0 -> 'P'; 1 -> 'C'; 2 -> 'B'; else -> 'U'
        }
        val firstDigit = (b1 shr 4) and 0x03
        val rest = ((b1 and 0x0F) shl 8) or b2
        return "%c%d%03X".format(letter, firstDigit, rest)
    }
}
