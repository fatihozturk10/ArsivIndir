package com.example

import android.app.Application
import com.example.browser.HeadlessWebViewSniffer
import com.example.browser.HlsPlaylistParser
import com.example.browser.HtmlVideoExtractor
import com.example.browser.UnifiedLinkResolver
import com.example.core.EngineInitializer
import com.example.core.MediaMetadataParser
import com.example.data.AppDatabase
import com.example.data.DownloadRepository
import com.example.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    val httpClient = HlsPlaylistParser.defaultHttpClient()
    val hlsPlaylistParser = HlsPlaylistParser(httpClient)
    val htmlVideoExtractor = HtmlVideoExtractor(httpClient)
    val headlessWebViewSniffer = HeadlessWebViewSniffer(application)
    val engineInitializer = EngineInitializer(application)
    val database = AppDatabase.getInstance(application)
    val settingsRepository = SettingsRepository(application)
    val metadataParser = MediaMetadataParser(application, engineInitializer)
    val unifiedLinkResolver = UnifiedLinkResolver(
        context = application,
        hlsParser = hlsPlaylistParser,
        htmlExtractor = htmlVideoExtractor,
        metadataParser = metadataParser,
        headlessSniffer = headlessWebViewSniffer
    )
    val downloadRepository = DownloadRepository(
        context = application,
        downloadDao = database.downloadDao(),
        unifiedLinkResolver = unifiedLinkResolver
    )
}

class ArsivIndirApp : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            if (container.engineInitializer.ensureInitialized()) {
                val version = container.engineInitializer.readInstalledVersion()
                container.settingsRepository.updateCachedVersion(version)
            }
        }
    }
}
