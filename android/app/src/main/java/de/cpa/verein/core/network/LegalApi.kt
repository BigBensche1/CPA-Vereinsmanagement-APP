package de.cpa.verein.core.network

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

/** AGBs, Datenschutz and Impressum (SPEC-legal). */
interface LegalApi {
    @GET("legal")
    suspend fun overview(): LegalOverviewDto

    @POST("legal/accept")
    suspend fun accept(
        @Body body: AcceptTermsRequest,
    ): AcceptTermsResponse

    @GET("legal/stats")
    suspend fun stats(): LegalStatsDto

    @PUT("legal/{doc}")
    suspend fun publish(
        @Path("doc") doc: String,
        @Body body: PublishLegalRequest,
    ): LegalVersionDto

    /** Impressum and Datenschutz, also without login. */
    @GET("legal/public/{doc}")
    suspend fun public(
        @Path("doc") doc: String,
    ): LegalVersionDto
}

@Serializable
data class LegalVersionDto(
    val id: String,
    val doc: String,
    val text: String,
    val publishedAt: String,
)

@Serializable
data class LegalDocumentDto(
    val doc: String,
    val current: LegalVersionDto? = null,
)

@Serializable
data class LegalOverviewDto(
    val documents: List<LegalDocumentDto>,
    val acceptanceRequired: Boolean,
) {
    fun current(doc: String): LegalVersionDto? = documents.firstOrNull { it.doc == doc }?.current
}

@Serializable
data class AcceptTermsRequest(
    val agbVersionId: String?,
    val datenschutzVersionId: String?,
)

@Serializable
data class AcceptTermsResponse(
    val acceptanceRequired: Boolean,
)

@Serializable
data class PublishLegalRequest(
    val text: String,
)

@Serializable
data class LegalStatsDto(
    val active: Int,
    val acceptedCurrent: Int,
    val members: List<LegalMemberDto>,
)

@Serializable
data class LegalMemberDto(
    val memberId: String,
    val displayName: String,
    val acceptedAt: String? = null,
    val acceptedCurrent: Boolean = false,
)
