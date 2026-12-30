package de.cpa.verein.feature.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import de.cpa.verein.R

/** Screens a start-page tile can open. Modules add their destination when they ship. */
enum class HomeDestination { CALENDAR, ANNOUNCEMENTS, TIME, INVENTORY, MY_GEAR, FINANCE, MEMBERS, PROFILE, DASHBOARD }

/** One start-page tile; [destination] null means the module is not built yet ("Bald verfügbar"). */
data class HomeTile(
    val id: String,
    @param:StringRes val title: Int,
    @param:DrawableRes val icon: Int,
    val permission: String,
    val destination: HomeDestination?,
    /** Not shown to whoever also has this permission (e.g. members reach their gear via Bestand). */
    val hiddenWith: String? = null,
)

/**
 * All tiles in start-page order: working modules first, "Bald verfügbar" tiles last, in the same
 * order for every role (SPEC-ui-polish B, Benji 2026-12-12; replaces "Dashboard first").
 */
val HOME_TILES =
    listOf(
        HomeTile(
            "calendar",
            R.string.tile_calendar,
            R.drawable.ic_calendar_month,
            "calendar.read",
            HomeDestination.CALENDAR,
        ),
        HomeTile(
            "announcements",
            R.string.tile_announcements,
            R.drawable.ic_campaign,
            "announcements.read",
            HomeDestination.ANNOUNCEMENTS,
        ),
        HomeTile("time", R.string.tile_time, R.drawable.ic_schedule, "time.own.read", HomeDestination.TIME),
        HomeTile(
            "inventory",
            R.string.tile_inventory,
            R.drawable.ic_inventory_2,
            "inventory.read",
            HomeDestination.INVENTORY,
        ),
        // Guests (SPEC-guest-role) don't see the Bestand; they reach their reservations here.
        HomeTile(
            "my_gear",
            R.string.reservation_my_title,
            R.drawable.ic_inventory_2,
            "inventory.reserve",
            HomeDestination.MY_GEAR,
            hiddenWith = "inventory.read",
        ),
        HomeTile("finance", R.string.tile_finance, R.drawable.ic_payments, "finance.read", HomeDestination.FINANCE),
        HomeTile("members", R.string.tile_members, R.drawable.ic_group, "members.manage", HomeDestination.MEMBERS),
        HomeTile("profile", R.string.tile_profile, R.drawable.ic_person, "profile.own", HomeDestination.PROFILE),
        HomeTile(
            "dashboard",
            R.string.tile_dashboard,
            R.drawable.ic_dashboard,
            "dashboard.view",
            HomeDestination.DASHBOARD,
        ),
        HomeTile("helpbox", R.string.tile_helpbox, R.drawable.ic_contact_support, "helpbox.submit", null),
    )

/**
 * The tiles a member may see, taken only from the permissions in `GET /me` (no role logic in the app).
 * Built modules always come before "Bald verfügbar" ones, also when a module ships later.
 */
fun visibleTiles(permissions: Collection<String>): List<HomeTile> =
    HOME_TILES
        .filter { it.permission in permissions && (it.hiddenWith == null || it.hiddenWith !in permissions) }
        .sortedBy { it.destination == null }
