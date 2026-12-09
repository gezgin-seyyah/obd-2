package com.obddiag.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.obddiag.app.coding.CodingBackupEntry
import com.obddiag.app.coding.CodingBackupStore
import com.obddiag.app.coding.CodingFeature
import com.obddiag.app.coding.CodingManager
import com.obddiag.app.coding.CodingProfile
import com.obddiag.app.connection.ConnectionState
import com.obddiag.app.connection.ObdConnectionManager
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CodingScreen(connectionManager: ObdConnectionManager) {
    val context = LocalContext.current
    val protocol = connectionManager.protocol
    val connectionState by connectionManager.state.collectAsState()
    val scope = rememberCoroutineScope()

    val backupStore = remember { CodingBackupStore(context) }
    val vin = (connectionState as? ConnectionState.Connected)?.vehicle?.vin

    var codingManager by remember { mutableStateOf<CodingManager?>(null) }
    var profiles by remember { mutableStateOf<List<CodingProfile>>(emptyList()) }
    var featuresByProfile by remember { mutableStateOf<Map<CodingProfile, List<CodingFeature>>>(emptyMap()) }
    var isChecking by remember { mutableStateOf(true) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var backups by remember { mutableStateOf<List<CodingBackupEntry>>(emptyList()) }
    var revertError by remember { mutableStateOf<String?>(null) }

    fun refreshBackups(manager: CodingManager) {
        backups = manager.listBackups(vin)
    }

    LaunchedEffect(protocol) {
        val p = protocol ?: return@LaunchedEffect
        val manager = CodingManager(
            p, backupStore, connectionManager.historyStore, connectionManager.currentSessionId, vin
        )
        codingManager = manager
        runCatching {
            val supported = manager.detectSupportedProfiles()
            profiles = supported
            featuresByProfile = supported.associateWith { it.availableFeatures() }
        }.onFailure { statusMessage = "Kodlama destegi kontrol edilemedi: ${it.message}" }
        refreshBackups(manager)
        isChecking = false
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Arac Kodlama", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Her kodlama oncesi mevcut deger otomatik yedeklenir (bu cihazda " +
            "saklanir). ECU sorun bildirirse veya yazilan deger dogrulanamazsa, " +
            "islem otomatik olarak eski degere geri donmeye calisir.",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(8.dp))

        if (isChecking) LinearProgressIndicator(Modifier.fillMaxWidth())
        statusMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        revertError?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        if (!isChecking && profiles.isEmpty() && statusMessage == null) {
            Text("Bagli arac/ECU icin desteklenen bir kodlama profili bulunamadi.")
        }

        LazyColumn(modifier = Modifier.weight(1f)) {
            profiles.forEach { profile ->
                item {
                    Text(
                        profile.vehicleFamily, style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
                items(featuresByProfile[profile].orEmpty()) { feature ->
                    FeatureRow(feature) {
                        codingManager?.let { refreshBackups(it) }
                    }
                }
            }

            if (backups.isNotEmpty()) {
                item {
                    Divider(modifier = Modifier.padding(vertical = 12.dp))
                    Text("Yedekler (onceki degerler)", style = MaterialTheme.typography.titleMedium)
                }
                items(backups) { entry ->
                    BackupRow(entry) {
                        scope.launch {
                            revertError = null
                            runCatching { codingManager?.revert(entry) }
                                .onSuccess { codingManager?.let { refreshBackups(it) } }
                                .onFailure { revertError = it.message ?: "Geri alma basarisiz" }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeatureRow(feature: CodingFeature, onChanged: () -> Unit) {
    val scope = rememberCoroutineScope()
    var isOn by remember { mutableStateOf<Boolean?>(null) }
    var busy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(feature.id) {
        isOn = runCatching { feature.currentlyOn() }.getOrNull()
    }

    Column {
        ListItem(
            headlineContent = { Text(feature.label) },
            supportingContent = { Text(feature.description, style = MaterialTheme.typography.bodySmall) },
            trailingContent = {
                Switch(
                    checked = isOn == true,
                    enabled = !busy,
                    onCheckedChange = { newValue ->
                        scope.launch {
                            busy = true
                            errorMessage = null
                            runCatching { feature.apply(newValue) }
                                .onFailure { errorMessage = it.message ?: "Islem basarisiz" }
                                .onSuccess { onChanged() }
                            isOn = runCatching { feature.currentlyOn() }.getOrNull()
                            busy = false
                        }
                    }
                )
            }
        )
        errorMessage?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
            )
        }
    }
    Divider()
}

@Composable
private fun BackupRow(entry: CodingBackupEntry, onRevert: () -> Unit) {
    val dateText = remember(entry.timestampMs) {
        SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(entry.timestampMs))
    }
    ListItem(
        headlineContent = { Text(entry.featureLabel) },
        supportingContent = { Text("${entry.vehicleFamily} - $dateText") },
        trailingContent = {
            TextButton(onClick = onRevert) { Text("Geri Yukle") }
        }
    )
    Divider()
}
