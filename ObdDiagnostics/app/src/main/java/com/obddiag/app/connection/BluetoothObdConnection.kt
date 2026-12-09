package com.obddiag.app.connection

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Klasik Bluetooth (SPP) tasima katmani. "OBD2 Bluetooth adaptoru" olarak
 * satilan cihazlarin buyuk cogunlugunu kapsar - marka ne olursa olsun
 * (ucuz klonlar, OBDLink, Vgate, Veepeak, Kiwi, Foxwell giris/orta seviye
 * vb.) cunku hepsi ayni standart Serial Port Profile soketini ve ayni AT
 * komut dilini konusur.
 */
class BluetoothObdConnection(
    private val device: BluetoothDevice
) : ObdConnection {

    companion object {
        // Neredeyse tum ELM327 sinifi adaptorlerin kullandigi standart SPP UUID.
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null

    override val isConnected: Boolean
        get() = socket?.isConnected == true

    @SuppressLint("MissingPermission") // cagiran taraf BLUETOOTH_CONNECT iznini onceden kontrol etmeli
    override suspend fun connect() = withContext(Dispatchers.IO) {
        try {
            BluetoothAdapter.getDefaultAdapter()?.cancelDiscovery()
            val s = device.createRfcommSocketToServiceRecord(SPP_UUID)
            s.connect()
            socket = s
            input = s.inputStream
            output = s.outputStream
        } catch (t: Throwable) {
            throw ObdConnectionException("Bluetooth baglantisi kurulamadi: ${device.name ?: device.address}", t)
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
