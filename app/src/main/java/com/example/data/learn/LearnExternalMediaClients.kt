package com.example.data.learn

import android.util.Log
import com.example.BuildConfig
import com.example.data.ExternalUrlValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

object LearnHttpClient {
    const val USER_AGENT = "VozVivaLearn/1.0 (Android; Educational Language Channel)"

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(5, 3, TimeUnit.MINUTES))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", USER_AGENT)
                    .build()
                chain.proceed(req)
            }
            .build()
    }
}

interface LearnPhotoSearchClient {
    suspend fun searchLicensedPhoto(
        primaryQuery: String,
        fallbackQueries: List<String> = emptyList(),
        excludedUrls: Set<String> = emptySet()
    ): LearnPhotoAttribution?
}

interface LearnVideoSearchClient {
    suspend fun searchPronunciationVideo(
        query: String,
        fallbackTitle: String
    ): LearnVideoMeta
}

class WikimediaCommonsClient(
    private val httpClient: OkHttpClient = LearnHttpClient.client,
    private val apiEndpoint: String = "https://commons.wikimedia.org/w/api.php"
) : LearnPhotoSearchClient {

    companion object {
        private const val TAG = "WikimediaCommonsClient"

        private val ALLOWED_LICENSE_TOKENS = listOf(
            "cc0",
            "cc-by",
            "cc by",
            "cc-by-sa",
            "cc by-sa",
            "public domain",
            "pd-"
        )

        private val BLOCKED_LICENSE_TOKENS = listOf(
            "non-free",
            "fair use",
            "all rights reserved",
            "copyrighted",
            "nc",
            "nd"
        )

        private val BLOCKED_TITLE_OR_MIME_TOKENS = listOf(
            "logo",
            "icon",
            "flag",
            "coat of arms",
            "emblem",
            "map",
            "diagram",
            "chart",
            "symbol",
            "signature",
            "seal",
            "svg",
            "pictogram",
            "banner"
        )

        internal fun isAcceptableLicense(licenseShortName: String, nonFreeFlag: String): Boolean {
            if (nonFreeFlag.equals("true", ignoreCase = true)) return false
            val norm = licenseShortName.trim().lowercase(Locale.ROOT)
            if (norm.isBlank()) return false
            if (BLOCKED_LICENSE_TOKENS.any { token -> norm.contains(token) }) return false
            return ALLOWED_LICENSE_TOKENS.any { token -> norm.contains(token) }
        }

        internal fun isCleanPhotoCandidate(title: String, mime: String, width: Int, height: Int): Boolean {
            val mimeNorm = mime.trim().lowercase(Locale.ROOT)
            if (mimeNorm != "image/jpeg" && mimeNorm != "image/png" && mimeNorm != "image/webp") {
                return false
            }
            if (width < 480 || height < 300) return false
            val titleNorm = title.trim().lowercase(Locale.ROOT)
            if (BLOCKED_TITLE_OR_MIME_TOKENS.any { token -> titleNorm.contains(token) }) {
                return false
            }
            return true
        }

        internal fun stripHtmlTags(raw: String): String {
            return raw.replace(Regex("<[^>]*>"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        internal fun parseFirstValidPhoto(
            responseJson: String,
            excludedUrls: Set<String>
        ): LearnPhotoAttribution? {
            if (responseJson.isBlank()) return null
            val root = JSONObject(responseJson)
            val pages = root.optJSONObject("query")?.optJSONObject("pages") ?: return null
            val keys = pages.keys()
            while (keys.hasNext()) {
                val page = pages.optJSONObject(keys.next()) ?: continue
                val title = page.optString("title")
                val infoArr = page.optJSONArray("imageinfo") ?: continue
                val info = infoArr.optJSONObject(0) ?: continue
                val mime = info.optString("mime")
                val width = info.optInt("width", 0)
                val height = info.optInt("height", 0)
                if (!isCleanPhotoCandidate(title, mime, width, height)) continue

                val rawUrl = info.optString("thumburl").ifBlank { info.optString("url") }.trim()
                val url = ExternalUrlValidator.parseSafeHttpsUrl(rawUrl) ?: continue
                val fullUrl = info.optString("url").trim().ifBlank { url }
                if (url in excludedUrls || fullUrl in excludedUrls) continue

                val meta = info.optJSONObject("extmetadata") ?: continue
                val license = stripHtmlTags(meta.optJSONObject("LicenseShortName")?.optString("value").orEmpty())
                val nonFree = stripHtmlTags(meta.optJSONObject("NonFree")?.optString("value").orEmpty())
                if (!isAcceptableLicense(license, nonFree)) continue

                val author = stripHtmlTags(meta.optJSONObject("Artist")?.optString("value").orEmpty())
                    .ifBlank { "Wikimedia Commons" }
                val description = stripHtmlTags(meta.optJSONObject("ImageDescription")?.optString("value").orEmpty())
                    .take(180)
                val fallbackSourceUrl = "https://commons.wikimedia.org/wiki/${title.replace(' ', '_')}"
                val sourceUrl = ExternalUrlValidator.parseSafeHttpsUrl(info.optString("descriptionurl"))
                    ?: fallbackSourceUrl

                return LearnPhotoAttribution(
                    imageUrl = url,
                    thumbUrl = url,
                    author = author.take(80),
                    licenseShortName = license,
                    sourceUrl = sourceUrl,
                    description = description
                )
            }
            return null
        }
    }

    override suspend fun searchLicensedPhoto(
        primaryQuery: String,
        fallbackQueries: List<String>,
        excludedUrls: Set<String>
    ): LearnPhotoAttribution? = withContext(Dispatchers.IO) {
        val queries = (listOf(primaryQuery) + fallbackQueries)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(3)

        for (query in queries) {
            try {
                val httpUrl = apiEndpoint.toHttpUrl().newBuilder()
                    .addQueryParameter("action", "query")
                    .addQueryParameter("format", "json")
                    .addQueryParameter("generator", "search")
                    .addQueryParameter("gsrnamespace", "6")
                    .addQueryParameter("gsrlimit", "8")
                    .addQueryParameter("gsrsearch", "$query filetype:bitmap")
                    .addQueryParameter("prop", "imageinfo")
                    .addQueryParameter("iiprop", "url|extmetadata|mime|size")
                    .addQueryParameter("iiurlwidth", "1080")
                    .build()

                val request = Request.Builder().url(httpUrl).get().build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val body = response.body?.string().orEmpty()
                    val candidate = parseFirstValidPhoto(body, excludedUrls)
                    if (candidate != null) return@withContext candidate
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Wikimedia search attempt failed for '$query'", t)
            }
        }
        null
    }
}

class YouTubePronunciationClient(
    private val httpClient: OkHttpClient = LearnHttpClient.client,
    private val apiKeyProvider: () -> String = { readConfiguredYouTubeApiKey() },
    private val apiEndpoint: String = "https://www.googleapis.com/youtube/v3/search"
) : LearnVideoSearchClient {

    companion object {
        private const val TAG = "YouTubePronunciation"
        private val SAFE_VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{1,32}$")

        internal fun readConfiguredYouTubeApiKey(): String {
            val raw = try {
                BuildConfig.YOUTUBE_API_KEY
            } catch (_: Throwable) {
                ""
            }.trim()
            if (raw.isBlank() || raw.equals("MY_YOUTUBE_API_KEY", ignoreCase = true)) {
                return ""
            }
            return raw
        }

        internal fun parseFirstVideoResult(responseJson: String): LearnVideoMeta? {
            if (responseJson.isBlank()) return null
            val root = JSONObject(responseJson)
            val items = root.optJSONArray("items") ?: return null
            for (idx in 0 until items.length()) {
                val item = items.optJSONObject(idx) ?: continue
                val videoId = item.optJSONObject("id")?.optString("videoId")?.trim().orEmpty()
                if (!SAFE_VIDEO_ID_REGEX.matches(videoId)) continue
                val snippet = item.optJSONObject("snippet") ?: continue
                val title = snippet.optString("title").trim()
                val channel = snippet.optString("channelTitle").trim()
                val thumbs = snippet.optJSONObject("thumbnails")
                val rawThumb = thumbs?.optJSONObject("high")?.optString("url")
                    ?.ifBlank { thumbs.optJSONObject("medium")?.optString("url").orEmpty() }
                val fallbackThumb = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                val thumbUrl = ExternalUrlValidator.parseSafeHttpsUrl(rawThumb) ?: fallbackThumb
                return LearnVideoMeta(
                    videoId = videoId,
                    title = title.ifBlank { "Pronunciation Guide" },
                    channelTitle = channel.ifBlank { "YouTube" },
                    thumbnailUrl = thumbUrl,
                    watchUrl = "https://www.youtube.com/watch?v=$videoId",
                    durationLabel = "",
                    isSearchFallback = false
                )
            }
            return null
        }
    }

    override suspend fun searchPronunciationVideo(
        query: String,
        fallbackTitle: String
    ): LearnVideoMeta = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim().ifBlank { fallbackTitle.trim() }
        val apiKey = apiKeyProvider().trim()
        if (apiKey.isBlank()) {
            return@withContext LearnOfflineFallbackCatalog.buildYouTubeSearchFallbackVideo(
                query = cleanQuery,
                title = fallbackTitle.ifBlank { cleanQuery }
            )
        }

        try {
            val httpUrl = apiEndpoint.toHttpUrl().newBuilder()
                .addQueryParameter("part", "snippet")
                .addQueryParameter("type", "video")
                .addQueryParameter("videoEmbeddable", "true")
                .addQueryParameter("safeSearch", "strict")
                .addQueryParameter("maxResults", "3")
                .addQueryParameter("q", cleanQuery)
                .addQueryParameter("key", apiKey)
                .build()

            val request = Request.Builder().url(httpUrl).get().build()
            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    val parsed = parseFirstVideoResult(body)
                    if (parsed != null) return@withContext parsed
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "YouTube Data API search failed; using honest search fallback", t)
        }

        LearnOfflineFallbackCatalog.buildYouTubeSearchFallbackVideo(
            query = cleanQuery,
            title = fallbackTitle.ifBlank { cleanQuery }
        )
    }
}
