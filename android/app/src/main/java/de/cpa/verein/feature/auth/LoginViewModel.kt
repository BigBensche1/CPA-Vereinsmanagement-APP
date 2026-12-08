package de.cpa.verein.feature.auth

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.R
import de.cpa.verein.core.auth.AuthGateway
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val submitting: Boolean = false,
    @StringRes val error: Int? = null,
)

/** On success the session switches to LoggedIn and the app leaves the login flow by itself. */
@HiltViewModel
class LoginViewModel
    @Inject
    constructor(
        private val auth: AuthGateway,
    ) : ViewModel() {
        private val _state = MutableStateFlow(LoginUiState())
        val state: StateFlow<LoginUiState> = _state.asStateFlow()

        fun onEmailChange(value: String) = _state.update { it.copy(email = value, error = null) }

        fun onPasswordChange(value: String) = _state.update { it.copy(password = value, error = null) }

        fun submit() {
            val s = _state.value
            if (s.submitting) return
            val error =
                when {
                    !isValidEmail(s.email) -> R.string.error_email_invalid
                    s.password.isEmpty() -> R.string.error_password_required
                    else -> null
                }
            if (error != null) return _state.update { it.copy(error = error) }

            _state.update { it.copy(submitting = true, error = null) }
            viewModelScope.launch {
                val result = auth.login(s.email, s.password)
                _state.update { it.copy(submitting = false, error = result.messageRes(), password = "") }
            }
        }
    }
