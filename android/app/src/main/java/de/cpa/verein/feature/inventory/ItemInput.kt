package de.cpa.verein.feature.inventory

import androidx.annotation.StringRes
import de.cpa.verein.R
import de.cpa.verein.core.network.ItemDto
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Limits shared with the API (SPEC-inventory). */
const val ITEM_NO_MAX = 20
const val ITEM_NAME_MAX = 80
const val ITEM_NOTES_MAX = 1000
const val QUANTITY_MAX = 9999

private val EURO = Regex("""^(\d{1,5})(?:[.,](\d{1,2}))?$""")
private val JOULE = Regex("""^(\d{1,2})(?:[.,](\d{1,2}))?$""")

/** What the Vorstand types into the item form; numbers stay text until saved. */
data class ItemInput(
    val categoryId: String? = null,
    val itemNo: String = "",
    val name: String = "",
    val joule: String = "",
    val value: String = "",
    val lendingPrice: String = "",
    val notes: String = "",
    /** Only for a new item; later changes go through "Bestand ändern". */
    val quantity: String = "1",
) {
    /**
     * The request body. A new item leaves out empty optional values; a change sends joule as null
     * and notes as "" so clearing them in the form clears them on the server too.
     */
    fun toJson(isEdit: Boolean): JsonObject =
        buildJsonObject {
            put("categoryId", categoryId)
            put("itemNo", itemNo.trim())
            put("name", name.trim())
            put("valueCents", parseEuroCents(value))
            put("lendingPriceCents", parseEuroCents(lendingPrice) ?: 0)
            val j = parseJoule(joule)
            when {
                j != null -> put("joule", j)
                isEdit -> put("joule", JsonNull)
            }
            val n = notes.trim()
            if (isEdit || n.isNotEmpty()) put("notes", n)
            if (!isEdit) put("quantity", quantity.trim().toIntOrNull())
        }
}

/** "250" → 25000, "12,5" → 1250, up to 99 999,99 €; null for "" or text that is no amount. */
fun parseEuroCents(text: String): Int? {
    val match = EURO.matchEntire(text.trim()) ?: return null
    return match.groupValues[1].toInt() * 100 + match.groupValues[2].padEnd(2, '0').toInt()
}

/** "1,14" → 1.14, "2" → 2.0 (0 to 99,99); null for "" or text that is no joule value. */
fun parseJoule(text: String): Double? {
    val match = JOULE.matchEntire(text.trim()) ?: return null
    return (match.groupValues[1].toInt() * 100 + match.groupValues[2].padEnd(2, '0').toInt()) / 100.0
}

/** 1250 → "12,50", 25000 → "250", 0 → "0" (for prefilling the form). */
fun euroText(cents: Int): String =
    if (cents % 100 == 0) "${cents / 100}" else "${cents / 100},${(cents % 100).toString().padStart(2, '0')}"

/** 1.14 → "1,14" (for prefilling the form). */
fun jouleText(joule: Double?): String = joule?.let { formatJoule(it).removeSuffix(" J") }.orEmpty()

/** The same rules as the API, checked before saving; returns the message to show, or null. */
@StringRes
fun validateItem(
    input: ItemInput,
    isWeapon: Boolean,
    isEdit: Boolean,
): Int? {
    val quantity = input.quantity.trim().toIntOrNull()
    return when {
        input.categoryId == null -> R.string.item_form_error_category
        input.itemNo.isBlank() || input.itemNo.trim().length > ITEM_NO_MAX -> R.string.item_form_error_item_no
        input.name.isBlank() || input.name.trim().length > ITEM_NAME_MAX -> R.string.item_form_error_name
        parseEuroCents(input.value) == null -> R.string.item_form_error_value
        input.lendingPrice.isNotBlank() && parseEuroCents(input.lendingPrice) == null -> R.string.item_form_error_price
        input.joule.isNotBlank() && !isWeapon -> R.string.item_error_joule
        input.joule.isNotBlank() && parseJoule(input.joule) == null -> R.string.item_form_error_joule
        !isEdit && (quantity == null || quantity !in 1..QUANTITY_MAX) -> R.string.item_form_error_quantity
        input.notes.trim().length > ITEM_NOTES_MAX -> R.string.error_validation
        else -> null
    }
}

/** The form prefilled with an existing item. */
fun ItemDto.toInput(): ItemInput =
    ItemInput(
        categoryId = category.id,
        itemNo = itemNo,
        name = name,
        joule = jouleText(joule),
        value = euroText(valueCents),
        lendingPrice = if (lendingPriceCents == 0) "" else euroText(lendingPriceCents),
        notes = notes.orEmpty(),
        quantity = quantities.total.toString(),
    )

/** German message for an API error code of an inventory call. */
@StringRes
fun inventoryErrorMessage(code: String?): Int =
    when (code) {
        "ITEM_NO_EXISTS" -> R.string.item_error_item_no_exists
        "JOULE_NOT_ALLOWED" -> R.string.item_error_joule
        "CATEGORY_INACTIVE" -> R.string.item_error_category_inactive
        "NOT_ENOUGH_STOCK" -> R.string.item_error_not_enough
        "ITEM_IN_USE" -> R.string.item_error_in_use
        "ITEM_RESERVED" -> R.string.item_error_reserved
        "CATEGORY_EXISTS" -> R.string.category_error_exists
        "CATEGORY_IN_USE" -> R.string.category_error_in_use
        "NOT_FOUND" -> R.string.item_error_not_found
        "VALIDATION" -> R.string.error_validation
        "OFFLINE" -> R.string.error_offline
        else -> R.string.error_unexpected
    }
