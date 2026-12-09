package com.obddiag.app.coding

/**
 * Kullaniciya sunulan tek bir kodlama ozelligi (orn. "Sis lambasi otomatik
 * yanma"). [currentlyOn] ECU'dan canli bayt(lar)i okur; [apply] yeni degeri
 * geri yazar. Bu uygulamadaki her profil, YALNIZCA guvenlik-erisimi
 * (seed/key) gerektirmeyen, belgeli "long coding"/adaptasyon kanallarina
 * dokunur - VCDS/OBDeleven gibi araclarin sundugu ayni sinif ayarlar.
 * Burada hicbir sey immobilizer'i, guvenlik gateway'ini veya emisyonla
 * ilgili bir yapilandirmayi atlamaz.
 */
interface CodingFeature {
    val id: String
    val label: String
    val description: String
    suspend fun currentlyOn(): Boolean
    suspend fun apply(enabled: Boolean)
}

/**
 * Bir ECU ailesi icin mevcut ozellikleri gruplar. [isSupported], herhangi bir
 * ozellik sunmadan once ucuz bir tanima okumasi (orn. parca numarasi/yazilim
 * surumu) yapmalidir - boylece UI sadece bagli aracin gercekten destekledigi
 * bilinen kodlamayi sunar.
 */
interface CodingProfile {
    val vehicleFamily: String
    suspend fun isSupported(): Boolean
    suspend fun availableFeatures(): List<CodingFeature>
}
