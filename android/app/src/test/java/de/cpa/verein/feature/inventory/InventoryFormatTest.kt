package de.cpa.verein.feature.inventory

import de.cpa.verein.core.network.ItemCategoryDto
import de.cpa.verein.core.network.ItemDto
import de.cpa.verein.core.network.QuantitiesDto
import org.junit.Assert.assertEquals
import org.junit.Test

class InventoryFormatTest {
    private val weapons = ItemCategoryDto("c1", "Waffen", isWeapon = true)
    private val masks = ItemCategoryDto("c2", "Schutzausrüstung")

    private fun item(
        id: String,
        category: ItemCategoryDto,
        joule: Double? = null,
    ) = ItemDto(id, "N-$id", "Artikel $id", category, QuantitiesDto(1, total = 1), 1000, joule = joule)

    @Test
    fun euro() {
        assertEquals("250 €", formatEuro(25000))
        assertEquals("12,50 €", formatEuro(1250))
        assertEquals("0,05 €", formatEuro(5))
        assertEquals("0 €", formatEuro(0))
        assertEquals("1.250 €", formatEuro(125000))
    }

    @Test
    fun joule() {
        assertEquals("1,14 J", formatJoule(1.14))
        assertEquals("0,90 J", formatJoule(0.9))
        assertEquals("2,00 J", formatJoule(2.0))
    }

    @Test
    fun subtitleShowsJouleOnlyWhenSet() {
        assertEquals("N-1 · 1,14 J", itemSubtitle(item("1", weapons, 1.14)))
        assertEquals("N-2", itemSubtitle(item("2", masks)))
    }

    @Test
    fun groupsKeepServerOrder() {
        val items = listOf(item("1", weapons), item("2", weapons), item("3", masks))
        val groups = groupByCategory(items)
        assertEquals(listOf("Waffen", "Schutzausrüstung"), groups.map { it.first.name })
        assertEquals(listOf("1", "2"), groups.first().second.map { it.id })
        assertEquals(emptyList<Any>(), groupByCategory(emptyList()))
    }
}
