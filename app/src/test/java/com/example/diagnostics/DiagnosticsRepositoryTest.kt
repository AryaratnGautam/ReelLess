package com.example.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Test

class DiagnosticsRepositoryTest {

    @Test
    fun `tracks aggregate session counts and resets cleanly`() {
        val repo = DiagnosticsRepository()
        repo.recordWebViewCapabilities(
            documentStartSupported = true,
            safeBrowsingSupported = true,
            engineVersion = "1.0.0",
        )
        repo.recordOriginStatus(OriginStatus.AllowedInstagram("www.instagram.com"))
        repo.recordFilterInitStatus(FilterInitStatus.DocumentStartActive)
        repo.updateSessionHiddenCount(4)
        repo.updateSessionHiddenCount(2) // keeps session max
        repo.incrementRedirectedRoutes()

        val active = repo.state.value
        assertEquals(OriginStatus.AllowedInstagram("www.instagram.com"), active.originStatus)
        assertEquals(FilterInitStatus.DocumentStartActive, active.filterInitStatus)
        assertEquals(4, active.sessionHiddenElementsCount)
        assertEquals(1, active.sessionRedirectedRoutesCount)
        assertEquals(true, active.documentStartSupported)

        repo.resetSession()
        val reset = repo.state.value
        assertEquals(OriginStatus.NotActive, reset.originStatus)
        assertEquals(FilterInitStatus.NotStarted, reset.filterInitStatus)
        assertEquals(0, reset.sessionHiddenElementsCount)
        assertEquals(0, reset.sessionRedirectedRoutesCount)
    }
}
