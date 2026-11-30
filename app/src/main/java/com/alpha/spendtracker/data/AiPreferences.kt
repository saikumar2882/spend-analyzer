package com.alpha.spendtracker.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Calendar

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ai_preferences")

data class AiPreferences(
    val defaultCurrency: String = "₹",
    val defaultApp: String = "Google Pay",
    val defaultPurpose: String = "Others",
    val dailyUsageCount: Int = 0,
    val lastUsageDate: Long = 0L,
    val isConfigured: Boolean = false,
    val isBiometricEnabled: Boolean = false,
    // Whether we've already offered to enable app-lock once on this device, so the one-time
    // prompt never nags again after the user enables or dismisses it.
    val hasPromptedBiometric: Boolean = false,
    val dismissedUpdateVersion: String = "",
    val lastVoiceLanguage: String = "te-IN",
    val monthlyBudget: Double = 0.0,
    val isDynamicColorEnabled: Boolean = false,
    val isOledBlackEnabled: Boolean = false,
    val isE2eEncryptionEnabled: Boolean = false,
    val hasAcceptedPrivacyPolicy: Boolean = false,
    val userAppOrder: List<String> = emptyList(),
    val userCategoryOrder: List<String> = emptyList(),
    // Apps and categories the user added; see CustomPresets.
    val customPresets: CustomPresets = CustomPresets.EMPTY,
    val settingsUpdatedAt: Long = 0L
)

class AiPreferencesRepository(private val context: Context) {

    private object PreferencesKeys {
        val CURRENCY = stringPreferencesKey("default_currency")
        val APP = stringPreferencesKey("default_app")
        val PURPOSE = stringPreferencesKey("default_purpose")
        val USAGE_COUNT = intPreferencesKey("daily_usage_count")
        val LAST_USAGE_DATE = longPreferencesKey("last_usage_date")
        val IS_CONFIGURED = booleanPreferencesKey("is_configured")
        val IS_BIOMETRIC_ENABLED = booleanPreferencesKey("is_biometric_enabled")
        val HAS_PROMPTED_BIOMETRIC = booleanPreferencesKey("has_prompted_biometric")
        val DISMISSED_UPDATE_VERSION = stringPreferencesKey("dismissed_update_version")
        val LAST_VOICE_LANGUAGE = stringPreferencesKey("last_voice_language")
        val MONTHLY_BUDGET = doublePreferencesKey("monthly_budget")
        val IS_DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("is_dynamic_color_enabled")
        val IS_OLED_BLACK_ENABLED = booleanPreferencesKey("is_oled_black_enabled")
        val IS_E2E_ENCRYPTION_ENABLED = booleanPreferencesKey("is_e2e_encryption_enabled")
        val HAS_ACCEPTED_PRIVACY_POLICY = booleanPreferencesKey("has_accepted_privacy_policy")
        val APP_ORDER = stringPreferencesKey("user_app_order")
        val CATEGORY_ORDER = stringPreferencesKey("user_category_order")
        val CUSTOM_APPS = stringPreferencesKey("custom_apps")
        val CUSTOM_CATEGORIES = stringPreferencesKey("custom_categories")
        val SETTINGS_UPDATED_AT = longPreferencesKey("settings_updated_at")
    }

    val aiPreferencesFlow: Flow<AiPreferences> = context.dataStore.data
        .map { preferences ->
            val lastDate = preferences[PreferencesKeys.LAST_USAGE_DATE] ?: 0L
            val currentCount = preferences[PreferencesKeys.USAGE_COUNT] ?: 0
            
            // Reset count if it's a new day
            val isNewDay = !isSameDay(lastDate, System.currentTimeMillis())
            val finalCount = if (isNewDay) 0 else currentCount

            val appOrderRaw = preferences[PreferencesKeys.APP_ORDER]
            val appOrderList = if (!appOrderRaw.isNullOrBlank()) {
                appOrderRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            } else emptyList()

            val catOrderRaw = preferences[PreferencesKeys.CATEGORY_ORDER]
            val catOrderList = if (!catOrderRaw.isNullOrBlank()) {
                catOrderRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            } else emptyList()

            AiPreferences(
                defaultCurrency = preferences[PreferencesKeys.CURRENCY] ?: "₹",
                defaultApp = preferences[PreferencesKeys.APP] ?: "Google Pay",
                defaultPurpose = preferences[PreferencesKeys.PURPOSE] ?: "Others",
                dailyUsageCount = finalCount,
                lastUsageDate = lastDate,
                isConfigured = preferences[PreferencesKeys.IS_CONFIGURED] ?: false,
                isBiometricEnabled = preferences[PreferencesKeys.IS_BIOMETRIC_ENABLED] ?: false,
                hasPromptedBiometric = preferences[PreferencesKeys.HAS_PROMPTED_BIOMETRIC] ?: false,
                dismissedUpdateVersion = preferences[PreferencesKeys.DISMISSED_UPDATE_VERSION] ?: "",
                lastVoiceLanguage = preferences[PreferencesKeys.LAST_VOICE_LANGUAGE] ?: "te-IN",
                monthlyBudget = preferences[PreferencesKeys.MONTHLY_BUDGET] ?: 0.0,
                isDynamicColorEnabled = preferences[PreferencesKeys.IS_DYNAMIC_COLOR_ENABLED] ?: false,
                isOledBlackEnabled = preferences[PreferencesKeys.IS_OLED_BLACK_ENABLED] ?: false,
                isE2eEncryptionEnabled = preferences[PreferencesKeys.IS_E2E_ENCRYPTION_ENABLED] ?: false,
                hasAcceptedPrivacyPolicy = preferences[PreferencesKeys.HAS_ACCEPTED_PRIVACY_POLICY] ?: false,
                userAppOrder = appOrderList,
                userCategoryOrder = catOrderList,
                customPresets = CustomPresets(
                    apps = CustomPresets.decode(preferences[PreferencesKeys.CUSTOM_APPS]),
                    categories = CustomPresets.decode(preferences[PreferencesKeys.CUSTOM_CATEGORIES])
                ),
                settingsUpdatedAt = preferences[PreferencesKeys.SETTINGS_UPDATED_AT] ?: 0L
            )
        }

    suspend fun updateSettings(currency: String, app: String, purpose: String) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.CURRENCY] = currency
            preferences[PreferencesKeys.APP] = app
            preferences[PreferencesKeys.PURPOSE] = purpose
            preferences[PreferencesKeys.IS_CONFIGURED] = true
        }
    }

    suspend fun updateBiometricEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_BIOMETRIC_ENABLED] = enabled
        }
    }

    /** Marks the one-time app-lock offer as shown so it is never prompted again. */
    suspend fun setBiometricPrompted() {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.HAS_PROMPTED_BIOMETRIC] = true
        }
    }

    /** Remembers the version the user already dismissed/downloaded so we never nag about it again. */
    suspend fun setDismissedUpdateVersion(version: String) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISMISSED_UPDATE_VERSION] = version
        }
    }

    suspend fun updateVoiceLanguage(language: String) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_VOICE_LANGUAGE] = language
        }
    }

    suspend fun updateMonthlyBudget(budget: Double) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.MONTHLY_BUDGET] = budget
            preferences[PreferencesKeys.SETTINGS_UPDATED_AT] = System.currentTimeMillis()
        }
    }

    suspend fun updateDynamicColor(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_DYNAMIC_COLOR_ENABLED] = enabled
        }
    }

    suspend fun updateOledBlack(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_OLED_BLACK_ENABLED] = enabled
        }
    }

    suspend fun updateE2eEncryption(enabled: Boolean) {
        try {
            context.dataStore.edit { preferences ->
                if (preferences[PreferencesKeys.IS_E2E_ENCRYPTION_ENABLED] != enabled) {
                    preferences[PreferencesKeys.IS_E2E_ENCRYPTION_ENABLED] = enabled
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("AiPreferencesRepository", "Failed to update E2E encryption setting", e)
        }
    }

    suspend fun updatePrivacyPolicyAccepted(accepted: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.HAS_ACCEPTED_PRIVACY_POLICY] = accepted
        }
    }

    suspend fun updateAppOrder(order: List<String>) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.APP_ORDER] = order.joinToString(",")
            preferences[PreferencesKeys.SETTINGS_UPDATED_AT] = System.currentTimeMillis()
        }
    }

    suspend fun updateCategoryOrder(order: List<String>) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.CATEGORY_ORDER] = order.joinToString(",")
            preferences[PreferencesKeys.SETTINGS_UPDATED_AT] = System.currentTimeMillis()
        }
    }

    /** Remembers [name] as one of the user's apps. A name that is already known is ignored (see [CustomPresets.withApp]). */
    suspend fun addCustomApp(name: String) = updateCustomPresets { it.withApp(name) }

    suspend fun addCustomCategory(name: String) = updateCustomPresets { it.withCategory(name) }

    suspend fun removeCustomApp(name: String) = updateCustomPresets { it.withoutApp(name) }

    suspend fun removeCustomCategory(name: String) = updateCustomPresets { it.withoutCategory(name) }

    suspend fun setCustomPresets(apps: List<String>, categories: List<String>) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.CUSTOM_APPS] = CustomPresets.encode(apps)
            preferences[PreferencesKeys.CUSTOM_CATEGORIES] = CustomPresets.encode(categories)
            preferences[PreferencesKeys.SETTINGS_UPDATED_AT] = System.currentTimeMillis()
        }
    }

    // Read-modify-write inside one edit, so two quick additions can't overwrite each other.
    private suspend fun updateCustomPresets(change: (CustomPresets) -> CustomPresets) {
        context.dataStore.edit { preferences ->
            val current = CustomPresets(
                apps = CustomPresets.decode(preferences[PreferencesKeys.CUSTOM_APPS]),
                categories = CustomPresets.decode(preferences[PreferencesKeys.CUSTOM_CATEGORIES])
            )
            val updated = change(current)
            if (updated != current) {
                preferences[PreferencesKeys.CUSTOM_APPS] = CustomPresets.encode(updated.apps)
                preferences[PreferencesKeys.CUSTOM_CATEGORIES] = CustomPresets.encode(updated.categories)
                preferences[PreferencesKeys.SETTINGS_UPDATED_AT] = System.currentTimeMillis()
            }
        }
    }

    // Keyed by user: this DataStore is device-wide, but the chat rows are per account.
    private fun chatClearedAtKey(userId: String) = longPreferencesKey("chat_cleared_at_$userId")

    /** Messages at or before this time are hidden from the assistant's chat; 0 means none are. */
    fun chatClearedAtFlow(userId: String): Flow<Long> = context.dataStore.data
        .map { it[chatClearedAtKey(userId)] ?: 0L }

    suspend fun setChatClearedAt(userId: String, time: Long) {
        context.dataStore.edit { it[chatClearedAtKey(userId)] = time }
    }

    suspend fun incrementUsage() {
        context.dataStore.edit { preferences ->
            val lastDate = preferences[PreferencesKeys.LAST_USAGE_DATE] ?: 0L
            val currentCount = preferences[PreferencesKeys.USAGE_COUNT] ?: 0
            
            val currentTime = System.currentTimeMillis()
            if (isSameDay(lastDate, currentTime)) {
                preferences[PreferencesKeys.USAGE_COUNT] = currentCount + 1
            } else {
                preferences[PreferencesKeys.USAGE_COUNT] = 1
                preferences[PreferencesKeys.LAST_USAGE_DATE] = currentTime
            }
        }
    }

    private fun isSameDay(time1: Long, time2: Long): Boolean {
        if (time1 == 0L) return false
        val cal1 = Calendar.getInstance().apply { timeInMillis = time1 }
        val cal2 = Calendar.getInstance().apply { timeInMillis = time2 }
        return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&
               cal1.get(Calendar.DAY_OF_YEAR) == cal2.get(Calendar.DAY_OF_YEAR)
    }
}
