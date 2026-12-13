package com.example.data.remote

import java.math.BigInteger
import java.net.URI

object InstagramUrlParser {

    private val reservedPaths = setOf(
        "p", "reel", "reels", "stories", "explore", "accounts", "direct", "tv", "about", "legal", "developer"
    )

    private val validUsernameRegex = Regex("^[A-Za-z0-9._]{1,30}$")
    private const val IG_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    /**
     * Parses either a full Instagram profile URL (e.g., https://www.instagram.com/cristiano/?igsh=...)
     * or a plain username / @username into a normalized lowercase username.
     */
    fun extractUsername(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val candidate = if (trimmed.contains("instagram.com", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            val normalizedUrl = if (trimmed.startsWith("http", ignoreCase = true)) {
                trimmed
            } else {
                "https://$trimmed"
            }
            val pathSegments = runCatching {
                URI(normalizedUrl).path.orEmpty()
                    .split("/")
                    .filter { it.isNotBlank() }
            }.getOrElse { emptyList() }

            val first = pathSegments.firstOrNull()?.removePrefix("@") ?: return null
            if (first.lowercase() in reservedPaths) return null
            first
        } else {
            trimmed.removePrefix("@").trim().substringBefore("?").substringBefore("/")
        }

        val cleaned = candidate.trim()
        return if (validUsernameRegex.matches(cleaned)) cleaned.lowercase() else null
    }

    /**
     * Extracts Instagram media shortcode from share links like:
     * - https://www.instagram.com/reel/C8abcXYZ/?igsh=...
     * - https://instagram.com/p/C8abcXYZ/
     * - https://www.instagram.com/username/reel/C8abcXYZ/
     * - https://www.instagram.com/tv/C8abcXYZ/
     */
    fun extractMediaShortCode(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val normalizedUrl = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else if (trimmed.contains("instagram.com", ignoreCase = true)) {
            "https://$trimmed"
        } else {
            // Raw shortcode fallback if alphanumeric/dash/underscore 5..20 chars
            val clean = trimmed.substringBefore("?").trim('/')
            return if (clean.matches(Regex("^[A-Za-z0-9_\\-]{5,24}$"))) clean else null
        }

        val segments = runCatching {
            URI(normalizedUrl).path.orEmpty()
                .split("/")
                .filter { it.isNotBlank() }
        }.getOrElse { emptyList() }

        val mediaMarkers = setOf("p", "reel", "reels", "tv")
        for (i in segments.indices) {
            if (segments[i].lowercase() in mediaMarkers && i + 1 < segments.size) {
                val code = segments[i + 1].trim()
                if (code.matches(Regex("^[A-Za-z0-9_\\-]{5,24}$"))) {
                    return code
                }
            }
        }
        return null
    }

    /**
     * Converts an Instagram shortcode to numeric media ID (pk).
     */
    fun shortcodeToMediaId(shortCode: String): String? {
        val clean = shortCode.trim()
        if (clean.isEmpty()) return null
        var mediaId = BigInteger.ZERO
        val base = BigInteger.valueOf(64L)
        for (ch in clean) {
            val idx = IG_ALPHABET.indexOf(ch)
            if (idx < 0) return null
            mediaId = mediaId.multiply(base).add(BigInteger.valueOf(idx.toLong()))
        }
        return mediaId.toString()
    }
}
