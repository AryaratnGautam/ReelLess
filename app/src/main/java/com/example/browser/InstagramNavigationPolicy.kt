package com.example.browser

import com.example.filtering.ReelsRouteMatcher
import java.net.URI
import java.util.Locale

sealed interface NavigationDecision {
    data class AllowInWebView(val host: String) : NavigationDecision
    data class RedirectReelToHome(val redirectUrl: String) : NavigationDecision
    data class OpenInExternalBrowser(val url: String) : NavigationDecision
    data class RejectUnsafeUrl(val reason: String) : NavigationDecision
}

/**
 * Enforces HTTPS-only navigation, an explicit Instagram host allow-list,
 * Reel-route redirection, and safe external-link routing.
 */
object InstagramNavigationPolicy {

    const val INSTAGRAM_HOME_URL = "https://www.instagram.com/"

    val ALLOWED_HOSTS: Set<String> = setOf(
        "instagram.com",
        "www.instagram.com",
        "m.instagram.com",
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

    fun extractAllowedHost(url: String?): String? {
        val uri = parseSafeUri(url) ?: return null
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
        val host = uri.host?.lowercase(Locale.US) ?: return null
        return if (scheme == "https" && host in ALLOWED_HOSTS) host else null
    }

    fun evaluateTopLevelNavigation(
        url: String?,
        blockDirectReelsRoutes: Boolean,
        hasUserGesture: Boolean,
    ): NavigationDecision {
        if (url.isNullOrBlank()) {
            return NavigationDecision.RejectUnsafeUrl("Empty URL")
        }

        val uri = parseSafeUri(url)
            ?: return NavigationDecision.RejectUnsafeUrl("Malformed URL")

        val scheme = uri.scheme?.lowercase(Locale.US)
            ?: return NavigationDecision.RejectUnsafeUrl("Missing URL scheme")

        val host = uri.host?.lowercase(Locale.US)

        if (scheme != "https") {
            // Non-HTTPS top-level loads (http, file, content, javascript, intent) are never loaded in WebView.
            return if (scheme == "http" && host != null && host !in ALLOWED_HOSTS && hasUserGesture) {
                NavigationDecision.OpenInExternalBrowser(uri.toString())
            } else {
                NavigationDecision.RejectUnsafeUrl("Blocked non-HTTPS scheme: $scheme")
            }
        }

        if (host == null || host !in ALLOWED_HOSTS) {
            return if (hasUserGesture) {
                NavigationDecision.OpenInExternalBrowser(uri.toString())
            } else {
                NavigationDecision.RejectUnsafeUrl("Blocked unapproved host outside user navigation")
            }
        }

        if (blockDirectReelsRoutes && ReelsRouteMatcher.isReelsOnlyPath(uri.path)) {
            return NavigationDecision.RedirectReelToHome("https://$host/")
        }

        return NavigationDecision.AllowInWebView(host)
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
