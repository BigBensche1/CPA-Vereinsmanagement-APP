package de.cpa.verein.core.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/** Stock list (SPEC-inventory): items with quantities per status, grouped by category. */
interface InventoryApi {
    /** Items ordered by category, then name; [categoryId] and [query] (name or item no.) filter. */
    @GET("inventory/items")
    suspend fun items(
        @Query("category") categoryId: String? = null,
        @Query("q") query: String? = null,
        @Query("archived") archived: Boolean? = null,
    ): List<ItemDto>

    @GET("inventory/items/{id}")
    suspend fun item(
        @Path("id") id: String,
    ): ItemDto

    /** Vorstand: [body] from [de.cpa.verein.feature.inventory.ItemInput.toJson]. */
    @POST("inventory/items")
    suspend fun createItem(
        @Body body: JsonObject,
    ): ItemDto

    /** Vorstand: changed fields; joule null clears it, notes "" clears them, archived true/false. */
    @PATCH("inventory/items/{id}")
    suspend fun updateItem(
        @Path("id") id: String,
        @Body body: JsonObject,
    ): ItemDto

    /** Vorstand: moves units between "in_stock" and "internal". */
    @POST("inventory/items/{id}/move")
    suspend fun move(
        @Path("id") id: String,
        @Body body: MoveRequest,
    ): ItemDto

    /** Vorstand: adds bought units to In Stock (positive) or writes units off (negative). */
    @POST("inventory/items/{id}/adjust")
    suspend fun adjust(
        @Path("id") id: String,
        @Body body: AdjustRequest,
    ): ItemDto

    /** Vorstand: only items never reserved or handed out (else ITEM_IN_USE, archive instead). */
    @DELETE("inventory/items/{id}")
    suspend fun deleteItem(
        @Path("id") id: String,
    )

    /** Active categories in the Vorstand's order; with [all] (Vorstand) also inactive ones and inUse. */
    @GET("inventory/categories")
    suspend fun categories(
        @Query("all") all: Boolean? = null,
    ): List<CategoryDto>

    @POST("inventory/categories")
    suspend fun createCategory(
        @Body body: CategoryRequest,
    ): CategoryDto

    @PATCH("inventory/categories/{id}")
    suspend fun updateCategory(
        @Path("id") id: String,
        @Body body: CategoryPatch,
    ): CategoryDto

    /** Only categories without items (else CATEGORY_IN_USE, deactivate instead). */
    @DELETE("inventory/categories/{id}")
    suspend fun deleteCategory(
        @Path("id") id: String,
    )

    /** Every reservable item with its free units for the game and my reservation (SPEC-reservations). */
    @GET("inventory/games/{id}/availability")
    suspend fun gameAvailability(
        @Path("id") gameId: String,
    ): GameAvailabilityDto

    /** My reservations for games that haven't started, grouped by game, soonest first. */
    @GET("inventory/reservations/mine")
    suspend fun myReservations(): List<ReservationGroupDto>

    /** Creates or changes a reservation; [ReserveRequest.memberId] only for the Vorstand. */
    @PUT("inventory/reservations")
    suspend fun reserve(
        @Body body: ReserveRequest,
    ): ReservationDto

    /**
     * Sets several reservations for one game in one go (SPEC-game-day-payments story 5); quantity 0
     * cancels a line. All lines are saved or none.
     */
    @PUT("inventory/games/{id}/reservations")
    suspend fun saveReservations(
        @Path("id") gameId: String,
        @Body body: ReserveBatchRequest,
    ): List<SavedReservationDto>

    /** Cancels my reservation (Vorstand: anyone's). */
    @DELETE("inventory/reservations/{id}")
    suspend fun cancelReservation(
        @Path("id") id: String,
    )

    /** Vorstand: what to pack for a game, per item with who reserved how many. */
    @GET("inventory/games/{id}/reservations")
    suspend fun packingList(
        @Path("id") gameId: String,
    ): PackingListDto
}

@Serializable
data class PackingMemberDto(
    val reservationId: String,
    val memberId: String,
    val displayName: String,
    val quantity: Int,
)

@Serializable
data class PackingLineDto(
    val item: ReservedItemDto,
    val total: Int,
    val members: List<PackingMemberDto>,
)

@Serializable
data class PackingListDto(
    val game: ReservationGameDto,
    val items: List<PackingLineDto>,
    val lendingTotalCents: Int = 0,
)

@Serializable
data class ReserveRequest(
    val gameId: String,
    val itemId: String,
    val quantity: Int,
    val memberId: String? = null,
)

/** One line of a batch reservation: the item and the quantity I want in total (0 = none). */
@Serializable
data class ReserveLineDto(
    val itemId: String,
    val quantity: Int,
)

@Serializable
data class ReserveBatchRequest(
    val lines: List<ReserveLineDto>,
    val memberId: String? = null,
)

/** A saved line; [id] is null when quantity 0 removed the reservation. */
@Serializable
data class SavedReservationDto(
    val id: String? = null,
    val itemId: String,
    val quantity: Int,
)

@Serializable
data class ReservationDto(
    val id: String,
    val gameId: String,
    val itemId: String,
    val memberId: String,
    val quantity: Int,
)

@Serializable
data class MyReservationDto(
    val id: String,
    val quantity: Int,
)

/** The game as seen for reserving: can I still reserve, and am I signed up. */
@Serializable
data class ReserveGameDto(
    val id: String,
    val startsAt: String,
    val fieldName: String,
    val reservationOpen: Boolean,
    val signedUp: Boolean,
)

/** One reservable item for the game: units still [free] for it and my own reservation, if any. */
@Serializable
data class ReservableItemDto(
    val id: String,
    val itemNo: String,
    val name: String,
    val categoryName: String,
    val lendingPriceCents: Int = 0,
    val valueCents: Int = 0,
    val joule: Double? = null,
    val inStock: Int,
    val free: Int,
    val myReservation: MyReservationDto? = null,
)

@Serializable
data class GameAvailabilityDto(
    val game: ReserveGameDto,
    val items: List<ReservableItemDto>,
)

@Serializable
data class ReservationGameDto(
    val id: String,
    val startsAt: String,
    val fieldName: String,
    val cancelled: Boolean = false,
    val reservationOpen: Boolean = true,
)

@Serializable
data class ReservedItemDto(
    val id: String,
    val itemNo: String,
    val name: String,
    val lendingPriceCents: Int = 0,
)

/** One reserved item; [lendingCents] = quantity × lending price per game day. */
@Serializable
data class ReservationLineDto(
    val id: String,
    val item: ReservedItemDto,
    val quantity: Int,
    val lendingCents: Int = 0,
)

@Serializable
data class ReservationGroupDto(
    val game: ReservationGameDto,
    val reservations: List<ReservationLineDto>,
    val lendingTotalCents: Int = 0,
)

@Serializable
data class CategoryRequest(
    val name: String,
    val isWeapon: Boolean = false,
)

/** Only the set values change. */
@Serializable
data class CategoryPatch(
    val name: String? = null,
    val isWeapon: Boolean? = null,
    val active: Boolean? = null,
    val sortOrder: Int? = null,
)

@Serializable
data class MoveRequest(
    val from: String,
    val to: String,
    val quantity: Int,
)

@Serializable
data class AdjustRequest(
    val inStockDelta: Int,
)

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
