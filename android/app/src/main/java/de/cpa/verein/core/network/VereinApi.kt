package de.cpa.verein.core.network

import kotlinx.serialization.Serializable
import retrofit2.http.GET

interface VereinApi {
    @GET("health")
    suspend fun health(): HealthResponse
}

@Serializable
data class HealthResponse(
    val ok: Boolean,
    val db: String,
)
