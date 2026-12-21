package com.example.domain

data class ParsedReleaseDetails(
    val improvedFeatures: List<String> = emptyList(),
    val bugFixes: List<String> = emptyList(),
    val otherNotes: List<String> = emptyList(),
    val breakingChanges: List<String> = emptyList()
) {
    val hasStructuredHighlights: Boolean
        get() = improvedFeatures.isNotEmpty() || bugFixes.isNotEmpty() || breakingChanges.isNotEmpty()

    fun summarySnippet(maxChars: Int = 180): String {
        val parts = mutableListOf<String>()
        if (improvedFeatures.isNotEmpty()) {
            parts.add("New & improved: ${improvedFeatures.take(2).joinToString("; ")}")
        }
        if (bugFixes.isNotEmpty() && parts.joinToString(" ").length < maxChars - 30) {
            parts.add("Fixes: ${bugFixes.first()}")
        }
        if (parts.isEmpty() && otherNotes.isNotEmpty()) {
            parts.add(otherNotes.take(2).joinToString(" · "))
        }
        val joined = parts.joinToString(" • ").ifBlank { "Open PatchBox to inspect the release notes and assets." }
        return if (joined.length > maxChars) joined.take(maxChars - 1).trimEnd() + "…" else joined
    }
}

object ReleaseNotesParser {

    private enum class Section { GENERAL, FEATURES, FIXES, BREAKING }

    private val headingRegex = Regex("^#{1,6}\\s+(.+)$")
    private val bulletRegex = Regex("^\\s*[-*+]\\s+(.+)$")
    private val numberedRegex = Regex("^\\s*\\d+\\.\\s+(.+)$")
    private val mdLinkRegex = Regex("\\[([^\\]]+)]\\([^)]+\\)")
    private val inlineCodeRegex = Regex("`([^`]+)`")
    private val boldItalicRegex = Regex("[*_]{1,3}([^*_]+)[*_]{1,3}")

    fun parse(rawBody: String?): ParsedReleaseDetails {
        if (rawBody.isNullOrBlank()) return ParsedReleaseDetails()

        val features = mutableListOf<String>()
        val fixes = mutableListOf<String>()
        val breaking = mutableListOf<String>()
        val other = mutableListOf<String>()

        var section = Section.GENERAL
        var inCodeBlock = false

        val lines = rawBody.replace("\r\n", "\n").split("\n")
        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("```")) {
                inCodeBlock = !inCodeBlock
                continue
            }
            if (inCodeBlock || trimmed.isEmpty()) continue
            if (trimmed.startsWith("<!--") && trimmed.endsWith("-->")) continue
            if (trimmed == "---" || trimmed == "***") continue

            val headingMatch = headingRegex.find(trimmed)
            if (headingMatch != null) {
                section = classifyHeading(headingMatch.groupValues[1])
                continue
            }

            // Bold pseudo-headings like **What's New:**
            if (trimmed.startsWith("**") && trimmed.endsWith(":**") || trimmed.startsWith("**") && trimmed.endsWith("**:")) {
                section = classifyHeading(trimmed)
                continue
            }

            val itemText = bulletRegex.find(rawLine)?.groupValues?.get(1)
                ?: numberedRegex.find(rawLine)?.groupValues?.get(1)

            if (itemText != null) {
                val cleaned = cleanMarkdownInline(itemText)
                if (cleaned.isBlank()) continue
                val lower = cleaned.lowercase()
                when {
                    section == Section.BREAKING || lower.startsWith("breaking") || lower.contains("breaking change") -> {
                        breaking.add(cleaned)
                    }
                    section == Section.FIXES || lower.startsWith("fix:") || lower.startsWith("fix(") || lower.startsWith("fixed ") || lower.startsWith("bugfix") -> {
                        fixes.add(cleaned)
                    }
                    section == Section.FEATURES || lower.startsWith("feat:") || lower.startsWith("feat(") ||
                        lower.startsWith("add ") || lower.startsWith("added ") ||
                        lower.startsWith("new ") || lower.startsWith("improve") ||
                        lower.startsWith("enhanced") || lower.startsWith("upgrade") -> {
                        features.add(cleaned)
                    }
                    else -> other.add(cleaned)
                }
            } else if (trimmed.length >= 12 && !trimmed.startsWith(">")) {
                val cleaned = cleanMarkdownInline(trimmed)
                if (cleaned.isNotBlank() && !cleaned.startsWith("Full Changelog:", ignoreCase = true)) {
                    when (section) {
                        Section.FEATURES -> features.add(cleaned)
                        Section.FIXES -> fixes.add(cleaned)
                        Section.BREAKING -> breaking.add(cleaned)
                        Section.GENERAL -> if (other.size < 4) other.add(cleaned)
                    }
                }
            }
        }

        // If release notes only had general bullets, treat top items as highlights so updates always read clearly
        val finalFeatures = if (features.isEmpty() && fixes.isEmpty() && other.isNotEmpty()) {
            other.take(6)
        } else {
            features.distinct().take(12)
        }
        val finalOther = if (features.isEmpty() && fixes.isEmpty()) {
            other.drop(6).take(6)
        } else {
            other.distinct().take(8)
        }

        return ParsedReleaseDetails(
            improvedFeatures = finalFeatures,
            bugFixes = fixes.distinct().take(10),
            otherNotes = finalOther,
            breakingChanges = breaking.distinct().take(6)
        )
    }

    private fun classifyHeading(heading: String): Section {
        val h = heading.lowercase()
        return when {
            h.contains("breaking") || h.contains("deprecated") || h.contains("migration") -> Section.BREAKING
            h.contains("fix") || h.contains("bug") || h.contains("patch") || h.contains("hotfix") || h.contains("resolved") -> Section.FIXES
            h.contains("feature") || h.contains("added") || h.contains("new") ||
                h.contains("improv") || h.contains("enhanc") || h.contains("highlight") ||
                h.contains("update") || h.contains("change") -> Section.FEATURES
            else -> Section.GENERAL
        }
    }

    private fun cleanMarkdownInline(text: String): String {
        return text
            .replace(mdLinkRegex, "$1")
            .replace(inlineCodeRegex, "$1")
            .replace(boldItalicRegex, "$1")
            .replace(Regex("\\s+by @\\S+ in https?://\\S+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
