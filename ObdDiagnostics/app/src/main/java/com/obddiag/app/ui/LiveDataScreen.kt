package com.obddiag.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.obddiag.app.connection.ObdConnectionManager
import com.obddiag.app.livedata.PidCatalog
import com.obddiag.app.livedata.SensorReading
import com.obddiag.app.livedata.SupportedPidScanner
import com.obddiag.app.livedata.LiveDataReader

@Composable
fun LiveDataScreen(connectionManager: ObdConnectionManager) {
    val protocol = connectionManager.protocol

    var readings by remember { mutableStateOf<Map<String, SensorReading>>(emptyMap()) }
    var isScanning by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(protocol) {
        val p = protocol ?: return@LaunchedEffect
        runCatching {
            val supportedPids = SupportedPidScanner(p).scanSupportedPids()
            val defs = PidCatalog.all.filter { it.pid in supportedPids }
            isScanning = false
            LiveDataReader(p).poll(defs).collect { reading ->
                readings = readings + (reading.definition.pid to reading)
            }
        }.onFailure {
            isScanning = false
            error = "Sensor taramasi basarisiz: ${it.message}"
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Canli Sensor Verileri", style = MaterialTheme.typography.headlineSmall)
        if (isScanning) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("Arac tarafindan desteklenen sensorler taraniyor...")
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        LazyColumn(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
            items(readings.values.sortedBy { it.definition.label }) { reading ->
                ListItem(
                    headlineContent = { Text(reading.definition.label) },
                    trailingContent = {
                        Text("%.1f %s".format(reading.value, reading.definition.unit))
                    }
                )
                Divider()
            }
        }
    }
}
