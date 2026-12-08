package de.cpa.verein.core.network

import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException

private val errorJson = Json { ignoreUnknownKeys = true }

/** Backend error code of a failed call ("OFFLINE" for network problems), or null if unknown. */
fun Throwable.apiErrorCode(): String? =
    when (this) {
        is IOException -> {
            "OFFLINE"
        }

        is HttpException -> {
            response()
                ?.errorBody()
                ?.string()
                ?.let { runCatching { errorJson.decodeFromString<ApiErrorBody>(it).error.code }.getOrNull() }
                ?: "HTTP_${code()}"
        }

        else -> {
            null
        }
    }
