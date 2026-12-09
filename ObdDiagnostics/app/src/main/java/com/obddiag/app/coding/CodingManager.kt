package com.obddiag.app.coding

import com.obddiag.app.connection.ElmProtocol
import com.obddiag.app.history.HistoryStore

/**
 * Kayitli her [CodingProfile]'i bagli araca karsi dener ve kendini
 * destekledigini bildirenleri dondurur. Ayrica TUM profillerin ortak
 * kullandigi guvenli-yazma/yedekleme altyapisini ([SafeCodingWriter],
 * [CodingBackupStore]) ve ek gecmis kaydini ([HistoryStore]) kurar -
 * "sorun oldugunda otomatik geri alma" ve "gecmise kayit" davranislari
 * burada MARKADAN BAGIMSIZ olarak saglanir.
 */
class CodingManager(
    protocol: ElmProtocol,
    private val backupStore: CodingBackupStore,
    historyStore: HistoryStore?,
    sessionId: String?,
    vin: String?
) {
    private val writer = SafeCodingWriter(protocol, backupStore, historyStore, sessionId, vin)

    private val registeredProfiles: List<CodingProfile> = listOf(
        VagCodingProfile(writer),
        OpelCodingProfile(writer)
        // Yeni marka: CodingProfile'i ayni 'writer' ile uygulayip buraya
        // ekleyin - yedekleme, otomatik geri alma ve gecmis kaydi hepsi
        // otomatik olarak gelir.
    )

    suspend fun detectSupportedProfiles(): List<CodingProfile> =
        registeredProfiles.filter { runCatching { it.isSupported() }.getOrDefault(false) }

    /** Bu arac (VIN) icin kayitli tum yedekleri dondurur, en yeniden eskiye. */
    fun listBackups(vin: String?): List<CodingBackupEntry> = backupStore.listAll(vin)

    /** Bir yedegi aracina geri yazar (manuel "Geri Yukle"). */
    suspend fun revert(entry: CodingBackupEntry) = writer.revert(entry)
}
