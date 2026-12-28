package com.wordtek.telegrab.explorer

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Telling the three refusals apart.
 *
 * Regression: every unreadable folder was reported as "needs root", so someone
 * who had simply not granted All-files access was told to root their phone.
 */
class AccessPolicyTest {

    private val pkg = "com.wordtek.telegrab"

    private fun classify(
        path: String,
        sdkInt: Int = 34,
        allFiles: Boolean = false,
        canRead: Boolean = false,
    ) = AccessPolicy.classify(path, sdkInt, allFiles, pkg, canRead)

    @Test
    fun `anything readable needs nothing`() {
        assertEquals(
            AccessRequirement.READABLE,
            classify("/data/data/other.app", canRead = true),
        )
    }

    @Test
    fun `shared storage without the permission needs the permission, not root`() {
        assertEquals(
            AccessRequirement.NEEDS_ALL_FILES,
            classify("/storage/emulated/0/Download"),
        )
        assertEquals(AccessRequirement.NEEDS_ALL_FILES, classify("/sdcard/DCIM"))
        assertEquals(AccessRequirement.NEEDS_ALL_FILES, classify("/storage/1A2B-3C4D/Music"))
    }

    @Test
    fun `shared storage with the permission is a different problem`() {
        // Permission held and still refused: not something a permission fixes.
        assertEquals(
            AccessRequirement.NEEDS_ROOT,
            classify("/storage/emulated/0/weird", allFiles = true),
        )
    }

    @Test
    fun `another app's Android data is blocked by the platform`() {
        assertEquals(
            AccessRequirement.PLATFORM_BLOCKED,
            classify("/storage/emulated/0/Android/data/com.whatsapp", allFiles = true),
        )
        assertEquals(
            AccessRequirement.PLATFORM_BLOCKED,
            classify("/storage/emulated/0/Android/obb/com.game", allFiles = true),
        )
    }

    @Test
    fun `our own Android data is not blocked`() {
        assertEquals(
            AccessRequirement.NEEDS_ALL_FILES,
            classify("/storage/emulated/0/Android/data/$pkg/files"),
        )
    }

    @Test
    fun `before Android 11 the Android data lockdown does not apply`() {
        assertEquals(
            AccessRequirement.NEEDS_ALL_FILES,
            classify("/storage/emulated/0/Android/data/com.whatsapp", sdkInt = 29),
        )
    }

    @Test
    fun `private system paths need root`() {
        assertEquals(AccessRequirement.NEEDS_ROOT, classify("/data"))
        assertEquals(AccessRequirement.NEEDS_ROOT, classify("/data/data/com.whatsapp"))
        assertEquals(AccessRequirement.NEEDS_ROOT, classify("/proc/1/fd"))
    }

    @Test
    fun `trailing slashes do not change the verdict`() {
        assertEquals(AccessRequirement.NEEDS_ALL_FILES, classify("/sdcard/"))
        assertEquals(AccessRequirement.NEEDS_ROOT, classify("/data/"))
    }

    @Test
    fun `granting all files access never downgrades a platform block`() {
        // The one case where the permission genuinely does not help.
        assertEquals(
            AccessRequirement.PLATFORM_BLOCKED,
            classify("/sdcard/Android/data/com.other", allFiles = true),
        )
    }
}
