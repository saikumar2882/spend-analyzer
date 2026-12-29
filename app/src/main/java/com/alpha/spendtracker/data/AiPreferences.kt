package com.alpha.spendtracker.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.google.firebase.firestore.DocumentSnapshot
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
    val isPrivacyModeEnabled: Boolean = false,
    val isE2eEncryptionEnabled: Boolean = false,
    val hasAcceptedPrivacyPolicy: Boolean = false,
    val userAppOrder: List<String> = emptyList(),
    val userCategoryOrder: List<String> = emptyList(),
    // Apps and categories the user added; see CustomPresets.
    val customPresets: CustomPresets = CustomPresets.EMPTY,
    val settingsUpdatedAt: Long = 0L,
    val monthlyBudgetUpdatedAt: Long = 0L,
    val customAppsUpdatedAt: Long = 0L,
    val customCategoriesUpdatedAt: Long = 0L,
    val userAppOrderUpdatedAt: Long = 0L,
    val userCategoryOrderUpdatedAt: Long = 0L
)

/**
 * Shared schema and last-write-wins reconciliation rules for `users/{uid}/profile/settings`.
 *
 * Each synced field keeps its own timestamp so updating one field on one device (for example,
 * adding a custom app) never overwrites or advances an unrelated field changed on another device
 * (for example, adding a custom category or changing the monthly budget).
 */
object UserSettingsSync {
    const val SETTINGS_DOC = "settings"

    const val FIELD_MONTHLY_BUDGET = "monthlyBudget"
    const val FIELD_MONTHLY_BUDGET_UPDATED_AT = "monthlyBudgetUpdatedAt"
    const val FIELD_CUSTOM_APPS = "customApps"
    const val FIELD_CUSTOM_APPS_UPDATED_AT = "customAppsUpdatedAt"
    const val FIELD_CUSTOM_CATEGORIES = "customCategories"
    const val FIELD_CUSTOM_CATEGORIES_UPDATED_AT = "customCategoriesUpdatedAt"
    const val FIELD_USER_APP_ORDER = "userAppOrder"
    const val FIELD_USER_APP_ORDER_UPDATED_AT = "userAppOrderUpdatedAt"
    const val FIELD_USER_CATEGORY_ORDER = "userCategoryOrder"
    const val FIELD_USER_CATEGORY_ORDER_UPDATED_AT = "userCategoryOrderUpdatedAt"
    // Document-level timestamp kept for backward compatibility with older app versions.
    const val FIELD_UPDATED_AT = "updatedAt"

    data class RemoteUserSettings(
        val monthlyBudget: Double? = null,
        val monthlyBudgetUpdatedAt: Long? = null,
        val customApps: List<String>? = null,
        val customAppsUpdatedAt: Long? = null,
        val customCategories: List<String>? = null,
        val customCategoriesUpdatedAt: Long? = null,
        val userAppOrder: List<String>? = null,
        val userAppOrderUpdatedAt: Long? = null,
        val userCategoryOrder: List<String>? = null,
        val userCategoryOrderUpdatedAt: Long? = null,
        val docUpdatedAt: Long = 0L
    )

    data class SyncPlan(
        val fieldsToPush: Map<String, Any>,
        val timestampsToStampLocally: Map<String, Long>,
        val shouldPull: Boolean
    )

    fun fromSnapshot(doc: DocumentSnapshot): RemoteUserSettings = RemoteUserSettings(
        monthlyBudget = doc.getDouble(FIELD_MONTHLY_BUDGET),
        monthlyBudgetUpdatedAt = doc.getLong(FIELD_MONTHLY_BUDGET_UPDATED_AT),
        customApps = (doc.get(FIELD_CUSTOM_APPS) as? List<*>)?.filterIsInstance<String>(),
        customAppsUpdatedAt = doc.getLong(FIELD_CUSTOM_APPS_UPDATED_AT),
        customCategories = (doc.get(FIELD_CUSTOM_CATEGORIES) as? List<*>)?.filterIsInstance<String>(),
        customCategoriesUpdatedAt = doc.getLong(FIELD_CUSTOM_CATEGORIES_UPDATED_AT),
        userAppOrder = (doc.get(FIELD_USER_APP_ORDER) as? List<*>)?.filterIsInstance<String>(),
        userAppOrderUpdatedAt = doc.getLong(FIELD_USER_APP_ORDER_UPDATED_AT),
        userCategoryOrder = (doc.get(FIELD_USER_CATEGORY_ORDER) as? List<*>)?.filterIsInstance<String>(),
        userCategoryOrderUpdatedAt = doc.getLong(FIELD_USER_CATEGORY_ORDER_UPDATED_AT),
        docUpdatedAt = doc.getLong(FIELD_UPDATED_AT) ?: 0L
    )

    /**
     * Decides whether a remote field value should overwrite the local copy.
     *
     * When both sides sit on the legacy `0L` baseline (created before timestamps were recorded),
     * prefer a non-default remote value over empty local defaults so a fresh device adopts legacy
     * cloud settings, while never wiping non-empty local data with a legacy empty field.
     */
    fun shouldApplyRemote(
        effectiveRemoteTs: Long,
        localTs: Long,
        remoteIsNonDefault: Boolean,
        localIsNonDefault: Boolean
    ): Boolean = when {
        effectiveRemoteTs > localTs -> true
        localTs == 0L && effectiveRemoteTs == 0L -> remoteIsNonDefault || !localIsNonDefault
        else -> false
    }

    /** Computes what `SyncWorker` should pull from and push to `users/{uid}/profile/settings`. */
    fun reconcile(local: AiPreferences, remote: RemoteUserSettings?, now: Long): SyncPlan {
        val push = linkedMapOf<String, Any>()
        val stampLocal = linkedMapOf<String, Long>()
        var shouldPull = false
        var maxPushedTs = 0L

        fun planField(
            fieldKey: String,
            tsKey: String,
            localValue: Any,
            localTs: Long,
            localNonDefault: Boolean,
            remoteValue: Any?,
            remoteFieldTs: Long?,
            remoteNonDefault: Boolean
        ) {
            val remotePresent = remote != null && remoteValue != null
            val effectiveRemoteTs = if (remotePresent) {
                remoteFieldTs ?: remote.docUpdatedAt
            } else {
                0L
            }

            if (remotePresent && shouldApplyRemote(effectiveRemoteTs, localTs, remoteNonDefault, localNonDefault)) {
                shouldPull = true
                return
            }

            when {
                localTs > effectiveRemoteTs -> {
                    push[fieldKey] = localValue
                    push[tsKey] = localTs
                    maxPushedTs = maxOf(maxPushedTs, localTs)
                }
                localTs == 0L && !remotePresent && localNonDefault -> {
                    push[fieldKey] = localValue
                    push[tsKey] = now
                    stampLocal[tsKey] = now
                    maxPushedTs = maxOf(maxPushedTs, now)
                }
            }
        }

        planField(
            FIELD_MONTHLY_BUDGET, FIELD_MONTHLY_BUDGET_UPDATED_AT,
            local.monthlyBudget, local.monthlyBudgetUpdatedAt, local.monthlyBudget > 0.0,
            remote?.monthlyBudget, remote?.monthlyBudgetUpdatedAt, (remote?.monthlyBudget ?: 0.0) > 0.0
        )
        planField(
            FIELD_CUSTOM_APPS, FIELD_CUSTOM_APPS_UPDATED_AT,
            local.customPresets.apps, local.customAppsUpdatedAt, local.customPresets.apps.isNotEmpty(),
            remote?.customApps, remote?.customAppsUpdatedAt, !remote?.customApps.isNullOrEmpty()
        )
        planField(
            FIELD_CUSTOM_CATEGORIES, FIELD_CUSTOM_CATEGORIES_UPDATED_AT,
            local.customPresets.categories, local.customCategoriesUpdatedAt, local.customPresets.categories.isNotEmpty(),
            remote?.customCategories, remote?.customCategoriesUpdatedAt, !remote?.customCategories.isNullOrEmpty()
        )
        planField(
            FIELD_USER_APP_ORDER, FIELD_USER_APP_ORDER_UPDATED_AT,
            local.userAppOrder, local.userAppOrderUpdatedAt, local.userAppOrder.isNotEmpty(),
            remote?.userAppOrder, remote?.userAppOrderUpdatedAt, !remote?.userAppOrder.isNullOrEmpty()
        )
        planField(
            FIELD_USER_CATEGORY_ORDER, FIELD_USER_CATEGORY_ORDER_UPDATED_AT,
            local.userCategoryOrder, local.userCategoryOrderUpdatedAt, local.userCategoryOrder.isNotEmpty(),
            remote?.userCategoryOrder, remote?.userCategoryOrderUpdatedAt, !remote?.userCategoryOrder.isNullOrEmpty()
        )

        if (push.isNotEmpty()) {
            push[FIELD_UPDATED_AT] = maxOf(maxPushedTs, remote?.docUpdatedAt ?: 0L)
        }

        return SyncPlan(
            fieldsToPush = push,
            timestampsToStampLocally = stampLocal,
            shouldPull = shouldPull
        )
    }

    internal fun cleanList(raw: List<String>): List<String> =
        CustomPresets.decode(CustomPresets.encode(raw))
}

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
        val IS_PRIVACY_MODE_ENABLED = booleanPreferencesKey("is_privacy_mode_enabled")
        val IS_E2E_ENCRYPTION_ENABLED = booleanPreferencesKey("is_e2e_encryption_enabled")
        val HAS_ACCEPTED_PRIVACY_POLICY = booleanPreferencesKey("has_accepted_privacy_policy")
        val APP_ORDER = stringPreferencesKey("user_app_order")
        val CATEGORY_ORDER = stringPreferencesKey("user_category_order")
        val CUSTOM_APPS = stringPreferencesKey("custom_apps")
        val CUSTOM_CATEGORIES = stringPreferencesKey("custom_categories")
        val SETTINGS_UPDATED_AT = longPreferencesKey("settings_updated_at")
        val MONTHLY_BUDGET_UPDATED_AT = longPreferencesKey("monthly_budget_updated_at")
        val CUSTOM_APPS_UPDATED_AT = longPreferencesKey("custom_apps_updated_at")
        val CUSTOM_CATEGORIES_UPDATED_AT = longPreferencesKey("custom_categories_updated_at")
        val USER_APP_ORDER_UPDATED_AT = longPreferencesKey("user_app_order_updated_at")
        val USER_CATEGORY_ORDER_UPDATED_AT = longPreferencesKey("user_category_order_updated_at")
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

            val legacyUpdatedAt = preferences[PreferencesKeys.SETTINGS_UPDATED_AT] ?: 0L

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
                isPrivacyModeEnabled = preferences[PreferencesKeys.IS_PRIVACY_MODE_ENABLED] ?: false,
                isE2eEncryptionEnabled = preferences[PreferencesKeys.IS_E2E_ENCRYPTION_ENABLED] ?: false,
                hasAcceptedPrivacyPolicy = preferences[PreferencesKeys.HAS_ACCEPTED_PRIVACY_POLICY] ?: false,
                userAppOrder = appOrderList,
                userCategoryOrder = catOrderList,
                customPresets = CustomPresets(
                    apps = CustomPresets.decode(preferences[PreferencesKeys.CUSTOM_APPS]),
                    categories = CustomPresets.decode(preferences[PreferencesKeys.CUSTOM_CATEGORIES])
                ),
                settingsUpdatedAt = legacyUpdatedAt,
                monthlyBudgetUpdatedAt = preferences[PreferencesKeys.MONTHLY_BUDGET_UPDATED_AT] ?: legacyUpdatedAt,
                customAppsUpdatedAt = preferences[PreferencesKeys.CUSTOM_APPS_UPDATED_AT] ?: legacyUpdatedAt,
                customCategoriesUpdatedAt = preferences[PreferencesKeys.CUSTOM_CATEGORIES_UPDATED_AT] ?: legacyUpdatedAt,
                userAppOrderUpdatedAt = preferences[PreferencesKeys.USER_APP_ORDER_UPDATED_AT] ?: legacyUpdatedAt,
                userCategoryOrderUpdatedAt = preferences[PreferencesKeys.USER_CATEGORY_ORDER_UPDATED_AT] ?: legacyUpdatedAt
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

    suspend fun updateMonthlyBudget(budget: Double): Long {
        var updatedAt = 0L
        context.dataStore.edit { preferences ->
            preferences.migrateLegacyTimestampIfNeeded()
            val prev = preferences[PreferencesKeys.MONTHLY_BUDGET_UPDATED_AT] ?: 0L
            updatedAt = nextTimestamp(prev)
            preferences[PreferencesKeys.MONTHLY_BUDGET] = budget
            preferences[PreferencesKeys.MONTHLY_BUDGET_UPDATED_AT] = updatedAt
            preferences[PreferencesKeys.SETTINGS_UPDATED_AT] = maxOf(preferences[PreferencesKeys.SETTINGS_UPDATED_AT] ?: 0L, updatedAt)
        }
        return updatedAt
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

    suspend fun updatePrivacyMode(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_PRIVACY_MODE_ENABLED] = enabled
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

    suspend fun updateAppOrder(order: List<String>): Long {
        var updatedAt = 0L
        context.dataStore.edit { preferences ->
            preferences.migrateLegacyTimestampIfNeeded()
            val prev = preferences[PreferencesKeys.USER_APP_ORDER_UPDATED_AT] ?: 0L
            updatedAt = nextTimestamp(prev)
            preferences[PreferencesKeys.APP_ORDER] = order.joinToString(",")
            preferences[PreferencesKeys.USER_APP_ORDER_UPDATED_AT] = updatedAt
            preferences[PreferencesKeys.SETTINGS_UPDATED_AT] = maxOf(preferences[PreferencesKeys.SETTINGS_UPDATED_AT] ?: 0L, updatedAt)
        }
        return updatedAt
    }

    suspend fun updateCategoryOrder(order: List<String>): Long {
        var updatedAt = 0L
        context.dataStore.edit { preferences ->
            preferences.migrateLegacyTimestampIfNeeded()
            val prev = preferences[PreferencesKeys.USER_CATEGORY_ORDER_UPDATED_AT] ?: 0L
            updatedAt = nextTimestamp(prev)
            preferences[PreferencesKeys.CATEGORY_ORDER] = order.joinToString(",")
            preferences[PreferencesKeys.USER_CATEGORY_ORDER_UPDATED_AT] = updatedAt
            preferences[PreferencesKeys.SETTINGS_UPDATED_AT] = maxOf(preferences[PreferencesKeys.SETTINGS_UPDATED_AT] ?: 0L, updatedAt)
        }
        return updatedAt
    }

    /** Remembers [name] as one of the user's apps. Returns null when nothing changed (see [CustomPresets.withApp]). */
    suspend fun addCustomApp(name: String): Pair<CustomPresets, Long>? =
        updateCustomPresets(isApps = true) { it.withApp(name) }

    suspend fun addCustomCategory(name: String): Pair<CustomPresets, Long>? =
        updateCustomPresets(isApps = false) { it.withCategory(name) }

    suspend fun removeCustomApp(name: String): Pair<CustomPresets, Long>? =
        updateCustomPresets(isApps = true) { it.withoutApp(name) }

    suspend fun removeCustomCategory(name: String): Pair<CustomPresets, Long>? =
        updateCustomPresets(isApps = false) { it.withoutCategory(name) }

    /**
     * Atomically applies synced fields from Firestore, keeping each field's remote timestamp
     * instead of stamping `System.currentTimeMillis()`. That prevents a stale snapshot from
     * overwriting newer local edits and stops synced devices from re-uploading old values.
     */
    suspend fun applyRemoteUserSettings(remote: UserSettingsSync.RemoteUserSettings) {
        context.dataStore.edit { preferences ->
            preferences.migrateLegacyTimestampIfNeeded()
            var maxAppliedTs = preferences[PreferencesKeys.SETTINGS_UPDATED_AT] ?: 0L

            remote.monthlyBudget?.let { remoteBudget ->
                val localTs = preferences[PreferencesKeys.MONTHLY_BUDGET_UPDATED_AT] ?: 0L
                val localBudget = preferences[PreferencesKeys.MONTHLY_BUDGET] ?: 0.0
                val effectiveRemoteTs = remote.monthlyBudgetUpdatedAt ?: remote.docUpdatedAt
                if (UserSettingsSync.shouldApplyRemote(effectiveRemoteTs, localTs, remoteBudget > 0.0, localBudget > 0.0)) {
                    if (localBudget != remoteBudget || preferences[PreferencesKeys.MONTHLY_BUDGET_UPDATED_AT] != effectiveRemoteTs) {
                        preferences[PreferencesKeys.MONTHLY_BUDGET] = remoteBudget
                        preferences[PreferencesKeys.MONTHLY_BUDGET_UPDATED_AT] = effectiveRemoteTs
                    }
                    maxAppliedTs = maxOf(maxAppliedTs, effectiveRemoteTs)
                }
            }

            remote.customApps?.let { rawApps ->
                val remoteApps = UserSettingsSync.cleanList(rawApps)
                val localTs = preferences[PreferencesKeys.CUSTOM_APPS_UPDATED_AT] ?: 0L
                val localApps = CustomPresets.decode(preferences[PreferencesKeys.CUSTOM_APPS])
                val effectiveRemoteTs = remote.customAppsUpdatedAt ?: remote.docUpdatedAt
                if (UserSettingsSync.shouldApplyRemote(effectiveRemoteTs, localTs, remoteApps.isNotEmpty(), localApps.isNotEmpty())) {
                    if (localApps != remoteApps || preferences[PreferencesKeys.CUSTOM_APPS_UPDATED_AT] != effectiveRemoteTs) {
                        preferences[PreferencesKeys.CUSTOM_APPS] = CustomPresets.encode(remoteApps)
                        preferences[PreferencesKeys.CUSTOM_APPS_UPDATED_AT] = effectiveRemoteTs
                    }
                    maxAppliedTs = maxOf(maxAppliedTs, effectiveRemoteTs)
                }
            }

            remote.customCategories?.let { rawCategories ->
                val remoteCategories = UserSettingsSync.cleanList(rawCategories)
                val localTs = preferences[PreferencesKeys.CUSTOM_CATEGORIES_UPDATED_AT] ?: 0L
                val localCategories = CustomPresets.decode(preferences[PreferencesKeys.CUSTOM_CATEGORIES])
                val effectiveRemoteTs = remote.customCategoriesUpdatedAt ?: remote.docUpdatedAt
                if (UserSettingsSync.shouldApplyRemote(effectiveRemoteTs, localTs, remoteCategories.isNotEmpty(), localCategories.isNotEmpty())) {
                    if (localCategories != remoteCategories || preferences[PreferencesKeys.CUSTOM_CATEGORIES_UPDATED_AT] != effectiveRemoteTs) {
                        preferences[PreferencesKeys.CUSTOM_CATEGORIES] = CustomPresets.encode(remoteCategories)
                        preferences[PreferencesKeys.CUSTOM_CATEGORIES_UPDATED_AT] = effectiveRemoteTs
                    }
                    maxAppliedTs = maxOf(maxAppliedTs, effectiveRemoteTs)
                }
            }

            remote.userAppOrder?.let { rawOrder ->
                val remoteOrder = rawOrder.map { it.trim() }.filter { it.isNotEmpty() }
                val localTs = preferences[PreferencesKeys.USER_APP_ORDER_UPDATED_AT] ?: 0L
                val localOrder = parseOrderList(preferences[PreferencesKeys.APP_ORDER])
                val effectiveRemoteTs = remote.userAppOrderUpdatedAt ?: remote.docUpdatedAt
                if (UserSettingsSync.shouldApplyRemote(effectiveRemoteTs, localTs, remoteOrder.isNotEmpty(), localOrder.isNotEmpty())) {
                    if (localOrder != remoteOrder || preferences[PreferencesKeys.USER_APP_ORDER_UPDATED_AT] != effectiveRemoteTs) {
                        preferences[PreferencesKeys.APP_ORDER] = remoteOrder.joinToString(",")
                        preferences[PreferencesKeys.USER_APP_ORDER_UPDATED_AT] = effectiveRemoteTs
                    }
                    maxAppliedTs = maxOf(maxAppliedTs, effectiveRemoteTs)
                }
            }

            remote.userCategoryOrder?.let { rawOrder ->
                val remoteOrder = rawOrder.map { it.trim() }.filter { it.isNotEmpty() }
                val localTs = preferences[PreferencesKeys.USER_CATEGORY_ORDER_UPDATED_AT] ?: 0L
                val localOrder = parseOrderList(preferences[PreferencesKeys.CATEGORY_ORDER])
                val effectiveRemoteTs = remote.userCategoryOrderUpdatedAt ?: remote.docUpdatedAt
                if (UserSettingsSync.shouldApplyRemote(effectiveRemoteTs, localTs, remoteOrder.isNotEmpty(), localOrder.isNotEmpty())) {
                    if (localOrder != remoteOrder || preferences[PreferencesKeys.USER_CATEGORY_ORDER_UPDATED_AT] != effectiveRemoteTs) {
                        preferences[PreferencesKeys.CATEGORY_ORDER] = remoteOrder.joinToString(",")
                        preferences[PreferencesKeys.USER_CATEGORY_ORDER_UPDATED_AT] = effectiveRemoteTs
                    }
                    maxAppliedTs = maxOf(maxAppliedTs, effectiveRemoteTs)
                }
            }

            if (maxAppliedTs > (preferences[PreferencesKeys.SETTINGS_UPDATED_AT] ?: 0L)) {
                preferences[PreferencesKeys.SETTINGS_UPDATED_AT] = maxAppliedTs
            }
        }
    }

    /** Persists timestamps assigned by `SyncWorker` when migrating legacy local-only values. */
    suspend fun stampSettingTimestamps(timestamps: Map<String, Long>) {
        if (timestamps.isEmpty()) return
        context.dataStore.edit { preferences ->
            preferences.migrateLegacyTimestampIfNeeded()
            var maxTs = preferences[PreferencesKeys.SETTINGS_UPDATED_AT] ?: 0L
            timestamps.forEach { (field, ts) ->
                val key = when (field) {
                    UserSettingsSync.FIELD_MONTHLY_BUDGET_UPDATED_AT -> PreferencesKeys.MONTHLY_BUDGET_UPDATED_AT
                    UserSettingsSync.FIELD_CUSTOM_APPS_UPDATED_AT -> PreferencesKeys.CUSTOM_APPS_UPDATED_AT
                    UserSettingsSync.FIELD_CUSTOM_CATEGORIES_UPDATED_AT -> PreferencesKeys.CUSTOM_CATEGORIES_UPDATED_AT
                    UserSettingsSync.FIELD_USER_APP_ORDER_UPDATED_AT -> PreferencesKeys.USER_APP_ORDER_UPDATED_AT
                    UserSettingsSync.FIELD_USER_CATEGORY_ORDER_UPDATED_AT -> PreferencesKeys.USER_CATEGORY_ORDER_UPDATED_AT
                    else -> null
                }
                if (key != null && (preferences[key] ?: 0L) == 0L) {
                    preferences[key] = ts
                    maxTs = maxOf(maxTs, ts)
                }
            }
            if (maxTs > (preferences[PreferencesKeys.SETTINGS_UPDATED_AT] ?: 0L)) {
                preferences[PreferencesKeys.SETTINGS_UPDATED_AT] = maxTs
            }
        }
    }

    // Read-modify-write inside one edit, so two quick additions can't overwrite each other.
    private suspend fun updateCustomPresets(
        isApps: Boolean,
        change: (CustomPresets) -> CustomPresets
    ): Pair<CustomPresets, Long>? {
        var result: Pair<CustomPresets, Long>? = null
        context.dataStore.edit { preferences ->
            preferences.migrateLegacyTimestampIfNeeded()
            val current = CustomPresets(
                apps = CustomPresets.decode(preferences[PreferencesKeys.CUSTOM_APPS]),
                categories = CustomPresets.decode(preferences[PreferencesKeys.CUSTOM_CATEGORIES])
            )
            val updated = change(current)
            if (updated != current) {
                val tsKey = if (isApps) PreferencesKeys.CUSTOM_APPS_UPDATED_AT else PreferencesKeys.CUSTOM_CATEGORIES_UPDATED_AT
                val updatedAt = nextTimestamp(preferences[tsKey] ?: 0L)
                if (isApps) {
                    preferences[PreferencesKeys.CUSTOM_APPS] = CustomPresets.encode(updated.apps)
                } else {
                    preferences[PreferencesKeys.CUSTOM_CATEGORIES] = CustomPresets.encode(updated.categories)
                }
                preferences[tsKey] = updatedAt
                preferences[PreferencesKeys.SETTINGS_UPDATED_AT] = maxOf(preferences[PreferencesKeys.SETTINGS_UPDATED_AT] ?: 0L, updatedAt)
                result = updated to updatedAt
            }
        }
        return result
    }

    private fun MutablePreferences.migrateLegacyTimestampIfNeeded() {
        val legacy = this[PreferencesKeys.SETTINGS_UPDATED_AT] ?: return
        if (legacy <= 0L) return
        listOf(
            PreferencesKeys.MONTHLY_BUDGET_UPDATED_AT,
            PreferencesKeys.CUSTOM_APPS_UPDATED_AT,
            PreferencesKeys.CUSTOM_CATEGORIES_UPDATED_AT,
            PreferencesKeys.USER_APP_ORDER_UPDATED_AT,
            PreferencesKeys.USER_CATEGORY_ORDER_UPDATED_AT
        ).forEach { key ->
            if (this[key] == null) this[key] = legacy
        }
    }

    private fun nextTimestamp(previous: Long): Long = maxOf(System.currentTimeMillis(), previous + 1L)

    private fun parseOrderList(raw: String?): List<String> =
        if (!raw.isNullOrBlank()) raw.split(",").map { it.trim() }.filter { it.isNotEmpty() } else emptyList()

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
