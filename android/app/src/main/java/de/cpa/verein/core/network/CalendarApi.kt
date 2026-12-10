package de.cpa.verein.core.network

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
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
}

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
