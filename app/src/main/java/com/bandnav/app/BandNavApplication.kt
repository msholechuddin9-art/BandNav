package com.bandnav.app

import android.app.Application
import com.bandnav.app.data.NavigationRepository
import com.bandnav.app.service.BandNotificationDispatcher
import org.osmdroid.config.Configuration
import java.io.File

class BandNavApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val osmConfig = Configuration.getInstance()
        osmConfig.userAgentValue = NavigationRepository.USER_AGENT
        val cacheDir = File(cacheDir, "osmdroid")
        osmConfig.osmdroidBasePath = cacheDir
        osmConfig.osmdroidTileCache = File(cacheDir, "tiles")

        BandNotificationDispatcher.ensureChannels(this)
    }
}
