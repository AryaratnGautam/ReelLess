package com.example.filtering

/**
 * Isolated detection signals, selectors, and heuristic rules for Instagram's web interface.
 *
 * Update this file independently if Instagram alters its DOM structure, tab attributes,
 * or navigation markup.
 *
 * Conservative filtering principles:
 * 1. Never hide bare `<video>` elements; normal posts and Stories contain video.
 * 2. Prioritize destination hrefs (`/reel/...`, `/reels/...`, `/<user>/reels/`) first.
 * 3. Use secondary accessible-label signals (`aria-label="Reels"`, `svg[aria-label="Reels"]`)
 *    strictly inside navigation/tab containers, never on arbitrary feed posts.
 * 4. Fail open: if a container holds ordinary `/p/` posts or `/stories/`, leave it visible.
 */
object ReelsDetectionRules {

    const val RULES_VERSION = "1.1.0"

    /** Navigation container selectors across Instagram's mobile and desktop responsive web views. */
    const val NAV_CONTAINER_SELECTOR =
        """nav, header, [role="navigation"], [role="tablist"], aside"""

    /** Closest navigation item wrapper that can be hidden without collapsing the whole bar. */
    const val NAV_ITEM_CLOSEST_SELECTOR =
        """li, [role="listitem"], [role="tab"]"""

    /** Explicit card containers in feed, Explore grid, and profile grids. */
    const val CARD_CLOSEST_SELECTOR =
        """article, [data-reelless-card]"""

    /** Shelf/recommendation sections (e.g., Suggested Reels carousel) in feed. */
    const val SHELF_CLOSEST_SELECTOR =
        """section, [data-reelless-shelf]"""

    /** JS snippet defining reusable multi-signal classifiers for navigation, feed, Explore, Search, and profile. */
    internal val JS_CLASSIFIER_HELPERS: String = """
        var NON_USER_SEGMENTS = {
            p: true, stories: true, direct: true, explore: true,
            accounts: true, about: true, developer: true, legal: true,
            privacy: true, safety: true, api: true, oauth: true, challenge: true,
            clips: true, audio: true, login: true, checkpoint: true
        };

        function getPathSegments(rawPath) {
            if (!rawPath || typeof rawPath !== "string") return [];
            var clean = rawPath.split("?")[0].split("#")[0];
            return clean.split("/").filter(function(s) { return s.length > 0; })
                .map(function(s) { return s.toLowerCase(); });
        }

        function isAuthPath(rawPath) {
            if (!rawPath || typeof rawPath !== "string") return false;
            var clean = rawPath.split("?")[0].split("#")[0].toLowerCase();
            return clean.indexOf("/accounts") === 0 ||
                clean.indexOf("/login") === 0 ||
                clean.indexOf("/challenge") === 0 ||
                clean.indexOf("/checkpoint") === 0 ||
                clean.indexOf("/two_factor") === 0 ||
                clean.indexOf("/consent") === 0 ||
                clean.indexOf("/oauth") === 0;
        }

        function isDirectPath(rawPath) {
            var parts = getPathSegments(rawPath);
            return parts.length > 0 && parts[0] === "direct";
        }

        function extractSingleReelId(rawPath) {
            var parts = getPathSegments(rawPath);
            if (parts.length >= 2 && parts[0] === "reel") {
                return parts[1];
            }
            if (parts.length >= 3 && !NON_USER_SEGMENTS[parts[0]] && parts[1] === "reel") {
                return parts[2];
            }
            return null;
        }

        function isReelsPath(rawPath) {
            var parts = getPathSegments(rawPath);
            if (parts.length === 0) return false;
            if (parts[0] === "reel" || parts[0] === "reels" || parts[0] === "clips" || parts[0] === "audio") return true;
            if (parts[0] === "explore" && parts.length >= 2 && (parts[1] === "reels" || parts[1] === "clips")) return true;
            if (parts.length >= 2 && !NON_USER_SEGMENTS[parts[0]]) {
                if (parts[1] === "reels" || parts[1] === "clips") return true;
                if (parts[1] === "reel" && parts.length >= 3) return true;
            }
            return false;
        }

        function resolveSameSitePathname(href) {
            if (!href || typeof href !== "string") return null;
            try {
                var parsed = new URL(href, window.location.origin);
                var h = (parsed.hostname || "").toLowerCase();
                if (parsed.protocol === "https:" && (h === "instagram.com" || h === "www.instagram.com" || h === "m.instagram.com")) {
                    return parsed.pathname || "/";
                }
                return null;
            } catch (_e) {
                return null;
            }
        }

        function hasExactReelsAriaSignal(el) {
            if (!el || !el.getAttribute) return false;
            var aria = (el.getAttribute("aria-label") || "").trim().toLowerCase();
            if (aria === "reels" || aria === "reel" || aria === "clips") return true;
            if (el.querySelector) {
                var svg = el.querySelector('svg[aria-label]');
                if (svg) {
                    var svgLabel = (svg.getAttribute("aria-label") || "").trim().toLowerCase();
                    if (svgLabel === "reels" || svgLabel === "reel" || svgLabel === "clips") return true;
                }
            }
            var role = (el.getAttribute("role") || "").trim().toLowerCase();
            if (role === "tab") {
                var txt = (el.textContent || "").trim().toLowerCase();
                if (txt === "reels" || txt === "reel" || txt === "clips" || txt === "audio") return true;
            }
            return false;
        }
    """.trimIndent()
}
