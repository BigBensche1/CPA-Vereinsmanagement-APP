package de.cpa.verein.feature.announcements

import androidx.annotation.StringRes
import de.cpa.verein.R
import de.cpa.verein.core.network.AnnouncementDto
import de.cpa.verein.core.network.AnnouncementRequest
import java.time.LocalDate

const val INFO_TITLE_MAX = 100
const val INFO_BODY_MAX = 4000

/** What the Vorstand types in the form; "Mitglied" is preselected (SPEC-announcements decision 1). */
data class AnnouncementInput(
    val title: String = "",
    val body: String = "",
    val audience: Set<Audience> = setOf(Audience.MITGLIED),
    val pinned: Boolean = false,
    /** "Anzeigen bis", required (decision 4). */
    val until: LocalDate? = null,
) {
    fun toggle(role: Audience): AnnouncementInput =
        copy(
            audience =
                if (role in
                    audience
                ) {
                    audience - role
                } else {
                    audience + role
                },
        )

    /** First problem to show, or null when the post can be saved. */
    @StringRes
    fun error(today: LocalDate): Int? =
        when {
            title.isBlank() -> R.string.info_form_error_title
            body.isBlank() -> R.string.info_form_error_body
            audience.isEmpty() -> R.string.info_form_error_audience
            until == null -> R.string.info_form_error_until
            until < today -> R.string.info_form_error_past
            else -> null
        }

    /** Only valid input (see [error]) is sent. */
    fun toRequest(): AnnouncementRequest =
        AnnouncementRequest(
            title = title.trim(),
            body = body.trim(),
            audience = Audience.entries.filter { it in audience }.map { it.key },
            pinned = pinned,
            visibleUntil = requireNotNull(until).toString(),
        )

    companion object {
        fun from(post: AnnouncementDto) =
            AnnouncementInput(
                title = post.title,
                body = post.body,
                audience = Audience.of(post.audience).toSet(),
                pinned = post.pinned,
                until = LocalDate.parse(post.visibleUntil),
            )
    }
}
