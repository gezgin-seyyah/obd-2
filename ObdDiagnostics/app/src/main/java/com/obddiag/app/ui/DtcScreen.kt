package com.obddiag.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.obddiag.app.connection.ConnectionState
import com.obddiag.app.connection.ObdConnectionManager
import com.obddiag.app.dtc.DtcCode
import com.obddiag.app.dtc.DtcDatabase
import com.obddiag.app.dtc.DtcLookupHelper
import com.obddiag.app.dtc.DtcReader
import kotlinx.coroutines.launch

@Composable
fun DtcScreen(
    connectionManager: ObdConnectionManager,
    onOpenLiveData: () -> Unit,
    onOpenCoding: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val protocol = connectionManager.protocol
    val connectionState by connectionManager.state.collectAsState()

    var storedCodes by remember { mutableStateOf<List<DtcCode>>(emptyList()) }
    var pendingCodes by remember { mutableStateOf<List<DtcCode>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val lookupHelper = remember { DtcLookupHelper(DtcDatabase.loadFromAssets(context)) }

    fun refresh() {
        val p = protocol ?: return
        scope.launch {
            isLoading = true
            runCatching {
                val reader = DtcReader(p)
                storedCodes = reader.readStored().map { it.copy(description = lookupHelper.describe(it.code)) }
                pendingCodes = reader.readPending().map { it.copy(description = lookupHelper.describe(it.code)) }
            }.onFailure { statusMessage = "Okuma hatasi: ${it.message}" }
            isLoading = false
        }
    }

    LaunchedEffect(protocol) { refresh() }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        VehicleBanner(connectionState)
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            Button(onClick = { refresh() }, enabled = !isLoading) { Text("Yenile") }
            OutlinedButton(onClick = onOpenLiveData) { Text("Canli Veri") }
            OutlinedButton(onClick = onOpenCoding) { Text("Kodlama") }
            OutlinedButton(onClick = onOpenHistory) { Text("Gecmis") }
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val p = protocol ?: return@Button
                scope.launch {
                    runCatching { DtcReader(p).clearCodes() }
                        .onSuccess { statusMessage = "Ariza kodlari temizlendi"; refresh() }
                        .onFailure { statusMessage = "Temizleme hatasi: ${it.message}" }
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
        ) { Text("Kodlari Temizle (Mode 04)") }

        statusMessage?.let { Text(it, modifier = Modifier.padding(top = 8.dp)) }
        if (isLoading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))

        Spacer(Modifier.height(12.dp))
        Text("Kayitli Arizalar (${storedCodes.size})", style = MaterialTheme.typography.titleMedium)
        LazyColumn(modifier = Modifier.weight(1f)) {
            items(storedCodes + pendingCodes) { dtc ->
                DtcRow(dtc = dtc, onSearchOnline = {
                    context.startActivity(lookupHelper.buildSearchIntent(dtc.code))
                })
                Divider()
            }
        }
    }
}

@Composable
private fun VehicleBanner(state: ConnectionState) {
    val connected = state as? ConnectionState.Connected ?: return
    val vehicle = connected.vehicle
    val label = when {
        vehicle?.manufacturer != null -> vehicle.manufacturer
        vehicle?.vin != null -> "Marka tespit edilemedi"
        else -> "Arac bilgisi (VIN) okunamadi"
    }
    Card {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            vehicle?.vin?.let { Text("VIN: $it", style = MaterialTheme.typography.bodySmall) }
            vehicle?.calibrationId?.let {
                Text("Kalibrasyon: $it", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun DtcRow(dtc: DtcCode, onSearchOnline: () -> Unit) {
    ListItem(
        headlineContent = { Text("${dtc.code}  .  ${dtc.status}") },
        supportingContent = { Text(dtc.description ?: "Aciklama bulunamadi") },
        trailingContent = {
            TextButton(onClick = onSearchOnline) { Text("Internette Ara") }
        }
    )
}
