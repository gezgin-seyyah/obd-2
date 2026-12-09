package com.obddiag.app.connection

/**
 * Fiziksel tasima katmani (Bluetooth SPP veya Wi-Fi soket). Sadece bayt
 * tasir; komut cercevelemesi [ElmProtocol] icinde yapilir.
 */
interface ObdConnection {
    val isConnected: Boolean
    suspend fun connect()
    suspend fun disconnect()
    suspend fun write(bytes: ByteArray)

    /**
     * ELM "> " prompt karakteri gelene veya [timeoutMs] dolana kadar karakter
     * okur. OBD seri haberlesmesi yari-cift-yonlu (half-duplex) oldugu icin
     * bu fonksiyon asla ayni anda birden fazla komut icin cagrilmamali -
     * cagiran taraf (bkz. ElmProtocol) bunu bir mutex ile senkronize eder.
     */
    suspend fun readUntilPrompt(timeoutMs: Long): String
}

class ObdConnectionException(message: String, cause: Throwable? = null) : Exception(message, cause)
