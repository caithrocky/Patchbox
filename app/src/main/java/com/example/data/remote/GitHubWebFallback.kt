package com.example.data.remote

import android.text.Html
import com.example.data.model.GitHubAssetDto
import com.example.data.model.GitHubOwnerDto
import com.example.data.model.GitHubReleaseDto
import com.example.data.model.GitHubRepoDto
import com.example.data.model.GitHubUserDto
import com.example.domain.VersionUtils
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Fetches public GitHub profiles, repositories, releases (Atom feed), and release assets
 * directly from github.com without consuming the 60/hr unauthenticated REST API rate limit.
 */
class GitHubWebFallback {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun fetchUser(username: String): GitHubUserDto? {
        val html = getText("https://github.com/$username") ?: return null
        val displayName = Regex("""<span class="p-name vcard-fullname[^"]*"[^>]*>\s*([^<]+?)\s*</span>""")
            .find(html)?.groupValues?.get(1)?.unescapeHtml()?.trim()
            ?.takeIf { it.isNotBlank() }
        val bio = Regex("""<div class="p-note user-profile-bio[^"]*"[^>]*data-bio-text="([^"]*)"""")
            .find(html)?.groupValues?.get(1)?.unescapeHtml()?.trim()
            ?: Regex("""<meta\s+name="description"\s+content="([^"]+)"""")
                .find(html)?.groupValues?.get(1)?.unescapeHtml()?.trim()
        val repoCount = Regex("""tab=repositories[\s\S]{0,400}?class="Counter"[^>]*title="([^"]+)"|tab=repositories[\s\S]{0,400}?class="Counter"[^>]*>\s*([0-9,kKmM.]+)\s*<""")
            .find(html)?.let { m ->
                parseCompactNumber(m.groupValues[1].ifBlank { m.groupValues[2] })
            } ?: 0
        val followers = Regex("""tab=followers[\s\S]{0,200}?class="text-bold[^"]*"[^>]*>\s*([0-9,kKmM.]+)\s*<""")
            .find(html)?.groupValues?.get(1)?.let(::parseCompactNumber) ?: 0
        val following = Regex("""tab=following[\s\S]{0,200}?class="text-bold[^"]*"[^>]*>\s*([0-9,kKmM.]+)\s*<""")
            .find(html)?.groupValues?.get(1)?.let(::parseCompactNumber) ?: 0

        return GitHubUserDto(
            login = username,
            name = displayName ?: username,
            avatarUrl = "https://github.com/$username.png?size=200",
            htmlUrl = "https://github.com/$username",
            bio = bio,
            publicRepos = repoCount,
            followers = followers,
            following = following
        )
    }

    fun fetchUserRepos(username: String, includeForks: Boolean): List<GitHubRepoDto> {
        val repos = mutableListOf<GitHubRepoDto>()
        val seen = mutableSetOf<String>()
        var pageUrl: String? = "https://github.com/$username?tab=repositories&sort=pushed"
        var pageCount = 0

        while (pageUrl != null && pageCount < 3) {
            pageCount++
            val html = getText(pageUrl) ?: break
            val listSection = html.substringAfter("id=\"user-repositories-list\"", html)
            val blocks = listSection.split(Regex("""<li[^>]*itemprop="owns""""))
            if (blocks.size <= 1) break

            for (i in 1 until blocks.size) {
                val block = blocks[i].substringBefore("</li>")
                val linkMatch = Regex("""href="/([^"/\s]+)/([^"/\s]+)"\s+itemprop="name codeRepository"""")
                    .find(block) ?: continue
                val owner = linkMatch.groupValues[1]
                val repoName = linkMatch.groupValues[2]
                val fullName = "$owner/$repoName"
                if (!seen.add(fullName.lowercase(Locale.ROOT))) continue

                val isFork = block.contains("Forked from", ignoreCase = true)
                if (isFork && !includeForks) continue

                val isArchived = block.contains(">Archived<", ignoreCase = true)
                val description = Regex("""itemprop="description"[^>]*>([\s\S]*?)</p>""")
                    .find(block)?.groupValues?.get(1)?.stripHtmlTags()?.trim()
                val language = Regex("""itemprop="programmingLanguage"[^>]*>([^<]+)</""")
                    .find(block)?.groupValues?.get(1)?.unescapeHtml()?.trim()
                val stars = Regex("""href="/[^"]+/stargazers"[^>]*>[\s\S]*?([0-9][0-9,.kKmM]*)\s*</a>""")
                    .find(block)?.groupValues?.get(1)?.let(::parseCompactNumber) ?: 0
                val forks = Regex("""href="/[^"]+/forks"[^>]*>[\s\S]*?([0-9][0-9,.kKmM]*)\s*</a>""")
                    .find(block)?.groupValues?.get(1)?.let(::parseCompactNumber) ?: 0
                val pushedIso = Regex("""<relative-time[^>]*datetime="([^"]+)"""")
                    .find(block)?.groupValues?.get(1)
                val license = Regex("""octicon-law[\s\S]{0,160}?</svg>\s*([^<\n]+?)\s*</span>""")
                    .find(block)?.groupValues?.get(1)?.unescapeHtml()?.trim()
                val topics = Regex("""class="topic-tag[^"]*"[^>]*>\s*([^<]+?)\s*</a>""")
                    .findAll(block).map { it.groupValues[1].unescapeHtml().trim() }.filter { it.isNotEmpty() }.toList()

                repos.add(
                    GitHubRepoDto(
                        id = abs(fullName.lowercase(Locale.ROOT).hashCode().toLong()) + 1_000_000_000L,
                        name = repoName,
                        fullName = fullName,
                        owner = GitHubOwnerDto(login = owner, avatarUrl = "https://github.com/$owner.png?size=200"),
                        description = description,
                        htmlUrl = "https://github.com/$fullName",
                        language = language,
                        stargazersCount = stars,
                        forksCount = forks,
                        archived = isArchived,
                        fork = isFork,
                        topics = topics,
                        license = license?.takeIf { it.isNotBlank() }?.let {
                            com.example.data.model.GitHubLicenseDto(name = it, spdxId = it)
                        },
                        pushedAt = pushedIso,
                        updatedAt = pushedIso
                    )
                )
            }

            pageUrl = Regex("""<a[^>]*rel="next"[^>]*href="([^"]+)"""")
                .find(listSection)?.groupValues?.get(1)?.unescapeHtml()?.let { nextHref ->
                    if (nextHref.startsWith("http")) nextHref else "https://github.com$nextHref"
                }
        }
        return repos
    }

    fun fetchSingleRepo(owner: String, repo: String): GitHubRepoDto? {
        val fullName = "$owner/$repo"
        val html = getText("https://github.com/$fullName") ?: return null
        val description = Regex("""<p class="f4 my-3"[^>]*>([\s\S]*?)</p>""")
            .find(html)?.groupValues?.get(1)?.stripHtmlTags()?.trim()
            ?: Regex("""<meta\s+property="og:description"\s+content="([^"]+)"""")
                .find(html)?.groupValues?.get(1)?.unescapeHtml()?.trim()
        val language = Regex("""<span class="color-fg-default text-bold mr-1">([^<]+)</span>""")
            .find(html)?.groupValues?.get(1)?.unescapeHtml()?.trim()
        val stars = Regex("""id="repo-stars-counter-star"[^>]*title="([^"]+)"""")
            .find(html)?.groupValues?.get(1)?.let(::parseCompactNumber) ?: 0
        val forks = Regex("""id="repo-network-counter"[^>]*title="([^"]+)"""")
            .find(html)?.groupValues?.get(1)?.let(::parseCompactNumber) ?: 0
        val topics = Regex("""class="topic-tag[^"]*"[^>]*>\s*([^<]+?)\s*</a>""")
            .findAll(html).map { it.groupValues[1].unescapeHtml().trim() }.distinct().toList()

        return GitHubRepoDto(
            id = abs(fullName.lowercase(Locale.ROOT).hashCode().toLong()) + 1_000_000_000L,
            name = repo,
            fullName = fullName,
            owner = GitHubOwnerDto(login = owner, avatarUrl = "https://github.com/$owner.png?size=200"),
            description = description,
            htmlUrl = "https://github.com/$fullName",
            language = language,
            stargazersCount = stars,
            forksCount = forks,
            topics = topics
        )
    }

    fun fetchReleasesFromAtom(owner: String, repo: String, maxAssetsForLatest: Int = 2): List<GitHubReleaseDto> {
        val atomXml = getText("https://github.com/$owner/$repo/releases.atom") ?: return emptyList()
        val parsedEntries = parseAtomEntries(atomXml, owner, repo)
        if (parsedEntries.isEmpty()) return emptyList()

        return parsedEntries.mapIndexed { index, entry ->
            val assets = if (index < maxAssetsForLatest) {
                fetchExpandedAssets(owner, repo, entry.tagName)
            } else {
                emptyList()
            }
            entry.copy(assets = assets)
        }
    }

    fun fetchExpandedAssets(owner: String, repo: String, tagName: String): List<GitHubAssetDto> {
        val encodedTag = URLEncoder.encode(tagName, "UTF-8").replace("+", "%20")
        val html = getText("https://github.com/$owner/$repo/releases/expanded_assets/$encodedTag")
            ?: return emptyList()
        val out = mutableListOf<GitHubAssetDto>()
        val seenUrls = mutableSetOf<String>()
        val itemBlocks = html.split("<li")

        for (i in 1 until itemBlocks.size) {
            val block = itemBlocks[i].substringBefore("</li>")
            val hrefMatch = Regex("""href="(/[^"/]+/[^"/]+/releases/download/[^"]+)"""")
                .find(block) ?: continue
            val path = hrefMatch.groupValues[1].unescapeHtml()
            val url = "https://github.com$path"
            if (!seenUrls.add(url)) continue

            val fileName = path.substringAfterLast('/')
            val sizeText = Regex("""([0-9]+(?:\.[0-9]+)?)\s*(Bytes|B|KB|MB|GB)""", RegexOption.IGNORE_CASE)
                .find(block)?.let { m ->
                    "${m.groupValues[1]} ${m.groupValues[2]}"
                }
            val sizeBytes = parseHumanFileSize(sizeText)
            val digest = Regex("""sha256:([a-fA-F0-9]{64})""").find(block)?.groupValues?.get(1)
                ?.let { "sha256:$it" }

            out.add(
                GitHubAssetDto(
                    id = abs(url.hashCode().toLong()) + 2_000_000_000L,
                    name = fileName,
                    size = sizeBytes,
                    browserDownloadUrl = url,
                    digest = digest
                )
            )
        }
        return out
    }

    private fun parseAtomEntries(xml: String, owner: String, repo: String): List<GitHubReleaseDto> {
        val results = mutableListOf<GitHubReleaseDto>()
        runCatching {
            val factory = XmlPullParserFactory.newInstance()
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xml))

            var inEntry = false
            var currentTag = ""
            var entryId = ""
            var title = ""
            var updated = ""
            var content = ""
            var linkHref = ""

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        currentTag = parser.name.orEmpty()
                        if (currentTag == "entry") {
                            inEntry = true
                            entryId = ""
                            title = ""
                            updated = ""
                            content = ""
                            linkHref = ""
                        } else if (inEntry && currentTag == "link") {
                            val href = parser.getAttributeValue(null, "href")
                            if (!href.isNullOrBlank()) linkHref = href
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inEntry) {
                            when (currentTag) {
                                "id" -> entryId += parser.text.orEmpty()
                                "title" -> title += parser.text.orEmpty()
                                "updated" -> updated += parser.text.orEmpty()
                                "content" -> content += parser.text.orEmpty()
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "entry" && inEntry) {
                            inEntry = false
                            val tagFromLink = linkHref.substringAfter("/releases/tag/", "").substringBefore('?')
                            val tagFromId = entryId.substringAfterLast('/')
                            val tagName = tagFromLink.ifBlank { tagFromId }.ifBlank { title.trim() }
                            if (tagName.isNotBlank()) {
                                val decodedBody = htmlReleaseNotesToMarkdown(content)
                                val lowerTag = tagName.lowercase(Locale.ROOT)
                                val isPre = lowerTag.contains("alpha") ||
                                    lowerTag.contains("beta") ||
                                    lowerTag.contains("rc") ||
                                    lowerTag.contains("pre")
                                val releaseUrl = linkHref.ifBlank { "https://github.com/$owner/$repo/releases/tag/$tagName" }
                                results.add(
                                    GitHubReleaseDto(
                                        id = abs("$owner/$repo@$tagName".hashCode().toLong()) + 3_000_000_000L,
                                        tagName = tagName,
                                        name = title.trim().ifBlank { tagName },
                                        body = decodedBody,
                                        draft = false,
                                        prerelease = isPre,
                                        htmlUrl = releaseUrl,
                                        publishedAt = updated.trim().takeIf { it.isNotEmpty() },
                                        createdAt = updated.trim().takeIf { it.isNotEmpty() },
                                        author = GitHubOwnerDto(
                                            login = owner,
                                            avatarUrl = "https://github.com/$owner.png?size=200"
                                        )
                                    )
                                )
                            }
                        }
                        currentTag = ""
                    }
                }
                eventType = parser.next()
            }
        }
        return results
    }

    private fun htmlReleaseNotesToMarkdown(rawHtml: String): String {
        if (rawHtml.isBlank()) return ""
        val cleaned = rawHtml
            .replace(Regex("(?i)<h1[^>]*>(.*?)</h1>"), "\n# $1\n")
            .replace(Regex("(?i)<h2[^>]*>(.*?)</h2>"), "\n## $1\n")
            .replace(Regex("(?i)<h3[^>]*>(.*?)</h3>"), "\n### $1\n")
            .replace(Regex("(?i)<li[^>]*>"), "\n- ")
            .replace(Regex("(?i)</li>"), "")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</p>"), "\n\n")
            .replace(Regex("(?i)<code>(.*?)</code>"), "`$1`")
            .replace(Regex("(?i)<strong>(.*?)</strong>"), "**$1**")
            .replace(Regex("(?i)<b>(.*?)</b>"), "**$1**")
            .replace(Regex("<[^>]+>"), "")
            .unescapeHtml()
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
        return cleaned
    }

    private fun getText(url: String): String? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) PatchBox/1.0")
                .header("Accept", "text/html,application/atom+xml,application/xml;q=0.9,*/*;q=0.8")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            }
        }.getOrNull()
    }

    private fun parseCompactNumber(raw: String): Int {
        val cleaned = raw.trim().replace(",", "").lowercase(Locale.ROOT)
        return when {
            cleaned.endsWith("k") -> (cleaned.removeSuffix("k").toDoubleOrNull()?.times(1000.0))?.toInt() ?: 0
            cleaned.endsWith("m") -> (cleaned.removeSuffix("m").toDoubleOrNull()?.times(1_000_000.0))?.toInt() ?: 0
            else -> cleaned.toIntOrNull() ?: 0
        }
    }

    private fun parseHumanFileSize(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val m = Regex("""([0-9]+(?:\.[0-9]+)?)\s*(Bytes|B|KB|MB|GB)""", RegexOption.IGNORE_CASE).find(raw)
            ?: return 0L
        val value = m.groupValues[1].toDoubleOrNull() ?: return 0L
        return when (m.groupValues[2].uppercase(Locale.ROOT)) {
            "GB" -> (value * 1024 * 1024 * 1024).toLong()
            "MB" -> (value * 1024 * 1024).toLong()
            "KB" -> (value * 1024).toLong()
            else -> value.toLong()
        }
    }

    private fun String.unescapeHtml(): String {
        return Html.fromHtml(this, Html.FROM_HTML_MODE_LEGACY).toString()
    }

    private fun String.stripHtmlTags(): String {
        return this.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").unescapeHtml()
    }
}
