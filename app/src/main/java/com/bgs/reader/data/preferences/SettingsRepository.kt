package com.bgs.reader.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bgs.reader.data.model.AppThemeMode
import com.bgs.reader.data.model.BookmarkEntry
import com.bgs.reader.data.model.ColorThemePreset
import com.bgs.reader.data.model.FitMode
import com.bgs.reader.data.model.HighlightCategory
import com.bgs.reader.data.model.ReaderColorFilter
import com.bgs.reader.data.model.ReaderLayoutMode
import com.bgs.reader.data.model.RecentDocEntry
import com.bgs.reader.data.model.StudyNoteEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "bgs_reader_prefs")

data class UserSettings(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val colorPreset: ColorThemePreset = ColorThemePreset.OCEAN_BLUE,
    val customAccentArgb: Long = 0xFF2563EB,
    val readerColorFilter: ReaderColorFilter = ReaderColorFilter.NORMAL,
    val layoutMode: ReaderLayoutMode = ReaderLayoutMode.CONTINUOUS_VERTICAL,
    val fitMode: FitMode = FitMode.FIT_WIDTH,
    val pageSpacingDp: Int = 8,
    val keepScreenAwake: Boolean = false,
    val highContrastUi: Boolean = false,
    val largeTouchTargets: Boolean = false,
    val reducedMotion: Boolean = false,
    val ttsSpeed: Float = 1.0f,
    val lowRamMode: Boolean = false,
    val appLockEnabled: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val pinCode: String = "",
    val autoLockMinutes: Int = 1,
    val customPageBgArgb: Long = 0xFFFFFFFF
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COLOR_PRESET = stringPreferencesKey("color_preset")
        val CUSTOM_ACCENT = longPreferencesKey("custom_accent")
        val READER_FILTER = stringPreferencesKey("reader_filter")
        val LAYOUT_MODE = stringPreferencesKey("layout_mode")
        val FIT_MODE = stringPreferencesKey("fit_mode")
        val PAGE_SPACING = intPreferencesKey("page_spacing")
        val KEEP_AWAKE = booleanPreferencesKey("keep_awake")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        val LARGE_TARGETS = booleanPreferencesKey("large_targets")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val TTS_SPEED = floatPreferencesKey("tts_speed")
        val LOW_RAM_MODE = booleanPreferencesKey("low_ram_mode")
        val APP_LOCK = booleanPreferencesKey("app_lock")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val PIN_CODE = stringPreferencesKey("pin_code")
        val AUTO_LOCK_MIN = intPreferencesKey("auto_lock_min")
        val CUSTOM_PAGE_BG = longPreferencesKey("custom_page_bg")
        val RECENT_DOCS = stringPreferencesKey("recent_docs_json")
        val BOOKMARKS = stringPreferencesKey("bookmarks_json")
        val STUDY_NOTES = stringPreferencesKey("study_notes_json")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() } ?: AppThemeMode.SYSTEM,
            colorPreset = prefs[Keys.COLOR_PRESET]?.let { runCatching { ColorThemePreset.valueOf(it) }.getOrNull() } ?: ColorThemePreset.OCEAN_BLUE,
            customAccentArgb = prefs[Keys.CUSTOM_ACCENT] ?: 0xFF2563EB,
            readerColorFilter = prefs[Keys.READER_FILTER]?.let { runCatching { ReaderColorFilter.valueOf(it) }.getOrNull() } ?: ReaderColorFilter.NORMAL,
            layoutMode = prefs[Keys.LAYOUT_MODE]?.let { runCatching { ReaderLayoutMode.valueOf(it) }.getOrNull() } ?: ReaderLayoutMode.CONTINUOUS_VERTICAL,
            fitMode = prefs[Keys.FIT_MODE]?.let { runCatching { FitMode.valueOf(it) }.getOrNull() } ?: FitMode.FIT_WIDTH,
            pageSpacingDp = prefs[Keys.PAGE_SPACING] ?: 8,
            keepScreenAwake = prefs[Keys.KEEP_AWAKE] ?: false,
            highContrastUi = prefs[Keys.HIGH_CONTRAST] ?: false,
            largeTouchTargets = prefs[Keys.LARGE_TARGETS] ?: false,
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
            ttsSpeed = prefs[Keys.TTS_SPEED] ?: 1.0f,
            lowRamMode = prefs[Keys.LOW_RAM_MODE] ?: false,
            appLockEnabled = prefs[Keys.APP_LOCK] ?: false,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
            pinCode = prefs[Keys.PIN_CODE] ?: "",
            autoLockMinutes = prefs[Keys.AUTO_LOCK_MIN] ?: 1,
            customPageBgArgb = prefs[Keys.CUSTOM_PAGE_BG] ?: 0xFFFFFFFF
        )
    }

    val recentDocsFlow: Flow<List<RecentDocEntry>> = context.dataStore.data.map { prefs ->
        parseRecentDocs(prefs[Keys.RECENT_DOCS] ?: "[]")
    }

    val bookmarksFlow: Flow<List<BookmarkEntry>> = context.dataStore.data.map { prefs ->
        parseBookmarks(prefs[Keys.BOOKMARKS] ?: "[]")
    }

    val studyNotesFlow: Flow<List<StudyNoteEntry>> = context.dataStore.data.map { prefs ->
        parseStudyNotes(prefs[Keys.STUDY_NOTES] ?: "[]")
    }

    suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        context.dataStore.edit { prefs ->
            val current = UserSettings(
                themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() } ?: AppThemeMode.SYSTEM,
                colorPreset = prefs[Keys.COLOR_PRESET]?.let { runCatching { ColorThemePreset.valueOf(it) }.getOrNull() } ?: ColorThemePreset.OCEAN_BLUE,
                customAccentArgb = prefs[Keys.CUSTOM_ACCENT] ?: 0xFF2563EB,
                readerColorFilter = prefs[Keys.READER_FILTER]?.let { runCatching { ReaderColorFilter.valueOf(it) }.getOrNull() } ?: ReaderColorFilter.NORMAL,
                layoutMode = prefs[Keys.LAYOUT_MODE]?.let { runCatching { ReaderLayoutMode.valueOf(it) }.getOrNull() } ?: ReaderLayoutMode.CONTINUOUS_VERTICAL,
                fitMode = prefs[Keys.FIT_MODE]?.let { runCatching { FitMode.valueOf(it) }.getOrNull() } ?: FitMode.FIT_WIDTH,
                pageSpacingDp = prefs[Keys.PAGE_SPACING] ?: 8,
                keepScreenAwake = prefs[Keys.KEEP_AWAKE] ?: false,
                highContrastUi = prefs[Keys.HIGH_CONTRAST] ?: false,
                largeTouchTargets = prefs[Keys.LARGE_TARGETS] ?: false,
                reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
                ttsSpeed = prefs[Keys.TTS_SPEED] ?: 1.0f,
                lowRamMode = prefs[Keys.LOW_RAM_MODE] ?: false,
                appLockEnabled = prefs[Keys.APP_LOCK] ?: false,
                biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
                pinCode = prefs[Keys.PIN_CODE] ?: "",
                autoLockMinutes = prefs[Keys.AUTO_LOCK_MIN] ?: 1,
                customPageBgArgb = prefs[Keys.CUSTOM_PAGE_BG] ?: 0xFFFFFFFF
            )
            val next = transform(current)
            prefs[Keys.THEME_MODE] = next.themeMode.name
            prefs[Keys.COLOR_PRESET] = next.colorPreset.name
            prefs[Keys.CUSTOM_ACCENT] = next.customAccentArgb
            prefs[Keys.READER_FILTER] = next.readerColorFilter.name
            prefs[Keys.LAYOUT_MODE] = next.layoutMode.name
            prefs[Keys.FIT_MODE] = next.fitMode.name
            prefs[Keys.PAGE_SPACING] = next.pageSpacingDp
            prefs[Keys.KEEP_AWAKE] = next.keepScreenAwake
            prefs[Keys.HIGH_CONTRAST] = next.highContrastUi
            prefs[Keys.LARGE_TARGETS] = next.largeTouchTargets
            prefs[Keys.REDUCED_MOTION] = next.reducedMotion
            prefs[Keys.TTS_SPEED] = next.ttsSpeed
            prefs[Keys.LOW_RAM_MODE] = next.lowRamMode
            prefs[Keys.APP_LOCK] = next.appLockEnabled
            prefs[Keys.BIOMETRIC_LOCK] = next.biometricLockEnabled
            prefs[Keys.PIN_CODE] = next.pinCode
            prefs[Keys.AUTO_LOCK_MIN] = next.autoLockMinutes
            prefs[Keys.CUSTOM_PAGE_BG] = next.customPageBgArgb
        }
    }

    suspend fun upsertRecentDoc(entry: RecentDocEntry) {
        context.dataStore.edit { prefs ->
            val list = parseRecentDocs(prefs[Keys.RECENT_DOCS] ?: "[]").toMutableList()
            val idx = list.indexOfFirst { it.uriString == entry.uriString }
            if (idx >= 0) {
                val existing = list[idx]
                list[idx] = entry.copy(
                    isFavourite = existing.isFavourite || entry.isFavourite,
                    tags = if (entry.tags.isEmpty()) existing.tags else entry.tags
                )
            } else {
                list.add(0, entry)
            }
            val trimmed = list.sortedByDescending { it.lastOpened }.take(50)
            prefs[Keys.RECENT_DOCS] = serializeRecentDocs(trimmed)
        }
    }

    suspend fun toggleFavourite(uriString: String) {
        context.dataStore.edit { prefs ->
            val list = parseRecentDocs(prefs[Keys.RECENT_DOCS] ?: "[]").map {
                if (it.uriString == uriString) it.copy(isFavourite = !it.isFavourite) else it
            }
            prefs[Keys.RECENT_DOCS] = serializeRecentDocs(list)
        }
    }

    suspend fun clearRecentDocs() {
        context.dataStore.edit { prefs ->
            prefs[Keys.RECENT_DOCS] = "[]"
        }
    }

    suspend fun addBookmark(bookmark: BookmarkEntry) {
        context.dataStore.edit { prefs ->
            val list = parseBookmarks(prefs[Keys.BOOKMARKS] ?: "[]").toMutableList()
            if (list.none { it.uriString == bookmark.uriString && it.pageIndex == bookmark.pageIndex }) {
                list.add(0, bookmark)
            }
            prefs[Keys.BOOKMARKS] = serializeBookmarks(list)
        }
    }

    suspend fun removeBookmark(id: String) {
        context.dataStore.edit { prefs ->
            val list = parseBookmarks(prefs[Keys.BOOKMARKS] ?: "[]").filterNot { it.id == id }
            prefs[Keys.BOOKMARKS] = serializeBookmarks(list)
        }
    }

    suspend fun addStudyNote(note: StudyNoteEntry) {
        context.dataStore.edit { prefs ->
            val list = parseStudyNotes(prefs[Keys.STUDY_NOTES] ?: "[]").toMutableList()
            list.add(0, note)
            prefs[Keys.STUDY_NOTES] = serializeStudyNotes(list)
        }
    }

    suspend fun removeStudyNote(id: String) {
        context.dataStore.edit { prefs ->
            val list = parseStudyNotes(prefs[Keys.STUDY_NOTES] ?: "[]").filterNot { it.id == id }
            prefs[Keys.STUDY_NOTES] = serializeStudyNotes(list)
        }
    }

    suspend fun resetAllSettings() {
        context.dataStore.edit { it.clear() }
    }

    private fun parseRecentDocs(json: String): List<RecentDocEntry> = runCatching {
        val arr = JSONArray(json)
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            val tagsArr = o.optJSONArray("tags") ?: JSONArray()
            val tags = List(tagsArr.length()) { t -> tagsArr.optString(t) }
            RecentDocEntry(
                uriString = o.getString("uriString"),
                name = o.getString("name"),
                lastPage = o.optInt("lastPage", 0),
                totalPages = o.optInt("totalPages", 0),
                sizeBytes = o.optLong("sizeBytes", 0L),
                lastOpened = o.optLong("lastOpened", 0L),
                isFavourite = o.optBoolean("isFavourite", false),
                tags = tags
            )
        }
    }.getOrDefault(emptyList())

    private fun serializeRecentDocs(list: List<RecentDocEntry>): String {
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(JSONObject().apply {
                put("uriString", d.uriString)
                put("name", d.name)
                put("lastPage", d.lastPage)
                put("totalPages", d.totalPages)
                put("sizeBytes", d.sizeBytes)
                put("lastOpened", d.lastOpened)
                put("isFavourite", d.isFavourite)
                put("tags", JSONArray(d.tags))
            })
        }
        return arr.toString()
    }

    private fun parseBookmarks(json: String): List<BookmarkEntry> = runCatching {
        val arr = JSONArray(json)
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            BookmarkEntry(
                id = o.getString("id"),
                uriString = o.getString("uriString"),
                fileName = o.getString("fileName"),
                pageIndex = o.getInt("pageIndex"),
                label = o.getString("label"),
                createdAt = o.optLong("createdAt", 0L)
            )
        }
    }.getOrDefault(emptyList())

    private fun serializeBookmarks(list: List<BookmarkEntry>): String {
        val arr = JSONArray()
        list.forEach { b ->
            arr.put(JSONObject().apply {
                put("id", b.id)
                put("uriString", b.uriString)
                put("fileName", b.fileName)
                put("pageIndex", b.pageIndex)
                put("label", b.label)
                put("createdAt", b.createdAt)
            })
        }
        return arr.toString()
    }

    private fun parseStudyNotes(json: String): List<StudyNoteEntry> = runCatching {
        val arr = JSONArray(json)
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            StudyNoteEntry(
                id = o.getString("id"),
                uriString = o.getString("uriString"),
                fileName = o.getString("fileName"),
                pageIndex = o.getInt("pageIndex"),
                category = runCatching { HighlightCategory.valueOf(o.getString("category")) }
                    .getOrDefault(HighlightCategory.IMPORTANT),
                content = o.getString("content"),
                createdAt = o.optLong("createdAt", 0L)
            )
        }
    }.getOrDefault(emptyList())

    private fun serializeStudyNotes(list: List<StudyNoteEntry>): String {
        val arr = JSONArray()
        list.forEach { n ->
            arr.put(JSONObject().apply {
                put("id", n.id)
                put("uriString", n.uriString)
                put("fileName", n.fileName)
                put("pageIndex", n.pageIndex)
                put("category", n.category.name)
                put("content", n.content)
                put("createdAt", n.createdAt)
            })
        }
        return arr.toString()
    }
}
