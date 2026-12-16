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

/** Spielkalender (SPEC-calendar): games on fields, sign-ups with guests. */
interface CalendarApi {
    /** [whenParam] is "upcoming" (soonest first) or "past" (newest first). */
    @GET("calendar/games")
    suspend fun games(
        @Query("when") whenParam: String,
    ): List<GameDto>

    @GET("calendar/games/{id}")
    suspend fun game(
        @Path("id") id: String,
    ): GameDto

    /** Signs me (or, for the Vorstand, [SignupRequest.memberId]) up, or changes the guests. */
    @PUT("calendar/games/{id}/signup")
    suspend fun signUp(
        @Path("id") gameId: String,
        @Body body: SignupRequest,
    ): GameDto

    /** Cancels my sign-up, or with [memberId] (Vorstand) someone else's. */
    @DELETE("calendar/games/{id}/signup")
    suspend fun leave(
        @Path("id") gameId: String,
        @Query("memberId") memberId: String? = null,
    ): GameDto

    /** Vorstand: [body] from [GameInput.toJson]; a JSON object so a change can clear values with null. */
    @POST("calendar/games")
    suspend fun createGame(
        @Body body: JsonObject,
    ): GameDto

    @PATCH("calendar/games/{id}")
    suspend fun updateGame(
        @Path("id") id: String,
        @Body body: JsonObject,
    ): GameDto

    @DELETE("calendar/games/{id}")
    suspend fun deleteGame(
        @Path("id") id: String,
    )

    /** Replaces who holds a job ("orga", "leitung", "aufbau") for the game (SPEC-game-roles). */
    @PUT("calendar/games/{id}/roles/{role}")
    suspend fun saveRole(
        @Path("id") gameId: String,
        @Path("role") role: String,
        @Body body: RoleRequest,
    ): GameRolesViewDto

    /** Active members (id and name only), for the role picker. */
    @GET("calendar/members")
    suspend fun pickerMembers(): List<PickerMemberDto>

    /** Active fields; with [all] (Vorstand) also inactive ones and whether games use them. */
    @GET("calendar/fields")
    suspend fun fields(
        @Query("all") all: Boolean? = null,
    ): List<FieldDto>

    @POST("calendar/fields")
    suspend fun createField(
        @Body body: FieldRequest,
    ): FieldDto

    @PATCH("calendar/fields/{id}")
    suspend fun updateField(
        @Path("id") id: String,
        @Body body: FieldPatch,
    ): FieldDto

    @DELETE("calendar/fields/{id}")
    suspend fun deleteField(
        @Path("id") id: String,
    )
}

@Serializable
data class FieldDto(
    val id: String,
    val name: String,
    val address: String,
    val notes: String? = null,
    val active: Boolean = true,
    val inUse: Boolean = false,
)

@Serializable
data class FieldRequest(
    val name: String,
    val address: String,
    val notes: String? = null,
)

/** Only the set values change; notes "" clears them. */
@Serializable
data class FieldPatch(
    val name: String? = null,
    val address: String? = null,
    val notes: String? = null,
    val active: Boolean? = null,
)

@Serializable
data class SignupRequest(
    val guests: Int,
    val memberId: String? = null,
)

/**
 * One game. Times are ISO instants. [signups] (names) is only sent to the Vorstand; everyone else
 * sees [signedUpCount] (members + guests) and their own [mySignup].
 */
@Serializable
data class GameDto(
    val id: String,
    val startsAt: String,
    val field: GameFieldDto,
    val signedUpCount: Int,
    val endsAt: String? = null,
    val priceCents: Int? = null,
    val maxPlayers: Int? = null,
    val signupDeadline: String? = null,
    val notes: String? = null,
    val cancelled: Boolean = false,
    val full: Boolean = false,
    val signupOpen: Boolean = true,
    val mySignup: MySignupDto? = null,
    val signups: List<SignupDto>? = null,
    /** Set when the game day was closed with the button (who and when). */
    val gameDayClosed: GameDayClosedDto? = null,
    /** Closed with the button or automatically: members can't change sign-up or gear any more. */
    val gameDayDone: Boolean = false,
    /** Who holds Orga, Leitung, Aufbau; only on the game detail. */
    val roles: GameRolesDto? = null,
    val rolesEditable: Boolean = false,
)

@Serializable
data class RoleHolderDto(
    val memberId: String,
    val name: String,
)

@Serializable
data class GameRolesDto(
    val orga: List<RoleHolderDto> = emptyList(),
    val leitung: List<RoleHolderDto> = emptyList(),
    val aufbau: List<RoleHolderDto> = emptyList(),
)

@Serializable
data class GameRolesViewDto(
    val roles: GameRolesDto,
    val rolesEditable: Boolean,
)

@Serializable
data class RoleRequest(
    val memberIds: List<String>,
)

@Serializable
data class PickerMemberDto(
    val id: String,
    val name: String,
)

@Serializable
data class GameDayClosedDto(
    val at: String,
    val by: String? = null,
)

@Serializable
data class GameFieldDto(
    val id: String,
    val name: String,
    val address: String,
    val notes: String? = null,
)

@Serializable
data class MySignupDto(
    val guests: Int,
)

@Serializable
data class SignupDto(
    val memberId: String,
    val displayName: String,
    val guests: Int,
)
