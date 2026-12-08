package de.cpa.verein.core.auth

import de.cpa.verein.core.network.MeResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface SessionState {
    /** App just started; stored tokens not checked yet. */
    data object Unknown : SessionState

    data object LoggedOut : SessionState

    data class LoggedIn(
        val me: MeResponse,
    ) : SessionState {
        fun can(permission: String) = permission in me.permissions
    }
}

/** Single source of truth for "who is logged in", observed by the UI. */
class SessionManager {
    private val _state = MutableStateFlow<SessionState>(SessionState.Unknown)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    fun loggedIn(me: MeResponse) {
        _state.value = SessionState.LoggedIn(me)
    }

    fun loggedOut() {
        _state.value = SessionState.LoggedOut
    }
}
