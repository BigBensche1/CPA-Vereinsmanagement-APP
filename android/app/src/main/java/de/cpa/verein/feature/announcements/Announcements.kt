package de.cpa.verein.feature.announcements

import androidx.annotation.StringRes
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import de.cpa.verein.R
import de.cpa.verein.feature.calendar.clubTime
import de.cpa.verein.feature.calendar.formatDate
import java.time.LocalDate

/** Roles a post can be written for (SPEC-announcements decision 1), in picker order. */
enum class Audience(
    val key: String,
    @param:StringRes val label: Int,
) {
    MITGLIED("MITGLIED", R.string.info_audience_mitglied),
    KASSENWART("KASSENWART", R.string.info_audience_kassenwart),
    VORSTAND("VORSTAND", R.string.info_audience_vorstand),
    GAST("GAST", R.string.info_audience_gast),
    ;

    companion object {
        /** The roles of a post in picker order; unknown keys are skipped. */
        fun of(keys: Collection<String>): List<Audience> = entries.filter { it.key in keys }
    }
}

/** "DI 22.12.2026" for when a post was written. */
fun formatPostDay(isoInstant: String): String = formatDate(clubTime(isoInstant).toLocalDate())

/** "DI 22.12.2026" for the "anzeigen bis" day ("YYYY-MM-DD"). */
fun formatUntil(isoDate: String): String = formatDate(LocalDate.parse(isoDate))

/** First lines of a post for its tile: line breaks become spaces, cut at [max] characters. */
fun preview(
    body: String,
    max: Int = 120,
): String {
    val flat = body.replace(Regex("\\s+"), " ").trim()
    return if (flat.length <= max) flat else flat.take(max).trimEnd() + "…"
}

private val LINK = Regex("""https?://[^\s<>"]+[^\s<>".,;:!?)\]]""")

/** Positions of web links in [text] (http/https; trailing punctuation is not part of the link). */
fun findLinks(text: String): List<IntRange> = LINK.findAll(text).map { it.range }.toList()

/** [text] with tappable, underlined web links. */
fun linkify(
    text: String,
    linkColor: androidx.compose.ui.graphics.Color,
): AnnotatedString =
    buildAnnotatedString {
        append(text)
        val style = TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
        findLinks(text).forEach { range ->
            addLink(LinkAnnotation.Url(text.substring(range), style), range.first, range.last + 1)
        }
    }
