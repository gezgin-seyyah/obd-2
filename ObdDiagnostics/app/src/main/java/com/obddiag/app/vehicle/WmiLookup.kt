package com.obddiag.app.vehicle

/**
 * VIN'in ilk 3 karakteri olan WMI (World Manufacturer Identifier) kodundan
 * markaya kaba bir eslesme. Kapsayici degildir - en yaygin markalarin en
 * yaygin WMI onekleri eklendi; eslesme yoksa null doner (VIN yine de
 * gosterilmeye devam eder).
 */
object WmiLookup {
    private val prefixes: Map<String, String> = mapOf(
        "WVW" to "Volkswagen", "WV1" to "Volkswagen (Ticari)", "WV2" to "Volkswagen (Ticari)",
        "WAU" to "Audi", "WUA" to "Audi",
        "VSS" to "SEAT", "TMB" to "Skoda",
        "WBA" to "BMW", "WBS" to "BMW M",
        "WDB" to "Mercedes-Benz", "WDD" to "Mercedes-Benz", "WDC" to "Mercedes-Benz",
        "W0L" to "Opel", "WOL" to "Opel", "W0V" to "Opel (Ticari)",
        "VF1" to "Renault", "VF3" to "Peugeot", "VF7" to "Citroen",
        "WF0" to "Ford", "NM0" to "Ford (Turkiye - Otosan)",
        "ZFA" to "Fiat", "NLE" to "Tofas/Fiat (Turkiye)",
        "KMH" to "Hyundai", "KNA" to "Kia",
        "JTD" to "Toyota", "JTM" to "Toyota", "JHM" to "Honda",
        "JN1" to "Nissan", "JA3" to "Mitsubishi", "JS1" to "Suzuki",
        "YV1" to "Volvo", "SAJ" to "Jaguar", "SAL" to "Land Rover",
        "ZAR" to "Alfa Romeo", "ZLA" to "Lancia"
    )

    fun lookup(wmi: String): String? = prefixes[wmi.uppercase()]
}
