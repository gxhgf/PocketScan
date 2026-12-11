package com.pocketscan.app.ui.nav

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.pocketscan.app.session.ScanSessionViewModel
import com.pocketscan.app.ui.camera.CameraScreen
import com.pocketscan.app.ui.crop.CropScreen
import com.pocketscan.app.ui.document.DocumentScreen
import com.pocketscan.app.ui.home.HomeScreen

private object Routes {
    const val HOME = "home"
    const val CAMERA = "camera"
    const val CROP = "crop"
    const val DOCUMENT = "document"
}

@Composable
fun PocketScanNavHost(session: ScanSessionViewModel) {
    val nav = rememberNavController()

    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                sessionPageCount = session.pages.size,
                onScan = { nav.navigate(Routes.CAMERA) },
                onContinue = { nav.navigate(Routes.DOCUMENT) },
                onDiscardSession = { session.clear() }
            )
        }

        composable(Routes.CAMERA) {
            CameraScreen(
                onBack = { nav.popBackStack() },
                onCaptured = { file, quad ->
                    session.setPending(file, quad)
                    nav.navigate(Routes.CROP)
                }
            )
        }

        composable(Routes.CROP) {
            CropScreen(
                pending = session.pending,
                onCancel = {
                    session.clearPending()
                    nav.popBackStack()
                },
                onConfirm = { baseFile, pageFile, filter ->
                    session.addPage(baseFile, pageFile, filter)
                    nav.navigate(Routes.DOCUMENT) {
                        popUpTo(Routes.HOME) { inclusive = false }
                    }
                }
            )
        }

        composable(Routes.DOCUMENT) {
            DocumentScreen(
                session = session,
                onBack = { nav.popBackStack(Routes.HOME, false) },
                onAddPage = { nav.navigate(Routes.CAMERA) }
            )
        }
    }
}
