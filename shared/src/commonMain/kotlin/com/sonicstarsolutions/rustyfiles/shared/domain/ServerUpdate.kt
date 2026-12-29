package com.sonicstarsolutions.rustyfiles.shared.domain

/** Latest RustyDrive server release compared with the connected server's version. */
data class ServerUpdate(
    val currentVersion: String,
    val latestVersion: String,
    val releaseUrl: String,
) {
    val isAvailable: Boolean
        get() = ServerVersion.compare(latestVersion, currentVersion) > 0

    /** e.g. "v1.0.0 → v1.1.0". */
    val label: String
        get() = "v${ServerVersion.normalize(currentVersion)} → v${ServerVersion.normalize(latestVersion)}"
}

/** Semver-style comparison for server versions and release tags. */
object ServerVersion {
    fun normalize(raw: String): String = raw.trim().trimStart('v', 'V')

    /** Positive when [a] is newer than [b], negative when older, zero when equal. */
    fun compare(a: String, b: String): Int {
        val left = parse(a)
        val right = parse(b)
        val coreLength = maxOf(left.core.size, right.core.size)
        for (index in 0 until coreLength) {
            val diff = (left.core.getOrNull(index) ?: 0L).compareTo(right.core.getOrNull(index) ?: 0L)
            if (diff != 0) return diff
        }
        return when {
            left.prerelease == null && right.prerelease == null -> 0
            left.prerelease == null -> 1
            right.prerelease == null -> -1
            else -> comparePrerelease(left.prerelease, right.prerelease)
        }
    }

    private data class ParsedVersion(
        val core: List<Long>,
        val prerelease: List<String>?,
    )

    private fun parse(raw: String): ParsedVersion {
        val withoutBuild = normalize(raw).substringBefore('+')
        val withoutPrefix = withoutBuild.removePrefix("v").removePrefix("V")
        val corePart = withoutPrefix.substringBefore('-')
        val prereleasePart = withoutPrefix.substringAfter('-', missingDelimiterValue = "")
        val core = corePart
            .split('.')
            .map { segment -> segment.takeWhile { it.isDigit() }.toLongOrNull() ?: 0L }
        val prerelease = prereleasePart
            .takeIf { it.isNotEmpty() }
            ?.split('.')
            ?.map { it.trim() }
        return ParsedVersion(core, prerelease)
    }

    private fun comparePrerelease(a: List<String>, b: List<String>): Int {
        val length = maxOf(a.size, b.size)
        for (index in 0 until length) {
            val left = a.getOrNull(index)
            val right = b.getOrNull(index)
            if (left == null) return -1
            if (right == null) return 1
            val leftNumber = left.toLongOrNull()
            val rightNumber = right.toLongOrNull()
            val diff = when {
                leftNumber != null && rightNumber != null -> leftNumber.compareTo(rightNumber)
                leftNumber != null -> -1
                rightNumber != null -> 1
                else -> left.compareTo(right)
            }
            if (diff != 0) return diff
        }
        return 0
    }
}
