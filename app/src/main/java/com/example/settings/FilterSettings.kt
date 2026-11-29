package com.example.settings

/**
 * Local user preferences for ReelLess.
 * Filtering is enabled by default.
 */
data class FilterSettings(
    val hasCompletedOnboarding: Boolean = false,
    val filteringEnabled: Boolean = true,
    val hideReelsNavigation: Boolean = true,
    val hideReelsCards: Boolean = true,
    val blockDirectReelsRoutes: Boolean = true,
    val showBlockedNotice: Boolean = true,
) {
    val effectiveHideNavigation: Boolean
        get() = filteringEnabled && hideReelsNavigation

    val effectiveHideCards: Boolean
        get() = filteringEnabled && hideReelsCards

    val effectiveBlockRoutes: Boolean
        get() = filteringEnabled && blockDirectReelsRoutes

    val hasAnyFilterEnabled: Boolean
        get() = filteringEnabled && (hideReelsNavigation || hideReelsCards || blockDirectReelsRoutes)
}
