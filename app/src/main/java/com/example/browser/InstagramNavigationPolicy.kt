package com.example.browser

import com.example.filtering.ReelsRouteMatcher
import java.net.URI
import java.util.Locale

sealed interface NavigationDecision {
    data class AllowInWebView(val host: String) : NavigationDecision
    data class AllowSingleDmReel(val host: String, val reelId: String) : NavigationDecision
    data class LoadSafeFallback(val url: String) : NavigationDecision
    data class RedirectReelToHome(val redirectUrl: String) : NavigationDecision
    data class OpenInExternalBrowser(val url: String) : NavigationDecision
    data class RejectUnsafeUrl(val reason: String) : NavigationDecision
}

/**
 * Enforces HTTPS-only navigation, an explicit Instagram & Meta auth host allow-list,
 * Reel-route redirection, and safe external-link routing.
 */
object InstagramNavigationPolicy {

    const val INSTAGRAM_HOME_URL = "https://www.instagram.com/"

    /** Primary Instagram web origins where Reels DOM filtering runs. */
    val ALLOWED_HOSTS: Set<String> = setOf(
        "instagram.com",
        "www.instagram.com",
        "m.instagram.com",
    )

    /**
     * Companion Instagram & Meta authentication hosts required for login, 2FA,
     * Accounts Center, and Facebook SSO redirects inside the WebView.
     */
    val ALLOWED_AUTH_HOSTS: Set<String> = setOf(
        "accounts.instagram.com",
        "auth.instagram.com",
        "api.instagram.com",
        "graph.instagram.com",
        "accountscenter.instagram.com",
        "i.instagram.com",
        "facebook.com",
        "www.facebook.com",
        "m.facebook.com",
        "web.facebook.com",
        "touch.facebook.com",
        "lm.facebook.com",
        "meta.com",
        "www.meta.com",
        "auth.meta.com",
        "accounts.meta.com",
        "accountscenter.meta.com",
    )

    val ALLOWED_ORIGIN_RULES: Set<String> = setOf(
        "https://instagram.com",
        "https://www.instagram.com",
        "https://m.instagram.com",
    )

    fun isAllowedInstagramOrigin(url: String?): Boolean {
        val uri = parseSafeUri(url) ?: return false
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
        val host = uri.host?.lowercase(Locale.US) ?: return false
        return scheme == "https" && host in ALLOWED_HOSTS
    }

    fun isAllowedAuthOrigin(url: String?): Boolean {
        val uri = parseSafeUri(url) ?: return false
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
        val host = uri.host?.lowercase(Locale.US) ?: return false
        return scheme == "https" && isAuthHost(host)
    }

    fun extractAllowedHost(url: String?): String? {
        val uri = parseSafeUri(url) ?: return null
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
        val host = uri.host?.lowercase(Locale.US) ?: return null
        return if (scheme == "https" && host in ALLOWED_HOSTS) host else null
    }

    fun extractAuthHost(url: String?): String? {
        val uri = parseSafeUri(url) ?: return null
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
        val host = uri.host?.lowercase(Locale.US) ?: return null
        return if (scheme == "https" && isAuthHost(host)) host else null
    }

    private fun isAuthHost(host: String): Boolean {
        if (host in ALLOWED_HOSTS) return false
        if (host in ALLOWED_AUTH_HOSTS) return true
        return host.endsWith(".instagram.com") ||
            host == "facebook.com" ||
            host.endsWith(".facebook.com") ||
            host == "meta.com" ||
            host.endsWith(".meta.com")
    }

    fun evaluateTopLevelNavigation(
        url: String?,
        blockDirectReelsRoutes: Boolean,
        hasUserGesture: Boolean,
        fromDirectContext: Boolean = false,
        allowedSingleReelId: String? = null,
    ): NavigationDecision {
        if (url.isNullOrBlank()) {
            return NavigationDecision.RejectUnsafeUrl("Empty URL")
        }

        val uri = parseSafeUri(url)
            ?: return NavigationDecision.RejectUnsafeUrl("Malformed URL")

        val scheme = uri.scheme?.lowercase(Locale.US)
            ?: return NavigationDecision.RejectUnsafeUrl("Missing URL scheme")

        val host = uri.host?.lowercase(Locale.US)

        if (scheme == "intent") {
            val fallback = extractSafeIntentFallbackUrl(
                rawIntentUrl = url,
                blockDirectReelsRoutes = blockDirectReelsRoutes,
            )
            return if (fallback != null) {
                NavigationDecision.LoadSafeFallback(fallback)
            } else {
                NavigationDecision.RejectUnsafeUrl("Blocked non-HTTPS scheme: intent")
            }
        }

        if (scheme != "https") {
            // Non-HTTPS top-level loads (http, file, content, javascript, intent) are never loaded in WebView.
            return if (scheme == "http" && host != null && host !in ALLOWED_HOSTS && !isAuthHost(host) && hasUserGesture) {
                NavigationDecision.OpenInExternalBrowser(uri.toString())
            } else {
                NavigationDecision.RejectUnsafeUrl("Blocked non-HTTPS scheme: $scheme")
            }
        }

        if (host != null && isAuthHost(host)) {
            return NavigationDecision.AllowInWebView(host)
        }

        if (host == null || host !in ALLOWED_HOSTS) {
            return if (hasUserGesture) {
                NavigationDecision.OpenInExternalBrowser(uri.toString())
            } else {
                NavigationDecision.RejectUnsafeUrl("Blocked unapproved host outside user navigation")
            }
        }

        if (blockDirectReelsRoutes && ReelsRouteMatcher.isReelsOnlyPath(uri.path)) {
            val singleReelId = ReelsRouteMatcher.extractSingleReelId(uri.path)
            if (singleReelId != null && (fromDirectContext || singleReelId == allowedSingleReelId)) {
                return NavigationDecision.AllowSingleDmReel(host = host, reelId = singleReelId)
            }
            return NavigationDecision.RedirectReelToHome("https://$host/")
        }

        return NavigationDecision.AllowInWebView(host)
    }

    private fun extractSafeIntentFallbackUrl(
        rawIntentUrl: String,
        blockDirectReelsRoutes: Boolean,
    ): String? {
        val marker = "S.browser_fallback_url="
        val start = rawIntentUrl.indexOf(marker)
        if (start < 0) return null
        val afterMarker = rawIntentUrl.substring(start + marker.length)
        val end = afterMarker.indexOf(';').let { if (it < 0) afterMarker.length else it }
        val encoded = afterMarker.substring(0, end).trim()
        if (encoded.isEmpty()) return null
        val decoded = runCatching {
            java.net.URLDecoder.decode(encoded, "UTF-8")
        }.getOrNull() ?: return null

        val fallbackUri = parseSafeUri(decoded) ?: return null
        val fallbackScheme = fallbackUri.scheme?.lowercase(Locale.US) ?: return null
        val fallbackHost = fallbackUri.host?.lowercase(Locale.US) ?: return null
        if (fallbackScheme != "https") return null
        if (fallbackHost !in ALLOWED_HOSTS && !isAuthHost(fallbackHost)) return null
        if (fallbackHost in ALLOWED_HOSTS && blockDirectReelsRoutes && ReelsRouteMatcher.isReelsOnlyPath(fallbackUri.path)) {
            return "https://$fallbackHost/"
        }
        return fallbackUri.toString()
    }

    private fun parseSafeUri(url: String?): URI? {
        if (url.isNullOrBlank()) return null
        return try {
            URI(url.trim())
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
