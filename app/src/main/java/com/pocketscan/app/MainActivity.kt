package com.pocketscan.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pocketscan.app.session.ScanSessionViewModel
import com.pocketscan.app.ui.nav.PocketScanNavHost
import com.pocketscan.app.ui.theme.PocketScanTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PocketScanTheme {
                val session: ScanSessionViewModel = viewModel()
                PocketScanNavHost(session)
            }
        }
    }
}
