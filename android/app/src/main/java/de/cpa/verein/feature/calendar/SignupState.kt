package de.cpa.verein.feature.calendar

import androidx.annotation.StringRes
import de.cpa.verein.R
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.feature.time.loadError

/** Most guests one member may bring (SPEC-calendar). */
const val MAX_GUESTS = 10

/** A sign-up change in progress, or the error of the last one. */
data class SignupUiState(
    val saving: Boolean = false,
    @param:StringRes val error: Int? = null,
)

/**
 * Most guests the member may bring without exceeding max. players. Their own current sign-up is
 * freed first, like the server does. Null maximum → up to [MAX_GUESTS].
 */
fun maxGuestsFor(
    game: GameDto,
    current: Int? = game.mySignup?.guests,
): Int {
    val max = game.maxPlayers ?: return MAX_GUESTS
    val mine = current?.let { it + 1 } ?: 0
    val free = max - (game.signedUpCount - mine)
    return (free - 1).coerceIn(-1, MAX_GUESTS)
}

@StringRes
fun signupError(code: String?): Int =
    when (code) {
        "GAME_FULL" -> R.string.calendar_error_full
        "SIGNUP_CLOSED" -> R.string.calendar_error_closed
        "GAME_CANCELLED" -> R.string.calendar_error_cancelled
        "NOT_SIGNED_UP" -> R.string.calendar_error_not_signed_up
        "TERMS_NOT_ACCEPTED" -> R.string.legal_error_not_accepted
        else -> loadError(code)
    }
