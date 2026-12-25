package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.browser.BrowserBookmark
import com.example.core.AudioFormatPreference
import com.example.core.EngineInitializer
import com.example.core.VideoQualityPreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "arsivindir_settings"
)

data class UserSettings(
    val defaultAudioFormat: AudioFormatPreference = AudioFormatPreference.M4A,
    val defaultVideoQuality: VideoQualityPreference = VideoQualityPreference.BEST,
    val notificationsEnabled: Boolean = true,
    val reduceMotion: Boolean = false,
    val ytDlpVersion: String = EngineInitializer.UNKNOWN_VERSION,
    val lastYtDlpCheckMillis: Long = 0L,
    val autoDetectClipboard: Boolean = true,
    val adBlockerEnabled: Boolean = true,
    val bookmarks: List<BrowserBookmark> = emptyList()
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DEFAULT_AUDIO_FORMAT = stringPreferencesKey("default_audio_format")
        val DEFAULT_VIDEO_QUALITY = stringPreferencesKey("default_video_quality")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val YTDLP_VERSION = stringPreferencesKey("ytdlp_version")
        val LAST_YTDLP_CHECK = longPreferencesKey("last_ytdlp_check")
        val AUTO_DETECT_CLIPBOARD = booleanPreferencesKey("auto_detect_clipboard")
        val AD_BLOCKER_ENABLED = booleanPreferencesKey("ad_blocker_enabled")
        val BOOKMARKS_SERIALIZED = stringPreferencesKey("browser_bookmarks_v1")
    }

    val settingsFlow: Flow<UserSettings> = context.settingsDataStore.data.map { prefs ->
        val formatName = prefs[Keys.DEFAULT_AUDIO_FORMAT] ?: AudioFormatPreference.M4A.name
        val audioPref = runCatching { AudioFormatPreference.valueOf(formatName) }
            .getOrDefault(AudioFormatPreference.M4A)
        val qualityName = prefs[Keys.DEFAULT_VIDEO_QUALITY] ?: VideoQualityPreference.BEST.name
        val qualityPref = runCatching { VideoQualityPreference.valueOf(qualityName) }
            .getOrDefault(VideoQualityPreference.BEST)
        UserSettings(
            defaultAudioFormat = audioPref,
            defaultVideoQuality = qualityPref,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false,
            ytDlpVersion = prefs[Keys.YTDLP_VERSION] ?: EngineInitializer.UNKNOWN_VERSION,
            lastYtDlpCheckMillis = prefs[Keys.LAST_YTDLP_CHECK] ?: 0L,
            autoDetectClipboard = prefs[Keys.AUTO_DETECT_CLIPBOARD] ?: true,
            adBlockerEnabled = prefs[Keys.AD_BLOCKER_ENABLED] ?: true,
            bookmarks = decodeBookmarks(prefs[Keys.BOOKMARKS_SERIALIZED])
        )
    }

    suspend fun setDefaultAudioFormat(format: AudioFormatPreference) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_AUDIO_FORMAT] = format.name
        }
    }

    suspend fun setDefaultVideoQuality(quality: VideoQualityPreference) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_VIDEO_QUALITY] = quality.name
        }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.NOTIFICATIONS_ENABLED] = enabled
        }
    }

    suspend fun setReduceMotion(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.REDUCE_MOTION] = enabled
        }
    }

    suspend fun setAutoDetectClipboard(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.AUTO_DETECT_CLIPBOARD] = enabled
        }
    }

    suspend fun setAdBlockerEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.AD_BLOCKER_ENABLED] = enabled
        }
    }

    suspend fun toggleBookmark(url: String, title: String): Boolean {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return false
        var added = false
        context.settingsDataStore.edit { prefs ->
            val current = decodeBookmarks(prefs[Keys.BOOKMARKS_SERIALIZED]).toMutableList()
            val existingIdx = current.indexOfFirst { it.url.equals(cleanUrl, ignoreCase = true) }
            if (existingIdx >= 0) {
                current.removeAt(existingIdx)
                added = false
            } else {
                val safeTitle = title.trim()
                    .replace("\t", " ")
                    .replace("\n", " ")
                    .ifBlank { cleanUrl.substringAfter("://").substringBefore('/') }
                current.add(0, BrowserBookmark(url = cleanUrl, title = safeTitle))
                added = true
            }
            prefs[Keys.BOOKMARKS_SERIALIZED] = encodeBookmarks(current.take(60))
        }
        return added
    }

    suspend fun removeBookmark(url: String) {
        context.settingsDataStore.edit { prefs ->
            val updated = decodeBookmarks(prefs[Keys.BOOKMARKS_SERIALIZED])
                .filterNot { it.url.equals(url.trim(), ignoreCase = true) }
            prefs[Keys.BOOKMARKS_SERIALIZED] = encodeBookmarks(updated)
        }
    }

    suspend fun recordYtDlpCheck(version: String, timestampMillis: Long = System.currentTimeMillis()) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.YTDLP_VERSION] = version
            prefs[Keys.LAST_YTDLP_CHECK] = timestampMillis
        }
    }

    suspend fun updateCachedVersion(version: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.YTDLP_VERSION] = version
        }
    }

    companion object {
        fun encodeBookmarks(list: List<BrowserBookmark>): String {
            return list.joinToString("\n") { bm ->
                val safeUrl = bm.url.replace("\t", "").replace("\n", "")
                val safeTitle = bm.title.replace("\t", " ").replace("\n", " ")
                "$safeUrl\t$safeTitle\t${bm.savedAt}"
            }
        }

        fun decodeBookmarks(raw: String?): List<BrowserBookmark> {
            if (raw.isNullOrBlank()) return emptyList()
            return raw.lineSequence()
                .mapNotNull { line ->
                    val parts = line.split("\t")
                    val url = parts.getOrNull(0)?.trim().orEmpty()
                    if (url.isBlank()) return@mapNotNull null
                    val title = parts.getOrNull(1)?.trim().orEmpty().ifBlank { url }
                    val savedAt = parts.getOrNull(2)?.toLongOrNull() ?: 0L
                    BrowserBookmark(url = url, title = title, savedAt = savedAt)
                }
                .toList()
        }
    }
}
