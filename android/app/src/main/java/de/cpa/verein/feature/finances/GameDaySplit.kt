package de.cpa.verein.feature.finances

import de.cpa.verein.core.network.GameDaySplitRequest
import de.cpa.verein.core.network.GameDaySuggestionDto
import de.cpa.verein.core.network.PartSplitDto

/** 18000 → "180,00": an amount as the money fields show it. */
fun centsToInput(cents: Long): String = "${cents / 100},${(cents % 100).toString().padStart(2, '0')}"

/**
 * One part of a game day's income (game fees or lending fees) while the Kassenwart splits it.
 * Typing one account fills the other with the rest, so the two always add up to [totalCents].
 */
data class PartSplitInput(
    val totalCents: Long,
    val barkasse: String,
    val vereinskonto: String,
) {
    val isValid: Boolean
        get() {
            val bar = parseMoneyCents(barkasse)
            val bank = parseMoneyCents(vereinskonto)
            return bar != null && bank != null && bar + bank == totalCents
        }

    fun withBarkasse(text: String) = copy(barkasse = text, vereinskonto = rest(text) ?: vereinskonto)

    fun withVereinskonto(text: String) = copy(vereinskonto = text, barkasse = rest(text) ?: barkasse)

    private fun rest(text: String) =
        parseMoneyCents(text)?.takeIf { it <= totalCents }?.let {
            centsToInput(totalCents - it)
        }

    fun toDto() = PartSplitDto(parseMoneyCents(barkasse) ?: 0, parseMoneyCents(vereinskonto) ?: 0)

    companion object {
        /** Everything to the Barkasse, as before the split existed. */
        fun allCash(totalCents: Long) = PartSplitInput(totalCents, centsToInput(totalCents), centsToInput(0))
    }
}

/** The split dialog's state for one suggestion: both parts, each starting all-Barkasse. */
data class GameDaySplitInput(
    val gameFees: PartSplitInput,
    val lendingFees: PartSplitInput,
) {
    val isValid get() = gameFees.isValid && lendingFees.isValid

    fun toRequest() = GameDaySplitRequest(gameFees.toDto(), lendingFees.toDto())

    companion object {
        fun of(suggestion: GameDaySuggestionDto) =
            GameDaySplitInput(
                PartSplitInput.allCash(suggestion.gameFeesCents),
                PartSplitInput.allCash(suggestion.lendingFeesCents),
            )
    }
}
