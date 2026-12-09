package com.obddiag.app.coding

/**
 * Template coding profile for the VAG group (VW/Audi/SEAT/Skoda), which is
 * the best-documented ecosystem for user-level "long coding" - the same
 * class of setting VCDS/OBDeleven expose.
 *
 * ONEMLI: her ozellik icin dogru ECU adresi, veri tanimlayicisi ve bayt/bit
 * konumu modele gore degisir. Asagidaki degerler YER TUTUCUDUR - gercek
 * araca yazmadan once dogrulanmis bir kaynakla eslestirilmelidir.
 *
 * Guvenlik erisimi (seed/key) kontrolu VE otomatik yedekleme/geri-alma
 * burada tekrar yazilmiyor - [SafeCodingWriter] tum profiller icin
 * ORTAK olarak bunu zaten yapiyor (bkz. o dosya).
 */
class VagCodingProfile(
    private val writer: SafeCodingWriter
) : CodingProfile {

    override val vehicleFamily = "Volkswagen Group (VW / Audi / SEAT / Skoda)"

    // Comfort/convenience control module - yaygin VAG tanisal adresi (yer tutucu).
    private val comfortModuleAddress = "19"

    override suspend fun isSupported(): Boolean {
        val response = writer.read(comfortModuleAddress, "F187")
        return response != null
    }

    override suspend fun availableFeatures(): List<CodingFeature> = listOf(
        object : CodingFeature {
            override val id = "comfort_turn_signal_3x"
            override val label = "3'lu sinyal (seride gecis sinyali)"
            override val description =
                "Konfor modulunun 'long coding' baytindaki ilgili biti degistirerek " +
                "serit degistirme sinyalinin 3 kez yanip sonmesini saglar. Bu bayt/bit " +
                "konumu modul donanim/yazilim surumune gore degisir - kullanmadan once " +
                "bagli aracin DOGRULANMIS kodlama tablosuyla eslestirilmelidir. Yazmadan " +
                "once mevcut deger otomatik yedeklenir; ECU sorun bildirirse veya " +
                "dogrulama basarisiz olursa eski deger otomatik geri yazilir."

            override suspend fun currentlyOn(): Boolean {
                val data = writer.read(comfortModuleAddress, LONG_CODING_DID) ?: return false
                return checkPlaceholderBit(data)
            }

            override suspend fun apply(enabled: Boolean) {
                val data = writer.read(comfortModuleAddress, LONG_CODING_DID)
                    ?: throw IllegalStateException("Modulden mevcut kodlama okunamadi")
                val updated = setPlaceholderBit(data, enabled)
                writer.writeGuarded(comfortModuleAddress, LONG_CODING_DID, updated, vehicleFamily, id, label)
            }
        }
        // Yeni ozellik eklemek icin: DOGRULANMIS bir (adres, DID, bayt/bit)
        // uclusune dayandirin - yedekleme/geri-alma writer.writeGuarded ile
        // otomatik gelir.
    )

    companion object {
        private const val LONG_CODING_DID = "0600"
    }

    private fun checkPlaceholderBit(data: List<Int>): Boolean {
        if (data.isEmpty()) return false
        return (data[0] and 0x01) == 0x01 // yer tutucu bit konumu
    }

    private fun setPlaceholderBit(data: List<Int>, enabled: Boolean): List<Int> {
        if (data.isEmpty()) return data
        val mutable = data.toMutableList()
        mutable[0] = if (enabled) mutable[0] or 0x01 else mutable[0] and 0x01.inv()
        return mutable
    }
}
