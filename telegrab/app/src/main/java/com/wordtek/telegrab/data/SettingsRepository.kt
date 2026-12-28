package com.wordtek.telegrab.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wordtek.telegrab.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("telegrab-settings")

/** Everything the user can configure, persisted with DataStore. */
data class AppSettings(
    val apiId: Int = BuildConfig.TELEGRAM_API_ID,
    val apiHash: String = BuildConfig.TELEGRAM_API_HASH,
    /** SAF tree uri for the download root, or "" to use the public Downloads folder. */
    val downloadTreeUri: String = "",
    val folderLayout: FolderLayout = FolderLayout.BY_CHAT,
    val concurrency: Int = 3,
    val wifiOnly: Boolean = false,
    /** Skip a file when one with the same content hash was already saved. */
    val skipDuplicates: Boolean = true,
    /** Never download from chats with "restrict saving content" enabled. */
    val respectSaveRestrictions: Boolean = true,
    /** 0 means no limit. */
    val maxFileSizeMb: Int = 0,
    val includeCaptionInName: Boolean = false,
    /** Keep downloaded photos and videos out of gallery apps. */
    val hideFromGallery: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    // Browser
    val browserHomepage: String = "https://www.google.com",
    val browserSearchEngine: SearchEngine = SearchEngine.GOOGLE,
    val browserJavaScript: Boolean = true,
    val browserBlockPopups: Boolean = true,
    val browserDesktopMode: Boolean = false,
    val browserDarkMode: Boolean = true,
    /** False means the engine's content filter is asked to stay off. */
    val browserSafeSearch: Boolean = false,
    val browserSaveHistory: Boolean = true,
    // Duplicate scanner
    val dedupeMinSizeKb: Int = 8,
    val dedupeIncludeVideos: Boolean = true,
    val dedupeIncludeDocuments: Boolean = true,
    /** Use `su` to read folders the normal permissions cannot reach. */
    val useRootAccess: Boolean = false,
)

enum class ThemeMode(val label: String) {
    SYSTEM("Ikuti sistem"),
    LIGHT("Terang"),
    DARK("Gelap"),
}

enum class SearchEngine(
    val label: String,
    val queryUrl: String,
    /** Parameter that turns this engine's content filter off. */
    val safeSearchOffParam: String,
) {
    GOOGLE("Google", "https://www.google.com/search?q=", "safe=off"),
    BING("Bing", "https://www.bing.com/search?q=", "adlt=off"),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=", "kp=-2"),
    BRAVE("Brave", "https://search.brave.com/search?q=", "safesearch=off"),
    ;

    /**
     * @param safeSearch false appends the engine's "filter off" parameter.
     *   It is a request, not a guarantee: a network, a DNS policy or a signed-in
     *   account can still force filtering on the server side.
     */
    fun urlFor(query: String, safeSearch: Boolean = true): String {
        val encoded = java.net.URLEncoder.encode(query, "UTF-8")
        return if (safeSearch) queryUrl + encoded else "$queryUrl$encoded&$safeSearchOffParam"
    }
}

/**
 * Reads and writes [AppSettings].
 *
 * Enum values are stored by name and resolved defensively, so a downgrade or a
 * renamed constant degrades to the default instead of crashing at startup.
 */
class SettingsRepository(private val context: Context) {

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs -> prefs.toSettings() }

    suspend fun current(): AppSettings = settings.first()

    private fun Preferences.toSettings() = AppSettings(
        apiId = this[Keys.API_ID] ?: BuildConfig.TELEGRAM_API_ID,
        apiHash = this[Keys.API_HASH] ?: BuildConfig.TELEGRAM_API_HASH,
        downloadTreeUri = this[Keys.DOWNLOAD_TREE] ?: "",
        folderLayout = enumOf(this[Keys.FOLDER_LAYOUT], FolderLayout.BY_CHAT),
        concurrency = (this[Keys.CONCURRENCY] ?: 3).coerceIn(1, 6),
        wifiOnly = this[Keys.WIFI_ONLY] ?: false,
        skipDuplicates = this[Keys.SKIP_DUPLICATES] ?: true,
        respectSaveRestrictions = this[Keys.RESPECT_RESTRICTIONS] ?: true,
        maxFileSizeMb = (this[Keys.MAX_SIZE_MB] ?: 0).coerceAtLeast(0),
        includeCaptionInName = this[Keys.CAPTION_IN_NAME] ?: false,
        hideFromGallery = this[Keys.HIDE_FROM_GALLERY] ?: true,
        themeMode = enumOf(this[Keys.THEME_MODE], ThemeMode.SYSTEM),
        dynamicColor = this[Keys.DYNAMIC_COLOR] ?: true,
        browserHomepage = this[Keys.BROWSER_HOME] ?: "https://www.google.com",
        browserSearchEngine = enumOf(this[Keys.BROWSER_ENGINE], SearchEngine.GOOGLE),
        browserJavaScript = this[Keys.BROWSER_JS] ?: true,
        browserBlockPopups = this[Keys.BROWSER_POPUPS] ?: true,
        browserDesktopMode = this[Keys.BROWSER_DESKTOP] ?: false,
        browserDarkMode = this[Keys.BROWSER_DARK] ?: true,
        browserSafeSearch = this[Keys.BROWSER_SAFE_SEARCH] ?: false,
        browserSaveHistory = this[Keys.BROWSER_HISTORY] ?: true,
        dedupeMinSizeKb = (this[Keys.DEDUPE_MIN_KB] ?: 8).coerceAtLeast(0),
        dedupeIncludeVideos = this[Keys.DEDUPE_VIDEOS] ?: true,
        dedupeIncludeDocuments = this[Keys.DEDUPE_DOCS] ?: true,
        useRootAccess = this[Keys.USE_ROOT] ?: false,
    )

    private inline fun <reified E : Enum<E>> enumOf(stored: String?, fallback: E): E =
        stored?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: fallback

    suspend fun setApiCredentials(apiId: Int, apiHash: String) = edit {
        it[Keys.API_ID] = apiId
        it[Keys.API_HASH] = apiHash.trim()
    }

    suspend fun setDownloadTreeUri(uri: String) = edit { it[Keys.DOWNLOAD_TREE] = uri }
    suspend fun setFolderLayout(value: FolderLayout) = edit { it[Keys.FOLDER_LAYOUT] = value.name }
    suspend fun setConcurrency(value: Int) = edit { it[Keys.CONCURRENCY] = value.coerceIn(1, 6) }
    suspend fun setWifiOnly(value: Boolean) = edit { it[Keys.WIFI_ONLY] = value }
    suspend fun setSkipDuplicates(value: Boolean) = edit { it[Keys.SKIP_DUPLICATES] = value }
    suspend fun setRespectRestrictions(value: Boolean) = edit { it[Keys.RESPECT_RESTRICTIONS] = value }
    suspend fun setMaxFileSizeMb(value: Int) = edit { it[Keys.MAX_SIZE_MB] = value.coerceAtLeast(0) }
    suspend fun setIncludeCaptionInName(value: Boolean) = edit { it[Keys.CAPTION_IN_NAME] = value }
    suspend fun setHideFromGallery(value: Boolean) = edit { it[Keys.HIDE_FROM_GALLERY] = value }
    suspend fun setThemeMode(value: ThemeMode) = edit { it[Keys.THEME_MODE] = value.name }
    suspend fun setDynamicColor(value: Boolean) = edit { it[Keys.DYNAMIC_COLOR] = value }

    suspend fun setBrowserHomepage(value: String) = edit { it[Keys.BROWSER_HOME] = value.trim() }
    suspend fun setBrowserSearchEngine(value: SearchEngine) = edit { it[Keys.BROWSER_ENGINE] = value.name }
    suspend fun setBrowserJavaScript(value: Boolean) = edit { it[Keys.BROWSER_JS] = value }
    suspend fun setBrowserBlockPopups(value: Boolean) = edit { it[Keys.BROWSER_POPUPS] = value }
    suspend fun setBrowserDesktopMode(value: Boolean) = edit { it[Keys.BROWSER_DESKTOP] = value }
    suspend fun setBrowserDarkMode(value: Boolean) = edit { it[Keys.BROWSER_DARK] = value }
    suspend fun setBrowserSafeSearch(value: Boolean) = edit { it[Keys.BROWSER_SAFE_SEARCH] = value }
    suspend fun setBrowserSaveHistory(value: Boolean) = edit { it[Keys.BROWSER_HISTORY] = value }

    suspend fun setDedupeMinSizeKb(value: Int) = edit { it[Keys.DEDUPE_MIN_KB] = value.coerceAtLeast(0) }
    suspend fun setDedupeIncludeVideos(value: Boolean) = edit { it[Keys.DEDUPE_VIDEOS] = value }
    suspend fun setDedupeIncludeDocuments(value: Boolean) = edit { it[Keys.DEDUPE_DOCS] = value }
    suspend fun setUseRootAccess(value: Boolean) = edit { it[Keys.USE_ROOT] = value }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit(block)
    }

    private object Keys {
        val API_ID = intPreferencesKey("api_id")
        val API_HASH = stringPreferencesKey("api_hash")
        val DOWNLOAD_TREE = stringPreferencesKey("download_tree_uri")
        val FOLDER_LAYOUT = stringPreferencesKey("folder_layout")
        val CONCURRENCY = intPreferencesKey("concurrency")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val SKIP_DUPLICATES = booleanPreferencesKey("skip_duplicates")
        val RESPECT_RESTRICTIONS = booleanPreferencesKey("respect_restrictions")
        val MAX_SIZE_MB = intPreferencesKey("max_size_mb")
        val CAPTION_IN_NAME = booleanPreferencesKey("caption_in_name")
        val HIDE_FROM_GALLERY = booleanPreferencesKey("hide_from_gallery")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val BROWSER_HOME = stringPreferencesKey("browser_home")
        val BROWSER_ENGINE = stringPreferencesKey("browser_engine")
        val BROWSER_JS = booleanPreferencesKey("browser_js")
        val BROWSER_POPUPS = booleanPreferencesKey("browser_popups")
        val BROWSER_DESKTOP = booleanPreferencesKey("browser_desktop")
        val BROWSER_DARK = booleanPreferencesKey("browser_dark")
        val BROWSER_SAFE_SEARCH = booleanPreferencesKey("browser_safe_search")
        val BROWSER_HISTORY = booleanPreferencesKey("browser_history")
        val DEDUPE_MIN_KB = intPreferencesKey("dedupe_min_kb")
        val DEDUPE_VIDEOS = booleanPreferencesKey("dedupe_videos")
        val DEDUPE_DOCS = booleanPreferencesKey("dedupe_docs")
        val USE_ROOT = booleanPreferencesKey("use_root_access")

        @Suppress("unused")
        val RESERVED = longPreferencesKey("reserved")
    }
}
