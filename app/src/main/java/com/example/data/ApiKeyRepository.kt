package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.CryptoKeyManager
import com.example.model.AiProvider
import com.example.model.ApiConfiguration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.apiConfigDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "viralcut_ai_config"
)

class ApiKeyRepository(context: Context) {
    private val dataStore = context.applicationContext.apiConfigDataStore

    private val selectedProviderKey = stringPreferencesKey("selected_provider")

    private fun modelPrefKey(provider: AiProvider) =
        stringPreferencesKey("model_${provider.name}")

    private fun encryptedApiKeyPref(provider: AiProvider) =
        stringPreferencesKey("enc_key_${provider.name}")

    val configFlow: Flow<ApiConfiguration> = dataStore.data.map { prefs ->
        val provider = AiProvider.fromRaw(
            prefs[selectedProviderKey] ?: AiProvider.GEMINI_FIREBASE.name
        )
        val models = AiProvider.entries.associateWith { p ->
            prefs[modelPrefKey(p)]?.takeIf { it.isNotBlank() } ?: p.defaultModel
        }
        val keys = AiProvider.entries
            .filter { it.requiresApiKey }
            .associateWith { p ->
                val encrypted = prefs[encryptedApiKeyPref(p)].orEmpty()
                if (encrypted.isNotBlank()) CryptoKeyManager.decrypt(encrypted) else ""
            }
        ApiConfiguration(
            selectedProvider = provider,
            selectedModels = models,
            apiKeys = keys
        )
    }

    suspend fun selectProvider(provider: AiProvider) {
        dataStore.edit { prefs ->
            prefs[selectedProviderKey] = provider.name
        }
    }

    suspend fun selectModel(provider: AiProvider, model: String) {
        dataStore.edit { prefs ->
            prefs[modelPrefKey(provider)] = model.trim()
        }
    }

    suspend fun saveApiKey(provider: AiProvider, plainApiKey: String) {
        val trimmed = plainApiKey.trim()
        val encrypted = if (trimmed.isNotEmpty()) CryptoKeyManager.encrypt(trimmed) else ""
        dataStore.edit { prefs ->
            if (encrypted.isNotEmpty()) {
                prefs[encryptedApiKeyPref(provider)] = encrypted
            } else {
                prefs.remove(encryptedApiKeyPref(provider))
            }
        }
    }

    suspend fun clearApiKey(provider: AiProvider) {
        dataStore.edit { prefs ->
            prefs.remove(encryptedApiKeyPref(provider))
        }
    }
}
