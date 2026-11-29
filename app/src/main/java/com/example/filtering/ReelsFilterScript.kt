package com.example.filtering

import com.example.settings.FilterSettings

/**
 * Builds origin-scoped JavaScript payloads for Reels filtering inside InstagramWebViewHost.
 *
 * Covers:
 * - Navigation links, icons, and labels (sidebar + bottom bar + profile Reels tabs)
 * - Feed Reels cards and Reels-only suggested shelves
 * - Explore grid Reels tiles (while keeping ordinary `/p/` Explore tiles)
 * - Profile Reels tabs and Reels grid entries (while keeping ordinary posts & profile UI)
 * - SPA history monitoring + throttled single MutationObserver
 * - Anti-loop direct Reel route redirection
 */
object ReelsFilterScript {

    const val FILTER_ENGINE_VERSION = ReelsDetectionRules.RULES_VERSION

    /**
     * Read-only expression evaluated by the Android host via `evaluateJavascript` to collect
     * aggregate session diagnostics without exposing any JavaScript-to-native bridge.
     */
    const val READ_STATE_JS: String = """
        (function() {
            try {
                var st = window.__reellessState || {};
                return JSON.stringify({
                    version: st.version || "",
                    initialized: Boolean(st.initialized),
                    hiddenCount: Number(st.hiddenCount || 0),
                    blockedRoutes: Number(st.blockedRoutes || 0),
                    lastError: st.lastError || ""
                });
            } catch (e) {
                return JSON.stringify({ version: "", initialized: false, hiddenCount: 0, blockedRoutes: 0, lastError: String(e) });
            }
        })();
    """

    fun buildDocumentStartScript(settings: FilterSettings): String {
        val hideNav = settings.effectiveHideNavigation
        val hideCards = settings.effectiveHideCards
        val blockRoutes = settings.effectiveBlockRoutes

        return """
            (function() {
                "use strict";

                // Origin gate: execute only on approved Instagram HTTPS origins.
                var protocol = window.location && window.location.protocol;
                var host = (window.location && window.location.hostname || "").toLowerCase();
                if (protocol !== "https:" || (host !== "instagram.com" && host !== "www.instagram.com" && host !== "m.instagram.com")) {
                    return;
                }

                window.__reellessConfig = {
                    hideNav: $hideNav,
                    hideCards: $hideCards,
                    blockRoutes: $blockRoutes
                };

                if (!window.__reellessState) {
                    window.__reellessState = {
                        version: "$FILTER_ENGINE_VERSION",
                        initialized: false,
                        hiddenCount: 0,
                        blockedRoutes: 0,
                        lastRedirectAt: 0,
                        lastError: ""
                    };
                }

                // Prevent duplicate listener / observer setup if script is evaluated again.
                if (typeof window.__reellessRunPass === "function") {
                    window.__reellessRunPass(true);
                    return;
                }

                ${ReelsDetectionRules.JS_CLASSIFIER_HELPERS}

                function isInsideNavigation(el) {
                    return Boolean(el.closest && el.closest('${ReelsDetectionRules.NAV_CONTAINER_SELECTOR}'));
                }

                function hideElement(el, kind) {
                    if (!el || !el.style) return false;
                    if (el.getAttribute("data-reelless-hidden") === kind) return false;
                    if (!el.hasAttribute("data-reelless-prev-display")) {
                        el.setAttribute("data-reelless-prev-display", el.style.display || "");
                    }
                    el.setAttribute("data-reelless-hidden", kind);
                    el.style.setProperty("display", "none", "important");
                    return true;
                }

                function restoreElements(kind) {
                    var hidden = document.querySelectorAll('[data-reelless-hidden="' + kind + '"]');
                    for (var i = 0; i < hidden.length; i++) {
                        var el = hidden[i];
                        var prev = el.getAttribute("data-reelless-prev-display") || "";
                        if (prev) {
                            el.style.display = prev;
                        } else {
                            el.style.removeProperty("display");
                        }
                        el.removeAttribute("data-reelless-hidden");
                        el.removeAttribute("data-reelless-prev-display");
                    }
                }

                function isSafeContainer(candidate) {
                    if (!candidate || !candidate.tagName) return false;
                    var tag = candidate.tagName.toLowerCase();
                    if (tag === "body" || tag === "html" || tag === "main" || tag === "nav" || tag === "header" || tag === "footer" || tag === "aside" || tag === "form") {
                        return false;
                    }
                    var elId = (candidate.getAttribute && candidate.getAttribute("id")) || "";
                    if (elId.indexOf("mount_") === 0 || elId === "react-root") {
                        return false;
                    }
                    var role = ((candidate.getAttribute && candidate.getAttribute("role")) || "").toLowerCase();
                    if (role === "feed" || role === "main" || role === "navigation" || role === "tablist" || role === "dialog" || role === "alertdialog" || role === "banner" || role === "contentinfo" || role === "region") {
                        return false;
                    }
                    // Never hide any wrapper containing structural landmarks or login/input/dialog controls.
                    if (candidate.querySelector) {
                        var hasProtectedDescendant = candidate.querySelector(
                            'form, input, textarea, [role="dialog"], [role="alertdialog"], nav, header, footer, main, [role="navigation"], [role="tablist"], [role="feed"], a[href*="/accounts/login"], a[href*="/accounts/emailsignup"]'
                        );
                        if (hasProtectedDescendant) {
                            return false;
                        }
                    }
                    // Fail open if container wraps ordinary posts or Stories alongside a Reel link.
                    var anchors = candidate.querySelectorAll("a[href]");
                    var nonReelPostLinks = 0;
                    for (var i = 0; i < anchors.length; i++) {
                        var p = resolveSameSitePathname(anchors[i].getAttribute("href"));
                        if (!p) continue;
                        if (p.indexOf("/p/") === 0 || p.indexOf("/stories/") === 0) {
                            nonReelPostLinks++;
                        }
                    }
                    return nonReelPostLinks === 0;
                }

                function findSmallestSafeCardContainer(anchor) {
                    if (!anchor) return null;
                    var explicitCard = anchor.closest('${ReelsDetectionRules.CARD_CLOSEST_SELECTOR}');
                    if (explicitCard && isSafeContainer(explicitCard)) {
                        return explicitCard;
                    }
                    var current = anchor.parentElement;
                    var depth = 0;
                    var best = anchor;
                    while (current && depth < 5) {
                        if (!isSafeContainer(current)) {
                            break;
                        }
                        var anchors = current.querySelectorAll("a[href]");
                        var distinctNonReelContent = 0;
                        for (var i = 0; i < anchors.length; i++) {
                            var path = resolveSameSitePathname(anchors[i].getAttribute("href"));
                            if (path && !isReelsPath(path)) {
                                var segs = path.split("/").filter(function(s) { return s.length > 0; });
                                if (segs.length === 0 || segs.length > 1 || NON_USER_SEGMENTS[segs[0].toLowerCase()]) {
                                    distinctNonReelContent++;
                                }
                            }
                        }
                        if (distinctNonReelContent > 0) {
                            break;
                        }
                        best = current;
                        if (current.hasAttribute("data-reelless-card") || current.tagName.toLowerCase() === "article") {
                            break;
                        }
                        current = current.parentElement;
                        depth++;
                    }
                    return isSafeContainer(best) ? best : anchor;
                }

                function maybeHidePureReelsShelf(anchor) {
                    var shelf = anchor.closest && anchor.closest('${ReelsDetectionRules.SHELF_CLOSEST_SELECTOR}');
                    if (!shelf || !isSafeContainer(shelf)) return false;
                    var anchors = shelf.querySelectorAll("a[href]");
                    if (anchors.length === 0) return false;
                    var reelCount = 0;
                    for (var i = 0; i < anchors.length; i++) {
                        var p = resolveSameSitePathname(anchors[i].getAttribute("href"));
                        if (!p) continue;
                        if (isReelsPath(p)) {
                            reelCount++;
                        } else {
                            // Shelf contains non-Reel destination; keep shelf visible and hide only the card.
                            return false;
                        }
                    }
                    return reelCount > 0 ? hideElement(shelf, "card") : false;
                }

                function checkRouteAndRedirectIfNeeded() {
                    var cfg = window.__reellessConfig;
                    if (!cfg || !cfg.blockRoutes) return false;
                    if (!isReelsPath(window.location.pathname)) return false;

                    var now = Date.now();
                    if (now - (window.__reellessState.lastRedirectAt || 0) < 800) {
                        return false;
                    }
                    window.__reellessState.lastRedirectAt = now;
                    window.__reellessState.blockedRoutes = (window.__reellessState.blockedRoutes || 0) + 1;
                    window.location.replace("https://" + host + "/");
                    return true;
                }

                function runFilterPass(forceReconcile) {
                    try {
                        var cfg = window.__reellessConfig || { hideNav: true, hideCards: true, blockRoutes: true };
                        if (checkRouteAndRedirectIfNeeded()) return;
                        if (!document.body && !document.documentElement) return;

                        // Never hide DOM elements on login, signup, 2FA, challenge, or OAuth flows.
                        if (isAuthPath(window.location && window.location.pathname)) {
                            restoreElements("nav");
                            restoreElements("card");
                            window.__reellessState.initialized = true;
                            window.__reellessState.lastError = "";
                            return;
                        }

                        var hasLoginUi = Boolean(
                            document.querySelector &&
                            document.querySelector('form input[name="username"], form input[name="password"], input[type="password"], a[href*="/accounts/login"]')
                        );
                        var allowHideCards = Boolean(cfg.hideCards) && !hasLoginUi;

                        if (forceReconcile || hasLoginUi) {
                            if (!cfg.hideNav) restoreElements("nav");
                            if (!allowHideCards) restoreElements("card");
                        }

                        var newlyHidden = 0;

                        // 1. Link-destination inspection across nav, feed, Explore, and profile tabs
                        var anchors = document.querySelectorAll("a[href]");
                        for (var i = 0; i < anchors.length; i++) {
                            var a = anchors[i];
                            var path = resolveSameSitePathname(a.getAttribute("href"));
                            if (!path || !isReelsPath(path)) continue;

                            if (isInsideNavigation(a)) {
                                if (cfg.hideNav) {
                                    var navTarget = a.closest('${ReelsDetectionRules.NAV_ITEM_CLOSEST_SELECTOR}') || a;
                                    if (isSafeContainer(navTarget) || navTarget === a) {
                                        if (hideElement(navTarget, "nav")) newlyHidden++;
                                    } else if (hideElement(a, "nav")) {
                                        newlyHidden++;
                                    }
                                }
                            } else {
                                if (allowHideCards) {
                                    if (maybeHidePureReelsShelf(a)) {
                                        newlyHidden++;
                                    } else {
                                        var cardTarget = findSmallestSafeCardContainer(a);
                                        if (cardTarget && hideElement(cardTarget, "card")) {
                                            newlyHidden++;
                                        }
                                    }
                                }
                            }
                        }

                        // 2. Secondary signal inside nav/tablists for icon/button-only Reels entries
                        if (cfg.hideNav) {
                            var navControls = document.querySelectorAll(
                                'nav [role="link"], nav [role="tab"], [role="navigation"] [role="link"], [role="tablist"] [role="tab"]'
                            );
                            for (var j = 0; j < navControls.length; j++) {
                                var ctrl = navControls[j];
                                if (hasExactReelsAriaSignal(ctrl)) {
                                    var target = ctrl.closest('${ReelsDetectionRules.NAV_ITEM_CLOSEST_SELECTOR}') || ctrl;
                                    if (isSafeContainer(target) || target === ctrl) {
                                        if (hideElement(target, "nav")) newlyHidden++;
                                    }
                                }
                            }
                        }

                        window.__reellessState.hiddenCount = (window.__reellessState.hiddenCount || 0) + newlyHidden;
                        window.__reellessState.initialized = true;
                        window.__reellessState.lastError = "";
                    } catch (err) {
                        window.__reellessState.initialized = false;
                        window.__reellessState.lastError = String(err && err.message ? err.message : err);
                    }
                }

                window.__reellessRunPass = runFilterPass;

                var scheduled = false;
                function schedulePass() {
                    if (scheduled) return;
                    scheduled = true;
                    setTimeout(function() {
                        scheduled = false;
                        runFilterPass(false);
                    }, 120);
                }

                function attachObservers() {
                    try {
                        if (!window.__reellessObserverAttached && typeof MutationObserver !== "undefined" && document.documentElement) {
                            window.__reellessObserverAttached = true;
                            var observer = new MutationObserver(function(mutations) {
                                for (var i = 0; i < mutations.length; i++) {
                                    if (mutations[i].addedNodes && mutations[i].addedNodes.length > 0) {
                                        schedulePass();
                                        return;
                                    }
                                }
                            });
                            observer.observe(document.documentElement, { childList: true, subtree: true });
                        }

                        if (!window.__reellessHistoryPatched && window.history) {
                            window.__reellessHistoryPatched = true;
                            var origPush = window.history.pushState;
                            var origReplace = window.history.replaceState;
                            window.history.pushState = function() {
                                var res = origPush.apply(this, arguments);
                                schedulePass();
                                return res;
                            };
                            window.history.replaceState = function() {
                                var res = origReplace.apply(this, arguments);
                                schedulePass();
                                return res;
                            };
                            window.addEventListener("popstate", schedulePass);
                        }
                    } catch (_err) {
                    }
                }

                if (document.readyState === "loading") {
                    document.addEventListener("DOMContentLoaded", function() {
                        attachObservers();
                        runFilterPass(true);
                    }, { once: true });
                } else {
                    attachObservers();
                    runFilterPass(true);
                }
            })();
        """.trimIndent()
    }

    /**
     * Updates active filter toggles on an already-loaded page without reloading or signing out.
     */
    fun buildUpdateConfigScript(settings: FilterSettings): String {
        val hideNav = settings.effectiveHideNavigation
        val hideCards = settings.effectiveHideCards
        val blockRoutes = settings.effectiveBlockRoutes

        return """
            (function() {
                var protocol = window.location && window.location.protocol;
                var host = (window.location && window.location.hostname || "").toLowerCase();
                if (protocol !== "https:" || (host !== "instagram.com" && host !== "www.instagram.com" && host !== "m.instagram.com")) {
                    return false;
                }
                window.__reellessConfig = {
                    hideNav: $hideNav,
                    hideCards: $hideCards,
                    blockRoutes: $blockRoutes
                };
                if (typeof window.__reellessRunPass === "function") {
                    window.__reellessRunPass(true);
                    return true;
                }
                return false;
            })();
        """.trimIndent()
    }
}
