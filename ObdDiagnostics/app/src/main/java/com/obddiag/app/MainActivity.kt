package com.obddiag.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Surface
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.obddiag.app.connection.ObdConnectionManager
import com.obddiag.app.history.HistoryStore
import com.obddiag.app.ui.CodingScreen
import com.obddiag.app.ui.ConnectScreen
import com.obddiag.app.ui.DtcScreen
import com.obddiag.app.ui.HistoryScreen
import com.obddiag.app.ui.LiveDataScreen
import com.obddiag.app.ui.theme.ObdDiagnosticsTheme

class MainActivity : ComponentActivity() {

    // Uygulama boyunca tek bir baglanti gecmisi deposu ve bir baglanti
    // yoneticisi - tum ekranlar bunlari paylasir. applicationContext hazir
    // oldugu icin 'by lazy' ile, ilk kullanimda (onCreate icinde) kurulur.
    private val historyStore by lazy { HistoryStore(applicationContext) }
    private val connectionManager by lazy { ObdConnectionManager(historyStore) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ObdDiagnosticsTheme {
                val navController = rememberNavController()
                Surface {
                    NavHost(navController = navController, startDestination = "connect") {
                        composable("connect") {
                            ConnectScreen(
                                connectionManager = connectionManager,
                                onConnected = { navController.navigate("dtc") }
                            )
                        }
                        composable("dtc") {
                            DtcScreen(
                                connectionManager = connectionManager,
                                onOpenLiveData = { navController.navigate("live") },
                                onOpenCoding = { navController.navigate("coding") },
                                onOpenHistory = { navController.navigate("history") }
                            )
                        }
                        composable("live") {
                            LiveDataScreen(connectionManager = connectionManager)
                        }
                        composable("coding") {
                            CodingScreen(connectionManager = connectionManager)
                        }
                        composable("history") {
                            HistoryScreen(connectionManager = connectionManager)
                        }
                    }
                }
            }
        }
    }
}
