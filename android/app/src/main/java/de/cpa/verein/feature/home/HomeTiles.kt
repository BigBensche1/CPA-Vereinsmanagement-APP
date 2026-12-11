package de.cpa.verein.feature.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import de.cpa.verein.R

/** Screens a start-page tile can open. Modules add their destination when they ship. */
enum class HomeDestination { CALENDAR, TIME, INVENTORY, MEMBERS, PROFILE }

/** One start-page tile; [destination] null means the module is not built yet ("Bald verfügbar"). */
data class HomeTile(
    val id: String,
    @param:StringRes val title: Int,
    @param:DrawableRes val icon: Int,
    val permission: String,
    val destination: HomeDestination?,
)

/** All tiles in start-page order (SPEC-app-shell, "Tiles"; Dashboard first per Benji). */
val HOME_TILES =
    listOf(
        HomeTile("dashboard", R.string.tile_dashboard, R.drawable.ic_dashboard, "dashboard.view", null),
        HomeTile(
            "calendar",
            R.string.tile_calendar,
            R.drawable.ic_calendar_month,
            "calendar.read",
            HomeDestination.CALENDAR,
        ),
        HomeTile("announcements", R.string.tile_announcements, R.drawable.ic_campaign, "announcements.read", null),
        HomeTile("time", R.string.tile_time, R.drawable.ic_schedule, "time.own.read", HomeDestination.TIME),
        HomeTile("helpbox", R.string.tile_helpbox, R.drawable.ic_contact_support, "helpbox.submit", null),
        HomeTile(
            "inventory",
            R.string.tile_inventory,
            R.drawable.ic_inventory_2,
            "inventory.read",
            HomeDestination.INVENTORY,
        ),
        HomeTile("finance", R.string.tile_finance, R.drawable.ic_payments, "finance.read", null),
        HomeTile("members", R.string.tile_members, R.drawable.ic_group, "members.manage", HomeDestination.MEMBERS),
        HomeTile("profile", R.string.tile_profile, R.drawable.ic_person, "profile.own", HomeDestination.PROFILE),
    )

/** The tiles a member may see, taken only from the permissions in `GET /me` (no role logic in the app). */
fun visibleTiles(permissions: Collection<String>): List<HomeTile> = HOME_TILES.filter { it.permission in permissions }
