package de.cpa.verein.feature.profile

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.R
import de.cpa.verein.core.auth.AuthGateway
import de.cpa.verein.core.auth.AuthResult
import de.cpa.verein.feature.auth.PASSWORD_MIN_LENGTH
import de.cpa.verein.feature.auth.messageRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileUiState(
    val displayName: String = "",
    val currentPassword: String = "",
    val newPassword: String = "",
    val newPasswordRepeat: String = "",
    val busy: Boolean = false,
    @StringRes val error: Int? = null,
    @StringRes val info: Int? = null,
)

@HiltViewModel
class ProfileViewModel
    @Inject
    constructor(
        private val auth: AuthGateway,
    ) : ViewModel() {
        private val _state = MutableStateFlow(ProfileUiState())
        val state: StateFlow<ProfileUiState> = _state.asStateFlow()

        /** Called once with the current name when the screen opens. */
        fun init(displayName: String) {
            if (_state.value.displayName.isEmpty()) _state.update { it.copy(displayName = displayName) }
        }

        fun onDisplayNameChange(v: String) = _state.update { it.copy(displayName = v, error = null, info = null) }

        fun onCurrentPasswordChange(v: String) =
            _state.update { it.copy(currentPassword = v, error = null, info = null) }

        fun onNewPasswordChange(v: String) = _state.update { it.copy(newPassword = v, error = null, info = null) }

        fun onNewPasswordRepeatChange(v: String) =
            _state.update { it.copy(newPasswordRepeat = v, error = null, info = null) }

        fun saveName() {
            val name = _state.value.displayName.trim()
            if (name.isEmpty()) return _state.update { it.copy(error = R.string.error_name_required) }
            submit(R.string.profile_saved) { auth.updateDisplayName(name) }
        }

        fun changePassword() {
            val s = _state.value
            val error =
                when {
                    s.currentPassword.isEmpty() -> R.string.error_password_required
                    s.newPassword.length < PASSWORD_MIN_LENGTH -> R.string.error_password_short
                    s.newPassword != s.newPasswordRepeat -> R.string.error_password_mismatch
                    else -> null
                }
            if (error != null) return _state.update { it.copy(error = error) }
            submit(R.string.profile_password_changed, clearPasswords = true) {
                auth.changePassword(s.currentPassword, s.newPassword)
            }
        }

        private fun submit(
            @StringRes success: Int,
            clearPasswords: Boolean = false,
            call: suspend () -> AuthResult,
        ) {
            if (_state.value.busy) return
            _state.update { it.copy(busy = true, error = null, info = null) }
            viewModelScope.launch {
                val result = call()
                _state.update {
                    val ok = result == AuthResult.Success
                    it.copy(
                        busy = false,
                        error = result.messageRes(),
                        info = if (ok) success else null,
                        currentPassword = if (ok && clearPasswords) "" else it.currentPassword,
                        newPassword = if (ok && clearPasswords) "" else it.newPassword,
                        newPasswordRepeat = if (ok && clearPasswords) "" else it.newPasswordRepeat,
                    )
                }
            }
        }
    }
