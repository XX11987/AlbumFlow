package com.albumflow.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** 相册列表的排序方式。相册与收藏两个页共用同一份设置。 */
enum class SortMode { NAME_ASC, NAME_DESC, TIME_DESC, TIME_ASC }

/** 阅读器版式：长条连续滚动 / 单张竖向翻页。全局记住。 */
enum class ReadMode { STRIP, SINGLE }

/** 相册列表的排版：两列大格 / 三列小格 / 单列列表。相册与收藏两个页共用。 */
enum class AlbumLayout { LARGE, SMALL, LIST }

/** 多标签筛选匹配模式：AND（同时满足所有选中标签）/ OR（满足任一选中标签）。 */
enum class TagMatchMode { AND, OR }

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsStore(private val context: Context) {

    private val themeKey = stringPreferencesKey("theme_mode")
    private val sortKey = stringPreferencesKey("sort_mode")
    private val readModeKey = stringPreferencesKey("read_mode")
    private val albumLayoutKey = stringPreferencesKey("album_layout")
    private val tagMatchModeKey = stringPreferencesKey("tag_match_mode")

    val themeMode: Flow<ThemeMode> = context.settingsDataStore.data.map { prefs ->
        when (prefs[themeKey]) {
            "LIGHT" -> ThemeMode.LIGHT
            "DARK" -> ThemeMode.DARK
            else -> ThemeMode.SYSTEM
        }
    }

    val sortMode: Flow<SortMode> = context.settingsDataStore.data.map { prefs ->
        when (prefs[sortKey]) {
            "NAME_DESC" -> SortMode.NAME_DESC
            "TIME_DESC" -> SortMode.TIME_DESC
            "TIME_ASC" -> SortMode.TIME_ASC
            else -> SortMode.NAME_ASC
        }
    }

    val readMode: Flow<ReadMode> = context.settingsDataStore.data.map { prefs ->
        if (prefs[readModeKey] == "SINGLE") ReadMode.SINGLE else ReadMode.STRIP
    }

    val albumLayout: Flow<AlbumLayout> = context.settingsDataStore.data.map { prefs ->
        when (prefs[albumLayoutKey]) {
            "SMALL" -> AlbumLayout.SMALL
            "LIST" -> AlbumLayout.LIST
            else -> AlbumLayout.LARGE
        }
    }

    val tagMatchMode: Flow<TagMatchMode> = context.settingsDataStore.data.map { prefs ->
        if (prefs[tagMatchModeKey] == "OR") TagMatchMode.OR else TagMatchMode.AND
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[themeKey] = mode.name
        }
    }

    suspend fun setSortMode(mode: SortMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[sortKey] = mode.name
        }
    }

    suspend fun setReadMode(mode: ReadMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[readModeKey] = mode.name
        }
    }

    suspend fun setAlbumLayout(layout: AlbumLayout) {
        context.settingsDataStore.edit { prefs ->
            prefs[albumLayoutKey] = layout.name
        }
    }

    suspend fun setTagMatchMode(mode: TagMatchMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[tagMatchModeKey] = mode.name
        }
    }
}
