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
}
