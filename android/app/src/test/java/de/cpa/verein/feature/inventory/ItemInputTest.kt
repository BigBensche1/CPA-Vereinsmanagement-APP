package de.cpa.verein.feature.inventory

import de.cpa.verein.R
import de.cpa.verein.core.network.ItemCategoryDto
import de.cpa.verein.core.network.ItemDto
import de.cpa.verein.core.network.QuantitiesDto
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ItemInputTest {
    private val valid =
        ItemInput("c1", "G-01", "M4 Mietwaffe", joule = "1,14", value = "250", lendingPrice = "", quantity = "3")

    @Test
    fun parsesEuroAndJoule() {
        assertEquals(25000, parseEuroCents("250"))
        assertEquals(1250, parseEuroCents("12,5"))
        assertEquals(1205, parseEuroCents("12.05"))
        assertEquals(9_999_999, parseEuroCents("99999,99"))
        assertNull(parseEuroCents("100000"))
        assertNull(parseEuroCents("abc"))
        assertNull(parseEuroCents(""))
        assertEquals(1.14, parseJoule("1,14")!!, 0.0)
        assertEquals(2.0, parseJoule("2")!!, 0.0)
        assertNull(parseJoule("100"))
        assertNull(parseJoule("1,145"))
    }

    @Test
    fun createLeavesOutEmptyValues() {
        val json = valid.copy(joule = "", notes = " ").toJson(isEdit = false)
        assertEquals(JsonPrimitive(25000), json["valueCents"])
        assertEquals(JsonPrimitive(0), json["lendingPriceCents"])
        assertEquals(JsonPrimitive(3), json["quantity"])
        assertFalse(json.containsKey("joule"))
        assertFalse(json.containsKey("notes"))
    }

    @Test
    fun editClearsJouleAndNotesAndSendsNoQuantity() {
        val json = valid.copy(joule = "", notes = "").toJson(isEdit = true)
        assertEquals(JsonNull, json["joule"])
        assertEquals(JsonPrimitive(""), json["notes"])
        assertFalse(json.containsKey("quantity"))
        assertEquals(JsonPrimitive(1.14), valid.toJson(isEdit = true)["joule"])
    }

    @Test
    fun validation() {
        assertNull(validateItem(valid, isWeapon = true, isEdit = false))
        assertEquals(R.string.item_form_error_category, validateItem(valid.copy(categoryId = null), true, false))
        assertEquals(R.string.item_form_error_item_no, validateItem(valid.copy(itemNo = " "), true, false))
        assertEquals(R.string.item_form_error_name, validateItem(valid.copy(name = ""), true, false))
        assertEquals(R.string.item_form_error_value, validateItem(valid.copy(value = ""), true, false))
        assertEquals(R.string.item_form_error_price, validateItem(valid.copy(lendingPrice = "x"), true, false))
        assertEquals(R.string.item_error_joule, validateItem(valid, isWeapon = false, isEdit = false))
        assertEquals(R.string.item_form_error_joule, validateItem(valid.copy(joule = "123"), true, false))
        assertEquals(R.string.item_form_error_quantity, validateItem(valid.copy(quantity = "0"), true, false))
        assertNull(validateItem(valid.copy(quantity = ""), isWeapon = true, isEdit = true))
    }

    @Test
    fun prefillsFromItem() {
        val item =
            ItemDto(
                "i1",
                "G-01",
                "M4",
                ItemCategoryDto("c1", "Waffen", true),
                QuantitiesDto(2, total = 2),
                valueCents = 1250,
                lendingPriceCents = 0,
                joule = 0.9,
                notes = null,
            )
        assertEquals(
            ItemInput(
                "c1",
                "G-01",
                "M4",
                joule = "0,90",
                value = "12,50",
                lendingPrice = "",
                notes = "",
                quantity = "2",
            ),
            item.toInput(),
        )
    }

    @Test
    fun errorMessages() {
        assertEquals(R.string.item_error_item_no_exists, inventoryErrorMessage("ITEM_NO_EXISTS"))
        assertEquals(R.string.item_error_in_use, inventoryErrorMessage("ITEM_IN_USE"))
        assertEquals(R.string.error_unexpected, inventoryErrorMessage("SOMETHING"))
    }
}
