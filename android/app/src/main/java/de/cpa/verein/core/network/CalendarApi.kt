package de.cpa.verein.core.network

import kotlinx.serialization.Serializable
import retrofit2.http.GET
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
}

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
