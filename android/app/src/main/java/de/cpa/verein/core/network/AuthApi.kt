package de.cpa.verein.core.network

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST

/** Auth endpoints of the backend (`/api/v1/auth/...`, `/api/v1/me`). */
interface AuthApi {
    @POST("auth/login")
    suspend fun login(
        @Body body: LoginRequest,
    ): TokenResponse

    @POST("auth/redeem")
    suspend fun redeem(
        @Body body: RedeemRequest,
    ): TokenResponse

    /** Self-registration with a multi-use guest code (SPEC-guest-role). */
    @POST("auth/guest-register")
    suspend fun guestRegister(
        @Body body: GuestRegisterRequest,
    ): TokenResponse

    @POST("auth/logout")
    suspend fun logout(
        @Body body: RefreshRequest,
    )

    @GET("me")
    suspend fun me(): MeResponse

    @PATCH("me")
    suspend fun updateMe(
        @Body body: UpdateMeRequest,
    ): UpdateMeResponse
}

/** Called by the token refresher only, on a client without the auth interceptor. */
interface RefreshApi {
    @POST("auth/refresh")
    suspend fun refresh(
        @Body body: RefreshRequest,
    ): TokenResponse
}

@Serializable
data class LoginRequest(
    val email: String,
    val password: String,
)

@Serializable
data class RedeemRequest(
    val code: String,
    val email: String,
    val password: String,
)

@Serializable
data class GuestRegisterRequest(
    val code: String,
    val displayName: String,
    val email: String,
    val password: String,
)

@Serializable
data class RefreshRequest(
    val refreshToken: String,
)

@Serializable
data class TokenResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresIn: Int,
)

@Serializable
data class MeResponse(
    val id: String,
    val email: String,
    val displayName: String,
    val roles: List<String>,
    val permissions: List<String>,
    /** CPA Tokens; older backends without the field count as 0. */
    val tokenBalance: Int = 0,
)

@Serializable
data class ApiErrorBody(
    val error: ApiErrorDetail,
)

@Serializable
data class ApiErrorDetail(
    val code: String,
    val message: String,
)

@Serializable
data class UpdateMeRequest(
    val displayName: String? = null,
    val currentPassword: String? = null,
    val newPassword: String? = null,
)

@Serializable
data class UpdateMeResponse(
    val displayName: String,
    val tokens: TokenResponse? = null,
)
