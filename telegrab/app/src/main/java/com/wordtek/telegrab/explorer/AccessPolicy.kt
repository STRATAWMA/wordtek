package com.wordtek.telegrab.explorer

/** Why a folder cannot be listed, and therefore what would actually fix it. */
enum class AccessRequirement {
    /** Readable right now. */
    READABLE,

    /** Shared storage, but "All files access" has not been granted yet. */
    NEEDS_ALL_FILES,

    /**
     * `Android/data` or `Android/obb` of another app. Since Android 11 no app
     * can read these, whatever permission the user grants.
     */
    PLATFORM_BLOCKED,

    /** A private system path. Nothing short of root opens it. */
    NEEDS_ROOT,
}

/**
 * Works out why a directory is refused.
 *
 * Split out as a pure function because the distinction matters to the user and
 * is easy to get wrong: telling someone to root their phone when they only
 * needed to flip a permission switch wastes their time, and the first version
 * of this app did exactly that.
 */
object AccessPolicy {

    private const val ANDROID_R = 30

    private val sharedStoragePrefixes = listOf(
        "/storage/emulated/",
        "/storage/self/",
        "/sdcard",
        "/mnt/sdcard",
    )

    /**
     * @param canRead what the filesystem says right now.
     * @param hasAllFilesAccess whether MANAGE_EXTERNAL_STORAGE is held.
     * @param ownPackage this app's package, whose own Android/data is readable.
     */
    fun classify(
        path: String,
        sdkInt: Int,
        hasAllFilesAccess: Boolean,
        ownPackage: String,
        canRead: Boolean,
    ): AccessRequirement {
        if (canRead) return AccessRequirement.READABLE

        val normalized = "/" + path.trim('/')

        val isOwnSandbox = normalized.contains("/Android/data/$ownPackage") ||
            normalized.contains("/Android/obb/$ownPackage")
        val isAppSandbox = !isOwnSandbox &&
            (normalized.contains("/Android/data") || normalized.contains("/Android/obb"))
        if (isAppSandbox && sdkInt >= ANDROID_R) return AccessRequirement.PLATFORM_BLOCKED

        val isSharedStorage = sharedStoragePrefixes.any {
            normalized == it.trimEnd('/') || normalized.startsWith(it)
        } || normalized.startsWith("/storage/")
        if (isSharedStorage && !hasAllFilesAccess) return AccessRequirement.NEEDS_ALL_FILES

        // Everything else that refuses a read is genuinely privileged:
        // /data, /data/data, parts of /proc and /sys, vendor partitions.
        return AccessRequirement.NEEDS_ROOT
    }
}
