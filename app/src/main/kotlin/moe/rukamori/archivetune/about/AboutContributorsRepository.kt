/*
 * Ariya (2026) | by TerrorBhai & Astrix Team
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.about

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.preferences.core.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import moe.rukamori.archivetune.constants.GitHubContributorsEtagKey
import moe.rukamori.archivetune.constants.GitHubContributorsJsonKey
import moe.rukamori.archivetune.constants.GitHubContributorsLastCheckedAtKey
import moe.rukamori.archivetune.utils.dataStore
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Immutable
data class AboutContributor(
    val login: String,
    val avatarUrl: String,
    val profileUrl: String,
    val contributions: Int = 0,
)

@Immutable
data class AboutContributorCollection private constructor(
    private val values: List<AboutContributor>,
) {
    val size: Int get() = values.size
    val isEmpty: Boolean get() = values.isEmpty()

    operator fun get(index: Int): AboutContributor = values[index]

    fun take(count: Int): AboutContributorCollection = AboutContributorCollection(values.take(count))

    fun forEach(action: (AboutContributor) -> Unit) {
        values.forEach(action)
    }

    fun toList(): List<AboutContributor> = values

    companion object {
        val Empty = AboutContributorCollection(emptyList())

        fun from(values: List<AboutContributor>): AboutContributorCollection = AboutContributorCollection(values.toList())
    }
}

class FetchAboutContributorsUseCase
@Inject
constructor(
    private val repository: AboutContributorsRepository,
) {
    suspend operator fun invoke(forceRefresh: Boolean = false): Result<AboutContributorCollection> =
        repository.contributors(forceRefresh)

    suspend fun cached(): AboutContributorCollection? = repository.cachedContributors()
}

@Serializable
internal data class GitHubContributorDto(
    val login: String = "",
    val type: String = "",
    @SerialName("avatar_url") val avatarUrl: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val contributions: Int = 0,
)

private val contributorsJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

internal fun parseGitHubContributorsJson(json: String): AboutContributorCollection =
    try {
        val dtos = contributorsJson.decodeFromString<List<GitHubContributorDto>>(json)
        val contributors = dtos.mapNotNull { dto ->
            val login = dto.login.trim()
            val isBot = dto.type.equals("Bot", ignoreCase = true) || login.lowercase().endsWith("[bot]")
            if (isBot || login.isBlank()) {
                null
            } else {
                val profileUrl = dto.htmlUrl.trim().ifBlank { "https://github.com/$login" }
                AboutContributor(
                    login = login,
                    avatarUrl = dto.avatarUrl.trim(),
                    profileUrl = profileUrl,
                    contributions = dto.contributions.coerceAtLeast(0),
                )
            }
        }
        val deduplicated =
            contributors
                .groupBy { it.login.lowercase() }
                .map { (_, entries) ->
                    entries.maxByOrNull { it.contributions } ?: entries.first()
                }
                .sortedByDescending { it.contributions }
        AboutContributorCollection.from(deduplicated)
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        AboutContributorCollection.Empty
    }

internal fun hasNextGitHubPage(linkHeader: String?): Boolean {
    if (linkHeader.isNullOrBlank()) return false
    return linkHeader.split(",").any { part ->
        part.contains("rel=\"next\"", ignoreCase = true)
    }
}

internal fun encodeGitHubContributorsCache(contributors: List<AboutContributor>): String =
    contributorsJson.encodeToString(
        contributors.map { contributor ->
            GitHubContributorDto(
                login = contributor.login,
                type = "User",
                avatarUrl = contributor.avatarUrl,
                htmlUrl = contributor.profileUrl,
                contributions = contributor.contributions,
            )
        },
    )

@Singleton
class AboutContributorsRepository
@Inject
constructor(
    @ApplicationContext private val context: Context,
) {
    private val client =
        HttpClient(OkHttp) {
            engine {
                config {
                    connectTimeout(10, TimeUnit.SECONDS)
                    readTimeout(10, TimeUnit.SECONDS)
                    writeTimeout(10, TimeUnit.SECONDS)
                    retryOnConnectionFailure(true)
                }
            }
        }

    suspend fun cachedContributors(): AboutContributorCollection? =
        withContext(Dispatchers.IO) {
            val preferences = context.dataStore.data.first()
            val cachedJson = preferences[GitHubContributorsJsonKey]
            cachedJson
                ?.takeIf { it.isNotBlank() }
                ?.let { parseGitHubContributorsJson(it) }
        }

    suspend fun contributors(forceRefresh: Boolean = false): Result<AboutContributorCollection> =
        withContext(Dispatchers.IO) {
            val preferences = context.dataStore.data.first()
            val cachedJson = preferences[GitHubContributorsJsonKey]
            val cachedContributors =
                cachedJson
                    ?.takeIf { it.isNotBlank() }
                    ?.let { parseGitHubContributorsJson(it) }

            val cachedEtag = preferences[GitHubContributorsEtagKey]
            val lastCheckedAt = preferences[GitHubContributorsLastCheckedAtKey] ?: 0L
            val cacheIsFresh =
                lastCheckedAt > 0L &&
                    System.currentTimeMillis() - lastCheckedAt < ContributorsRefreshIntervalMillis

            if (!forceRefresh && cachedContributors != null && cacheIsFresh) {
                return@withContext Result.success(cachedContributors)
            }

            val networkResult =
                try {
                    fetchAllRepoContributorsNetwork(
                        owner = GitHubOwner,
                        repo = GitHubRepo,
                        etag = if (!forceRefresh && cachedContributors != null) cachedEtag else null,
                    )
                } catch (throwable: Throwable) {
                    if (throwable is CancellationException) throw throwable
                    null
                }

            when {
                networkResult != null && networkResult.status == HttpStatusCode.NotModified && cachedContributors != null -> {
                    context.dataStore.edit { prefs ->
                        prefs[GitHubContributorsLastCheckedAtKey] = System.currentTimeMillis()
                    }
                    return@withContext Result.success(cachedContributors)
                }

                networkResult != null && networkResult.status.value in 200..299 -> {
                    val contributors = networkResult.contributors
                    val serialized = encodeGitHubContributorsCache(contributors.toList())
                    context.dataStore.edit { prefs ->
                        prefs[GitHubContributorsJsonKey] = serialized
                        prefs[GitHubContributorsLastCheckedAtKey] = System.currentTimeMillis()
                        if (networkResult.etag.isNullOrBlank()) {
                            prefs.remove(GitHubContributorsEtagKey)
                        } else {
                            prefs[GitHubContributorsEtagKey] = networkResult.etag
                        }
                    }
                    return@withContext Result.success(contributors)
                }

                cachedContributors != null && !cachedContributors.isEmpty -> {
                    return@withContext Result.success(cachedContributors)
                }

                else -> {
                    val errorMessage = when (networkResult?.status) {
                        HttpStatusCode.Forbidden,
                        HttpStatusCode.TooManyRequests,
                        -> "GitHub API rate limit exceeded"
                        null -> "Network connection error"
                        else -> "Failed to load contributors: ${networkResult.status.value}"
                    }
                    Result.failure(IOException(errorMessage))
                }
            }
        }

    private suspend fun fetchAllRepoContributorsNetwork(
        owner: String,
        repo: String,
        etag: String?,
    ): ContributorsNetworkResult {
        val mergedContributors = ArrayList<AboutContributor>()
        var page = 1
        var firstPageEtag: String? = null

        while (page <= MaxPages) {
            val apiUrl = "https://api.github.com/repos/$owner/$repo/contributors?per_page=$PerPage&page=$page"
            val response: HttpResponse = client.get(apiUrl) {
                header(HttpHeaders.UserAgent, "Ariya-Android-App")
                header(HttpHeaders.Accept, "application/vnd.github.v3+json")
                if (page == 1 && !etag.isNullOrBlank()) {
                    header(HttpHeaders.IfNoneMatch, etag)
                }
            }

            if (page == 1 && response.status == HttpStatusCode.NotModified) {
                return ContributorsNetworkResult(
                    status = HttpStatusCode.NotModified,
                    contributors = AboutContributorCollection.Empty,
                    etag = etag,
                )
            }

            if (response.status.value !in 200..299) {
                return if (mergedContributors.isNotEmpty()) {
                    val sorted = mergedContributors
                        .groupBy { it.login.lowercase() }
                        .map { (_, entries) -> entries.maxByOrNull { it.contributions } ?: entries.first() }
                        .sortedByDescending { it.contributions }
                    ContributorsNetworkResult(
                        status = HttpStatusCode.OK,
                        contributors = AboutContributorCollection.from(sorted),
                        etag = null,
                    )
                } else {
                    ContributorsNetworkResult(
                        status = response.status,
                        contributors = AboutContributorCollection.Empty,
                        etag = null,
                    )
                }
            }

            val body = response.bodyAsText()
            val pageContributors = parseGitHubContributorsJson(body)
            val linkHeader = response.headers[HttpHeaders.Link]
            val pageEtag = response.headers[HttpHeaders.ETag]
            val hasNext = hasNextGitHubPage(linkHeader)

            if (page == 1 && !hasNext) {
                firstPageEtag = pageEtag
            }

            if (!pageContributors.isEmpty) {
                pageContributors.forEach { mergedContributors.add(it) }
            }

            if (!hasNext || body.isBlank() || body.trim() == "[]") {
                break
            }
            page++
        }

        val sorted =
            mergedContributors
                .groupBy { it.login.lowercase() }
                .map { (_, entries) -> entries.maxByOrNull { it.contributions } ?: entries.first() }
                .sortedByDescending { it.contributions }

        return ContributorsNetworkResult(
            status = HttpStatusCode.OK,
            contributors = AboutContributorCollection.from(sorted),
            etag = firstPageEtag,
        )
    }

    private data class ContributorsNetworkResult(
        val status: HttpStatusCode,
        val contributors: AboutContributorCollection,
        val etag: String?,
    )

    private companion object {
        const val ContributorsRefreshIntervalMillis = 15L * 60 * 1000
        const val PerPage = 100
        const val MaxPages = 10
        const val GitHubOwner = "vickyhubhai"
        const val GitHubRepo = "Ariya"
    }
}



