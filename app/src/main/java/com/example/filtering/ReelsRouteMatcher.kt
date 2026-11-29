package com.example.filtering

import java.net.URI
import java.util.Locale

/**
 * Pure Kotlin classifier for Instagram Reels route patterns.
 *
 * Heuristics note:
 * Matches explicit Reel-only route segments (`/reel/...`, `/reels/...`, `/<user>/reels/`,
 * `/<user>/reel/<id>/`) while preserving ordinary posts (`/p/...`), Stories (`/stories/...`),
 * Direct Messages (`/direct/...`), Explore (`/explore/...`), search, and user profiles
 * (including usernames like `/reel_daily/` or `/reels_archive/`).
 */
object ReelsRouteMatcher {

    private val NON_USER_TOP_SEGMENTS = setOf(
        "p",
        "stories",
        "direct",
        "explore",
        "accounts",
        "about",
        "developer",
        "legal",
        "privacy",
        "safety",
        "api",
        "oauth",
        "challenge",
    )

    fun isReelsOnlyPath(rawPath: String?): Boolean {
        if (rawPath.isNullOrBlank()) return false

        val pathOnly = rawPath
            .substringBefore('?')
            .substringBefore('#')
            .trim()

        val segments = pathOnly
            .split('/')
            .filter { it.isNotBlank() }
            .map { it.lowercase(Locale.US) }

        if (segments.isEmpty()) return false

        // Top-level `/reel`, `/reel/<shortcode>`, `/reels`, `/reels/...`
        if (segments[0] == "reel" || segments[0] == "reels") {
            return true
        }

        // Profile-scoped Reels tab `/<username>/reels` or `/<username>/reel/<shortcode>`
        if (segments.size >= 2 && segments[0] !in NON_USER_TOP_SEGMENTS) {
            if (segments[1] == "reels") {
                return true
            }
            if (segments[1] == "reel" && segments.size >= 3) {
                return true
            }
        }

        return false
    }

    fun isReelsOnlyUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = parseSafeUri(url) ?: return false
        return isReelsOnlyPath(uri.path)
    }

    internal fun parseSafeUri(url: String): URI? {
        return try {
            val uri = URI(url.trim())
            if (uri.scheme == null && uri.path == null) null else uri
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
