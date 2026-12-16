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

data class RedeemUiState(
    /** Guest code (SPEC-guest-role): creates a new guest account, so a name is needed too. */
    val guest: Boolean = false,
    val name: String = "",
    val code: String = "",
    val email: String = "",
    val password: String = "",
    val passwordRepeat: String = "",
    val submitting: Boolean = false,
    @StringRes val error: Int? = null,
)

/** Invite codes, password-reset codes and guest codes use the same screen. */
@HiltViewModel
class RedeemViewModel
    @Inject
    constructor(
        private val auth: AuthGateway,
    ) : ViewModel() {
        private val _state = MutableStateFlow(RedeemUiState())
        val state: StateFlow<RedeemUiState> = _state.asStateFlow()

        fun onCodeChange(value: String) = _state.update { it.copy(code = value.uppercase(), error = null) }

        fun onGuestChange(value: Boolean) = _state.update { it.copy(guest = value, error = null) }

        fun onNameChange(value: String) = _state.update { it.copy(name = value, error = null) }

        fun onEmailChange(value: String) = _state.update { it.copy(email = value, error = null) }

        fun onPasswordChange(value: String) = _state.update { it.copy(password = value, error = null) }

        fun onPasswordRepeatChange(value: String) = _state.update { it.copy(passwordRepeat = value, error = null) }

        fun submit() {
            val s = _state.value
            if (s.submitting) return
            val error =
                when {
                    s.code.isBlank() -> R.string.error_code_required
                    s.guest && s.name.isBlank() -> R.string.error_name_required
                    !isValidEmail(s.email) -> R.string.error_email_invalid
                    s.password.length < PASSWORD_MIN_LENGTH -> R.string.error_password_short
                    s.password != s.passwordRepeat -> R.string.error_password_mismatch
                    else -> null
                }
            if (error != null) return _state.update { it.copy(error = error) }

            _state.update { it.copy(submitting = true, error = null) }
            viewModelScope.launch {
                val result =
                    if (s.guest) {
                        auth.registerGuest(s.code, s.name, s.email, s.password)
                    } else {
                        auth.redeem(s.code, s.email, s.password)
                    }
                _state.update { it.copy(submitting = false, error = result.messageRes()) }
            }
        }
    }
