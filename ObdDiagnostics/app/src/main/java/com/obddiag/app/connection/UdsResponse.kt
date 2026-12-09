package com.obddiag.app.connection

/**
 * UDS negatif yanitlarini ("7F <servis> <NRC>") ayirt eder. Bu, ECU'nun
 * "bu islem icin guvenlik erisimi (seed/key) gerekiyor" dedigi durumlari
 * sessizce yutup yazma islemini zorlamak yerine, acikca tespit edip
 * durdurmak icin kullanilir - bu uygulamanin hicbir kodlama ozelligi
 * guvenlik erisimini asmaya CALISMAZ; ECU bunu istedigi an islem iptal
 * edilir.
 */
object UdsResponse {
    const val NRC_SECURITY_ACCESS_DENIED = 0x33
    const val NRC_SERVICE_NOT_SUPPORTED = 0x11
    const val NRC_SUB_FUNCTION_NOT_SUPPORTED = 0x12
    const val NRC_CONDITIONS_NOT_CORRECT = 0x22
    const val NRC_REQUEST_OUT_OF_RANGE = 0x31

    data class NegativeResponse(val requestedService: Int, val nrc: Int)

    /** [rows], ElmProtocol.request(...) cagrisinin dondurdugu bayt listeleridir. */
    fun findNegativeResponse(rows: List<List<Int>>): NegativeResponse? {
        for (row in rows) {
            val idx = row.indexOf(0x7F)
            if (idx in row.indices && idx + 2 < row.size) {
                return NegativeResponse(requestedService = row[idx + 1], nrc = row[idx + 2])
            }
        }
        return null
    }
}

/**
 * ECU, yazma islemi icin guvenlik erisimi (seed/key) istedi. Bu uygulama
 * hicbir sekilde guvenlik erisimini asmaya calismaz - bu istisna firlatilip
 * islem orada durur.
 */
class SecurityAccessRequiredException(message: String) : Exception(message)
