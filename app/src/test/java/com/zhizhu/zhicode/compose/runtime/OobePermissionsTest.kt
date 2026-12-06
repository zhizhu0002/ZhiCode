package com.zhizhu.zhicode.compose.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OobePermissionsTest {

    @Test
    fun allRequiredGranted_requiresStorageNotificationsAndBattery() {
        val missingAllFiles = OobePermissionsSnapshot(
            legacyStorageGranted = true,
            allFilesGranted = false,
            notificationsGranted = true,
            batteryOptimizationIgnored = true,
        )
        assertFalse(missingAllFiles.storageGranted)
        assertFalse(missingAllFiles.allRequiredGranted)

        val missingLegacyStorage = OobePermissionsSnapshot(
            legacyStorageGranted = false,
            allFilesGranted = true,
            notificationsGranted = true,
            batteryOptimizationIgnored = true,
        )
        assertFalse(missingLegacyStorage.storageGranted)
        assertFalse(missingLegacyStorage.allRequiredGranted)

        val missingNotifications = OobePermissionsSnapshot(
            legacyStorageGranted = true,
            allFilesGranted = true,
            notificationsGranted = false,
            batteryOptimizationIgnored = true,
        )
        assertFalse(missingNotifications.allRequiredGranted)

        val missingBattery = OobePermissionsSnapshot(
            legacyStorageGranted = true,
            allFilesGranted = true,
            notificationsGranted = true,
            batteryOptimizationIgnored = false,
        )
        assertFalse(missingBattery.allRequiredGranted)

        val readyWithoutOptionals = OobePermissionsSnapshot(
            legacyStorageGranted = true,
            allFilesGranted = true,
            notificationsGranted = true,
            batteryOptimizationIgnored = true,
            installPackagesGranted = false,
            rootBinaryPresent = false,
        )
        assertTrue(readyWithoutOptionals.storageGranted)
        assertTrue(readyWithoutOptionals.allRequiredGranted)
    }

    @Test
    fun nextButtonIsAlwaysEnabledInDebugButStrictInRelease() {
        val missingEverything = OobePermissionsSnapshot()
        assertFalse(missingEverything.allRequiredGranted)
        assertTrue(oobeNextEnabled(missingEverything.allRequiredGranted, debug = true))
        assertFalse(oobeNextEnabled(missingEverything.allRequiredGranted, debug = false))

        val releaseReady = OobePermissionsSnapshot(
            legacyStorageGranted = true,
            allFilesGranted = true,
            notificationsGranted = true,
            batteryOptimizationIgnored = true,
        )
        assertTrue(oobeNextEnabled(releaseReady.allRequiredGranted, debug = false))
    }

    @Test
    fun sharedStorageUsesOnlyThePermissionAvailableOnThatSdk() {
        assertTrue(OobePermissions.canAccessSharedStorage(29, { error("API unavailable") }, { true }))
        assertFalse(OobePermissions.canAccessSharedStorage(24, { error("API unavailable") }, { false }))
        assertTrue(OobePermissions.canAccessSharedStorage(30, { true }, { error("legacy check not required") }))
        assertFalse(OobePermissions.canAccessSharedStorage(35, { false }, { true }))
    }

    @Test
    fun oobeSteps_startAtPermissionsAndPlaceAppearanceBeforeModel() {
        // 协议页已移出引导流程，改为引导完成后再弹，所以第一步是权限。
        assertEquals(
            listOf(
                OobeStep.PERMISSIONS,
                OobeStep.RUNTIME,
                OobeStep.APPEARANCE,
                OobeStep.MODEL,
            ),
            OobeStep.entries,
        )
        assertEquals(listOf(0, 1, 2, 3), OobeStep.entries.map { it.index })
    }
}
