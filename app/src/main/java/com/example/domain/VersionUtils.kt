package com.example.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object VersionUtils {

    private val semverSegmentRegex = Regex("""\d+""")

    fun normalizeTag(tag: String?): String {
        if (tag.isNullOrBlank()) return ""
        return tag.trim()
            .removePrefix("refs/tags/")
            .removePrefix("v")
            .removePrefix("V")
    }

    /**
     * Returns positive if [candidate] is newer than [current], negative if older, 0 if equal.
     */
    fun compareVersions(candidate: String?, current: String?): Int {
        val cNorm = normalizeTag(candidate)
        val curNorm = normalizeTag(current)
        if (cNorm.isEmpty() && curNorm.isEmpty()) return 0
        if (cNorm.isNotEmpty() && curNorm.isEmpty()) return 1
        if (cNorm.isEmpty() && curNorm.isNotEmpty()) return -1
        if (cNorm.equals(curNorm, ignoreCase = true)) return 0

        val cNums = semverSegmentRegex.findAll(cNorm.substringBefore('-')).mapNotNull { it.value.toLongOrNull() }.toList()
        val curNums = semverSegmentRegex.findAll(curNorm.substringBefore('-')).mapNotNull { it.value.toLongOrNull() }.toList()

        if (cNums.isNotEmpty() && curNums.isNotEmpty()) {
            val maxLen = maxOf(cNums.size, curNums.size)
            for (i in 0 until maxLen) {
                val a = cNums.getOrElse(i) { 0L }
                val b = curNums.getOrElse(i) { 0L }
                if (a != b) return a.compareTo(b)
            }
            val cPre = cNorm.contains('-')
            val curPre = curNorm.contains('-')
            if (cPre != curPre) return if (cPre) -1 else 1
            return cNorm.compareTo(curNorm, ignoreCase = true)
        }
        return cNorm.compareTo(curNorm, ignoreCase = true)
    }

    fun isUpdateAvailable(latestTag: String?, installedTag: String?, isPinned: Boolean): Boolean {
        if (isPinned || installedTag.isNullOrBlank() || latestTag.isNullOrBlank()) return false
        return compareVersions(latestTag, installedTag) > 0
    }

    fun detectAbi(assetName: String): String {
        val lower = assetName.lowercase(Locale.ROOT)
        return when {
            lower.contains("arm64-v8a") || lower.contains("arm64") || lower.contains("aarch64") -> "arm64-v8a"
            lower.contains("armeabi-v7a") || lower.contains("armv7") || lower.contains("arm32") -> "armeabi-v7a"
            lower.contains("x86_64") || lower.contains("x64") -> "x86_64"
            lower.contains("x86") -> "x86"
            lower.contains("universal") -> "Universal"
            lower.endsWith(".apk") -> "Universal"
            lower.endsWith(".aab") -> "App Bundle"
            lower.endsWith(".zip") -> "Archive"
            lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> "Source"
            lower.endsWith(".exe") || lower.endsWith(".msi") -> "Windows"
            lower.endsWith(".dmg") -> "macOS"
            lower.endsWith(".appimage") || lower.endsWith(".deb") || lower.endsWith(".rpm") -> "Linux"
            else -> "Asset"
        }
    }

    fun isApkAsset(assetName: String): Boolean = assetName.lowercase(Locale.ROOT).endsWith(".apk")

    fun isAndroidAsset(assetName: String): Boolean {
        val lower = assetName.lowercase(Locale.ROOT)
        return lower.endsWith(".apk") || lower.endsWith(".aab")
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "—"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatCompactCount(count: Int): String {
        return when {
            count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
            count >= 1_000 -> String.format(Locale.US, "%.1fk", count / 1_000.0)
            else -> count.toString()
        }
    }

    fun parseIsoToMillis(iso: String?): Long {
        if (iso.isNullOrBlank()) return 0L
        val cleaned = iso.trim()
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(cleaned)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return 0L
    }

    fun formatRelativeTime(epochMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        if (epochMillis <= 0L) return "Never"
        val diffMs = nowMillis - epochMillis
        if (diffMs < 0 && abs(diffMs) < 60_000) return "Just now"
        val minutes = diffMs / 60_000L
        val hours = diffMs / 3_600_000L
        val days = diffMs / 86_400_000L
        return when {
            minutes < 1 -> "Just now"
            minutes < 60 -> "${minutes}m ago"
            hours < 24 -> "${hours}h ago"
            days == 1L -> "Yesterday"
            days < 7 -> "${days}d ago"
            days < 30 -> "${days / 7}w ago"
            days < 365 -> SimpleDateFormat("MMM d", Locale.US).format(Date(epochMillis))
            else -> SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(epochMillis))
        }
    }

    fun formatShortDate(epochMillis: Long): String {
        if (epochMillis <= 0L) return "Unknown"
        return SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(epochMillis))
    }

    fun formatFullDateTime(epochMillis: Long): String {
        if (epochMillis <= 0L) return "Date unavailable"
        return SimpleDateFormat("MMM d, yyyy 'at' h:mm a", Locale.US).format(Date(epochMillis))
    }

    fun formatPrettyRepoName(repoName: String): String {
        return repoName
            .replace(Regex("[-_]+"), " ")
            .trim()
            .split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                if (word.length <= 2 && word.all { it.isUpperCase() }) word
                else word.replaceFirstChar { it.titlecase(Locale.US) }
            }
            .ifBlank { repoName }
    }

    fun parseOwnerRepo(input: String): Pair<String, String>? {
        val cleaned = input.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .trim('/')
            .removeSuffix(".git")
        val parts = cleaned.split("/").filter { it.isNotBlank() }
        if (parts.size < 2) return null
        val owner = parts[0]
        val repo = parts[1]
        val validRegex = Regex("^[A-Za-z0-9._-]+$")
        if (!validRegex.matches(owner) || !validRegex.matches(repo)) return null
        return owner to repo
    }

    fun parseUsername(input: String): String? {
        val cleaned = input.trim()
            .removePrefix("@")
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .trim('/')
            .substringBefore('/')
        val validRegex = Regex("^[A-Za-z0-9-]+$")
        return cleaned.takeIf { it.isNotEmpty() && validRegex.matches(it) }
    }
}
