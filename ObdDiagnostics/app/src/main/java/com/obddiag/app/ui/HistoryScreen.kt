package com.obddiag.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.obddiag.app.connection.ObdConnectionManager
import com.obddiag.app.dtc.DtcDatabase
import com.obddiag.app.dtc.DtcLookupHelper
import com.obddiag.app.history.CodingEventEntry
import com.obddiag.app.history.HistorySession
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Car Scanner tarzi baglanti gecmisi: her OBD baglantisi, baglanti ANINDA
 * ve baglanti KAPANIRKEN okunan ariza kodlariyla birlikte listelenir; o
 * oturumda yapilan kodlama islemleri de (onceki/sonraki deger, sonuc)
 * her oturumun altinda gosterilir.
 */
@Composable
fun HistoryScreen(connectionManager: ObdConnectionManager) {
    val context = LocalContext.current
    val lookupHelper = remember { DtcLookupHelper(DtcDatabase.loadFromAssets(context)) }
    val historyStore = connectionManager.historyStore

    var sessions by remember { mutableStateOf<List<HistorySession>>(emptyList()) }
    var codingEvents by remember { mutableStateOf<List<CodingEventEntry>>(emptyList()) }

    LaunchedEffect(Unit) {
        sessions = historyStore.listSessions(vin = null)
        codingEvents = historyStore.listCodingEvents(sessionId = null)
    }

    val dateFormat = remember { SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Baglanti ve Kodlama Gecmisi", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Her baglantida arac arizalari oncesi/sonrasi, ve o oturumda " +
            "yapilan tum kodlama islemleri burada otomatik kayit altina alinir.",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(8.dp))

        if (sessions.isEmpty()) {
            Text("Henuz kayitli bir baglanti yok.")
        }

        LazyColumn(modifier = Modifier.weight(1f)) {
            items(sessions) { session ->
                SessionCard(
                    session = session,
                    lookupHelper = lookupHelper,
                    codingEvents = codingEvents.filter { it.sessionId == session.id },
                    dateFormat = dateFormat
                )
            }
        }
    }
}

@Composable
private fun SessionCard(
    session: HistorySession,
    lookupHelper: DtcLookupHelper,
    codingEvents: List<CodingEventEntry>,
    dateFormat: SimpleDateFormat
) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                session.manufacturer ?: session.vin ?: "Bilinmeyen arac",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                dateFormat.format(Date(session.startTimestampMs)) +
                    (session.endTimestampMs?.let { " - ${dateFormat.format(Date(it))}" } ?: " (devam ediyor)"),
                style = MaterialTheme.typography.bodySmall
            )

            Spacer(Modifier.height(6.dp))
            Text(
                "Baglanti ONCESI arizalar (${session.dtcBefore.size})",
                style = MaterialTheme.typography.labelMedium
            )
            if (session.dtcBefore.isEmpty()) {
                Text("  Ariza yok", style = MaterialTheme.typography.bodySmall)
            } else {
                session.dtcBefore.forEach {
                    Text(
                        "  ${it.code}: ${lookupHelper.describe(it.code)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            session.dtcAfter?.let { after ->
                Spacer(Modifier.height(6.dp))
                Text(
                    "Baglanti SONRASI arizalar (${after.size})",
                    style = MaterialTheme.typography.labelMedium
                )
                if (after.isEmpty()) {
                    Text("  Ariza yok", style = MaterialTheme.typography.bodySmall)
                } else {
                    after.forEach {
                        Text(
                            "  ${it.code}: ${lookupHelper.describe(it.code)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            if (codingEvents.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Divider()
                Spacer(Modifier.height(6.dp))
                Text("Bu oturumda yapilan kodlamalar", style = MaterialTheme.typography.labelMedium)
                codingEvents.forEach { event ->
                    Text(
                        "  ${event.featureLabel} - ${event.result}" +
                            (event.message?.let { " ($it)" } ?: "") +
                            "\n    onceki: ${event.previousBytesHex}  ->  yeni: ${event.newBytesHex}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}
