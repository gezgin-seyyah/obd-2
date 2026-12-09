package com.obddiag.app.dtc

data class DtcCode(
    val code: String,            // orn. "P0301"
    val description: String?,    // yerel veritabanindan; yerelde yoksa null
    val status: DtcStatus
)

enum class DtcStatus { STORED, PENDING, PERMANENT }
