package com.spaceaudio.app.core.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {
    @Test
    fun numericReleaseTagIsReadAsVersionCode() {
        assertTrue(AppUpdateManager.isNewerVersion("v3", 2))
        assertFalse(AppUpdateManager.isNewerVersion("v2", 2))
        assertFalse(AppUpdateManager.isNewerVersion("v1", 2))
    }

    @Test
    fun invalidOrOverflowingReleaseTagIsIgnored() {
        assertNull(AppUpdateManager.parseVersionCode("v1.2.0"))
        assertNull(AppUpdateManager.parseVersionCode("release-candidate"))
        assertFalse(AppUpdateManager.isNewerVersion("v999999999999999999999", 2))
    }
}
