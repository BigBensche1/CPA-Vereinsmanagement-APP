package de.cpa.verein.feature.auth

import androidx.annotation.StringRes
import de.cpa.verein.R
import de.cpa.verein.core.auth.AuthResult

private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

fun isValidEmail(email: String) = EMAIL.matches(email.trim())

const val PASSWORD_MIN_LENGTH = 10

/** German message for a failed auth call; null on success. */
@StringRes
fun AuthResult.messageRes(): Int? =
    when (this) {
        AuthResult.Success -> {
            null
        }

        AuthResult.Offline -> {
            R.string.error_offline
        }

        is AuthResult.Failure -> {
            when (code) {
                "INVALID_CREDENTIALS" -> R.string.error_invalid_credentials
                "TOO_MANY_ATTEMPTS" -> R.string.error_too_many_attempts
                "INVALID_CODE" -> R.string.error_invalid_code
                "VALIDATION" -> R.string.error_validation
                "WRONG_PASSWORD" -> R.string.error_wrong_password
                "EMAIL_TAKEN" -> R.string.error_email_taken
                else -> R.string.error_unexpected
            }
        }
    }
