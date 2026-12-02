package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.apiKeyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "muse_settings"
)

/**
 * The user's Gemini API key, entered once inside the app and kept only on
 * this device (DataStore Preferences). No Firebase project, no .env file and
 * no developer setup is needed to use the agent.
 */
class ApiKeyStore(private val context: Context) {

    companion object {
        private val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
    }

    /** The saved key, or "" when the user has not entered one yet. */
    val apiKey: Flow<String> = context.apiKeyDataStore.data
        .map { it[GEMINI_API_KEY].orEmpty() }

    suspend fun currentApiKey(): String = apiKey.first()

    suspend fun saveApiKey(key: String) {
        context.apiKeyDataStore.edit { it[GEMINI_API_KEY] = key.trim() }
    }

    suspend fun clearApiKey() {
        context.apiKeyDataStore.edit { it.remove(GEMINI_API_KEY) }
    }
}
