package com.example.filtering

import com.example.settings.FilterSettings

/**
 * Builds origin-scoped CSS & JavaScript payloads for Reels filtering inside InstagramWebViewHost.
 *
 * Covers:
 * - Pre-paint CSS hiding for Reels nav/tabs + non-selectable UI text (preserving editable inputs)
 * - Navigation links, icons, and labels (sidebar + bottom bar + Search/Explore/profile Reels tabs)
 * - Feed Reels cards, Explore/Search Reels tiles, and Reels-only suggested shelves
 * - DM Single-Reel mode: allows opening a friend-sent Reel from Direct Messages while locking
 *   vertical scrolling, swipe-to-next, wheel, keyboard navigation, and next-reel feeds
 * - Fast throttled single MutationObserver + SPA history monitoring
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
                        wasInDirect: false,
                        allowedDmReelId: "",
                        lastError: ""
                    };
                }

                // Prevent duplicate listener / observer setup if script is evaluated again.
                if (typeof window.__reellessRunPass === "function") {
                    window.__reellessRunPass(true);
                    return;
                }

                ${ReelsDetectionRules.JS_CLASSIFIER_HELPERS}

                function isEditableTarget(node) {
                    if (!node || !node.tagName) return false;
                    var tag = node.tagName.toLowerCase();
                    if (tag === "input" || tag === "textarea" || tag === "select") return true;
                    if (node.isContentEditable) return true;
                    return Boolean(node.closest && node.closest('[contenteditable="true"], [contenteditable=""]'));
                }

                function injectStealthStyles() {
                    try {
                        if (!document || !document.createElement) return;
                        if (document.getElementById && document.getElementById("reelless-stealth-style")) return;
                        var style = document.createElement("style");
                        style.id = "reelless-stealth-style";
                        style.textContent = [
                            'html, body, body *:not(input):not(textarea):not([contenteditable="true"]):not([contenteditable=""]) { -webkit-user-select: none !important; user-select: none !important; -webkit-touch-callout: none !important; }',
                            'input, textarea, [contenteditable="true"], [contenteditable=""] { -webkit-user-select: text !important; user-select: text !important; -webkit-touch-callout: default !important; }',
                            'html:not([data-reelless-auth="true"]) nav a[href="/reels/"],',
                            'html:not([data-reelless-auth="true"]) nav a[href^="/reels/"],',
                            'html:not([data-reelless-auth="true"]) [role="navigation"] a[href="/reels/"],',
                            'html:not([data-reelless-auth="true"]) [role="navigation"] a[href^="/reels/"],',
                            'html:not([data-reelless-auth="true"]) [role="tablist"] a[href*="/reels"],',
                            'html:not([data-reelless-auth="true"]) a[href^="/clips/"] { display: none !important; }',
                            'html[data-reelless-dm-reel="true"], html[data-reelless-dm-reel="true"] body { overflow: hidden !important; overscroll-behavior-y: none !important; touch-action: pan-x pinch-zoom !important; }',
                            'html[data-reelless-dm-reel="true"] main, html[data-reelless-dm-reel="true"] [role="main"] { overscroll-behavior-y: none !important; touch-action: pan-x pinch-zoom !important; }'
                        ].join(" ");
                        var root = document.head || document.documentElement;
                        if (root && root.appendChild) {
                            root.appendChild(style);
                        }
                    } catch (_e) {
                    }
                }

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

                function getReferrerPathname() {
                    try {
                        if (!document || !document.referrer) return "";
                        var u = new URL(document.referrer);
                        return u.pathname || "";
                    } catch (_e) {
                        return "";
                    }
                }

                function setDmReelFlag(active) {
                    if (document.documentElement && document.documentElement.setAttribute) {
                        if (active) {
                            document.documentElement.setAttribute("data-reelless-dm-reel", "true");
                        } else {
                            document.documentElement.removeAttribute("data-reelless-dm-reel");
                        }
                    }
                }

                function setAuthFlag(active) {
                    if (document.documentElement && document.documentElement.setAttribute) {
                        if (active) {
                            document.documentElement.setAttribute("data-reelless-auth", "true");
                        } else {
                            document.documentElement.removeAttribute("data-reelless-auth");
                        }
                    }
                }

                function lockSingleDmReelView(singleId) {
                    setDmReelFlag(true);
                    if (!document.querySelectorAll) return;

                    // Hide Next/Previous Reel pager controls so the user cannot step to another Reel.
                    var nextPrevControls = document.querySelectorAll(
                        'button[aria-label*="Next" i], button[aria-label*="Previous" i], [role="button"][aria-label*="Next" i], [role="button"][aria-label*="Previous" i]'
                    );
                    for (var i = 0; i < nextPrevControls.length; i++) {
                        var btn = nextPrevControls[i];
                        var label = (btn.getAttribute("aria-label") || "").toLowerCase();
                        if (label.indexOf("reel") >= 0 || label.indexOf("video") >= 0 || label === "next" || label === "previous") {
                            hideElement(btn, "card");
                        }
                    }

                    // Clamp vertical scroll containers holding the Reel video and hide sibling Reel slides.
                    var videos = document.querySelectorAll("video");
                    if (videos.length > 1) {
                        for (var v = 1; v < videos.length; v++) {
                            var slide = videos[v].closest("article, [data-reelless-card]") || videos[v].parentElement;
                            if (slide && isSafeContainer(slide)) {
                                hideElement(slide, "card");
                            }
                        }
                    }
                    var reelLinks = document.querySelectorAll('a[href*="/reel/"]');
                    for (var r = 0; r < reelLinks.length; r++) {
                        var rPath = resolveSameSitePathname(reelLinks[r].getAttribute("href"));
                        var rId = extractSingleReelId(rPath);
                        if (rId && rId !== singleId) {
                            var card = findSmallestSafeCardContainer(reelLinks[r]);
                            if (card) hideElement(card, "card");
                        }
                    }
                }

                function checkRouteAndRedirectIfNeeded() {
                    var cfg = window.__reellessConfig;
                    var path = (window.location && window.location.pathname) || "/";

                    if (isDirectPath(path)) {
                        window.__reellessState.wasInDirect = true;
                        window.__reellessState.allowedDmReelId = "";
                        setDmReelFlag(false);
                        return false;
                    }

                    if (!isReelsPath(path)) {
                        window.__reellessState.wasInDirect = false;
                        window.__reellessState.allowedDmReelId = "";
                        setDmReelFlag(false);
                        return false;
                    }

                    var singleId = extractSingleReelId(path);
                    var refPath = getReferrerPathname();
                    var fromDirect = Boolean(
                        window.__reellessState.wasInDirect ||
                        isDirectPath(refPath) ||
                        (singleId && singleId === window.__reellessState.allowedDmReelId)
                    );

                    if (singleId && fromDirect) {
                        window.__reellessState.wasInDirect = false;
                        window.__reellessState.allowedDmReelId = singleId;
                        lockSingleDmReelView(singleId);
                        return false;
                    }

                    setDmReelFlag(false);
                    if (!cfg || !cfg.blockRoutes) return false;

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
                        injectStealthStyles();
                        var cfg = window.__reellessConfig || { hideNav: true, hideCards: true, blockRoutes: true };
                        if (checkRouteAndRedirectIfNeeded()) return;
                        if (!document.body && !document.documentElement) return;

                        var pathname = (window.location && window.location.pathname) || "/";
                        if (isAuthPath(pathname)) {
                            setAuthFlag(true);
                            restoreElements("nav");
                            restoreElements("card");
                            window.__reellessState.initialized = true;
                            window.__reellessState.lastError = "";
                            return;
                        }
                        setAuthFlag(false);

                        // Inside DM single-reel view, preserve the active clip & lock extra reels/scroll.
                        if (window.__reellessState.allowedDmReelId && extractSingleReelId(pathname) === window.__reellessState.allowedDmReelId) {
                            lockSingleDmReelView(window.__reellessState.allowedDmReelId);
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

                        // 1. Link-destination inspection across nav, feed, Explore, Search, and profile tabs
                        var anchors = document.querySelectorAll("a[href]");
                        for (var i = 0; i < anchors.length; i++) {
                            var a = anchors[i];
                            var path = resolveSameSitePathname(a.getAttribute("href"));
                            if (!path || !isReelsPath(path)) continue;

                            // Preserve Reel links inside active Direct Messages chat bubbles so friends'
                            // shared clips remain clickable; single-reel scroll lock activates on open.
                            if (isDirectPath(pathname) && !isInsideNavigation(a)) {
                                continue;
                            }

                            if (isInsideNavigation(a)) {
                                if (cfg.hideNav) {
                                    var navTarget = a.closest('${ReelsDetectionRules.NAV_ITEM_CLOSEST_SELECTOR}') || a;
                                    if (isSafeContainer(navTarget) || navTarget === a) {
                                        if (hideElement(navTarget, "nav")) newlyHidden++;
                                    } else if (hideElement(a, "nav")) {
                                        newlyHidden++;
                                    }
                                }
                            } else if (allowHideCards) {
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

                        // 2. Secondary signal inside nav & Search/Profile tablists for icon/label-only Reels tabs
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

                        // 3. Explore / Search grid tiles marked solely with Reels SVG icon badges
                        if (allowHideCards && !isDirectPath(pathname)) {
                            var reelBadges = document.querySelectorAll('svg[aria-label="Reels"], svg[aria-label="Clip"]');
                            for (var k = 0; k < reelBadges.length; k++) {
                                var badge = reelBadges[k];
                                if (isInsideNavigation(badge)) continue;
                                var tileAnchor = badge.closest && badge.closest("a[href]");
                                if (tileAnchor) {
                                    var tilePath = resolveSameSitePathname(tileAnchor.getAttribute("href"));
                                    if (tilePath && (tilePath.indexOf("/p/") === 0 || tilePath.indexOf("/stories/") === 0)) {
                                        continue;
                                    }
                                    var tileTarget = findSmallestSafeCardContainer(tileAnchor);
                                    if (tileTarget && hideElement(tileTarget, "card")) newlyHidden++;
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
                    }, 90);
                }

                function attachObservers() {
                    try {
                        injectStealthStyles();

                        // Capture DM clicks on /reel/<id>/ before SPA pushState updates location.pathname.
                        if (!window.__reellessClickListenerAttached && document.addEventListener) {
                            window.__reellessClickListenerAttached = true;
                            document.addEventListener("click", function(evt) {
                                var target = evt && evt.target;
                                var anchor = target && target.closest ? target.closest("a[href]") : null;
                                if (!anchor) return;
                                var currentPath = (window.location && window.location.pathname) || "/";
                                if (!isDirectPath(currentPath)) return;
                                var clickedPath = resolveSameSitePathname(anchor.getAttribute("href"));
                                var reelId = extractSingleReelId(clickedPath);
                                if (reelId) {
                                    window.__reellessState.wasInDirect = true;
                                    window.__reellessState.allowedDmReelId = reelId;
                                }
                            }, true);
                        }

                        // Suppress long-press text selection and callouts outside editable inputs.
                        if (!window.__reellessSelectionGuardAttached && document.addEventListener) {
                            window.__reellessSelectionGuardAttached = true;
                            document.addEventListener("selectstart", function(evt) {
                                if (!isEditableTarget(evt && evt.target)) {
                                    evt.preventDefault();
                                }
                            }, true);
                            document.addEventListener("contextmenu", function(evt) {
                                if (!isEditableTarget(evt && evt.target)) {
                                    evt.preventDefault();
                                }
                            }, true);
                        }

                        // Lock vertical swipe/wheel/keyboard navigation inside DM Single-Reel mode.
                        if (!window.__reellessScrollGuardAttached && document.addEventListener) {
                            window.__reellessScrollGuardAttached = true;
                            var touchStartY = 0;
                            var isInDmReelLock = function() {
                                return Boolean(
                                    document.documentElement &&
                                    document.documentElement.getAttribute("data-reelless-dm-reel") === "true"
                                );
                            };
                            var isCommentSheetTarget = function(target) {
                                var dlg = target && target.closest ? target.closest('[role="dialog"]') : null;
                                return Boolean(dlg && (!dlg.querySelector || !dlg.querySelector("video")));
                            };
                            document.addEventListener("touchstart", function(evt) {
                                if (evt && evt.touches && evt.touches.length > 0) {
                                    touchStartY = evt.touches[0].clientY;
                                }
                            }, { capture: true, passive: true });
                            document.addEventListener("touchmove", function(evt) {
                                if (!isInDmReelLock() || isCommentSheetTarget(evt && evt.target)) return;
                                if (evt && evt.touches && evt.touches.length > 0) {
                                    var dy = Math.abs(evt.touches[0].clientY - touchStartY);
                                    if (dy > 6 && evt.cancelable) {
                                        evt.preventDefault();
                                    }
                                }
                            }, { capture: true, passive: false });
                            document.addEventListener("wheel", function(evt) {
                                if (!isInDmReelLock() || isCommentSheetTarget(evt && evt.target)) return;
                                if (evt && Math.abs(evt.deltaY || 0) > 0 && evt.cancelable) {
                                    evt.preventDefault();
                                }
                            }, { capture: true, passive: false });
                            document.addEventListener("keydown", function(evt) {
                                if (!isInDmReelLock() || isEditableTarget(evt && evt.target)) return;
                                var key = evt && evt.key;
                                if (key === "ArrowDown" || key === "ArrowUp" || key === "PageDown" || key === "PageUp") {
                                    evt.preventDefault();
                                }
                            }, true);
                        }

                        if (!window.__reellessObserverAttached && typeof MutationObserver !== "undefined" && document.documentElement) {
                            window.__reellessObserverAttached = true;
                            var observer = new MutationObserver(function(mutations) {
                                for (var i = 0; i < mutations.length; i++) {
                                    var added = mutations[i].addedNodes;
                                    if (!added || added.length === 0) continue;
                                    for (var j = 0; j < added.length; j++) {
                                        if (added[j].nodeType === 1) {
                                            schedulePass();
                                            return;
                                        }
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
                                var prevPath = (window.location && window.location.pathname) || "/";
                                if (isDirectPath(prevPath)) {
                                    window.__reellessState.wasInDirect = true;
                                }
                                var res = origPush.apply(this, arguments);
                                runFilterPass(false);
                                return res;
                            };
                            window.history.replaceState = function() {
                                var prevPath = (window.location && window.location.pathname) || "/";
                                if (isDirectPath(prevPath)) {
                                    window.__reellessState.wasInDirect = true;
                                }
                                var res = origReplace.apply(this, arguments);
                                runFilterPass(false);
                                return res;
                            };
                            window.addEventListener("popstate", function() { runFilterPass(false); });
                        }
                    } catch (_err) {
                    }
                }

                injectStealthStyles();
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
