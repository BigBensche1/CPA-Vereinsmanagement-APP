package de.cpa.verein.core.network

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** Vereinskalender (SPEC-club-calendar): club dates plus games for Mitglieder. */
interface ClubCalendarApi {
    /** Club dates and games overlapping [from, to) (ISO instants), soonest first. */
    @GET("calendar/agenda")
    suspend fun agenda(
        @Query("from") from: String,
        @Query("to") to: String,
    ): List<AgendaItemDto>

    @GET("calendar/events/{id}")
    suspend fun event(
        @Path("id") id: String,
    ): ClubEventDto

    @POST("calendar/events")
    suspend fun create(
        @Body body: ClubEventRequest,
    ): ClubEventDto

    @PATCH("calendar/events/{id}")
    suspend fun update(
        @Path("id") id: String,
        @Body body: ClubEventRequest,
    ): ClubEventDto

    @DELETE("calendar/events/{id}")
    suspend fun delete(
        @Path("id") id: String,
    )
}

/** One agenda entry: a club date ([TYPE_EVENT]) or a game ([TYPE_GAME], with [fieldName]). */
@Serializable
data class AgendaItemDto(
    val type: String,
    val id: String,
    val startsAt: String,
    val endsAt: String? = null,
    val title: String? = null,
    val kind: String? = null,
    val color: String? = null,
    val allDay: Boolean = false,
    val place: String? = null,
    val vorstandOnly: Boolean = false,
    val fieldName: String? = null,
    val cancelled: Boolean = false,
) {
    val isGame: Boolean get() = type == TYPE_GAME

    companion object {
        const val TYPE_EVENT = "EVENT"
        const val TYPE_GAME = "GAME"
    }
}

@Serializable
data class ClubEventDto(
    val id: String,
    val title: String,
    val kind: String,
    val color: String,
    val startsAt: String,
    val endsAt: String? = null,
    val allDay: Boolean = false,
    val place: String? = null,
    val description: String? = null,
    val vorstandOnly: Boolean = false,
)

@Serializable
data class ClubEventRequest(
    val title: String,
    val kind: String,
    val color: String,
    val startsAt: String,
    val endsAt: String?,
    val allDay: Boolean,
    val place: String?,
    val description: String?,
    val vorstandOnly: Boolean,
)
