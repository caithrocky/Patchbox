package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class GitHubUserDto(
    val login: String,
    val name: String? = null,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "html_url") val htmlUrl: String? = null,
    val bio: String? = null,
    @Json(name = "public_repos") val publicRepos: Int = 0,
    val followers: Int = 0,
    val following: Int = 0,
    val company: String? = null,
    val location: String? = null,
    val blog: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubOwnerDto(
    val login: String,
    @Json(name = "avatar_url") val avatarUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubLicenseDto(
    val key: String? = null,
    val name: String? = null,
    @Json(name = "spdx_id") val spdxId: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubRepoDto(
    val id: Long,
    val name: String,
    @Json(name = "full_name") val fullName: String,
    val owner: GitHubOwnerDto,
    val description: String? = null,
    @Json(name = "html_url") val htmlUrl: String,
    val homepage: String? = null,
    val language: String? = null,
    @Json(name = "stargazers_count") val stargazersCount: Int = 0,
    @Json(name = "forks_count") val forksCount: Int = 0,
    @Json(name = "watchers_count") val watchersCount: Int = 0,
    @Json(name = "open_issues_count") val openIssuesCount: Int = 0,
    val archived: Boolean = false,
    val fork: Boolean = false,
    val private: Boolean = false,
    @Json(name = "default_branch") val defaultBranch: String = "main",
    val topics: List<String> = emptyList(),
    val license: GitHubLicenseDto? = null,
    @Json(name = "created_at") val createdAt: String? = null,
    @Json(name = "updated_at") val updatedAt: String? = null,
    @Json(name = "pushed_at") val pushedAt: String? = null,
    val size: Int = 0
)

@JsonClass(generateAdapter = true)
data class GitHubAssetDto(
    val id: Long,
    val name: String,
    @Json(name = "content_type") val contentType: String? = null,
    val size: Long = 0L,
    @Json(name = "download_count") val downloadCount: Int = 0,
    @Json(name = "browser_download_url") val browserDownloadUrl: String,
    @Json(name = "updated_at") val updatedAt: String? = null,
    val digest: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubReleaseDto(
    val id: Long,
    @Json(name = "tag_name") val tagName: String,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @Json(name = "html_url") val htmlUrl: String,
    @Json(name = "published_at") val publishedAt: String? = null,
    @Json(name = "created_at") val createdAt: String? = null,
    val assets: List<GitHubAssetDto> = emptyList(),
    val author: GitHubOwnerDto? = null
)

@JsonClass(generateAdapter = true)
data class GitHubTagDto(
    val name: String
)
