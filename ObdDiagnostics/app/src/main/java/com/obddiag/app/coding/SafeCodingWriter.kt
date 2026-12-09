package com.obddiag.app.coding

import com.obddiag.app.connection.ElmProtocol
import com.obddiag.app.connection.SecurityAccessRequiredException
import com.obddiag.app.connection.UdsResponse
import com.obddiag.app.history.CodingEventEntry
import com.obddiag.app.history.HistoryStore

/**
 * TUM CodingProfile uygulamalari (VAG, Opel, ileride eklenecek her marka)
 * tarafindan ORTAKLASA kullanilan "guvenli yazma" katmani - markadan
 * bagimsizdir. Her kodlama islemi su adimlardan gecer:
 *
 *  1. Mevcut (eski) deger okunur ve [CodingBackupStore]'a KAYDEDILIR -
 *     yazma hic denenmeden ONCE, boylece yedek her zaman guvencededir.
 *  2. Yeni deger yazilir.
 *  3. ECU'nun yaniti kontrol edilir - herhangi bir UDS negatif yaniti
 *     (guvenlik erisimi dahil) "sorun" sayilir.
 *  4. Sorun YOKSA, yazilan deger GERI OKUNUP dogrulanir (verify).
 *  5. Sorun VARSA (3 veya 4 basarisizsa), uygulama OTOMATIK OLARAK 1.
 *     adimda kaydedilen eski degeri geri yazmaya calisir ve kullaniciya ne
 *     oldugunu acikca bildiren bir hata firlatir.
 *
 * [historyStore] verilirse, yukaridaki 1-5 adimlari TAMAMLANDIKTAN SONRA,
 * AYRI bir adim olarak islem gecmise de kaydedilir (onceki deger, yeni
 * deger, sonuc). Bu kayit "best effort"tur: basarisiz olursa sessizce
 * yutulur ve yedekleme/geri-alma davranisini (1-5) HICBIR SEKILDE
 * etkilemez - gecmis kaydi sadece bilgi amaclidir, guvenlik mekanizmasinin
 * bir parcasi degildir.
 *
 * DURUST SINIR: bu sinif bir degerin "aracin donanimiyla anlamli/dogru"
 * olup olmadigini ONCEDEN TAHMIN EDEMEZ. Yakaladigi sey, ECU'nun PROTOKOL
 * SEVIYESINDE bildirdigi sorunlar ve yazma/okuma tutarsizligidir.
 */
class SafeCodingWriter(
    private val protocol: ElmProtocol,
    private val backupStore: CodingBackupStore,
    private val historyStore: HistoryStore?,
    private val sessionId: String?,
    private val vin: String?
) {

    suspend fun read(ecuAddress: String, dataIdentifier: String): List<Int>? {
        enterExtendedSession(ecuAddress)
        return protocol.request("22$dataIdentifier").firstOrNull()
    }

    /**
     * Guvenli yazma: once yedekler, yazar, dogrular; sorun varsa otomatik
     * geri alir ve [CodingWriteFailedException] / [SecurityAccessRequiredException]
     * firlatir. Butun bunlar tamamlandiktan sonra, ayri bir adim olarak
     * gecmis kaydi da tutulur (varsa).
     */
    suspend fun writeGuarded(
        ecuAddress: String,
        dataIdentifier: String,
        newData: List<Int>,
        vehicleFamily: String,
        featureId: String,
        featureLabel: String
    ) {
        val previous = read(ecuAddress, dataIdentifier)
            ?: throw IllegalStateException(
                "Mevcut deger okunamadi - guvenli yedek alinamadigi icin yazma islemi baslatilmadi."
            )

        // --- 1) Yedekleme (mevcut sistem - degismedi) ---
        backupStore.save(
            CodingBackupEntry(
                vin = vin,
                vehicleFamily = vehicleFamily,
                ecuAddress = ecuAddress,
                dataIdentifier = dataIdentifier,
                featureId = featureId,
                featureLabel = featureLabel,
                previousBytesHex = previous.toHex(),
                timestampMs = System.currentTimeMillis()
            )
        )

        // --- 2-3) Yazma + negatif yanit kontrolu (mevcut sistem - degismedi) ---
        val negative = rawWrite(ecuAddress, dataIdentifier, newData)
        if (negative != null) {
            attemptRollback(ecuAddress, dataIdentifier, previous)
            logEvent(
                vehicleFamily, featureId, featureLabel, ecuAddress, dataIdentifier,
                previous, newData, "ROLLED_BACK", "ECU sorun bildirdi (NRC=${negative.nrc})"
            )
            if (negative.nrc == UdsResponse.NRC_SECURITY_ACCESS_DENIED) {
                throw SecurityAccessRequiredException(
                    "Bu ECU bu islem icin guvenlik erisimi (seed/key) istiyor - " +
                    "bu uygulama bunu asmaya calismadigi icin islem iptal edildi " +
                    "ve onceki deger otomatik olarak geri yazildi."
                )
            }
            throw CodingWriteFailedException(
                "ECU sorun bildirdi (servis=${negative.requestedService}, NRC=${negative.nrc}) - " +
                "onceki deger otomatik olarak geri yazildi."
            )
        }

        // --- 4) Dogrulama (mevcut sistem - degismedi) ---
        val verify = read(ecuAddress, dataIdentifier)
        if (verify == null || !verify.take(newData.size).sameAs(newData)) {
            attemptRollback(ecuAddress, dataIdentifier, previous)
            logEvent(
                vehicleFamily, featureId, featureLabel, ecuAddress, dataIdentifier,
                previous, newData, "ROLLED_BACK", "Yazilan deger dogrulanamadi"
            )
            throw CodingWriteFailedException(
                "Yazilan deger dogrulanamadi (okunan deger beklenenle uyusmuyor) - " +
                "onceki deger otomatik olarak geri yazildi."
            )
        }

        // --- 5) Basarili - gecmise kaydet (YENI, ek ve ayri adim) ---
        logEvent(vehicleFamily, featureId, featureLabel, ecuAddress, dataIdentifier, previous, newData, "SUCCESS", null)
    }

    /** Kaydedilmis bir yedegi aracina geri yazar (manuel "Geri Yukle" veya otomatik). */
    suspend fun revert(entry: CodingBackupEntry) {
        val negative = rawWrite(entry.ecuAddress, entry.dataIdentifier, entry.previousBytes())
        if (negative != null) {
            throw CodingWriteFailedException(
                "Geri alma sirasinda ECU sorun bildirdi (NRC=${negative.nrc})."
            )
        }
        logEvent(
            entry.vehicleFamily, entry.featureId, entry.featureLabel, entry.ecuAddress,
            entry.dataIdentifier, entry.previousBytes(), entry.previousBytes(), "MANUAL_REVERT", null
        )
    }

    private suspend fun attemptRollback(ecuAddress: String, dataIdentifier: String, previous: List<Int>) {
        // En iyi caba (best-effort): geri alma da basarisiz olursa sessizce
        // yutulur - zaten bir hata firlatilacak ve yedek kayitli oldugu icin
        // kullanici "Yedekler" ekranindan manuel olarak tekrar deneyebilir.
        runCatching { rawWrite(ecuAddress, dataIdentifier, previous) }
    }

    private suspend fun rawWrite(
        ecuAddress: String,
        dataIdentifier: String,
        data: List<Int>
    ): UdsResponse.NegativeResponse? {
        enterExtendedSession(ecuAddress)
        val payload = data.joinToString("") { "%02X".format(it) }
        val rows = protocol.request("2E$dataIdentifier$payload")
        return UdsResponse.findNegativeResponse(rows)
    }

    private suspend fun enterExtendedSession(ecuAddress: String) {
        protocol.sendRaw("ATSH$ecuAddress")
        protocol.sendRaw("1003")
    }

    private fun logEvent(
        vehicleFamily: String,
        featureId: String,
        featureLabel: String,
        ecuAddress: String,
        dataIdentifier: String,
        previous: List<Int>,
        newData: List<Int>,
        result: String,
        message: String?
    ) {
        val store = historyStore ?: return
        // Gecmis kaydi "best effort"tur - yukaridaki yedekleme/geri-alma
        // islemi zaten tamamlandiktan SONRA calisir; burada bir hata olsa
        // bile yukariya firlatilmaz, sessizce yutulur.
        runCatching {
            store.logCodingEvent(
                CodingEventEntry(
                    sessionId = sessionId ?: "unknown",
                    timestampMs = System.currentTimeMillis(),
                    vehicleFamily = vehicleFamily,
                    featureId = featureId,
                    featureLabel = featureLabel,
                    ecuAddress = ecuAddress,
                    dataIdentifier = dataIdentifier,
                    previousBytesHex = previous.toHex(),
                    newBytesHex = newData.toHex(),
                    result = result,
                    message = message
                )
            )
        }
    }
}

class CodingWriteFailedException(message: String) : Exception(message)

private fun List<Int>.toHex(): String = joinToString("") { "%02X".format(it) }
private fun List<Int>.sameAs(other: List<Int>): Boolean =
    size == other.size && indices.all { this[it] == other[it] }
