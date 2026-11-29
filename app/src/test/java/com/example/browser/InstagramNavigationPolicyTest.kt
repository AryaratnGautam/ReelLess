package com.example.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstagramNavigationPolicyTest {

    @Test
    fun `allows approved https instagram origins`() {
        assertTrue(InstagramNavigationPolicy.isAllowedInstagramOrigin("https://www.instagram.com/"))
        assertTrue(InstagramNavigationPolicy.isAllowedInstagramOrigin("https://instagram.com/p/123/"))
        assertTrue(InstagramNavigationPolicy.isAllowedInstagramOrigin("https://m.instagram.com/"))
        assertFalse(InstagramNavigationPolicy.isAllowedInstagramOrigin("http://www.instagram.com/"))
        assertFalse(InstagramNavigationPolicy.isAllowedInstagramOrigin("https://evil-instagram.com/"))
        assertFalse(InstagramNavigationPolicy.isAllowedInstagramOrigin("https://example.com/"))
        assertFalse(InstagramNavigationPolicy.isAllowedInstagramOrigin("file:///android_asset/index.html"))
    }

    @Test
    fun `redirects direct reel routes when enabled`() {
        val decision = InstagramNavigationPolicy.evaluateTopLevelNavigation(
            url = "https://www.instagram.com/reel/AbC123/",
            blockDirectReelsRoutes = true,
            hasUserGesture = true,
        )
        assertEquals(
            NavigationDecision.RedirectReelToHome("https://www.instagram.com/"),
            decision,
        )
    }

    @Test
    fun `allows reel routes when blocking is disabled`() {
        val decision = InstagramNavigationPolicy.evaluateTopLevelNavigation(
            url = "https://www.instagram.com/reels/",
            blockDirectReelsRoutes = false,
            hasUserGesture = true,
        )
        assertEquals(NavigationDecision.AllowInWebView("www.instagram.com"), decision)
    }

    @Test
    fun `opens external links in system browser only on user gesture`() {
        val userTapped = InstagramNavigationPolicy.evaluateTopLevelNavigation(
            url = "https://example.com/article",
            blockDirectReelsRoutes = true,
            hasUserGesture = true,
        )
        assertEquals(
            NavigationDecision.OpenInExternalBrowser("https://example.com/article"),
            userTapped,
        )

        val scriptTriggered = InstagramNavigationPolicy.evaluateTopLevelNavigation(
            url = "https://example.com/article",
            blockDirectReelsRoutes = true,
            hasUserGesture = false,
        )
        assertTrue(scriptTriggered is NavigationDecision.RejectUnsafeUrl)
    }

    @Test
    fun `rejects non-https and dangerous schemes`() {
        assertTrue(
            InstagramNavigationPolicy.evaluateTopLevelNavigation(
                url = "http://www.instagram.com/",
                blockDirectReelsRoutes = true,
                hasUserGesture = true,
            ) is NavigationDecision.RejectUnsafeUrl
        )
        assertTrue(
            InstagramNavigationPolicy.evaluateTopLevelNavigation(
                url = "javascript:alert(1)",
                blockDirectReelsRoutes = true,
                hasUserGesture = true,
            ) is NavigationDecision.RejectUnsafeUrl
        )
        assertTrue(
            InstagramNavigationPolicy.evaluateTopLevelNavigation(
                url = "file:///data/local/tmp/test.html",
                blockDirectReelsRoutes = true,
                hasUserGesture = true,
            ) is NavigationDecision.RejectUnsafeUrl
        )
    }

    @Test
    fun `allows https instagram and meta auth hosts during login redirects`() {
        assertEquals(
            NavigationDecision.AllowInWebView("accountscenter.instagram.com"),
            InstagramNavigationPolicy.evaluateTopLevelNavigation(
                url = "https://accountscenter.instagram.com/profiles/",
                blockDirectReelsRoutes = true,
                hasUserGesture = false,
            ),
        )
        assertEquals(
            NavigationDecision.AllowInWebView("m.facebook.com"),
            InstagramNavigationPolicy.evaluateTopLevelNavigation(
                url = "https://m.facebook.com/login.php",
                blockDirectReelsRoutes = true,
                hasUserGesture = false,
            ),
        )
        assertEquals(
            NavigationDecision.AllowInWebView("accounts.meta.com"),
            InstagramNavigationPolicy.evaluateTopLevelNavigation(
                url = "https://accounts.meta.com/",
                blockDirectReelsRoutes = true,
                hasUserGesture = false,
            ),
        )
        assertEquals(
            NavigationDecision.AllowInWebView("l.instagram.com"),
            InstagramNavigationPolicy.evaluateTopLevelNavigation(
                url = "https://l.instagram.com/login/",
                blockDirectReelsRoutes = true,
                hasUserGesture = false,
            ),
        )
        assertEquals(
            NavigationDecision.AllowInWebView("mbasic.facebook.com"),
            InstagramNavigationPolicy.evaluateTopLevelNavigation(
                url = "https://mbasic.facebook.com/login/",
                blockDirectReelsRoutes = true,
                hasUserGesture = false,
            ),
        )
        assertTrue(
            InstagramNavigationPolicy.evaluateTopLevelNavigation(
                url = "https://evil-instagram.com/login",
                blockDirectReelsRoutes = true,
                hasUserGesture = false,
            ) is NavigationDecision.RejectUnsafeUrl
        )
        assertTrue(
            InstagramNavigationPolicy.evaluateTopLevelNavigation(
                url = "http://m.facebook.com/login.php",
                blockDirectReelsRoutes = true,
                hasUserGesture = false,
            ) is NavigationDecision.RejectUnsafeUrl
        )
    }

    @Test
    fun `loads validated https instagram login fallback from intent urls and rejects unsafe ones`() {
        val safeIntent =
            "intent://instagram.com/#Intent;scheme=https;package=com.instagram.android;" +
                "S.browser_fallback_url=https%3A%2F%2Fwww.instagram.com%2Faccounts%2Flogin%2F;end"
        assertEquals(
            NavigationDecision.LoadSafeFallback("https://www.instagram.com/accounts/login/"),
            InstagramNavigationPolicy.evaluateTopLevelNavigation(
                url = safeIntent,
                blockDirectReelsRoutes = true,
                hasUserGesture = true,
            ),
        )

        val noFallbackIntent = "intent://instagram.com/#Intent;package=com.instagram.android;end"
        assertTrue(
            InstagramNavigationPolicy.evaluateTopLevelNavigation(
                url = noFallbackIntent,
                blockDirectReelsRoutes = true,
                hasUserGesture = true,
            ) is NavigationDecision.RejectUnsafeUrl
        )

        val externalFallbackIntent =
            "intent://evil.com/#Intent;S.browser_fallback_url=https%3A%2F%2Fevil.com%2Fphish;end"
        assertTrue(
            InstagramNavigationPolicy.evaluateTopLevelNavigation(
                url = externalFallbackIntent,
                blockDirectReelsRoutes = true,
                hasUserGesture = true,
            ) is NavigationDecision.RejectUnsafeUrl
        )
    }

    @Test
    fun `allows single reel opened from direct messages and blocks scrolling to another reel`() {
        val dmSingleReel = InstagramNavigationPolicy.evaluateTopLevelNavigation(
            url = "https://www.instagram.com/reel/FriendReel1/",
            blockDirectReelsRoutes = true,
            hasUserGesture = true,
            fromDirectContext = true,
            allowedSingleReelId = null,
        )
        assertEquals(
            NavigationDecision.AllowSingleDmReel("www.instagram.com", "friendreel1"),
            dmSingleReel,
        )

        val nextReelAttempt = InstagramNavigationPolicy.evaluateTopLevelNavigation(
            url = "https://www.instagram.com/reel/NextRandomReel2/",
            blockDirectReelsRoutes = true,
            hasUserGesture = false,
            fromDirectContext = false,
            allowedSingleReelId = "friendreel1",
        )
        assertEquals(
            NavigationDecision.RedirectReelToHome("https://www.instagram.com/"),
            nextReelAttempt,
        )

        val reelsTabFromDm = InstagramNavigationPolicy.evaluateTopLevelNavigation(
            url = "https://www.instagram.com/reels/",
            blockDirectReelsRoutes = true,
            hasUserGesture = true,
            fromDirectContext = true,
            allowedSingleReelId = null,
        )
        assertEquals(
            NavigationDecision.RedirectReelToHome("https://www.instagram.com/"),
            reelsTabFromDm,
        )
    }
}
