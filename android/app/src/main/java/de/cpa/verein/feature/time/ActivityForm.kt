package de.cpa.verein.feature.time

import androidx.annotation.StringRes
import de.cpa.verein.R
import de.cpa.verein.core.network.ActivityDto

/** What the activity dialog edits; points and minimum hours as typed (German decimals allowed). */
data class ActivityForm(
    val name: String,
    val noteRequired: Boolean = false,
    val mode: PointsMode = PointsMode.NONE,
    val points: String = "",
    val minHours: String = "",
) {
    fun validate(): ActivityValidation {
        if (name.isBlank()) return ActivityValidation(error = R.string.activities_error_name)
        if (mode == PointsMode.NONE) {
            return ActivityValidation(ValidActivity(name.trim(), noteRequired, mode, 0, null))
        }
        val milli = parsePoints(points) ?: return ActivityValidation(error = R.string.activities_error_points)
        val minMinutes =
            if (mode == PointsMode.FLAT) {
                parseMinHours(minHours).getOrElse {
                    return ActivityValidation(error = R.string.activities_error_min_hours)
                }
            } else {
                null
            }
        return ActivityValidation(ValidActivity(name.trim(), noteRequired, mode, milli, minMinutes))
    }

    companion object {
        fun of(activity: ActivityDto): ActivityForm {
            val mode = pointsModeOf(activity.pointsMode)
            return ActivityForm(
                name = activity.name,
                noteRequired = activity.noteRequired,
                mode = mode,
                points = if (mode == PointsMode.NONE) "" else formatPoints(activity.pointsMilli),
                minHours = activity.minMinutes?.let(::formatHours) ?: "",
            )
        }
    }
}

data class ValidActivity(
    val name: String,
    val noteRequired: Boolean,
    val mode: PointsMode,
    val pointsMilli: Int,
    val minMinutes: Int?,
)

data class ActivityValidation(
    val valid: ValidActivity? = null,
    @StringRes val error: Int? = null,
)
