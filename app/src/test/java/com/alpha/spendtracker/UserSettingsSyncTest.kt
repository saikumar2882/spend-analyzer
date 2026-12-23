package com.alpha.spendtracker

import androidx.test.core.app.ApplicationProvider
import com.alpha.spendtracker.data.AiPreferences
import com.alpha.spendtracker.data.AiPreferencesRepository
import com.alpha.spendtracker.data.CustomPresets
import com.alpha.spendtracker.data.UserSettingsSync
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UserSettingsSyncTest {

    @Test
    fun freshDevicePullsLegacyCloudSettingsInsteadOfWipingThem() {
        val freshLocal = AiPreferences()
        val legacyRemote = UserSettingsSync.RemoteUserSettings(
            monthlyBudget = 15000.0,
            customApps = listOf("JioMart"),
            customCategories = listOf("Pets"),
            docUpdatedAt = 0L
        )

        val plan = UserSettingsSync.reconcile(freshLocal, legacyRemote, now = 10_000L)

        assertTrue(plan.shouldPull)
        assertTrue(plan.fieldsToPush.isEmpty())
    }

    @Test
    fun concurrentCustomAppAndCategoryEditsMergeIndependently() {
        val deviceA = AiPreferences(
            customPresets = CustomPresets(apps = listOf("JioMart"), categories = emptyList()),
            customAppsUpdatedAt = 200L,
            customCategoriesUpdatedAt = 0L
        )
        val remoteWithDeviceBCategory = UserSettingsSync.RemoteUserSettings(
            customApps = emptyList(),
            customAppsUpdatedAt = 100L,
            customCategories = listOf("Pets"),
            customCategoriesUpdatedAt = 300L,
            docUpdatedAt = 300L
        )

        val plan = UserSettingsSync.reconcile(deviceA, remoteWithDeviceBCategory, now = 400L)

        assertTrue(plan.shouldPull)
        assertEquals(listOf("JioMart"), plan.fieldsToPush[UserSettingsSync.FIELD_CUSTOM_APPS])
        assertEquals(200L, plan.fieldsToPush[UserSettingsSync.FIELD_CUSTOM_APPS_UPDATED_AT])
        assertFalse(plan.fieldsToPush.containsKey(UserSettingsSync.FIELD_CUSTOM_CATEGORIES))
    }

    @Test
    fun missingRemoteDocWithAllDefaultsPushesNothing() {
        val plan = UserSettingsSync.reconcile(AiPreferences(), remote = null, now = 5_000L)

        assertFalse(plan.shouldPull)
        assertTrue(plan.fieldsToPush.isEmpty())
        assertTrue(plan.timestampsToStampLocally.isEmpty())
    }

    @Test
    fun missingRemoteDocWithLegacyLocalPresetsStampsAndUploadsOnlyThoseFields() {
        val local = AiPreferences(
            customPresets = CustomPresets(apps = listOf("JioMart"), categories = listOf("Pets"))
        )

        val plan = UserSettingsSync.reconcile(local, remote = null, now = 5_000L)

        assertFalse(plan.shouldPull)
        assertEquals(listOf("JioMart"), plan.fieldsToPush[UserSettingsSync.FIELD_CUSTOM_APPS])
        assertEquals(5_000L, plan.fieldsToPush[UserSettingsSync.FIELD_CUSTOM_APPS_UPDATED_AT])
        assertEquals(listOf("Pets"), plan.fieldsToPush[UserSettingsSync.FIELD_CUSTOM_CATEGORIES])
        assertEquals(5_000L, plan.fieldsToPush[UserSettingsSync.FIELD_CUSTOM_CATEGORIES_UPDATED_AT])
        assertFalse(plan.fieldsToPush.containsKey(UserSettingsSync.FIELD_MONTHLY_BUDGET))
        assertEquals(5_000L, plan.timestampsToStampLocally[UserSettingsSync.FIELD_CUSTOM_APPS_UPDATED_AT])
        assertEquals(5_000L, plan.timestampsToStampLocally[UserSettingsSync.FIELD_CUSTOM_CATEGORIES_UPDATED_AT])
    }

    @Test
    fun applyRemotePreservesRemoteTimestampsAndIgnoresStaleSnapshots() = runTest {
        val repo = AiPreferencesRepository(ApplicationProvider.getApplicationContext())

        // Apply remote apps at T=100 and categories at T=200.
        repo.applyRemoteUserSettings(
            UserSettingsSync.RemoteUserSettings(
                customApps = listOf("JioMart"),
                customAppsUpdatedAt = 100L,
                customCategories = listOf("Pets"),
                customCategoriesUpdatedAt = 200L,
                docUpdatedAt = 200L
            )
        )

        val afterPull = repo.aiPreferencesFlow.first()
        assertEquals(listOf("JioMart"), afterPull.customPresets.apps)
        assertEquals(100L, afterPull.customAppsUpdatedAt)
        assertEquals(listOf("Pets"), afterPull.customPresets.categories)
        assertEquals(200L, afterPull.customCategoriesUpdatedAt)

        // A stale snapshot must not overwrite newer local data.
        repo.applyRemoteUserSettings(
            UserSettingsSync.RemoteUserSettings(
                customApps = listOf("StaleApp"),
                customAppsUpdatedAt = 50L,
                customCategories = listOf("StaleCat"),
                customCategoriesUpdatedAt = 150L,
                docUpdatedAt = 150L
            )
        )

        val afterStale = repo.aiPreferencesFlow.first()
        assertEquals(listOf("JioMart"), afterStale.customPresets.apps)
        assertEquals(100L, afterStale.customAppsUpdatedAt)
        assertEquals(listOf("Pets"), afterStale.customPresets.categories)
        assertEquals(200L, afterStale.customCategoriesUpdatedAt)

        // A newer remote removal (empty list) must propagate cleanly.
        repo.applyRemoteUserSettings(
            UserSettingsSync.RemoteUserSettings(
                customApps = emptyList(),
                customAppsUpdatedAt = 300L,
                docUpdatedAt = 300L
            )
        )

        val afterRemoval = repo.aiPreferencesFlow.first()
        assertEquals(emptyList<String>(), afterRemoval.customPresets.apps)
        assertEquals(300L, afterRemoval.customAppsUpdatedAt)
        assertEquals(listOf("Pets"), afterRemoval.customPresets.categories)
        assertEquals(200L, afterRemoval.customCategoriesUpdatedAt)
    }

    @Test
    fun legacyEmptyRemoteDoesNotOverwriteNonEmptyLegacyLocal() {
        assertFalse(
            UserSettingsSync.shouldApplyRemote(
                effectiveRemoteTs = 0L,
                localTs = 0L,
                remoteIsNonDefault = false,
                localIsNonDefault = true
            )
        )
        assertTrue(
            UserSettingsSync.shouldApplyRemote(
                effectiveRemoteTs = 0L,
                localTs = 0L,
                remoteIsNonDefault = true,
                localIsNonDefault = false
            )
        )
    }
}
