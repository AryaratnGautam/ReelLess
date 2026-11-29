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
        "clips",
        "audio",
        "login",
        "checkpoint",
    )

    fun isReelsOnlyPath(rawPath: String?): Boolean {
        val segments = pathSegments(rawPath)
        if (segments.isEmpty()) return false

        // Top-level `/reel`, `/reel/<shortcode>`, `/reels`, `/reels/...`, `/clips/...`, `/audio/...`
        if (segments[0] == "reel" || segments[0] == "reels" || segments[0] == "clips" || segments[0] == "audio") {
            return true
        }

        // `/explore/reels` or `/explore/clips`
        if (segments[0] == "explore" && segments.size >= 2 && (segments[1] == "reels" || segments[1] == "clips")) {
            return true
        }

        // Profile-scoped Reels tab `/<username>/reels` or `/<username>/reel/<shortcode>`
        if (segments.size >= 2 && segments[0] !in NON_USER_TOP_SEGMENTS) {
            if (segments[1] == "reels" || segments[1] == "clips") {
                return true
            }
            if (segments[1] == "reel" && segments.size >= 3) {
                return true
            }
        }

        return false
    }

    /**
     * Returns the single Reel shortcode if the path points to an individual Reel item
     * (`/reel/<id>` or `/<user>/reel/<id>`), or null for feeds/tabs (`/reels`, `/reels/audio/...`).
     */
    fun extractSingleReelId(rawPath: String?): String? {
        val segments = pathSegments(rawPath)
        if (segments.size >= 2 && segments[0] == "reel") {
            return segments[1]
        }
        if (segments.size >= 3 && segments[0] !in NON_USER_TOP_SEGMENTS && segments[1] == "reel") {
            return segments[2]
        }
        return null
    }

    fun isDirectMessagePath(rawPath: String?): Boolean {
        val segments = pathSegments(rawPath)
        return segments.firstOrNull() == "direct"
    }

    fun isReelsOnlyUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = parseSafeUri(url) ?: return false
        return isReelsOnlyPath(uri.path)
    }

    private fun pathSegments(rawPath: String?): List<String> {
        if (rawPath.isNullOrBlank()) return emptyList()
        val pathOnly = rawPath
            .substringBefore('?')
            .substringBefore('#')
            .trim()
        return pathOnly
            .split('/')
            .filter { it.isNotBlank() }
            .map { it.lowercase(Locale.US) }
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
