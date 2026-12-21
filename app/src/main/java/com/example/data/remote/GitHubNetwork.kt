package com.example.data.remote

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Cache
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

data class RateLimitInfo(
    val remaining: Int? = null,
    val limit: Int? = null,
    val resetEpochSeconds: Long? = null,
    val usingWebFallback: Boolean = false
)

class GitHubNetwork(
    context: Context,
    private val tokenProvider: () -> String
) {
    private val _rateLimit = MutableStateFlow(RateLimitInfo())
    val rateLimit: StateFlow<RateLimitInfo> = _rateLimit.asStateFlow()

    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    val webFallback = GitHubWebFallback()

    fun markWebFallback(active: Boolean) {
        _rateLimit.value = _rateLimit.value.copy(usingWebFallback = active)
    }

    private val headerAndRateLimitInterceptor = Interceptor { chain ->
        val token = tokenProvider().trim()
        val requestBuilder = chain.request().newBuilder()
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "PatchBox-Android/1.0")

        if (token.isNotEmpty() && chain.request().url.host == "api.github.com") {
            requestBuilder.header("Authorization", "Bearer $token")
        }

        val response = chain.proceed(requestBuilder.build())
        val remaining = response.header("X-RateLimit-Remaining")?.toIntOrNull()
        val limit = response.header("X-RateLimit-Limit")?.toIntOrNull()
        val reset = response.header("X-RateLimit-Reset")?.toLongOrNull()
        if (remaining != null || limit != null || reset != null) {
            _rateLimit.value = RateLimitInfo(
                remaining = remaining ?: _rateLimit.value.remaining,
                limit = limit ?: _rateLimit.value.limit,
                resetEpochSeconds = reset ?: _rateLimit.value.resetEpochSeconds,
                usingWebFallback = _rateLimit.value.usingWebFallback
            )
        }
        response
    }

    // 10 MB HTTP cache allows conditional ETag/If-None-Match 304 responses that cost 0 GitHub API quota
    private val httpCache = Cache(
        directory = File(context.cacheDir, "github_http_cache"),
        maxSize = 10L * 1024L * 1024L
    )

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cache(httpCache)
        .addInterceptor(headerAndRateLimitInterceptor)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val api: GitHubApiService = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GitHubApiService::class.java)
}
