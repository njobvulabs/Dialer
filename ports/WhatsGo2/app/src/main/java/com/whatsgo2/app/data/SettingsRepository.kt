package com.whatsgo2.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.whatsgo2.app.ui.settings.SettingsRegistry
import com.whatsgo2.app.ui.settings.model.SettingType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged

val Context.appSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "whatsgo2_settings"
)

class SettingsRepository(private val context: Context) {

    val appContext: Context get() = context.applicationContext

    private val ds = context.appSettingsDataStore

    fun observeBoolean(id: String, default: Boolean = false): Flow<Boolean> =
        ds.data.map { it[booleanPreferencesKey(id)] ?: default }.distinctUntilChanged()

    fun observeString(id: String, default: String = ""): Flow<String> =
        ds.data.map { it[stringPreferencesKey(id)] ?: default }.distinctUntilChanged()

    suspend fun getBoolean(id: String, default: Boolean = false): Boolean =
        ds.data.first()[booleanPreferencesKey(id)] ?: default

    suspend fun getString(id: String, default: String = ""): String =
        ds.data.first()[stringPreferencesKey(id)] ?: default

    suspend fun getStringSet(id: String): Set<String> =
        ds.data.first()[stringSetPreferencesKey(id)].orEmpty()

    suspend fun setBoolean(id: String, value: Boolean) {
        ds.edit { it[booleanPreferencesKey(id)] = value }
    }

    suspend fun setString(id: String, value: String) {
        ds.edit { it[stringPreferencesKey(id)] = value }
    }

    fun observeStringSet(id: String): Flow<Set<String>> =
        ds.data.map { it[stringSetPreferencesKey(id)].orEmpty() }.distinctUntilChanged()

    /** Adds or removes one entry in a single write, so quick changes do not overwrite each other. */
    suspend fun setInStringSet(id: String, entry: String, present: Boolean) {
        ds.edit {
            val key = stringSetPreferencesKey(id)
            val now = it[key].orEmpty()
            it[key] = if (present) now + entry else now - entry
        }
    }

    suspend fun clearAll() {
        ds.edit { it.clear() }
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun <T> get(id: String): T {
        val def = SettingsRegistry.interactive.firstOrNull { it.id == id }
            ?: throw IllegalArgumentException("Unknown setting: $id")
        return when (def.type) {
            SettingType.TOGGLE        -> getBoolean(id, def.defaultValue) as T
            SettingType.SINGLE_SELECT -> getString(id, def.defaultOptionKey) as T
            else -> throw UnsupportedOperationException("'$id' is not a value type")
        }
    }
}
