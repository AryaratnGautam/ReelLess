package com.example.filtering

import com.example.settings.FilterSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HtmlFixtureFilterTest {

    private fun loadFixtureHtml(): String {
        val stream = javaClass.classLoader?.getResourceAsStream("fixtures/instagram_sample_fixture.html")
        assertNotNull("Expected local HTML fixture to exist in test resources", stream)
        return stream!!.bufferedReader().use { it.readText() }
    }

    @Test
    fun `fixture contains required non-reel and reel elements and classifies only reels destinations`() {
        val html = loadFixtureHtml()
        assertTrue(html.contains("/p/ImgPost123/"))
        assertTrue(html.contains("/p/VidPost456/"))
        assertTrue(html.contains("<video"))
        assertTrue(html.contains("/reel/Reel789/"))
        assertTrue(html.contains("/reels/"))
        assertTrue(html.contains("/stories/friend/999/"))
        assertTrue(html.contains("/alex_photo/"))

        val hrefRegex = Regex("""href="([^"]+)"""")
        val hrefs = hrefRegex.findAll(html).map { it.groupValues[1] }.toList()
        val classifiedAsReels = hrefs.filter { ReelsRouteMatcher.isReelsOnlyUrl(it) }

        assertEquals(
            listOf(
                "https://www.instagram.com/reels/",
                "https://www.instagram.com/reel/Reel789/",
            ),
            classifiedAsReels,
        )

        assertFalse(ReelsRouteMatcher.isReelsOnlyUrl("https://www.instagram.com/p/ImgPost123/"))
        assertFalse(ReelsRouteMatcher.isReelsOnlyUrl("https://www.instagram.com/p/VidPost456/"))
        assertFalse(ReelsRouteMatcher.isReelsOnlyUrl("https://www.instagram.com/stories/friend/999/"))
        assertFalse(ReelsRouteMatcher.isReelsOnlyUrl("https://www.instagram.com/alex_photo/"))
        assertFalse(ReelsRouteMatcher.isReelsOnlyUrl("https://www.instagram.com/reel_creator/"))
        assertFalse(ReelsRouteMatcher.isReelsOnlyUrl("https://www.instagram.com/direct/inbox/"))
    }

    @Test
    fun `filter engine handles nav feed explore profile dynamic insertion duplicate guards and restore`() {
        val nodeBinary = runCatching {
            val p = ProcessBuilder("node", "--version").start()
            if (p.waitFor() == 0) "node" else null
        }.getOrNull() ?: return

        val filterJs = ReelsFilterScript.buildDocumentStartScript(FilterSettings())
        val disableJs = ReelsFilterScript.buildUpdateConfigScript(
            FilterSettings(filteringEnabled = false)
        )
        val harness = """
            var observerInstances = 0;
            var observerCallback = null;
            global.MutationObserver = function(cb) {
                observerInstances++;
                observerCallback = cb;
                this.observe = function() {};
            };

            function makeEl(tag, attrs, parent) {
                var el = {
                    tagName: tag.toUpperCase(),
                    nodeType: 1,
                    _attrs: Object.assign({}, attrs || {}),
                    children: [],
                    parentElement: parent || null,
                    style: {
                        _props: {},
                        display: "",
                        setProperty: function(k, v) { this._props[k] = v; if (k === "display") this.display = v; },
                        removeProperty: function(k) { delete this._props[k]; if (k === "display") this.display = ""; }
                    },
                    getAttribute: function(k) { return this._attrs.hasOwnProperty(k) ? this._attrs[k] : null; },
                    setAttribute: function(k, v) { this._attrs[k] = String(v); },
                    hasAttribute: function(k) { return this._attrs.hasOwnProperty(k); },
                    removeAttribute: function(k) { delete this._attrs[k]; },
                    closest: function(selector) {
                        var sels = selector.split(",").map(function(s) { return s.trim(); });
                        var cur = this;
                        while (cur) {
                            for (var i = 0; i < sels.length; i++) {
                                if (matchesSimple(cur, sels[i])) return cur;
                            }
                            cur = cur.parentElement;
                        }
                        return null;
                    },
                    querySelector: function(selector) {
                        var all = this.querySelectorAll(selector);
                        return all.length > 0 ? all[0] : null;
                    },
                    querySelectorAll: function(selector) {
                        var out = [];
                        var sels = selector.split(",").map(function(s) { return s.trim(); });
                        function walk(node) {
                            for (var i = 0; i < node.children.length; i++) {
                                var c = node.children[i];
                                for (var j = 0; j < sels.length; j++) {
                                    if (matchesSimple(c, sels[j])) { out.push(c); break; }
                                }
                                walk(c);
                            }
                        }
                        walk(this);
                        return out;
                    }
                };
                if (parent) parent.children.push(el);
                return el;
            }

            function matchesSimple(el, sel) {
                if (sel === "a[href]") return el.tagName === "A" && el.hasAttribute("href");
                if (sel === "article") return el.tagName === "ARTICLE";
                if (sel === "section") return el.tagName === "SECTION";
                if (sel === "li") return el.tagName === "LI";
                if (sel === "nav") return el.tagName === "NAV";
                if (sel === "header") return el.tagName === "HEADER";
                if (sel === "aside") return el.tagName === "ASIDE";
                if (sel === "svg[aria-label]") return el.tagName === "SVG" && el.hasAttribute("aria-label");
                if (sel === '[role="navigation"]') return el.getAttribute("role") === "navigation";
                if (sel === '[role="tablist"]') return el.getAttribute("role") === "tablist";
                if (sel === '[role="listitem"]') return el.getAttribute("role") === "listitem";
                if (sel === '[role="tab"]') return el.getAttribute("role") === "tab";
                if (sel === '[role="link"]') return el.getAttribute("role") === "link";
                if (sel === '[role="presentation"]') return el.getAttribute("role") === "presentation";
                if (sel === '[data-reelless-card]') return el.hasAttribute("data-reelless-card");
                if (sel === '[data-reelless-shelf]') return el.hasAttribute("data-reelless-shelf");
                if (sel === 'nav [role="link"]') return el.getAttribute("role") === "link" && el.closest("nav");
                if (sel === 'nav [role="tab"]') return el.getAttribute("role") === "tab" && el.closest("nav");
                if (sel === '[role="navigation"] [role="link"]') return el.getAttribute("role") === "link" && el.closest('[role="navigation"]');
                if (sel === '[role="tablist"] [role="tab"]') return el.getAttribute("role") === "tab" && el.closest('[role="tablist"]');
                if (sel.indexOf('[data-reelless-hidden=') === 0) {
                    var val = sel.split('"')[1];
                    return el.getAttribute("data-reelless-hidden") === val;
                }
                return false;
            }

            var body = makeEl("body", {}, null);

            // Navigation (standard links + aria-label icon-only Reels button)
            var nav = makeEl("nav", { role: "navigation" }, body);
            var navHome = makeEl("li", { id: "nav-home" }, nav);
            makeEl("a", { href: "https://www.instagram.com/" }, navHome);
            var navExplore = makeEl("li", { id: "nav-explore" }, nav);
            makeEl("a", { href: "https://www.instagram.com/explore/" }, navExplore);
            var navReels = makeEl("li", { id: "nav-reels" }, nav);
            makeEl("a", { href: "https://www.instagram.com/reels/" }, navReels);
            var navReelsAriaItem = makeEl("li", { id: "nav-reels-aria" }, nav);
            var navReelsAriaBtn = makeEl("div", { role: "link" }, navReelsAriaItem);
            makeEl("svg", { "aria-label": "Reels" }, navReelsAriaBtn);
            var navDirect = makeEl("li", { id: "nav-direct" }, nav);
            makeEl("a", { href: "https://www.instagram.com/direct/inbox/" }, navDirect);

            var main = makeEl("main", { role: "main" }, body);

            // Stories tray
            var stories = makeEl("section", { id: "stories-tray" }, main);
            makeEl("a", { href: "https://www.instagram.com/stories/friend/999/" }, stories);

            // Feed posts + Reel card + Suggested Reels shelf
            var feed = makeEl("div", { role: "feed" }, main);
            var postImage = makeEl("article", { id: "post-image" }, feed);
            makeEl("a", { href: "https://www.instagram.com/alex_photo/" }, postImage);
            makeEl("a", { href: "https://www.instagram.com/p/ImgPost123/" }, postImage);

            var postVideo = makeEl("article", { id: "post-normal-video" }, feed);
            makeEl("a", { href: "https://www.instagram.com/alex_photo/" }, postVideo);
            makeEl("a", { href: "https://www.instagram.com/p/VidPost456/" }, postVideo);

            var postReel = makeEl("article", { id: "post-reel-card" }, feed);
            makeEl("a", { href: "https://www.instagram.com/reel_creator/" }, postReel);
            makeEl("a", { href: "https://www.instagram.com/reel/Reel789/" }, postReel);

            var suggestedReelsShelf = makeEl("section", { id: "suggested-reels-shelf" }, feed);
            makeEl("a", { href: "https://www.instagram.com/reel/SugReel1/" }, suggestedReelsShelf);
            makeEl("a", { href: "https://www.instagram.com/reel/SugReel2/" }, suggestedReelsShelf);

            // Explore grid tiles
            var exploreGrid = makeEl("div", { id: "explore-grid" }, main);
            var explorePostTile = makeEl("div", { "data-reelless-card": "1" }, exploreGrid);
            makeEl("a", { href: "https://www.instagram.com/p/ExpPost1/" }, explorePostTile);
            var exploreReelTile = makeEl("div", { "data-reelless-card": "1" }, exploreGrid);
            makeEl("a", { href: "https://www.instagram.com/reel/ExpReel1/" }, exploreReelTile);

            // Profile tabs
            var profileTabList = makeEl("div", { role: "tablist" }, main);
            var profilePostsTab = makeEl("a", { role: "tab", href: "https://www.instagram.com/alex_photo/" }, profileTabList);
            var profileReelsTab = makeEl("a", { role: "tab", href: "https://www.instagram.com/alex_photo/reels/" }, profileTabList);

            global.window = {
                location: {
                    protocol: "https:",
                    hostname: "www.instagram.com",
                    origin: "https://www.instagram.com",
                    pathname: "/",
                    replace: function() {}
                },
                addEventListener: function() {},
                history: { pushState: function() {}, replaceState: function() {} }
            };
            global.document = {
                readyState: "complete",
                documentElement: body,
                body: body,
                querySelectorAll: function(sel) { return body.querySelectorAll(sel); },
                addEventListener: function() {}
            };

            // Initial injection
            $filterJs
            // Duplicate injection attempt must NOT attach a second MutationObserver
            $filterJs

            // Dynamic content insertion
            var dynamicReel = makeEl("article", { id: "dynamic-reel" }, feed);
            makeEl("a", { href: "https://www.instagram.com/reel/DynReel99/" }, dynamicReel);
            if (observerCallback) {
                observerCallback([{ addedNodes: [dynamicReel] }]);
            }

            setTimeout(function() {
                var afterActive = {
                    initialized: window.__reellessState.initialized,
                    observerInstances: observerInstances,
                    navReelsHidden: navReels.style.display === "none",
                    navReelsAriaHidden: navReelsAriaItem.style.display === "none",
                    navHomeHidden: navHome.style.display === "none",
                    navExploreHidden: navExplore.style.display === "none",
                    navDirectHidden: navDirect.style.display === "none",
                    storiesHidden: stories.style.display === "none",
                    postImageHidden: postImage.style.display === "none",
                    postVideoHidden: postVideo.style.display === "none",
                    postReelHidden: postReel.style.display === "none",
                    suggestedShelfHidden: suggestedReelsShelf.style.display === "none",
                    explorePostHidden: explorePostTile.style.display === "none",
                    exploreReelHidden: exploreReelTile.style.display === "none",
                    profilePostsTabHidden: profilePostsTab.style.display === "none",
                    profileReelsTabHidden: profileReelsTab.style.display === "none",
                    dynamicReelHidden: dynamicReel.style.display === "none"
                };

                // Disabling master switch must restore previously hidden elements cleanly
                $disableJs
                var afterRestore = {
                    postReelRestored: postReel.style.display !== "none",
                    navReelsRestored: navReels.style.display !== "none"
                };

                console.log(JSON.stringify({ afterActive: afterActive, afterRestore: afterRestore }));
            }, 160);
        """.trimIndent()

        val tempFile = File.createTempFile("reelless_fixture_test", ".js")
        try {
            tempFile.writeText(harness)
            val process = ProcessBuilder(nodeBinary, tempFile.absolutePath)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().readText().trim()
            val exit = process.waitFor()
            assertEquals("Node fixture execution failed: $output", 0, exit)
            assertTrue(output.contains("\"initialized\":true"))
            assertTrue(output.contains("\"observerInstances\":1"))
            assertTrue(output.contains("\"navReelsHidden\":true"))
            assertTrue(output.contains("\"navReelsAriaHidden\":true"))
            assertTrue(output.contains("\"navHomeHidden\":false"))
            assertTrue(output.contains("\"navExploreHidden\":false"))
            assertTrue(output.contains("\"navDirectHidden\":false"))
            assertTrue(output.contains("\"storiesHidden\":false"))
            assertTrue(output.contains("\"postImageHidden\":false"))
            assertTrue(output.contains("\"postVideoHidden\":false"))
            assertTrue(output.contains("\"postReelHidden\":true"))
            assertTrue(output.contains("\"suggestedShelfHidden\":true"))
            assertTrue(output.contains("\"explorePostHidden\":false"))
            assertTrue(output.contains("\"exploreReelHidden\":true"))
            assertTrue(output.contains("\"profilePostsTabHidden\":false"))
            assertTrue(output.contains("\"profileReelsTabHidden\":true"))
            assertTrue(output.contains("\"dynamicReelHidden\":true"))
            assertTrue(output.contains("\"postReelRestored\":true"))
            assertTrue(output.contains("\"navReelsRestored\":true"))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun `filter engine preserves login pages and containers with form inputs`() {
        val nodeBinary = runCatching {
            val p = ProcessBuilder("node", "--version").start()
            if (p.waitFor() == 0) "node" else null
        }.getOrNull() ?: return

        val filterJs = ReelsFilterScript.buildDocumentStartScript(FilterSettings())
        val harness = """
            function makeNode(tag, attrs, parent) {
                var el = {
                    tagName: tag.toUpperCase(),
                    _attrs: Object.assign({}, attrs || {}),
                    children: [],
                    parentElement: parent || null,
                    style: {
                        display: "",
                        setProperty: function(k, v) { if (k === "display") this.display = v; },
                        removeProperty: function(k) { if (k === "display") this.display = ""; }
                    },
                    getAttribute: function(k) { return this._attrs.hasOwnProperty(k) ? this._attrs[k] : null; },
                    setAttribute: function(k, v) { this._attrs[k] = String(v); },
                    hasAttribute: function(k) { return this._attrs.hasOwnProperty(k); },
                    removeAttribute: function(k) { delete this._attrs[k]; },
                    closest: function() { return null; },
                    querySelector: function(sel) {
                        var list = this.querySelectorAll(sel);
                        return list.length ? list[0] : null;
                    },
                    querySelectorAll: function(sel) {
                        var out = [];
                        var sels = sel.split(",").map(function(s) { return s.trim().toLowerCase(); });
                        function walk(n) {
                            for (var i = 0; i < n.children.length; i++) {
                                var c = n.children[i];
                                for (var j = 0; j < sels.length; j++) {
                                    if (sels[j] === "form" && c.tagName === "FORM") { out.push(c); break; }
                                    if (sels[j] === "input" && c.tagName === "INPUT") { out.push(c); break; }
                                    if (sels[j] === "a[href]" && c.tagName === "A" && c.hasAttribute("href")) { out.push(c); break; }
                                }
                                walk(c);
                            }
                        }
                        walk(this);
                        return out;
                    }
                };
                if (parent) parent.children.push(el);
                return el;
            }

            var body = makeNode("body", {}, null);
            var loginWrapper = makeNode("div", { id: "mount_0_0_abc" }, body);
            var form = makeNode("form", {}, loginWrapper);
            makeNode("input", { name: "username" }, form);
            makeNode("a", { href: "https://www.instagram.com/reels/" }, loginWrapper);

            global.window = {
                location: {
                    protocol: "https:",
                    hostname: "www.instagram.com",
                    origin: "https://www.instagram.com",
                    pathname: "/accounts/login/",
                    replace: function() {}
                },
                addEventListener: function() {},
                history: { pushState: function() {}, replaceState: function() {} }
            };
            global.document = {
                readyState: "complete",
                documentElement: body,
                body: body,
                querySelectorAll: function(sel) { return body.querySelectorAll(sel); },
                addEventListener: function() {}
            };

            $filterJs
            console.log(JSON.stringify({
                initialized: window.__reellessState.initialized,
                wrapperHidden: loginWrapper.style.display === "none",
                formHidden: form.style.display === "none"
            }));
        """.trimIndent()

        val tempFile = File.createTempFile("reelless_auth_test", ".js")
        try {
            tempFile.writeText(harness)
            val process = ProcessBuilder(nodeBinary, tempFile.absolutePath)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().readText().trim()
            val exit = process.waitFor()
            assertEquals("Node auth fixture execution failed: $output", 0, exit)
            assertTrue(output.contains("\"initialized\":true"))
            assertTrue(output.contains("\"wrapperHidden\":false"))
            assertTrue(output.contains("\"formHidden\":false"))
        } finally {
            tempFile.delete()
        }

        val rootLandingHarness = """
            function makeNode(tag, attrs, parent) {
                var el = {
                    tagName: tag.toUpperCase(),
                    _attrs: Object.assign({}, attrs || {}),
                    children: [],
                    parentElement: parent || null,
                    style: {
                        display: "",
                        setProperty: function(k, v) { if (k === "display") this.display = v; },
                        removeProperty: function(k) { if (k === "display") this.display = ""; }
                    },
                    getAttribute: function(k) { return this._attrs.hasOwnProperty(k) ? this._attrs[k] : null; },
                    setAttribute: function(k, v) { this._attrs[k] = String(v); },
                    hasAttribute: function(k) { return this._attrs.hasOwnProperty(k); },
                    removeAttribute: function(k) { delete this._attrs[k]; },
                    closest: function() { return null; },
                    querySelector: function(sel) {
                        var list = this.querySelectorAll(sel);
                        return list.length ? list[0] : null;
                    },
                    querySelectorAll: function(sel) {
                        var out = [];
                        var sels = sel.split(",").map(function(s) { return s.trim().toLowerCase(); });
                        function walk(n) {
                            for (var i = 0; i < n.children.length; i++) {
                                var c = n.children[i];
                                for (var j = 0; j < sels.length; j++) {
                                    if (sels[j] === "a[href]" && c.tagName === "A" && c.hasAttribute("href")) { out.push(c); break; }
                                    if (sels[j] === 'a[href*="/accounts/login"]' && c.tagName === "A" && (c.getAttribute("href") || "").indexOf("/accounts/login") >= 0) { out.push(c); break; }
                                }
                                walk(c);
                            }
                        }
                        walk(this);
                        return out;
                    }
                };
                if (parent) parent.children.push(el);
                return el;
            }

            var body = makeNode("body", {}, null);
            var presentationWrapper = makeNode("div", { role: "presentation" }, body);
            makeNode("a", { href: "https://www.instagram.com/accounts/login/" }, presentationWrapper);
            makeNode("a", { href: "https://www.instagram.com/reels/" }, presentationWrapper);

            global.window = {
                location: {
                    protocol: "https:",
                    hostname: "www.instagram.com",
                    origin: "https://www.instagram.com",
                    pathname: "/",
                    replace: function() {}
                },
                addEventListener: function() {},
                history: { pushState: function() {}, replaceState: function() {} }
            };
            global.document = {
                readyState: "complete",
                documentElement: body,
                body: body,
                querySelector: function(sel) { return body.querySelector(sel); },
                querySelectorAll: function(sel) { return body.querySelectorAll(sel); },
                addEventListener: function() {}
            };

            $filterJs
            console.log(JSON.stringify({
                initialized: window.__reellessState.initialized,
                presentationHidden: presentationWrapper.style.display === "none"
            }));
        """.trimIndent()

        val rootTemp = File.createTempFile("reelless_root_login_test", ".js")
        try {
            rootTemp.writeText(rootLandingHarness)
            val process = ProcessBuilder(nodeBinary, rootTemp.absolutePath)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().readText().trim()
            val exit = process.waitFor()
            assertEquals("Node root landing execution failed: $output", 0, exit)
            assertTrue(output.contains("\"initialized\":true"))
            assertTrue(output.contains("\"presentationHidden\":false"))
        } finally {
            rootTemp.delete()
        }
    }

    @Test
    fun `filter engine locks dm single reel scrolling hides search reels tabs and blocks text selection`() {
        val nodeBinary = runCatching {
            val p = ProcessBuilder("node", "--version").start()
            if (p.waitFor() == 0) "node" else null
        }.getOrNull() ?: return

        val filterJs = ReelsFilterScript.buildDocumentStartScript(FilterSettings())
        val harness = """
            function makeNode(tag, attrs, parent, textContent) {
                var el = {
                    tagName: tag.toUpperCase(),
                    nodeType: 1,
                    _attrs: Object.assign({}, attrs || {}),
                    children: [],
                    parentElement: parent || null,
                    textContent: textContent || "",
                    isContentEditable: false,
                    style: {
                        display: "",
                        setProperty: function(k, v) { if (k === "display") this.display = v; },
                        removeProperty: function(k) { if (k === "display") this.display = ""; }
                    },
                    getAttribute: function(k) { return this._attrs.hasOwnProperty(k) ? this._attrs[k] : null; },
                    setAttribute: function(k, v) { this._attrs[k] = String(v); },
                    hasAttribute: function(k) { return this._attrs.hasOwnProperty(k); },
                    removeAttribute: function(k) { delete this._attrs[k]; },
                    appendChild: function(child) { child.parentElement = this; this.children.push(child); return child; },
                    closest: function(sel) {
                        var sels = sel.split(",").map(function(s) { return s.trim().toLowerCase(); });
                        var cur = this;
                        while (cur) {
                            for (var i = 0; i < sels.length; i++) {
                                if (matches(cur, sels[i])) return cur;
                            }
                            cur = cur.parentElement;
                        }
                        return null;
                    },
                    querySelector: function(sel) {
                        var list = this.querySelectorAll(sel);
                        return list.length ? list[0] : null;
                    },
                    querySelectorAll: function(sel) {
                        var out = [];
                        var sels = sel.split(",").map(function(s) { return s.trim().toLowerCase(); });
                        function walk(n) {
                            for (var i = 0; i < n.children.length; i++) {
                                var c = n.children[i];
                                for (var j = 0; j < sels.length; j++) {
                                    if (matches(c, sels[j])) { out.push(c); break; }
                                }
                                walk(c);
                            }
                        }
                        walk(this);
                        return out;
                    }
                };
                if (parent) parent.children.push(el);
                return el;
            }
            function matches(c, s) {
                if (s === "a[href]") return c.tagName === "A" && c.hasAttribute("href");
                if (s === "video") return c.tagName === "VIDEO";
                if (s === "article") return c.tagName === "ARTICLE";
                if (s === '[data-reelless-card]') return c.hasAttribute("data-reelless-card");
                if (s === '[role="tablist"] [role="tab"]') return c.getAttribute("role") === "tab" && c.closest('[role="tablist"]');
                if (s === '[role="tablist"]') return c.getAttribute("role") === "tablist";
                if (s === '[role="tab"]') return c.getAttribute("role") === "tab";
                if (s === 'button[aria-label*="next" i]') return c.tagName === "BUTTON" && ((c.getAttribute("aria-label") || "").toLowerCase().indexOf("next") >= 0);
                if (s === '[role="dialog"]') return c.getAttribute("role") === "dialog";
                if (s === '[contenteditable="true"]') return c.getAttribute("contenteditable") === "true";
                return false;
            }

            var htmlEl = makeNode("html", {}, null);
            var headEl = makeNode("head", {}, htmlEl);
            var body = makeNode("body", {}, htmlEl);
            var main = makeNode("main", {}, body);
            var captionP = makeNode("p", {}, main, "Friend caption");
            var dmInput = makeNode("input", { type: "text" }, main);
            var tabList = makeNode("div", { role: "tablist" }, main);
            var searchReelsTab = makeNode("div", { role: "tab" }, tabList, "Reels");

            var video1Wrap = makeNode("article", {}, main);
            makeNode("video", {}, video1Wrap);
            var video2Wrap = makeNode("article", {}, main);
            makeNode("video", {}, video2Wrap);
            var nextBtn = makeNode("button", { "aria-label": "Next Reel" }, main);

            var listeners = {};
            global.window = {
                location: {
                    protocol: "https:",
                    hostname: "www.instagram.com",
                    origin: "https://www.instagram.com",
                    pathname: "/reel/FriendClip1/",
                    replace: function() {}
                },
                addEventListener: function() {},
                history: { pushState: function() {}, replaceState: function() {} }
            };
            global.document = {
                readyState: "complete",
                referrer: "https://www.instagram.com/direct/t/123456/",
                documentElement: htmlEl,
                head: headEl,
                body: body,
                createElement: function(tag) { return makeNode(tag, {}, null); },
                getElementById: function(id) {
                    return headEl.children.find(function(c) { return c.id === id || c.getAttribute("id") === id; }) || null;
                },
                querySelector: function(sel) { return body.querySelector(sel); },
                querySelectorAll: function(sel) { return body.querySelectorAll(sel); },
                addEventListener: function(name, fn) { listeners[name] = fn; }
            };

            $filterJs

            var selectBlockedOnCaption = false;
            listeners["selectstart"]({ target: captionP, preventDefault: function() { selectBlockedOnCaption = true; } });
            var selectAllowedOnInput = true;
            listeners["selectstart"]({ target: dmInput, preventDefault: function() { selectAllowedOnInput = false; } });
            var wheelBlocked = false;
            listeners["wheel"]({ target: main, deltaY: 120, cancelable: true, preventDefault: function() { wheelBlocked = true; } });

            var dmResult = {
                dmReelAttr: htmlEl.getAttribute("data-reelless-dm-reel"),
                hasStealthStyle: Boolean(global.document.getElementById("reelless-stealth-style")),
                nextBtnHidden: nextBtn.style.display === "none",
                secondVideoHidden: video2Wrap.style.display === "none",
                firstVideoVisible: video1Wrap.style.display !== "none",
                selectBlockedOnCaption: selectBlockedOnCaption,
                selectAllowedOnInput: selectAllowedOnInput,
                wheelBlocked: wheelBlocked
            };

            // Now navigate to Search results and verify Reels tab is hidden
            global.window.location.pathname = "/explore/search/keyword/";
            global.document.referrer = "https://www.instagram.com/";
            window.__reellessRunPass(true);

            console.log(JSON.stringify({
                dm: dmResult,
                searchReelsTabHidden: searchReelsTab.style.display === "none"
            }));
        """.trimIndent()

        val tempFile = File.createTempFile("reelless_dm_lock_test", ".js")
        try {
            tempFile.writeText(harness)
            val process = ProcessBuilder(nodeBinary, tempFile.absolutePath)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().readText().trim()
            val exit = process.waitFor()
            assertEquals("Node DM lock execution failed: $output", 0, exit)
            assertTrue("Expected dmReelAttr=true in: $output", output.contains("\"dmReelAttr\":\"true\""))
            assertTrue("Expected hasStealthStyle=true in: $output", output.contains("\"hasStealthStyle\":true"))
            assertTrue("Expected nextBtnHidden=true in: $output", output.contains("\"nextBtnHidden\":true"))
            assertTrue("Expected secondVideoHidden=true in: $output", output.contains("\"secondVideoHidden\":true"))
            assertTrue("Expected firstVideoVisible=true in: $output", output.contains("\"firstVideoVisible\":true"))
            assertTrue("Expected selectBlockedOnCaption=true in: $output", output.contains("\"selectBlockedOnCaption\":true"))
            assertTrue("Expected selectAllowedOnInput=true in: $output", output.contains("\"selectAllowedOnInput\":true"))
            assertTrue("Expected wheelBlocked=true in: $output", output.contains("\"wheelBlocked\":true"))
            assertTrue("Expected searchReelsTabHidden=true in: $output", output.contains("\"searchReelsTabHidden\":true"))
        } finally {
            tempFile.delete()
        }
    }
}
