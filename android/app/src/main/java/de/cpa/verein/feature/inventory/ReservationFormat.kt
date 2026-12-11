package de.cpa.verein.feature.inventory

import de.cpa.verein.R
import de.cpa.verein.core.network.GameAvailabilityDto

/** Most units I can reserve for the game: what's free plus what I already hold for it. */
fun reservableMax(game: GameAvailabilityDto): Int = game.free + (game.myReservation?.quantity ?: 0)

/** Lending fee for [quantity] units at [priceCents] per unit and game day. */
fun lendingCents(
    quantity: Int,
    priceCents: Int,
): Int = quantity * priceCents

/** My reservations of this item, for the reservation tile on the item detail. */
fun myReservedGames(games: List<GameAvailabilityDto>): List<GameAvailabilityDto> =
    games.filter { it.myReservation != null }

/** Error texts for reserving (SPEC-reservations error codes). */
fun reservationErrorMessage(code: String?): Int =
    when (code) {
        "NOT_ENOUGH_AVAILABLE" -> R.string.reservation_error_not_enough
        "RESERVATION_CLOSED" -> R.string.reservation_error_closed
        "ITEM_NOT_RESERVABLE" -> R.string.reservation_error_not_reservable
        "NOT_SIGNED_UP" -> R.string.reservation_error_not_signed_up
        "GAME_FULL" -> R.string.reservation_error_game_full
        "SIGNUP_CLOSED", "GAME_CANCELLED" -> R.string.reservation_error_closed
        "NOT_FOUND" -> R.string.reservation_error_not_found
        "VALIDATION" -> R.string.error_validation
        "OFFLINE" -> R.string.error_offline
        else -> R.string.error_unexpected
    }
