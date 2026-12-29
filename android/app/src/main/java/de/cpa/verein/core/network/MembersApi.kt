package de.cpa.verein.core.network

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

/** Member management, Vorstand only (`members.manage`). */
interface MembersApi {
    @GET("members")
    suspend fun list(): List<MemberDto>

    @POST("members")
    suspend fun invite(
        @Body body: InviteRequest,
    ): CodeResponse

    @PUT("members/{id}/roles")
    suspend fun setRoles(
        @Path("id") id: String,
        @Body body: RolesRequest,
    ): RolesResponse

    @PUT("members/{id}/recruiter")
    suspend fun setRecruiter(
        @Path("id") id: String,
        @Body body: RecruiterRequest,
    )

    @PUT("members/{id}/status")
    suspend fun setStatus(
        @Path("id") id: String,
        @Body body: StatusRequest,
    ): StatusResponse

    @POST("members/{id}/reset-code")
    suspend fun resetCode(
        @Path("id") id: String,
    ): CodeResponse
}

@Serializable
data class MemberDto(
    val id: String,
    val email: String,
    val displayName: String,
    val status: String,
    val roles: List<String>,
    /** "Angeworben von": id of the member who gets the recruiting points (SPEC-token-points). */
    val recruitedBy: String? = null,
)

@Serializable
data class InviteRequest(
    val email: String,
    val displayName: String,
    val roles: List<String>,
    val recruitedBy: String? = null,
)

/** A missing [recruitedBy] clears it (nulls aren't sent). */
@Serializable
data class RecruiterRequest(
    val recruitedBy: String? = null,
)

@Serializable
data class CodeResponse(
    val code: String,
    val expiresAt: String,
)

@Serializable
data class RolesRequest(
    val roles: List<String>,
)

@Serializable
data class RolesResponse(
    val roles: List<String>,
)

@Serializable
data class StatusRequest(
    val status: String,
)

@Serializable
data class StatusResponse(
    val status: String,
)

/** Multi-use guest codes (SPEC-guest-role), Vorstand only (`members.manage`). */
interface GuestCodesApi {
    @GET("members/guest-codes")
    suspend fun list(): List<GuestCodeDto>

    @POST("members/guest-codes")
    suspend fun create(
        @Body body: GuestCodeRequest,
    ): GuestCodeDto

    @POST("members/guest-codes/{id}/revoke")
    suspend fun revoke(
        @Path("id") id: String,
    ): GuestCodeDto
}

@Serializable
data class GuestCodeRequest(
    val maxUses: Int,
    val expiresAt: String,
)

/** [code] is only set in the answer to [GuestCodesApi.create], exactly once. */
@Serializable
data class GuestCodeDto(
    val id: String,
    val maxUses: Int,
    val usedCount: Int,
    val expiresAt: String,
    val active: Boolean,
    val revokedAt: String? = null,
    val code: String? = null,
)
