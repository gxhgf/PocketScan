package com.pocketscan.app

import android.app.Application
import android.util.Log
import org.opencv.android.OpenCVLoader

class PocketScanApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val ok = runCatching { OpenCVLoader.initLocal() }.getOrElse { false }
        Log.i(TAG, if (ok) "OpenCV ${OpenCVLoader.OPENCV_VERSION} loaded" else "OpenCV failed to load")
    }

    private companion object {
        const val TAG = "PocketScan"
    }
}
