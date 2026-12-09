package com.obddiag.app.connection

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Bluetooth yerine TCP soket aciklayan adaptorler icin Wi-Fi tasima katmani.
 * Cogu Wi-Fi ELM327 cihazi varsayilan olarak 192.168.0.10:35000 kullanir,
 * ancak bazi markalar farkli varsayilanlara sahiptir (orn. 192.168.4.1) -
 * bu yuzden host/port kullanicidan alinabilir sekilde birakildi.
 */
class WifiObdConnection(
    private val host: String = "192.168.0.10",
    private val port: Int = 35000
) : ObdConnection {

    private var socket: Socket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null

    override val isConnected: Boolean
        get() = socket?.let { it.isConnected && !it.isClosed } == true

    override suspend fun connect() = withContext(Dispatchers.IO) {
        try {
            val s = Socket()
            s.connect(InetSocketAddress(host, port), 5000)
            socket = s
            input = s.getInputStream()
            output = s.getOutputStream()
        } catch (t: Throwable) {
            throw ObdConnectionException("Wi-Fi baglantisi kurulamadi: $host:$port", t)
        }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        runCatching { input?.close() }
        runCatching { output?.close() }
        runCatching { socket?.close() }
        socket = null; input = null; output = null
    }

    override suspend fun write(bytes: ByteArray) = withContext(Dispatchers.IO) {
        val out = output ?: throw ObdConnectionException("Baglanti yok")
        out.write(bytes)
        out.flush()
    }

    override suspend fun readUntilPrompt(timeoutMs: Long): String = withContext(Dispatchers.IO) {
        val inp = input ?: throw ObdConnectionException("Baglanti yok")
        val sb = StringBuilder()
        withTimeoutOrNull(timeoutMs) {
            while (true) {
                val c = inp.read()
                if (c == -1) break
                val ch = c.toChar()
                if (ch == '>') break
                sb.append(ch)
            }
        }
        sb.toString()
    }
}
