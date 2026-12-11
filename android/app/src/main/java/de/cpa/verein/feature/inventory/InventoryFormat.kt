package de.cpa.verein.feature.inventory

import de.cpa.verein.core.network.ItemCategoryDto
import de.cpa.verein.core.network.ItemDto
import java.util.Locale
import kotlin.math.roundToInt

/** 25000 → "250 €", 1250 → "12,50 €", 0 → "0 €"; thousands with a dot ("1.250 €"). */
fun formatEuro(cents: Int): String {
    val euros = "%,d".format(Locale.GERMANY, cents / 100)
    val rest = cents % 100
    return if (rest == 0) "$euros €" else "$euros,${rest.toString().padStart(2, '0')} €"
}

/** 1.14 → "1,14 J", 0.9 → "0,90 J". */
fun formatJoule(joule: Double): String {
    val hundredths = (joule * 100).roundToInt()
    return "${hundredths / 100},${(hundredths % 100).toString().padStart(2, '0')} J"
}

/** Item number, plus joule for weapons: "G-01 · 1,14 J". */
fun itemSubtitle(item: ItemDto): String = listOfNotNull(item.itemNo, item.joule?.let(::formatJoule)).joinToString(" · ")

/** Items in the server's order, split into one section per category. */
fun groupByCategory(items: List<ItemDto>): List<Pair<ItemCategoryDto, List<ItemDto>>> {
    val groups = LinkedHashMap<String, Pair<ItemCategoryDto, MutableList<ItemDto>>>()
    for (item in items) groups.getOrPut(item.category.id) { item.category to mutableListOf() }.second += item
    return groups.values.map { (category, list) -> category to list.toList() }
}
