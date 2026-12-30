package de.cpa.verein

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.R
import de.cpa.verein.core.auth.AuthGateway
import de.cpa.verein.core.auth.SessionManager
import de.cpa.verein.core.auth.SessionState
import de.cpa.verein.core.network.AgendaItemDto
import de.cpa.verein.feature.announcements.AnnouncementDetailScreen
import de.cpa.verein.feature.announcements.AnnouncementFormRoute
import de.cpa.verein.feature.announcements.AnnouncementFormScreen
import de.cpa.verein.feature.announcements.AnnouncementRoute
import de.cpa.verein.feature.announcements.AnnouncementsRoute
import de.cpa.verein.feature.announcements.AnnouncementsScreen
import de.cpa.verein.feature.announcements.UnreadAnnouncementsViewModel
import de.cpa.verein.feature.auth.LoginScreen
import de.cpa.verein.feature.auth.RedeemScreen
import de.cpa.verein.feature.calendar.ClubCalendarRoute
import de.cpa.verein.feature.calendar.ClubCalendarScreen
import de.cpa.verein.feature.calendar.ClubEventDetailScreen
import de.cpa.verein.feature.calendar.ClubEventFormRoute
import de.cpa.verein.feature.calendar.ClubEventFormScreen
import de.cpa.verein.feature.calendar.ClubEventRoute
import de.cpa.verein.feature.calendar.FieldsRoute
import de.cpa.verein.feature.calendar.FieldsScreen
import de.cpa.verein.feature.calendar.GameCalendarRoute
import de.cpa.verein.feature.calendar.GameCalendarScreen
import de.cpa.verein.feature.calendar.GameDetailRoute
import de.cpa.verein.feature.calendar.GameDetailScreen
import de.cpa.verein.feature.calendar.GameFormRoute
import de.cpa.verein.feature.calendar.GameFormScreen
import de.cpa.verein.feature.calendar.MonthCalendarViewModel
import de.cpa.verein.feature.dashboard.DashboardLink
import de.cpa.verein.feature.dashboard.DashboardRoute
import de.cpa.verein.feature.dashboard.DashboardScreen
import de.cpa.verein.feature.finances.BookingFormRoute
import de.cpa.verein.feature.finances.BookingFormScreen
import de.cpa.verein.feature.finances.FinanceCategoriesRoute
import de.cpa.verein.feature.finances.FinanceCategoriesScreen
import de.cpa.verein.feature.finances.FinancesRoute
import de.cpa.verein.feature.finances.FinancesScreen
import de.cpa.verein.feature.gameday.GameDayRoute
import de.cpa.verein.feature.gameday.GameDayScreen
import de.cpa.verein.feature.home.HomeContent
import de.cpa.verein.feature.home.HomeDestination
import de.cpa.verein.feature.home.MonthCalendarUi
import de.cpa.verein.feature.inventory.CategoriesRoute
import de.cpa.verein.feature.inventory.CategoriesScreen
import de.cpa.verein.feature.inventory.ItemDetailRoute
import de.cpa.verein.feature.inventory.ItemDetailScreen
import de.cpa.verein.feature.inventory.ItemFormRoute
import de.cpa.verein.feature.inventory.ItemFormScreen
import de.cpa.verein.feature.inventory.MyReservationsRoute
import de.cpa.verein.feature.inventory.MyReservationsScreen
import de.cpa.verein.feature.inventory.PackingListRoute
import de.cpa.verein.feature.inventory.PackingListScreen
import de.cpa.verein.feature.inventory.StockListRoute
import de.cpa.verein.feature.inventory.StockListScreen
import de.cpa.verein.feature.legal.LegalScreen
import de.cpa.verein.feature.members.MembersScreen
import de.cpa.verein.feature.profile.ProfileScreen
import de.cpa.verein.feature.time.ActivitiesRoute
import de.cpa.verein.feature.time.ActivitiesScreen
import de.cpa.verein.feature.time.EntryFormRoute
import de.cpa.verein.feature.time.MemberTimeRoute
import de.cpa.verein.feature.time.MemberTimeScreen
import de.cpa.verein.feature.time.MyTimeScreen
import de.cpa.verein.feature.time.TimeEntryFormScreen
import de.cpa.verein.feature.time.TimeOverviewRoute
import de.cpa.verein.feature.time.TimeOverviewScreen
import de.cpa.verein.feature.time.toFormRoute
import de.cpa.verein.feature.tokens.MemberTokensRoute
import de.cpa.verein.feature.tokens.MemberTokensScreen
import de.cpa.verein.feature.tokens.TokenOverviewRoute
import de.cpa.verein.feature.tokens.TokenOverviewScreen
import de.cpa.verein.feature.tokens.TokensScreen
import de.cpa.verein.ui.components.TokenChipState
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

@HiltViewModel
class AppViewModel
    @Inject
    constructor(
        session: SessionManager,
        private val auth: AuthGateway,
    ) : ViewModel() {
        val session = session.state

        init {
            viewModelScope.launch { auth.restoreSession() }
        }

        fun logout() {
            viewModelScope.launch { auth.logout() }
        }

        /** Keeps the token chip current: hours or bookings may have changed on the last screen. */
        fun refreshMe() {
            viewModelScope.launch { auth.refreshMe() }
        }
    }

@Serializable
private object LoginRoute

@Serializable
private object RedeemRoute

@Serializable
private object HomeRoute

@Serializable
private object MembersRoute

@Serializable
private object ProfileRoute

@Serializable
private object TokensRoute

@Serializable
private object LegalRoute

@Serializable
private object TimeRoute

/** Switches between the login flow and the logged-in app based on the session. */
@Composable
fun AppRoot(viewModel: AppViewModel = hiltViewModel()) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    when (val s = session) {
        SessionState.Unknown -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }

        SessionState.LoggedOut -> {
            AuthNavigation()
        }

        is SessionState.LoggedIn -> {
            LoggedInNavigation(session = s, onLogout = viewModel::logout, onNavigate = viewModel::refreshMe)
        }
    }
}

@Composable
private fun AuthNavigation() {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = LoginRoute) {
        composable<LoginRoute> { LoginScreen(onRedeemCode = { nav.navigate(RedeemRoute) }) }
        composable<RedeemRoute> { RedeemScreen(onBack = { nav.popBackStack() }) }
    }
}

@Composable
private fun LoggedInNavigation(
    session: SessionState.LoggedIn,
    onLogout: () -> Unit,
    onNavigate: () -> Unit,
) {
    val nav = rememberNavController()
    // After login /me is fresh, so skip the first destination; then refresh on every screen change.
    LaunchedEffect(nav) { nav.currentBackStackEntryFlow.drop(1).collect { onNavigate() } }
    // Guests have no tokens (SPEC-guest-role): no badge top right.
    val tokens =
        if (session.can("tokens.own.read")) {
            TokenChipState(session.me.tokenBalance) { nav.navigate(TokensRoute) { launchSingleTop = true } }
        } else {
            null
        }
    NavHost(navController = nav, startDestination = HomeRoute) {
        composable<HomeRoute> {
            val openAgendaItem = { item: AgendaItemDto ->
                if (item.isGame) nav.navigate(GameDetailRoute(item.id)) else nav.navigate(ClubEventRoute(item.id))
            }
            val calendar =
                if (session.can("club.read")) {
                    val monthViewModel: MonthCalendarViewModel = hiltViewModel()
                    val monthState by monthViewModel.state.collectAsStateWithLifecycle()
                    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { monthViewModel.reload() }
                    MonthCalendarUi(
                        state = monthState,
                        onPrevious = monthViewModel::previous,
                        onNext = monthViewModel::next,
                        onOpenItem = openAgendaItem,
                        onOpenAll = { nav.navigate(ClubCalendarRoute) },
                    )
                } else {
                    null
                }
            val newAnnouncements =
                if (session.can("announcements.read")) {
                    val unreadViewModel: UnreadAnnouncementsViewModel = hiltViewModel()
                    val count by unreadViewModel.count.collectAsStateWithLifecycle()
                    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { unreadViewModel.reload() }
                    count
                } else {
                    0
                }
            HomeContent(
                me = session.me,
                tokens = tokens,
                calendar = calendar,
                newAnnouncements = newAnnouncements,
                onOpen = { destination ->
                    when (destination) {
                        HomeDestination.CALENDAR -> nav.navigate(GameCalendarRoute)
                        HomeDestination.ANNOUNCEMENTS -> nav.navigate(AnnouncementsRoute)
                        HomeDestination.TIME -> nav.navigate(TimeRoute)
                        HomeDestination.INVENTORY -> nav.navigate(StockListRoute)
                        HomeDestination.FINANCE -> nav.navigate(FinancesRoute)
                        HomeDestination.MEMBERS -> nav.navigate(MembersRoute)
                        HomeDestination.PROFILE -> nav.navigate(ProfileRoute)
                        HomeDestination.MY_GEAR -> nav.navigate(MyReservationsRoute)
                        HomeDestination.DASHBOARD -> nav.navigate(DashboardRoute)
                    }
                },
            )
        }
        composable<AnnouncementsRoute> {
            if (session.can("announcements.read")) {
                AnnouncementsScreen(
                    onBack = { nav.popBackStack() },
                    onOpen = { nav.navigate(AnnouncementRoute(it.id)) },
                    tokens = tokens,
                    showAudience = session.can("announcements.write"),
                    onNewPost =
                        if (session.can("announcements.write")) ({ nav.navigate(AnnouncementFormRoute()) }) else null,
                )
            }
        }
        composable<AnnouncementRoute> {
            if (session.can("announcements.read")) {
                AnnouncementDetailScreen(
                    onBack = { nav.popBackStack() },
                    tokens = tokens,
                    showAudience = session.can("announcements.write"),
                    actions = { post ->
                        if (session.can("announcements.write")) {
                            IconButton(
                                onClick = { nav.navigate(AnnouncementFormRoute(post.id)) },
                                modifier = Modifier.testTag("info_edit"),
                            ) { Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.info_edit)) }
                        }
                    },
                )
            }
        }
        composable<AnnouncementFormRoute> {
            if (session.can("announcements.write")) {
                AnnouncementFormScreen(
                    onBack = { nav.popBackStack() },
                    // Form and the deleted post's detail both go.
                    onDeleted = {
                        nav.popBackStack()
                        nav.popBackStack()
                    },
                    tokens = tokens,
                )
            }
        }
        composable<ClubCalendarRoute> {
            if (session.can("club.read")) {
                ClubCalendarScreen(
                    onBack = { nav.popBackStack() },
                    onOpenItem = { item ->
                        if (item.isGame) {
                            nav.navigate(
                                GameDetailRoute(item.id),
                            )
                        } else {
                            nav.navigate(ClubEventRoute(item.id))
                        }
                    },
                    tokens = tokens,
                    onNewEvent = if (session.can("calendar.write")) ({ nav.navigate(ClubEventFormRoute()) }) else null,
                )
            }
        }
        composable<ClubEventRoute> {
            if (session.can("club.read")) {
                val context = LocalContext.current
                ClubEventDetailScreen(
                    onBack = { nav.popBackStack() },
                    tokens = tokens,
                    onOpenMap = { place -> openMap(context, place) },
                    actions = { event ->
                        if (session.can("calendar.write")) {
                            IconButton(
                                onClick = { nav.navigate(ClubEventFormRoute(event.id)) },
                                modifier = Modifier.testTag("club_event_edit"),
                            ) { Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.club_edit)) }
                        }
                    },
                )
            }
        }
        composable<ClubEventFormRoute> {
            if (session.can("calendar.write")) {
                ClubEventFormScreen(
                    onBack = { nav.popBackStack() },
                    // Form and the deleted date's detail both go.
                    onDeleted = {
                        nav.popBackStack()
                        nav.popBackStack()
                    },
                    tokens = tokens,
                )
            }
        }
        composable<GameCalendarRoute> {
            val canWrite = session.can("calendar.write")
            GameCalendarScreen(
                onBack = { nav.popBackStack() },
                onOpenGame = { nav.navigate(GameDetailRoute(it.id)) },
                tokens = tokens,
                onNewGame = if (canWrite) ({ nav.navigate(GameFormRoute()) }) else null,
                onOpenFields = if (canWrite) ({ nav.navigate(FieldsRoute) }) else null,
            )
        }
        composable<GameDetailRoute> { entry ->
            val gameId = entry.toRoute<GameDetailRoute>().gameId
            val canWrite = session.can("calendar.write")
            GameDetailScreen(
                onBack = { nav.popBackStack() },
                tokens = tokens,
                onEdit = if (canWrite) ({ nav.navigate(GameFormRoute(gameId)) }) else null,
                // The member picker needs the member list too.
                canManageSignups = canWrite && session.can("members.manage"),
                canReserve = session.can("inventory.reserve"),
                // Hand-outs need calendar.help (no guests, SPEC-guest-role).
                onOpenGameDay = if (session.can("calendar.help")) ({ nav.navigate(GameDayRoute(gameId)) }) else null,
                gameDayAlways = session.can("inventory.write"),
                canHelp = session.can("calendar.help"),
            )
        }
        composable<GameDayRoute> {
            GameDayScreen(
                onBack = { nav.popBackStack() },
                tokens = tokens,
                isVorstand = session.can("inventory.write"),
            )
        }
        composable<GameFormRoute> {
            if (session.can("calendar.write")) {
                GameFormScreen(
                    onBack = { nav.popBackStack() },
                    // The deleted game's detail page is gone too: back to the list.
                    onDeleted = { nav.popBackStack(GameCalendarRoute, inclusive = false) },
                    onOpenFields = { nav.navigate(FieldsRoute) },
                    tokens = tokens,
                )
            }
        }
        composable<FieldsRoute> {
            if (session.can("calendar.write")) FieldsScreen(onBack = { nav.popBackStack() }, tokens = tokens)
        }
        composable<StockListRoute> {
            val canWrite = session.can("inventory.write")
            StockListScreen(
                onBack = { nav.popBackStack() },
                onOpenItem = { nav.navigate(ItemDetailRoute(it.id)) },
                tokens = tokens,
                onNewItem = if (canWrite) ({ nav.navigate(ItemFormRoute()) }) else null,
                onOpenCategories = if (canWrite) ({ nav.navigate(CategoriesRoute) }) else null,
                onOpenMyReservations =
                    if (session.can("inventory.reserve")) ({ nav.navigate(MyReservationsRoute) }) else null,
                onOpenPacking = if (canWrite) ({ nav.navigate(PackingListRoute) }) else null,
            )
        }
        composable<PackingListRoute> {
            if (session.can("inventory.write")) PackingListScreen(onBack = { nav.popBackStack() }, tokens = tokens)
        }
        composable<MyReservationsRoute> {
            MyReservationsScreen(onBack = { nav.popBackStack() }, tokens = tokens)
        }
        composable<ItemDetailRoute> { entry ->
            val itemId = entry.toRoute<ItemDetailRoute>().itemId
            ItemDetailScreen(
                onBack = { nav.popBackStack() },
                tokens = tokens,
                onEdit = if (session.can("inventory.write")) ({ nav.navigate(ItemFormRoute(itemId)) }) else null,
            )
        }
        composable<CategoriesRoute> {
            if (session.can("inventory.write")) CategoriesScreen(onBack = { nav.popBackStack() }, tokens = tokens)
        }
        composable<ItemFormRoute> {
            if (session.can("inventory.write")) ItemFormScreen(onBack = { nav.popBackStack() }, tokens = tokens)
        }
        composable<FinancesRoute> {
            if (session.can("finance.read")) {
                FinancesScreen(
                    onBack = { nav.popBackStack() },
                    tokens = tokens,
                    onNewBooking = if (session.can("finance.write")) ({ nav.navigate(BookingFormRoute) }) else null,
                    onOpenCategories = { nav.navigate(FinanceCategoriesRoute) },
                )
            }
        }
        composable<FinanceCategoriesRoute> {
            if (session.can("finance.write")) FinanceCategoriesScreen(onBack = { nav.popBackStack() }, tokens = tokens)
        }
        composable<BookingFormRoute> {
            if (session.can("finance.write")) BookingFormScreen(onDone = { nav.popBackStack() }, tokens = tokens)
        }
        composable<MembersRoute> {
            // Guard for deep links / stale back stacks: the server checks again anyway.
            if (session.can("members.manage")) {
                MembersScreen(
                    onBack = { nav.popBackStack() },
                    tokens = tokens,
                    onOpenTokens =
                        if (session.can("tokens.all.read")) {
                            { member -> nav.navigate(MemberTokensRoute(member.id, member.displayName)) }
                        } else {
                            null
                        },
                )
            }
        }
        composable<ProfileRoute> {
            ProfileScreen(
                me = session.me,
                onBack = { nav.popBackStack() },
                onLogout = onLogout,
                tokens = tokens,
                onOpenLegal = if (session.can("legal.read")) ({ nav.navigate(LegalRoute) }) else null,
            )
        }
        composable<LegalRoute> {
            LegalScreen(onBack = { nav.popBackStack() }, tokens = tokens, canWrite = session.can("legal.write"))
        }
        composable<TimeRoute> {
            val canWriteAll = session.can("time.all.write")
            MyTimeScreen(
                onBack = { nav.popBackStack() },
                onAdd = { nav.navigate(EntryFormRoute(canWriteAll = canWriteAll)) },
                onOpenEntry = { nav.navigate(it.toFormRoute(canWriteAll)) },
                tokens = tokens,
                onOpenOverview = if (session.can("time.all.read")) ({ nav.navigate(TimeOverviewRoute) }) else null,
                onOpenActivities = if (canWriteAll) ({ nav.navigate(ActivitiesRoute) }) else null,
            )
        }
        composable<ActivitiesRoute> {
            if (session.can("time.all.write")) ActivitiesScreen(onBack = { nav.popBackStack() }, tokens = tokens)
        }
        composable<TimeOverviewRoute> {
            if (session.can("time.all.read")) {
                TimeOverviewScreen(
                    onBack = { nav.popBackStack() },
                    onOpenMember = { nav.navigate(MemberTimeRoute(it.memberId, it.displayName)) },
                    tokens = tokens,
                )
            }
        }
        composable<MemberTimeRoute> {
            if (session.can("time.all.read")) {
                val canWriteAll = session.can("time.all.write")
                MemberTimeScreen(
                    onBack = { nav.popBackStack() },
                    onAdd = { member ->
                        nav.navigate(
                            EntryFormRoute(canWriteAll, memberId = member.memberId, memberName = member.memberName),
                        )
                    },
                    onOpenEntry = { entry, member -> nav.navigate(entry.toFormRoute(canWriteAll, member.memberName)) },
                    tokens = tokens,
                )
            }
        }
        composable<EntryFormRoute> { TimeEntryFormScreen(onDone = { nav.popBackStack() }, tokens = tokens) }
        composable<TokensRoute> {
            TokensScreen(
                onBack = { nav.popBackStack() },
                tokens = tokens?.copy(onClick = null),
                // The Vorstand sees balances under "Mitglieder"; the Kassenwart (no member list) keeps the overview.
                onOpenOverview =
                    if (session.can("tokens.all.read") && !session.can("members.manage")) {
                        { nav.navigate(TokenOverviewRoute) }
                    } else {
                        null
                    },
            )
        }
        composable<DashboardRoute> {
            if (session.can("dashboard.view")) {
                DashboardScreen(
                    onBack = { nav.popBackStack() },
                    tokens = tokens,
                    onOpen = { link ->
                        when (link) {
                            DashboardLink.Finances -> nav.navigate(FinancesRoute)
                            DashboardLink.Stock -> nav.navigate(StockListRoute)
                            DashboardLink.Hours -> nav.navigate(TimeOverviewRoute)
                            DashboardLink.Tokens -> nav.navigate(TokenOverviewRoute)
                            DashboardLink.Members -> nav.navigate(MembersRoute)
                            is DashboardLink.Game -> nav.navigate(GameDetailRoute(link.id))
                            is DashboardLink.GameDay -> nav.navigate(GameDayRoute(link.gameId))
                        }
                    },
                )
            }
        }
        composable<TokenOverviewRoute> {
            if (session.can("tokens.all.read")) {
                TokenOverviewScreen(
                    onBack = { nav.popBackStack() },
                    onOpenMember = { nav.navigate(MemberTokensRoute(it.memberId, it.displayName)) },
                    tokens = tokens,
                )
            }
        }
        composable<MemberTokensRoute> {
            if (session.can("tokens.all.read")) {
                MemberTokensScreen(
                    onBack = { nav.popBackStack() },
                    tokens = tokens,
                    canBookAll = session.can("tokens.all.write"),
                )
            }
        }
    }
}

/** Opens [address] in a maps app; nothing happens without one. */
private fun openMap(
    context: Context,
    address: String,
) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(address)))
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        // No maps app installed: nothing to open.
    }
}
