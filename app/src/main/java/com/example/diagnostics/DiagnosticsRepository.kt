package com.example.diagnostics

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface OriginStatus {
    data object NotActive : OriginStatus
    data class AllowedInstagram(val host: String) : OriginStatus
    data object BlockedOrExternal : OriginStatus
}

sealed interface FilterInitStatus {
    data object NotStarted : FilterInitStatus
    data object DocumentStartActive : FilterInitStatus
    data object FallbackEvaluateActive : FilterInitStatus
    data class Failed(val reason: String) : FilterInitStatus
}

data class DiagnosticsState(
    val originStatus: OriginStatus = OriginStatus.NotActive,
    val filterInitStatus: FilterInitStatus = FilterInitStatus.NotStarted,
    val sessionHiddenElementsCount: Int = 0,
    val sessionRedirectedRoutesCount: Int = 0,
    val documentStartSupported: Boolean? = null,
    val safeBrowsingSupported: Boolean? = null,
    val filterEngineVersion: String = "",
)

/**
 * In-memory, session-only diagnostics store.
 * Never persists or records page text, usernames, messages, or full URLs.
 */
class DiagnosticsRepository {
    private val _state = MutableStateFlow(DiagnosticsState())
    val state: StateFlow<DiagnosticsState> = _state.asStateFlow()

    fun recordWebViewCapabilities(
        documentStartSupported: Boolean,
        safeBrowsingSupported: Boolean,
        engineVersion: String,
    ) {
        _state.update {
            it.copy(
                documentStartSupported = documentStartSupported,
                safeBrowsingSupported = safeBrowsingSupported,
                filterEngineVersion = engineVersion,
            )
        }
    }

    fun recordOriginStatus(status: OriginStatus) {
        _state.update { it.copy(originStatus = status) }
    }

    fun recordFilterInitStatus(status: FilterInitStatus) {
        _state.update { it.copy(filterInitStatus = status) }
    }

    fun updateSessionHiddenCount(pageHiddenCount: Int) {
        if (pageHiddenCount >= 0) {
            _state.update { current ->
                current.copy(
                    sessionHiddenElementsCount = maxOf(current.sessionHiddenElementsCount, pageHiddenCount)
                )
            }
        }
    }

    fun incrementRedirectedRoutes() {
        _state.update { current ->
            current.copy(sessionRedirectedRoutesCount = current.sessionRedirectedRoutesCount + 1)
        }
    }

    fun resetSession() {
        _state.update { current ->
            current.copy(
                originStatus = OriginStatus.NotActive,
                filterInitStatus = FilterInitStatus.NotStarted,
                sessionHiddenElementsCount = 0,
                sessionRedirectedRoutesCount = 0,
            )
        }
    }
}
