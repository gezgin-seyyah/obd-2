package com.obddiag.app.coding

/**
 * Opel/Vauxhall (CAN tabanli CIM nesli: Astra-H, Zafira-B, Vectra-C/Signum)
 * icin SABLON bir kodlama profili - Astra-H'in resmi servis kilavuzlarinda
 * B-033..B-041 olarak numaralanmis "Code Index" prosedurleriyle ayni
 * kategoriyi hedefler (ECC/SAC, IPC, REC, Radio, DIS, ve CIM'in konfor
 * kodlamasi).
 *
 * DOGRU AYRIM "HANGI MODUL" DEGIL, "GUVENLIK ERISIMI ISTIYOR MU": CIM hem
 * immobilizer'i hem merkezi kilit/korna gibi konfor sinyallerini birlikte
 * barindirsa da, CIM'in konfor kodlamasi normalde guvenlik erisimi istemez
 * - sadece CIM'in "yeni modul/immobilizer eslestirme" ekrani (ayri bir
 * "Security Code" prosedurudur) kapsam disinda kalir. Bu ayrim
 * [SafeCodingWriter] tarafindan ONCEDEN VARSAYILMAZ, her yazmadan sonra
 * ECU'nun yaniti kontrol edilerek calisma zamaninda dogrulanir.
 *
 * Guvenlik erisimi kontrolu VE otomatik yedekleme/geri-alma burada tekrar
 * yazilmiyor - [SafeCodingWriter] tum profiller icin ORTAK olarak bunu
 * zaten yapiyor.
 *
 * ONEMLI - DEGERLER DOGRULANMADAN KULLANILMAMALI: asagidaki ECU adresi,
 * veri tanimlayicisi (DID) ve kod-indeksi degerleri birer YER TUTUCUDUR.
 * Gercek deger, arac/modulun donanim-yazilim revizyonuna gore degisir.
 */
class OpelCodingProfile(
    private val writer: SafeCodingWriter
) : CodingProfile {

    override val vehicleFamily = "Opel / Vauxhall (Astra-H / Zafira-B CAN nesli)"

    // Gosterge paneli (IPC) - genel tanima/kontrol icin.
    private val ipcAddress = "72" // yer tutucu - bagli arac icin dogrulanmali

    // CIM (Column Integration Module) - merkezi kilit/korna sinyali burada
    // kodlanir. SafeCodingWriter, ECU guvenlik erisimi isterse yazmayi
    // otomatik durdurur ve eski degeri geri yazar.
    private val cimAddress = "50" // yer tutucu - bagli arac icin dogrulanmali

    override suspend fun isSupported(): Boolean {
        val response = writer.read(ipcAddress, "F194")
        return response != null
    }

    override suspend fun availableFeatures(): List<CodingFeature> = listOf(
        object : CodingFeature {
            override val id = "cim_lock_horn_confirm"
            override val label = "Kilitlerken korna ile onay"
            override val description =
                "Uzaktan kumandayla kilitleme yapildiginda kornanin kisa bir " +
                "sinyal vermesini saglar - CIM'in merkezi kilit 'code index' " +
                "ayarini degistirir. Yazmadan once mevcut deger otomatik " +
                "yedeklenir; ECU guvenlik erisimi isterse veya baska bir sorun " +
                "bildirirse, islem otomatik iptal edilip eski deger geri yazilir. " +
                "Gercek kod-indeksi degeri CIM revizyonuna gore degisir - " +
                "kullanmadan once OP-COM'un bu arac icin listeledigi degerle " +
                "dogrulanmalidir."

            override suspend fun currentlyOn(): Boolean {
                val data = writer.read(cimAddress, CODE_INDEX_DID) ?: return false
                return checkPlaceholderBit(data)
            }

            override suspend fun apply(enabled: Boolean) {
                val data = writer.read(cimAddress, CODE_INDEX_DID)
                    ?: throw IllegalStateException("CIM'den mevcut kodlama okunamadi")
                val updated = setPlaceholderBit(data, enabled)
                writer.writeGuarded(cimAddress, CODE_INDEX_DID, updated, vehicleFamily, id, label)
            }
        },
        object : CodingFeature {
            override val id = "ipc_display_unit_variant"
            override val label = "Gosterge paneli gosterim varyanti (orn. birim/dil secimi)"
            override val description =
                "IPC modulunun 'kod-indeksi' (variant coding) degerini degistirerek " +
                "gosterge panelinin bazi gosterim secimlerini ayarlar. Gercek " +
                "kod-indeksi degerleri modele gore degisir - kullanmadan once " +
                "bagli aracin dogrulanmis tablosuyla eslestirilmelidir."

            override suspend fun currentlyOn(): Boolean {
                val data = writer.read(ipcAddress, CODE_INDEX_DID) ?: return false
                return checkPlaceholderBit(data)
            }

            override suspend fun apply(enabled: Boolean) {
                val data = writer.read(ipcAddress, CODE_INDEX_DID)
                    ?: throw IllegalStateException("IPC'den mevcut kodlama okunamadi")
                val updated = setPlaceholderBit(data, enabled)
                writer.writeGuarded(ipcAddress, CODE_INDEX_DID, updated, vehicleFamily, id, label)
            }
        }
        // Yeni ozellik eklemek icin: DOGRULANMIS bir (adres, DID, bayt/bit)
        // uclusune dayandirin - yedekleme/geri-alma otomatik gelir.
    )

    companion object {
        private const val CODE_INDEX_DID = "0A00"
    }

    private fun checkPlaceholderBit(data: List<Int>): Boolean {
        if (data.isEmpty()) return false
        return (data[0] and 0x01) == 0x01
    }

    private fun setPlaceholderBit(data: List<Int>, enabled: Boolean): List<Int> {
        if (data.isEmpty()) return data
        val mutable = data.toMutableList()
        mutable[0] = if (enabled) mutable[0] or 0x01 else mutable[0] and 0x01.inv()
        return mutable
    }
}
