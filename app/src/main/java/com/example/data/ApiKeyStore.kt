package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ai.AiProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.apiKeyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "muse_settings"
)

/**
 * The user's AI provider choice and API keys, entered once inside the app
 * and kept only on this device (DataStore Preferences). No Firebase project,
 * no .env file and no developer setup is needed to use the agent — and no
 * key is ever baked into the APK: keys are user-entered only, one per
 * provider, and the user can switch providers at any time.
 */
class ApiKeyStore(private val context: Context) {

    companion object {
        private val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        private val GROQ_API_KEY = stringPreferencesKey("groq_api_key")
        private val OPENROUTER_API_KEY = stringPreferencesKey("openrouter_api_key")
        private val SELECTED_PROVIDER = stringPreferencesKey("ai_provider")
    }

    private fun keyFor(provider: AiProvider) = when (provider) {
        AiProvider.GEMINI -> GEMINI_API_KEY
        AiProvider.GROQ -> GROQ_API_KEY
        AiProvider.OPENROUTER -> OPENROUTER_API_KEY
    }

    /** The provider the user picked (Gemini by default). */
    val selectedProvider: Flow<AiProvider> = context.apiKeyDataStore.data
        .map { AiProvider.fromId(it[SELECTED_PROVIDER]) }

    suspend fun currentProvider(): AiProvider = selectedProvider.first()

    suspend fun saveProvider(provider: AiProvider) {
        context.apiKeyDataStore.edit { it[SELECTED_PROVIDER] = provider.id }
    }

    /** The saved key for [provider], or "" when the user has not entered one yet. */
    fun keyFlow(provider: AiProvider): Flow<String> = context.apiKeyDataStore.data
        .map { it[keyFor(provider)].orEmpty() }

    suspend fun currentKeyFor(provider: AiProvider): String = keyFlow(provider).first()

    suspend fun saveKeyFor(provider: AiProvider, key: String) {
        context.apiKeyDataStore.edit { it[keyFor(provider)] = key.trim() }
    }

    suspend fun clearKeyFor(provider: AiProvider) {
        context.apiKeyDataStore.edit { it.remove(keyFor(provider)) }
    }

    /** The saved Gemini key, or "" when the user has not entered one yet. */
    val apiKey: Flow<String> = keyFlow(AiProvider.GEMINI)

    suspend fun currentApiKey(): String = currentKeyFor(AiProvider.GEMINI)

    suspend fun saveApiKey(key: String) {
        saveKeyFor(AiProvider.GEMINI, key)
    }

    suspend fun clearApiKey() {
        clearKeyFor(AiProvider.GEMINI)
    }
}
