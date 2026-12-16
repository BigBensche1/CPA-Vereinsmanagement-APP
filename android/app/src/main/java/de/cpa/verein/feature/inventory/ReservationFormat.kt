package de.cpa.verein.feature.inventory

import de.cpa.verein.R
import de.cpa.verein.core.network.ApiErrorDetail
import de.cpa.verein.core.network.PackingListDto
import de.cpa.verein.core.network.ReservableItemDto
import de.cpa.verein.core.network.ReserveLineDto
import de.cpa.verein.core.network.ReservedItemDto

/** Most units of [item] I can reserve for the game: what's free plus what I already hold. */
fun reservableMax(item: ReservableItemDto): Int = item.free + (item.myReservation?.quantity ?: 0)

/** Lending fee for [quantity] units at [priceCents] per unit and game day. */
fun lendingCents(
    quantity: Int,
    priceCents: Int,
): Int = quantity * priceCents

/** The items I reserved for the game, for the "Ausrüstung" tile on the game detail. */
fun myReservedItems(items: List<ReservableItemDto>): List<ReservableItemDto> = items.filter { it.myReservation != null }

/** Items grouped by category, keeping the server's order (category sort order, then name). */
fun groupReservable(items: List<ReservableItemDto>): List<Pair<String, List<ReservableItemDto>>> =
    items.groupBy { it.categoryName }.toList()

/** Units and lending fee of everything reserved, e.g. my gear for one game. */
data class ReservedTotals(
    val units: Int,
    val lendingCents: Int,
)

/** What I reserved for the game, summed up: units and lending fee. */
fun myReservationTotals(items: List<ReservableItemDto>): ReservedTotals =
    myReservedItems(items).fold(ReservedTotals(0, 0)) { sum, item ->
        val quantity = item.myReservation?.quantity ?: 0
        ReservedTotals(sum.units + quantity, sum.lendingCents + lendingCents(quantity, item.lendingPriceCents))
    }

/** One reserved item of one member for the game. */
data class PersonLine(
    val reservationId: String,
    val item: ReservedItemDto,
    val quantity: Int,
)

/** Everything one member reserved for the game, with units and lending fee summed up. */
data class PersonSummary(
    val memberId: String,
    val displayName: String,
    val lines: List<PersonLine>,
) {
    val units: Int get() = lines.sumOf { it.quantity }
    val lendingCents: Int get() = lines.sumOf { lendingCents(it.quantity, it.item.lendingPriceCents) }
}

/** The packing list turned around: one entry per member (by name), each with their items. */
fun summarizeByPerson(list: PackingListDto): List<PersonSummary> =
    list.items
        .flatMap { line -> line.members.map { m -> m to PersonLine(m.reservationId, line.item, m.quantity) } }
        .groupBy({ it.first.memberId }, { it })
        .map { (memberId, entries) ->
            PersonSummary(memberId, entries.first().first.displayName, entries.map { it.second })
        }.sortedBy { it.displayName.lowercase() }

/**
 * The item a batch save failed on: the server prefixes its message with the item name
 * ("M4 Mietwaffe: not enough available"). Null for other errors.
 */
fun failedItemName(error: ApiErrorDetail): String? =
    error.message.substringBefore(": ", missingDelimiterValue = "").ifBlank { null }

/**
 * The lines to send when saving the reserve dialog: only items whose quantity differs from what I
 * hold now (0 cancels), in the list's order.
 */
fun changedLines(
    items: List<ReservableItemDto>,
    quantities: Map<String, Int>,
): List<ReserveLineDto> =
    items.mapNotNull { item ->
        val wanted = quantities[item.id] ?: return@mapNotNull null
        if (wanted == (item.myReservation?.quantity ?: 0)) null else ReserveLineDto(item.id, wanted)
    }

/** Units and lending fee of the quantities picked in the reserve dialog. */
fun pickedTotals(
    items: List<ReservableItemDto>,
    quantities: Map<String, Int>,
): ReservedTotals =
    items.fold(ReservedTotals(0, 0)) { sum, item ->
        val quantity = quantities[item.id] ?: item.myReservation?.quantity ?: 0
        ReservedTotals(sum.units + quantity, sum.lendingCents + lendingCents(quantity, item.lendingPriceCents))
    }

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
        "TERMS_NOT_ACCEPTED" -> R.string.legal_error_not_accepted
        "VALIDATION" -> R.string.error_validation
        "OFFLINE" -> R.string.error_offline
        else -> R.string.error_unexpected
    }
