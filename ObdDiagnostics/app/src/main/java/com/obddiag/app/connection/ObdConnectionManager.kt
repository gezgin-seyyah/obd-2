package com.obddiag.app.connection

import android.bluetooth.BluetoothDevice
import com.obddiag.app.dtc.DtcReader
import com.obddiag.app.history.DtcSnapshotEntry
import com.obddiag.app.history.HistoryStore
import com.obddiag.app.vehicle.VehicleIdentity
import com.obddiag.app.vehicle.VehicleIdentityReader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

sealed class ConnectionState {
    object Disconnected : ConnectionState()
    object Connecting : ConnectionState()
    data class Connected(
        val adapterInfo: ElmProtocol.AdapterInfo,
        val vehicle: VehicleIdentity?
    ) : ConnectionState()
    data class Failed(val message: String) : ConnectionState()
}

/**
 * Mevcut OBD baglantisinin tek dogruluk kaynagi. UI ekranlari [state]'i okur
 * ve [connectBluetooth]/[connectWifi]/[disconnect] cagirir; baglandiktan
 * sonra DTC okuma, canli veri ve kodlama hep [protocol] uzerinden gider.
 *
 * Baglanti kurulduktan hemen sonra Mode 09 (VIN) de okunur, boylece UI
 * "hangi arac/markaya baglandim" sorusuna cevap verebilir.
 *
 * Her baglanti bir "oturum" olarak [historyStore]'a kaydedilir (Car
 * Scanner tarzi baglanti gecmisi): baglanti ANINDA ve baglanti KAPANIRKEN
 * aracin ariza kodu (DTC) durumu otomatik okunup gecmise yazilir. Bu
 * gunluk, kodlama islemlerinin kendi yedekleme/geri-alma mekanizmasindan
 * ([com.obddiag.app.coding.CodingBackupStore]) TAMAMEN BAGIMSIZDIR - o
 * sistemi hicbir sekilde etkilemez, sadece ek bir kayit katmanidir.
 */
class ObdConnectionManager(val historyStore: HistoryStore) {

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val state: StateFlow<ConnectionState> = _state

    var protocol: ElmProtocol? = null
        private set

    /** Aktif baglantinin gecmis-kaydi oturum kimligi; kodlama ekrani bunu kullanir. */
    var currentSessionId: String? = null
        private set

    private var activeConnection: ObdConnection? = null

    suspend fun connectBluetooth(device: BluetoothDevice) {
        _state.value = ConnectionState.Connecting
        connectWith(BluetoothObdConnection(device))
    }

    suspend fun connectWifi(host: String, port: Int) {
        _state.value = ConnectionState.Connecting
        connectWith(WifiObdConnection(host, port))
    }

    private suspend fun connectWith(connection: ObdConnection) {
        try {
            connection.connect()
            val elm = ElmProtocol(connection)
            val info = elm.initialize()
            activeConnection = connection
            protocol = elm
            // VIN okuma bazi araclarda/adaptorlerde basarisiz olabilir (orn.
            // kontak sadece aksesuar konumundaysa); bu durumda baglantiyi
            // bozmadan vehicle alanini null birakiyoruz.
            val vehicle = runCatching { VehicleIdentityReader(elm).read() }.getOrNull()
            // Baglanti ANINDAKI ariza kodlarini oku ve oturumu gecmise kaydet.
            // Bu, kodlama yedekleme sisteminden tamamen bagimsiz, "best effort"
            // (basarisiz olsa bile baglantiyi etkilemeyen) bir ek kayittir.
            val dtcBefore = runCatching { DtcReader(elm).readStored() }.getOrDefault(emptyList())
            currentSessionId = runCatching {
                historyStore.startSession(
                    vin = vehicle?.vin,
                    manufacturer = vehicle?.manufacturer,
                    adapterId = info.rawId,
                    dtcBefore = dtcBefore.map { DtcSnapshotEntry(it.code, it.status.name) }
                )
            }.getOrNull()
            _state.value = ConnectionState.Connected(info, vehicle)
        } catch (t: Throwable) {
            runCatching { connection.disconnect() }
            activeConnection = null
            protocol = null
            currentSessionId = null
            _state.value = ConnectionState.Failed(t.message ?: "Baglanti basarisiz")
        }
    }

    suspend fun disconnect() {
        // Baglanti KAPANMADAN ONCE ariza kodlarini tekrar okuyup oturumu
        // kapatiyoruz - boylece "baglanti oncesi / sonrasi" karsilastirmasi
        // mumkun olur. Bu okuma basarisiz olsa bile normal kapanmayi engellemez.
        val sessionId = currentSessionId
        val p = protocol
        if (sessionId != null && p != null) {
            val dtcAfter = runCatching { DtcReader(p).readStored() }.getOrDefault(emptyList())
            runCatching {
                historyStore.endSession(sessionId, dtcAfter.map { DtcSnapshotEntry(it.code, it.status.name) })
            }
        }
        runCatching { activeConnection?.disconnect() }
        activeConnection = null
        protocol = null
        currentSessionId = null
        _state.value = ConnectionState.Disconnected
    }
}
