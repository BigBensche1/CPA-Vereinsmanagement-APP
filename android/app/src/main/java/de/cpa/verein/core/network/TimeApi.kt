package de.cpa.verein.core.network

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/** Time tracking (SPEC-time-tracking). Minutes are whole numbers, dates "YYYY-MM-DD" (Vienna days). */
interface TimeApi {
    @GET("time/activities")
    suspend fun activities(
        @Query("all") all: Boolean? = null,
    ): List<ActivityDto>

    @POST("time/activities")
    suspend fun createActivity(
        @Body body: ActivityRequest,
    ): ActivityDto

    @PATCH("time/activities/{id}")
    suspend fun updateActivity(
        @Path("id") id: String,
        @Body body: ActivityPatch,
    ): ActivityDto

    @DELETE("time/activities/{id}")
    suspend fun deleteActivity(
        @Path("id") id: String,
    )

    @GET("time/activities/settings")
    suspend fun pointSettings(): PointSettingsDto

    @PUT("time/activities/settings")
    suspend fun setPointSettings(
        @Body body: PointSettingsDto,
    ): PointSettingsDto

    @GET("time/entries")
    suspend fun entries(
        @Query("year") year: Int,
    ): List<TimeEntryDto>

    @GET("time/summary")
    suspend fun summary(): TimeSummaryDto

    @POST("time/entries")
    suspend fun createEntry(
        @Body body: EntryRequest,
    ): IdResponse

    @PATCH("time/entries/{id}")
    suspend fun updateEntry(
        @Path("id") id: String,
        @Body body: EntryRequest,
    ): IdResponse

    @DELETE("time/entries/{id}")
    suspend fun deleteEntry(
        @Path("id") id: String,
    )

    @GET("time/overview")
    suspend fun overview(
        @Query("year") year: Int,
    ): TimeOverviewDto

    @GET("time/members/{id}/entries")
    suspend fun memberEntries(
        @Path("id") memberId: String,
        @Query("year") year: Int,
    ): List<TimeEntryDto>
}

@Serializable
data class ActivityDto(
    val id: String,
    val name: String,
    val noteRequired: Boolean,
    val active: Boolean = true,
    val sortOrder: Int = 0,
    /** Only in the Vorstand list (`?all=true`). */
    val inUse: Boolean = false,
    /** Point setup, only in the Vorstand list (SPEC-token-points): NONE, FLAT or PER_HOUR. */
    val pointsMode: String = "NONE",
    /** Points × 1000, per entry (FLAT) or per hour (PER_HOUR). */
    val pointsMilli: Int = 0,
    /** FLAT only: the points count from this many minutes on. */
    val minMinutes: Int? = null,
)

@Serializable
data class ActivityRequest(
    val name: String,
    val noteRequired: Boolean,
    val pointsMode: String = "NONE",
    val pointsMilli: Int = 0,
    val minMinutes: Int? = null,
)

/** Only set fields are sent; `minMinutes` is always sent with a point setup (null clears it). */
@Serializable
data class ActivityPatch(
    val name: String? = null,
    val noteRequired: Boolean? = null,
    val active: Boolean? = null,
    val sortOrder: Int? = null,
    val pointsMode: String? = null,
    val pointsMilli: Int? = null,
    val minMinutes: Int? = null,
)

@Serializable
data class PointSettingsDto(
    /** Points × 1000 the recruiter gets per new member ("Angeworben von"). */
    val recruitPointsMilli: Int,
)

@Serializable
data class TimeEntryDto(
    val id: String,
    val memberId: String,
    val workDate: String,
    val minutes: Int,
    val activityId: String,
    val activityName: String,
    val note: String? = null,
    val editable: Boolean,
    /** Set only when someone else (the Vorstand) entered or changed the entry. */
    val createdByName: String? = null,
    val updatedByName: String? = null,
)

@Serializable
data class TimeSummaryDto(
    val monthMinutes: Int,
    val yearMinutes: Int,
    val totalMinutes: Int,
)

/** Create (all fields) or change an entry; [memberId] only when the Vorstand books for someone else. */
@Serializable
data class EntryRequest(
    val workDate: String,
    val minutes: Int,
    val activityId: String,
    val note: String?,
    val memberId: String? = null,
)

@Serializable
data class IdResponse(
    val id: String,
)

@Serializable
data class TimeOverviewDto(
    val year: Int,
    val totalMinutes: Int,
    val members: List<MemberHoursDto>,
)

@Serializable
data class MemberHoursDto(
    val memberId: String,
    val displayName: String,
    val status: String,
    val yearMinutes: Int,
    val monthMinutes: Int,
)
