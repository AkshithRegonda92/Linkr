package com.akshith.ringtonesetter

import android.app.Application
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        try {
            // Initialize core downloader only
            YoutubeDL.getInstance().init(this)
        } catch (e: Exception) {
            Log.e("RingtoneMaker", "Initialization failed", e)
        }
    }
}
