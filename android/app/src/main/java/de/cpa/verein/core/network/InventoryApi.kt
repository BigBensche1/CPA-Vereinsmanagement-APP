package de.cpa.verein.core.network

import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/** Stock list (SPEC-inventory): items with quantities per status, grouped by category. */
interface InventoryApi {
    /** Items ordered by category, then name; [categoryId] and [query] (name or item no.) filter. */
    @GET("inventory/items")
    suspend fun items(
        @Query("category") categoryId: String? = null,
        @Query("q") query: String? = null,
    ): List<ItemDto>

    @GET("inventory/items/{id}")
    suspend fun item(
        @Path("id") id: String,
    ): ItemDto

    /** Active categories in the Vorstand's order. */
    @GET("inventory/categories")
    suspend fun categories(): List<CategoryDto>
}

@Serializable
data class CategoryDto(
    val id: String,
    val name: String,
    val isWeapon: Boolean = false,
    val sortOrder: Int = 0,
    val active: Boolean = true,
    val inUse: Boolean = false,
)

@Serializable
data class ItemCategoryDto(
    val id: String,
    val name: String,
    val isWeapon: Boolean = false,
)

/** Units per status; they always add up to [total]. */
@Serializable
data class QuantitiesDto(
    val inStock: Int,
    val internal: Int = 0,
    val reserved: Int = 0,
    val deducted: Int = 0,
    val total: Int,
)

/** One stock item. Money in cents; [lendingPriceCents] is per unit and game day (0 = free). */
@Serializable
data class ItemDto(
    val id: String,
    val itemNo: String,
    val name: String,
    val category: ItemCategoryDto,
    val quantities: QuantitiesDto,
    val valueCents: Int,
    val lendingPriceCents: Int = 0,
    val joule: Double? = null,
    val notes: String? = null,
    val archived: Boolean = false,
)
