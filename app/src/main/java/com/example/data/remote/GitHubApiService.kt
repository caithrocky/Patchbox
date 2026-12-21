package com.example.data.remote

import com.example.data.model.GitHubReleaseDto
import com.example.data.model.GitHubRepoDto
import com.example.data.model.GitHubTagDto
import com.example.data.model.GitHubUserDto
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface GitHubApiService {

    @GET("users/{username}")
    suspend fun getUser(
        @Path("username") username: String
    ): Response<GitHubUserDto>

    @GET("users/{username}/repos")
    suspend fun getUserRepos(
        @Path("username") username: String,
        @Query("sort") sort: String = "pushed",
        @Query("direction") direction: String = "desc",
        @Query("per_page") perPage: Int = 100
    ): Response<List<GitHubRepoDto>>

    @GET("repos/{owner}/{repo}")
    suspend fun getRepo(
        @Path("owner") owner: String,
        @Path("repo") repo: String
    ): Response<GitHubRepoDto>

    @GET("repos/{owner}/{repo}/releases")
    suspend fun getRepoReleases(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 15
    ): Response<List<GitHubReleaseDto>>

    @GET("repos/{owner}/{repo}/tags")
    suspend fun getRepoTags(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 5
    ): Response<List<GitHubTagDto>>
}
