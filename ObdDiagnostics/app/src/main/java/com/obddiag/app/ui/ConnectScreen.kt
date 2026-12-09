package com.obddiag.app.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.SuppressLint
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.obddiag.app.connection.ConnectionState
import com.obddiag.app.connection.ObdConnectionManager
import kotlinx.coroutines.launch

@Composable
fun ConnectScreen(
    connectionManager: ObdConnectionManager,
    onConnected: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val state by connectionManager.state.collectAsState()

    var pairedDevices by remember { mutableStateOf<List<BluetoothDevice>>(emptyList()) }
    var wifiHost by remember { mutableStateOf("192.168.0.10") }
    var wifiPort by remember { mutableStateOf("35000") }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            pairedDevices = loadPairedDevices()
        }
    }

    LaunchedEffect(Unit) {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        permissionLauncher.launch(permissions)
    }

    LaunchedEffect(state) {
        if (state is ConnectionState.Connected) onConnected()
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("OBD Cihazina Baglan", style = MaterialTheme.typography.headlineSmall)

        when (val s = state) {
            is ConnectionState.Connecting -> LinearProgressIndicator(Modifier.fillMaxWidth())
            is ConnectionState.Failed -> Text(
                "Baglanti hatasi: ${s.message}",
                color = MaterialTheme.colorScheme.error
            )
            else -> {}
        }

        Text("Eslestirilmis Bluetooth cihazlari", style = MaterialTheme.typography.titleMedium)
        LazyColumn(modifier = Modifier.weight(1f)) {
            items(pairedDevices) { device ->
                ListItem(
                    headlineContent = { Text(deviceLabel(device)) },
                    supportingContent = { Text(device.address) },
                    modifier = Modifier.clickable {
                        scope.launch { connectionManager.connectBluetooth(device) }
                    }
                )
                Divider()
            }
        }

        Divider()
        Text("Wi-Fi cihazi (IP/port ile)", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = wifiHost, onValueChange = { wifiHost = it },
                label = { Text("IP") }, modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = wifiPort, onValueChange = { wifiPort = it },
                label = { Text("Port") }, modifier = Modifier.width(100.dp)
            )
        }
        Button(
            onClick = {
                scope.launch {
                    connectionManager.connectWifi(wifiHost, wifiPort.toIntOrNull() ?: 35000)
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Wi-Fi ile Baglan") }
    }
}

@SuppressLint("MissingPermission") // izin yukarida LaunchedEffect'te istendi
private fun loadPairedDevices(): List<BluetoothDevice> {
    val adapter = BluetoothAdapter.getDefaultAdapter() ?: return emptyList()
    return adapter.bondedDevices?.toList() ?: emptyList()
}

@SuppressLint("MissingPermission")
private fun deviceLabel(device: BluetoothDevice): String = device.name ?: device.address
