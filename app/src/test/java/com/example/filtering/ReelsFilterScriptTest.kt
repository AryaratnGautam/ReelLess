package com.example.filtering

import com.example.settings.FilterSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReelsFilterScriptTest {

    @Test
    fun `all filter switch combinations produce expected script configuration`() {
        val booleans = listOf(false, true)
        for (master in booleans) {
            for (hideNav in booleans) {
                for (hideCards in booleans) {
                    for (blockRoutes in booleans) {
                        val settings = FilterSettings(
                            hasCompletedOnboarding = true,
                            filteringEnabled = master,
                            hideReelsNavigation = hideNav,
                            hideReelsCards = hideCards,
                            blockDirectReelsRoutes = blockRoutes,
                            showBlockedNotice = true,
                        )
                        val expectedNav = master && hideNav
                        val expectedCards = master && hideCards
                        val expectedRoutes = master && blockRoutes

                        val script = ReelsFilterScript.buildDocumentStartScript(settings)
                        assertTrue(script.contains("hideNav: $expectedNav"))
                        assertTrue(script.contains("hideCards: $expectedCards"))
                        assertTrue(script.contains("blockRoutes: $expectedRoutes"))

                        val updateScript = ReelsFilterScript.buildUpdateConfigScript(settings)
                        assertTrue(updateScript.contains("hideNav: $expectedNav"))
                        assertTrue(updateScript.contains("hideCards: $expectedCards"))
                        assertTrue(updateScript.contains("blockRoutes: $expectedRoutes"))
                    }
                }
            }
        }
    }

    @Test
    fun `script enforces https instagram origin gate and never uses native bridge`() {
        val script = ReelsFilterScript.buildDocumentStartScript(FilterSettings())
        assertTrue(script.contains("protocol !== \"https:\""))
        assertTrue(script.contains("host !== \"instagram.com\" && host !== \"www.instagram.com\" && host !== \"m.instagram.com\""))
        assertTrue(script.contains(ReelsFilterScript.FILTER_ENGINE_VERSION))
        assertFalse(script.contains("addJavascriptInterface"))
        assertFalse(script.contains("AndroidBridge"))
    }
}
