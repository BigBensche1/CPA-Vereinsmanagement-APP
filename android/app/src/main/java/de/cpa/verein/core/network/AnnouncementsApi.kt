package de.cpa.verein.core.network

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** Informationen (SPEC-announcements): posts for chosen roles, written by the Vorstand. */
interface AnnouncementsApi {
    /** One page of the posts visible to me, pinned first, newest first; expired ones last (Vorstand). */
    @GET("announcements")
    suspend fun list(
        @Query("page") page: Int = 0,
    ): AnnouncementPageDto

    /** Number of new posts for the home tile badge. */
    @GET("announcements/unread-count")
    suspend fun unreadCount(): UnreadCountDto

    /** Marks the list as seen, which resets the badge. */
    @POST("announcements/seen")
    suspend fun markSeen()

    @GET("announcements/{id}")
    suspend fun post(
        @Path("id") id: String,
    ): AnnouncementDto

    @POST("announcements")
    suspend fun create(
        @Body body: AnnouncementRequest,
    ): AnnouncementDto

    @PATCH("announcements/{id}")
    suspend fun update(
        @Path("id") id: String,
        @Body body: AnnouncementRequest,
    ): AnnouncementDto

    @DELETE("announcements/{id}")
    suspend fun delete(
        @Path("id") id: String,
    )
}

@Serializable
data class AnnouncementDto(
    val id: String,
    val title: String,
    val body: String,
    val audience: List<String>,
    val pinned: Boolean = false,
    /** Last day shown, "YYYY-MM-DD" (Vienna). */
    val visibleUntil: String,
    val authorName: String? = null,
    val createdAt: String,
    val editedAt: String? = null,
    val expired: Boolean = false,
    val isNew: Boolean = false,
)

@Serializable
data class AnnouncementPageDto(
    val items: List<AnnouncementDto>,
    val nextPage: Int? = null,
)

@Serializable
data class UnreadCountDto(
    val count: Int,
)

@Serializable
data class AnnouncementRequest(
    val title: String,
    val body: String,
    val audience: List<String>,
    val pinned: Boolean,
    val visibleUntil: String,
)
