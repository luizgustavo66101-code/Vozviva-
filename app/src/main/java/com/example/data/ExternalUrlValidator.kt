package com.example.data

import java.net.URI
import java.net.URISyntaxException

/**
 * Validates untrusted external URLs so only well-formed HTTPS links with a non-empty host
 * (and no credentials/userinfo or control characters) can be rendered as clickable links
 * or passed to external browsers/activities.
 */
object ExternalUrlValidator {

    private const val MAX_URL_LENGTH = 2048

    fun parseSafeHttpsUrl(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.length > MAX_URL_LENGTH) return null
        if (trimmed.any { it.isISOControl() || it.isWhitespace() }) return null

        val uri = try {
            URI(trimmed)
        } catch (_: URISyntaxException) {
            return null
        }

        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        if (uri.host.isNullOrBlank()) return null
        if (!uri.userInfo.isNullOrEmpty()) return null

        return if (trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://" + trimmed.substringAfter("://")
        }
    }

    fun isSafeHttpsUrl(rawUrl: String?): Boolean = parseSafeHttpsUrl(rawUrl) != null
}
