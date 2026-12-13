package de.cpa.verein.core.network

import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException

private val errorJson = Json { ignoreUnknownKeys = true }

/** Backend error code of a failed call ("OFFLINE" for network problems), or null if unknown. */
fun Throwable.apiErrorCode(): String? = apiError()?.code

/**
 * Backend error of a failed call: code and server message ("OFFLINE" for network problems), or null
 * if unknown. The error body can be read only once, so call this once per failure.
 */
fun Throwable.apiError(): ApiErrorDetail? =
    when (this) {
        is IOException -> {
            ApiErrorDetail("OFFLINE", "")
        }

        is HttpException -> {
            response()
                ?.errorBody()
                ?.string()
                ?.let { runCatching { errorJson.decodeFromString<ApiErrorBody>(it).error }.getOrNull() }
                ?: ApiErrorDetail("HTTP_${code()}", "")
        }

        else -> {
            null
        }
    }
