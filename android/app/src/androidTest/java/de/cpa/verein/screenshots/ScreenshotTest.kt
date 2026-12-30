package de.cpa.verein.screenshots

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.cpa.verein.R
import de.cpa.verein.core.network.ActivityDto
import de.cpa.verein.core.network.AgendaItemDto
import de.cpa.verein.core.network.AnnouncementDto
import de.cpa.verein.core.network.BookingDto
import de.cpa.verein.core.network.CategoryDto
import de.cpa.verein.core.network.ClubEventDto
import de.cpa.verein.core.network.FieldDto
import de.cpa.verein.core.network.FinanceBalancesDto
import de.cpa.verein.core.network.FinanceBookingDto
import de.cpa.verein.core.network.FinanceCategoryDto
import de.cpa.verein.core.network.FinanceSummaryDto
import de.cpa.verein.core.network.GameAvailabilityDto
import de.cpa.verein.core.network.GameDayPayerDto
import de.cpa.verein.core.network.GameDaySuggestionDto
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.core.network.GameFieldDto
import de.cpa.verein.core.network.GameRolesDto
import de.cpa.verein.core.network.GuestCodeDto
import de.cpa.verein.core.network.ItemCategoryDto
import de.cpa.verein.core.network.ItemDto
import de.cpa.verein.core.network.LegalDocumentDto
import de.cpa.verein.core.network.LegalOverviewDto
import de.cpa.verein.core.network.LegalStatsDto
import de.cpa.verein.core.network.LegalVersionDto
import de.cpa.verein.core.network.MeResponse
import de.cpa.verein.core.network.MemberDto
import de.cpa.verein.core.network.MemberHoursDto
import de.cpa.verein.core.network.MemberTokensDto
import de.cpa.verein.core.network.MonthMinutesDto
import de.cpa.verein.core.network.MyReservationDto
import de.cpa.verein.core.network.MySignupDto
import de.cpa.verein.core.network.PackingLineDto
import de.cpa.verein.core.network.PackingListDto
import de.cpa.verein.core.network.PackingMemberDto
import de.cpa.verein.core.network.PickerMemberDto
import de.cpa.verein.core.network.QuantitiesDto
import de.cpa.verein.core.network.ReservableItemDto
import de.cpa.verein.core.network.ReservationGameDto
import de.cpa.verein.core.network.ReservationGroupDto
import de.cpa.verein.core.network.ReservationLineDto
import de.cpa.verein.core.network.ReserveGameDto
import de.cpa.verein.core.network.ReservedItemDto
import de.cpa.verein.core.network.RoleHolderDto
import de.cpa.verein.core.network.SignupDto
import de.cpa.verein.core.network.TimeEntryDto
import de.cpa.verein.core.network.TimeOverviewDto
import de.cpa.verein.core.network.TimeSummaryDto
import de.cpa.verein.core.network.TokenBalancesDto
import de.cpa.verein.core.network.TokenMemberDto
import de.cpa.verein.core.network.TokenOverviewDto
import de.cpa.verein.core.network.TokenTotalsDto
import de.cpa.verein.feature.announcements.AnnouncementDetailContent
import de.cpa.verein.feature.announcements.AnnouncementFormContent
import de.cpa.verein.feature.announcements.AnnouncementFormUiState
import de.cpa.verein.feature.announcements.AnnouncementInput
import de.cpa.verein.feature.announcements.AnnouncementsContent
import de.cpa.verein.feature.announcements.AnnouncementsUiState
import de.cpa.verein.feature.auth.LoginContent
import de.cpa.verein.feature.auth.LoginUiState
import de.cpa.verein.feature.auth.RedeemContent
import de.cpa.verein.feature.auth.RedeemUiState
import de.cpa.verein.feature.calendar.ClubCalendarContent
import de.cpa.verein.feature.calendar.ClubEventDetailContent
import de.cpa.verein.feature.calendar.ClubEventFormContent
import de.cpa.verein.feature.calendar.ClubEventFormUiState
import de.cpa.verein.feature.calendar.ClubEventInput
import de.cpa.verein.feature.calendar.ClubKind
import de.cpa.verein.feature.calendar.ClubListUiState
import de.cpa.verein.feature.calendar.FieldsContent
import de.cpa.verein.feature.calendar.FieldsUiState
import de.cpa.verein.feature.calendar.GameCalendarContent
import de.cpa.verein.feature.calendar.GameDetailContent
import de.cpa.verein.feature.calendar.GameFormContent
import de.cpa.verein.feature.calendar.GameFormUiState
import de.cpa.verein.feature.calendar.GameListUiState
import de.cpa.verein.feature.calendar.GameRole
import de.cpa.verein.feature.calendar.MonthCalendarUiState
import de.cpa.verein.feature.calendar.RolePickerDialog
import de.cpa.verein.feature.calendar.RolesUi
import de.cpa.verein.feature.calendar.RolesUiState
import de.cpa.verein.feature.calendar.SignupAdmin
import de.cpa.verein.feature.calendar.toInput
import de.cpa.verein.feature.dashboard.DashboardContent
import de.cpa.verein.feature.dashboard.sampleDashboard
import de.cpa.verein.feature.finances.BookingFormContent
import de.cpa.verein.feature.finances.BookingFormUiState
import de.cpa.verein.feature.finances.BookingInput
import de.cpa.verein.feature.finances.FinanceActions
import de.cpa.verein.feature.finances.FinanceCategoriesContent
import de.cpa.verein.feature.finances.FinanceCategoriesUiState
import de.cpa.verein.feature.finances.FinanceCategoryActions
import de.cpa.verein.feature.finances.FinanceFilter
import de.cpa.verein.feature.finances.FinancesContent
import de.cpa.verein.feature.finances.FinancesData
import de.cpa.verein.feature.finances.FinancesUiState
import de.cpa.verein.feature.finances.GameDayPayersDialog
import de.cpa.verein.feature.finances.GameDaySplitDialog
import de.cpa.verein.feature.finances.PayersView
import de.cpa.verein.feature.gameday.BorrowerCallbacks
import de.cpa.verein.feature.gameday.BorrowerDialog
import de.cpa.verein.feature.gameday.GameDayActionState
import de.cpa.verein.feature.gameday.GameDayContent
import de.cpa.verein.feature.gameday.GameDaySamples
import de.cpa.verein.feature.gameday.PinDialog
import de.cpa.verein.feature.gameday.ReturnDialog
import de.cpa.verein.feature.home.HomeContent
import de.cpa.verein.feature.home.MonthCalendarUi
import de.cpa.verein.feature.inventory.CategoriesContent
import de.cpa.verein.feature.inventory.CategoriesUiState
import de.cpa.verein.feature.inventory.ItemActionUiState
import de.cpa.verein.feature.inventory.ItemAdmin
import de.cpa.verein.feature.inventory.ItemDetailContent
import de.cpa.verein.feature.inventory.ItemFormContent
import de.cpa.verein.feature.inventory.ItemFormUiState
import de.cpa.verein.feature.inventory.ItemInfoDialog
import de.cpa.verein.feature.inventory.MyReservationsContent
import de.cpa.verein.feature.inventory.PackingListContent
import de.cpa.verein.feature.inventory.PackingListUiState
import de.cpa.verein.feature.inventory.ReserveActionState
import de.cpa.verein.feature.inventory.ReserveDialog
import de.cpa.verein.feature.inventory.ReserveUi
import de.cpa.verein.feature.inventory.StockListContent
import de.cpa.verein.feature.inventory.StockListUiState
import de.cpa.verein.feature.inventory.toInput
import de.cpa.verein.feature.legal.LegalContent
import de.cpa.verein.feature.legal.LegalDoc
import de.cpa.verein.feature.legal.LegalEditDialog
import de.cpa.verein.feature.legal.LegalUiState
import de.cpa.verein.feature.legal.TermsAcceptDialog
import de.cpa.verein.feature.legal.TermsUi
import de.cpa.verein.feature.members.GuestCodesDialog
import de.cpa.verein.feature.members.MembersContent
import de.cpa.verein.feature.members.MembersUiState
import de.cpa.verein.feature.members.ShownCode
import de.cpa.verein.feature.profile.ProfileContent
import de.cpa.verein.feature.profile.ProfileUiState
import de.cpa.verein.feature.time.ActivitiesContent
import de.cpa.verein.feature.time.ActivitiesUiState
import de.cpa.verein.feature.time.EntryFormUiState
import de.cpa.verein.feature.time.MemberTimeContent
import de.cpa.verein.feature.time.MyTimeContent
import de.cpa.verein.feature.time.MyTimeUiState
import de.cpa.verein.feature.time.TimeEntryFormContent
import de.cpa.verein.feature.time.TimeOverviewContent
import de.cpa.verein.feature.time.YearUiState
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.feature.tokens.MemberTokensContent
import de.cpa.verein.feature.tokens.TokenOverviewContent
import de.cpa.verein.feature.tokens.TokensContent
import de.cpa.verein.feature.tokens.TokensUiState
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.PokerChip
import de.cpa.verein.ui.components.Tile
import de.cpa.verein.ui.components.TileGrid
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Renders each screen with sample data and saves a PNG to the app's files/screenshots folder.
 * Not part of the normal test run; CI starts it on its own and pulls the PNGs (see android.yml).
 */
@RunWith(AndroidJUnit4::class)
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val me =
        MeResponse(
            "1",
            "vorstand@cpa.example",
            "Benji",
            listOf("MITGLIED", "VORSTAND"),
            listOf(
                "profile.own",
                "time.own.read",
                "calendar.read",
                "announcements.read",
                "helpbox.submit",
                "inventory.read",
                "finance.read",
                "members.manage",
                "dashboard.view",
            ),
        )

    private val vorstandOnly = setOf("finance.read", "members.manage", "dashboard.view")

    private val members =
        listOf(
            MemberDto("1", "vorstand@cpa.example", "Benji", "active", listOf("MITGLIED", "VORSTAND")),
            MemberDto("2", "anna@cpa.example", "Anna Berger", "active", listOf("MITGLIED", "KASSENWART")),
            MemberDto("3", "max@cpa.example", "Max Huber", "invited", listOf("MITGLIED"), recruitedBy = "2"),
            MemberDto("4", "lea@cpa.example", "Lea Gruber", "disabled", listOf("MITGLIED")),
        )

    private fun shoot(
        name: String,
        content: @Composable () -> Unit,
    ) {
        compose.setContent { CpaVereinTheme { content() } }
        compose.waitForIdle()
        save(name, compose.onRoot().captureToImage().asAndroidBitmap())
    }

    /** Like [shoot], but captures the dialog window that [content] opens. */
    private fun shootDialog(
        name: String,
        content: @Composable () -> Unit,
    ) {
        compose.setContent { CpaVereinTheme { content() } }
        compose.waitForIdle()
        save(name, compose.onNode(isDialog()).captureToImage().asAndroidBitmap())
    }

    private fun save(
        name: String,
        bitmap: Bitmap,
    ) {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "screenshots")
        dir.mkdirs()
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun login() =
        shoot("01-login") {
            LoginContent(LoginUiState(email = "vorstand@cpa.example"), {}, {}, {}, {})
        }

    @Test
    fun redeem() =
        shoot("02-code-einloesen") {
            RedeemContent(RedeemUiState(code = "YE8UD92Y", email = "vorstand@cpa.example"), {}, {}, {}, {}, {}, {})
        }

    @Test
    fun home() = shoot("03-start-vorstand") { HomeContent(me = me, onOpen = {}, tokens = TokenChipState(25, {})) }

    @Test
    fun homeMitglied() =
        shoot("03b-start-mitglied") {
            HomeContent(
                me =
                    me.copy(
                        displayName = "Anna",
                        roles = listOf("MITGLIED"),
                        permissions = me.permissions.filter { it !in vorstandOnly },
                    ),
                onOpen = {},
            )
        }

    @Test
    fun members() =
        shoot("04-mitglieder") {
            MembersContent(
                MembersUiState(
                    members = members,
                    loading = false,
                    tokenBalances = mapOf("1" to 25, "2" to 7, "3" to 0, "4" to 3),
                ),
                {},
                { _, _, _, _ -> true },
                { _, _ -> },
                { _, _ -> },
                {},
                {},
                tokens = TokenChipState(25, {}),
                onOpenTokens = {},
            )
        }

    @Test
    fun membersCode() =
        shoot("05-einladungscode") {
            MembersContent(
                MembersUiState(
                    members = members,
                    loading = false,
                    shownCode = ShownCode("Max Huber", "K7M2QX9P", false),
                ),
                {},
                { _, _, _, _ -> true },
                { _, _ -> },
                { _, _ -> },
                {},
                {},
                tokens = TokenChipState(25, {}),
            )
        }

    @Test
    fun profile() =
        shoot("06-profil") {
            ProfileContent(
                me,
                ProfileUiState(displayName = "Benji"),
                {},
                {},
                {},
                {},
                {},
                {},
                {},
                tokens = TokenChipState(25, {}),
            )
        }

    @Test
    fun components() =
        shoot("07-kacheln-und-chip") {
            CpaScaffold(title = "Kacheln", tokens = TokenChipState(25, {})) { padding ->
                Column(Modifier.padding(padding)) {
                    TileGrid(Modifier.height(360.dp)) {
                        item { Tile("Mitglieder", R.drawable.ic_arrow_back, onClick = {}, subtitle = "12 aktiv") }
                        item { Tile("Spielkalender", R.drawable.ic_arrow_back, onClick = null) }
                    }
                    Column(
                        Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CpaListTile("Anna Berger", subtitle = "Mitglied, Kassenwart", onClick = {})
                        CpaListTile("Max Huber", subtitle = "eingeladen")
                        PokerChip(size = 96.dp)
                    }
                }
            }
        }

    @Test
    fun tokens() =
        shoot("08-tokens") {
            TokensContent(
                TokensUiState(
                    data =
                        TokenOverviewDto(
                            earned = 5,
                            spent = 2,
                            adjustments = 1,
                            balance = 4,
                            bookings =
                                listOf(
                                    BookingDto(
                                        "b1",
                                        "spend",
                                        -2,
                                        "Leihgebühr Spieltag 14.12.",
                                        "2026-12-06T10:00:00Z",
                                        "Benji",
                                    ),
                                    BookingDto(
                                        "b2",
                                        "bonus",
                                        1,
                                        "Helfer beim Platzbau",
                                        "2026-11-20T10:00:00Z",
                                        "Benji",
                                    ),
                                    BookingDto(
                                        "b3",
                                        "spend",
                                        -1,
                                        "Getränke",
                                        "2026-11-02T10:00:00Z",
                                        "Benji",
                                        cancelledAt = "2026-11-03T10:00:00Z",
                                        cancelledByName = "Benji",
                                    ),
                                ),
                            totalMinutes = 960,
                            pointsToNextToken = 7.5,
                            months = listOf(MonthMinutesDto("2026-12", 495), MonthMinutesDto("2026-11", 465)),
                        ),
                    loading = false,
                ),
                onBack = {},
                onRetry = {},
                tokens = TokenChipState(4, null),
            )
        }

    private val balances =
        TokenBalancesDto(
            TokenTotalsDto(earned = 23, spent = 6, balance = 17),
            listOf(
                MemberTokensDto("1", "Anna Berger", "active", 9, 2, 0, 7),
                MemberTokensDto("2", "Max Huber", "active", 8, 3, 1, 6),
                MemberTokensDto("3", "Lisa Gruber", "deactivated", 6, 1, -1, 4),
            ),
        )

    @Test
    fun tokenOverview() =
        shoot("14-tokens-alle") {
            TokenOverviewContent(
                LoadUiState(data = balances, loading = false),
                onBack = {},
                onRetry = {},
                onOpenMember = {},
                tokens = TokenChipState(4, {}),
            )
        }

    @Test
    fun memberTokens() =
        shoot("15-tokens-mitglied") {
            MemberTokensContent(
                "Anna Berger",
                TokensUiState(
                    data =
                        TokenOverviewDto(
                            earned = 9,
                            spent = 2,
                            adjustments = 0,
                            balance = 7,
                            bookings =
                                listOf(
                                    BookingDto(
                                        "b1",
                                        "spend",
                                        -2,
                                        "Leihgebühr Spieltag 14.12.",
                                        "2026-12-06T10:00:00Z",
                                        "Benji",
                                    ),
                                ),
                            totalMinutes = 1680,
                            pointsToNextToken = 7.5,
                            months = listOf(MonthMinutesDto("2026-12", 600), MonthMinutesDto("2026-11", 1080)),
                            member = TokenMemberDto("1", "Anna Berger", "active"),
                        ),
                    loading = false,
                ),
                onBack = {},
                onRetry = {},
                tokens = TokenChipState(4, {}),
            )
        }

    private val timeEntries =
        listOf(
            TimeEntryDto("e1", "1", "2026-12-06", 180, "a", "Aufbau/Abbau Spieltag", editable = true),
            TimeEntryDto("e2", "1", "2026-12-01", 135, "a", "Platzpflege", note = "Hecke geschnitten", editable = true),
            TimeEntryDto("e3", "1", "2026-11-15", 60, "a", "Material/Reparatur", editable = true),
            TimeEntryDto(
                "e4",
                "1",
                "2026-09-20",
                240,
                "a",
                "Spieltag-Orga",
                editable = false,
                createdByName = "Benji",
            ),
        )

    @Test
    fun myTime() =
        shoot("09-meine-stunden") {
            MyTimeContent(
                MyTimeUiState(2026, 2026, TimeSummaryDto(315, 615, 615), timeEntries, loading = false),
                onBack = {},
                onYear = {},
                onRetry = {},
                tokens = TokenChipState(51, {}),
                onAdd = {},
                onOpenOverview = {},
            )
        }

    @Test
    fun timeOverview() =
        shoot("11-alle-mitglieder") {
            TimeOverviewContent(
                YearUiState(
                    2026,
                    2026,
                    TimeOverviewDto(
                        2026,
                        2235,
                        listOf(
                            MemberHoursDto("1", "Benji", "active", 1020, 315),
                            MemberHoursDto("2", "Anna Berger", "active", 615, 120),
                            MemberHoursDto("3", "Max Huber", "active", 360, 0),
                            MemberHoursDto("4", "Lea Gruber", "deactivated", 240, 0),
                        ),
                    ),
                    loading = false,
                ),
                onBack = {},
                onYear = {},
                onRetry = {},
                onOpenMember = {},
                tokens = TokenChipState(51, {}),
            )
        }

    @Test
    fun memberTime() =
        shoot("12-mitglied-stunden") {
            MemberTimeContent(
                memberName = "Anna Berger",
                state = YearUiState(2026, 2026, timeEntries, loading = false),
                onBack = {},
                onYear = {},
                onRetry = {},
                onAdd = {},
                onOpenEntry = {},
                tokens = TokenChipState(51, {}),
            )
        }

    @Test
    fun myTimeEmpty() =
        shoot("09b-meine-stunden-leer") {
            MyTimeContent(
                MyTimeUiState(2026, 2026, TimeSummaryDto(0, 0, 0), emptyList(), loading = false),
                onBack = {},
                onYear = {},
                onRetry = {},
                tokens = TokenChipState(0, {}),
            )
        }

    @Test
    fun timeEntryForm() =
        shoot("10-stunden-eintragen") {
            TimeEntryFormContent(
                EntryFormUiState(
                    isEdit = false,
                    canWriteAll = false,
                    today = java.time.LocalDate.of(2026, 12, 9),
                    date = java.time.LocalDate.of(2026, 12, 6),
                    minutes = 195,
                    activityId = "a",
                    note = "Barrikaden aufgebaut",
                    activities = listOf(ActivityDto("a", "Aufbau/Abbau Spieltag", noteRequired = false)),
                    loading = false,
                ),
                onBack = {},
                onDate = {},
                onMinutes = {},
                onActivity = {},
                onNote = {},
                onSave = {},
                onDelete = {},
                tokens = TokenChipState(51, {}),
            )
        }

    @Test
    fun activities() =
        shoot("13-taetigkeiten") {
            ActivitiesContent(
                ActivitiesUiState(
                    listOf(
                        ActivityDto(
                            "1",
                            "Spieltag",
                            noteRequired = false,
                            sortOrder = 1,
                            inUse = true,
                            pointsMode = "FLAT",
                            pointsMilli = 1000,
                            minMinutes = 180,
                        ),
                        ActivityDto(
                            "2",
                            "Orga",
                            noteRequired = true,
                            sortOrder = 2,
                            inUse = true,
                            pointsMode = "FLAT",
                            pointsMilli = 2000,
                        ),
                        ActivityDto(
                            "3",
                            "Dienst",
                            noteRequired = false,
                            sortOrder = 3,
                            pointsMode = "PER_HOUR",
                            pointsMilli = 100,
                        ),
                        ActivityDto("4", "Grillen", noteRequired = false, active = false, sortOrder = 4),
                    ),
                    recruitPointsMilli = 5000,
                    loading = false,
                ),
                onBack = {},
                onAdd = { true },
                onEdit = { _, _ -> true },
                onSetActive = { _, _ -> },
                onMove = { _, _ -> },
                onDelete = {},
                tokens = TokenChipState(51, {}),
            )
        }

    private val field = GameFieldDto("f1", "Waldgelände St. Nikola", "Achleiten 10, 4381 St. Nikola", "Parken beim Hof")
    private val games =
        listOf(
            GameDto(
                "g1",
                "2026-12-12T09:00:00.000Z",
                field,
                signedUpCount = 18,
                endsAt = "2026-12-12T15:00:00.000Z",
                priceCents = 1250,
                maxPlayers = 24,
                signupDeadline = "2026-12-11T17:00:00.000Z",
                notes = "Mittagessen inklusive. Bitte Schutzbrille mitnehmen.",
                mySignup = MySignupDto(2),
            ),
            GameDto(
                "g2",
                "2026-12-21T09:00:00.000Z",
                field.copy(name = "Halle Linz"),
                signedUpCount = 30,
                maxPlayers = 30,
                full = true,
            ),
            GameDto("g3", "2027-01-04T09:00:00.000Z", field, signedUpCount = 4, cancelled = true, signupOpen = false),
        )

    @Test
    fun gameCalendar() =
        shoot("16-spielkalender") {
            GameCalendarContent(
                GameListUiState(games = LoadUiState(data = games, loading = false)),
                onBack = {},
                onRetry = {},
                onShowPast = {},
                onOpenGame = {},
                tokens = TokenChipState(4, {}),
            )
        }

    @Test
    fun gameDetail() =
        shoot("17-spiel") {
            GameDetailContent(
                LoadUiState(data = games.first(), loading = false),
                onBack = {},
                onRetry = {},
                tokens = TokenChipState(4, {}),
                onSignUp = { _, _ -> },
                onEdit = {},
            )
        }

    @Test
    fun gameDetailVorstand() =
        shoot("20-spiel-vorstand") {
            GameDetailContent(
                LoadUiState(
                    data =
                        games.first().copy(
                            signedUpCount = 6,
                            signups =
                                listOf(
                                    SignupDto("m1", "Anna Berger", 0),
                                    SignupDto("m2", "Bernd Huber", 2),
                                    SignupDto("m3", "Carla Moser", 1),
                                ),
                        ),
                    loading = false,
                ),
                onBack = {},
                onRetry = {},
                tokens = TokenChipState(4, {}),
                onSignUp = { _, _ -> },
                onEdit = {},
                admin =
                    SignupAdmin(members = emptyList(), onLoadMembers = {}, onSignUp = {
                        _,
                        _,
                        _,
                        ->
                    }, onRemove = {}),
            )
        }

    private val fieldList =
        listOf(
            FieldDto("f1", "Waldgelände St. Nikola", "Achleiten 10, 4381 St. Nikola", "Parken beim Hof", inUse = true),
            FieldDto("f2", "Halle Linz", "Industriezeile 12, 4020 Linz", inUse = true),
            FieldDto("f3", "Steinbruch", "Am Bruch 1, 4381 St. Nikola", active = false),
        )

    @Test
    fun gameForm() =
        shoot("18-spiel-bearbeiten") {
            GameFormContent(
                GameFormUiState(
                    isEdit = true,
                    input = games.first().toInput(),
                    fields = fieldList,
                    signedUpCount = 18,
                    loading = false,
                    loaded = true,
                ),
                onBack = {},
                onChange = {},
                onSave = {},
                onSetCancelled = {},
                onDelete = {},
                onOpenFields = {},
                tokens = TokenChipState(4, {}),
            )
        }

    @Test
    fun fields() =
        shoot("19-spielfelder") {
            FieldsContent(
                FieldsUiState(fields = fieldList, loading = false),
                onBack = {},
                onAdd = { true },
                onEdit = { _, _ -> true },
                onSetActive = { _, _ -> },
                onDelete = {},
                tokens = TokenChipState(4, {}),
            )
        }

    private val weapons = ItemCategoryDto("c1", "Waffen", isWeapon = true)
    private val protection = ItemCategoryDto("c2", "Schutzausrüstung")
    private val stock =
        listOf(
            ItemDto(
                "i1",
                "G-01",
                "M4 Mietwaffe",
                weapons,
                QuantitiesDto(inStock = 1, total = 1),
                valueCents = 25000,
                lendingPriceCents = 1500,
                joule = 1.14,
                notes = "Akku und Magazin liegen im Koffer.",
            ),
            ItemDto(
                "i2",
                "G-02",
                "AK Mietwaffe",
                weapons,
                QuantitiesDto(inStock = 0, internal = 1, total = 1),
                valueCents = 22000,
                lendingPriceCents = 1500,
                joule = 1.02,
            ),
            ItemDto("i3", "S-01", "Vollmaske", protection, QuantitiesDto(inStock = 12, internal = 2, total = 14), 4000),
        )

    @Test
    fun stockList() =
        shoot("21-bestand") {
            StockListContent(
                StockListUiState(
                    categories =
                        listOf(CategoryDto("c1", "Waffen", isWeapon = true), CategoryDto("c2", "Schutzausrüstung")),
                    items = LoadUiState(data = stock, loading = false),
                ),
                onBack = {},
                onRetry = {},
                onQueryChange = {},
                onCategory = {},
                onOpenItem = {},
                tokens = TokenChipState(4, {}),
            )
        }

    @Test
    fun itemDetail() =
        shoot("22-artikel") {
            ItemDetailContent(
                LoadUiState(data = stock.first(), loading = false),
                onBack = {},
                onRetry = {},
                tokens = TokenChipState(4, {}),
            )
        }

    @Test
    fun itemForm() =
        shoot("23-artikel-bearbeiten") {
            ItemFormContent(
                ItemFormUiState(
                    isEdit = true,
                    input = stock.first().toInput(),
                    categories =
                        listOf(CategoryDto("c1", "Waffen", isWeapon = true), CategoryDto("c2", "Schutzausrüstung")),
                    loading = false,
                    loaded = true,
                ),
                onBack = {},
                onChange = {},
                onSave = {},
                tokens = TokenChipState(4, {}),
            )
        }

    @Test
    fun itemDetailVorstand() =
        shoot("24-artikel-vorstand") {
            ItemDetailContent(
                LoadUiState(data = stock.last(), loading = false),
                onBack = {},
                onRetry = {},
                tokens = TokenChipState(4, {}),
                admin =
                    ItemAdmin(
                        action = ItemActionUiState(),
                        onEdit = {},
                        onMove = { _, _, _, _ -> },
                        onAdjust = { _, _ -> },
                        onSetArchived = {},
                        onDelete = {},
                    ),
            )
        }

    @Test
    fun categories() =
        shoot("25-kategorien") {
            CategoriesContent(
                CategoriesUiState(
                    categories =
                        listOf(
                            CategoryDto("c1", "Waffen", isWeapon = true, sortOrder = 1, inUse = true),
                            CategoryDto("c2", "Schutzausrüstung", sortOrder = 2, inUse = true),
                            CategoryDto("c3", "BBs & Gas", sortOrder = 3),
                            CategoryDto("c4", "Zubehör", sortOrder = 4, active = false),
                        ),
                    loading = false,
                ),
                onBack = {},
                onAdd = { _, _ -> true },
                onEdit = { _, _, _ -> true },
                onSetActive = { _, _ -> },
                onMove = { _, _ -> },
                onDelete = {},
                tokens = TokenChipState(4, {}),
            )
        }

    private val reservable =
        listOf(
            ReservableItemDto(
                "i1",
                "G-01",
                "M4 Mietwaffe",
                "Waffen",
                1500,
                valueCents = 25000,
                joule = 1.14,
                inStock = 3,
                free = 1,
                myReservation = MyReservationDto("r1", 2),
            ),
            ReservableItemDto("i2", "G-02", "AK Mietwaffe", "Waffen", 1500, inStock = 2, free = 0),
            ReservableItemDto("i3", "S-01", "Vollmaske", "Schutzausrüstung", 0, inStock = 12, free = 10),
        )

    @Test
    fun gameDetailReserve() =
        shoot("26-spiel-ausruestung") {
            GameDetailContent(
                LoadUiState(data = games.first().copy(mySignup = MySignupDto(1)), loading = false),
                onBack = {},
                onRetry = {},
                tokens = TokenChipState(4, {}),
                onSignUp = { _, _ -> },
                reserve =
                    ReserveUi(
                        availability =
                            LoadUiState(
                                data =
                                    GameAvailabilityDto(
                                        ReserveGameDto(
                                            "g1",
                                            "2026-12-13T09:00:00Z",
                                            "Waldgelände",
                                            true,
                                            signedUp = true,
                                        ),
                                        reservable,
                                    ),
                                loading = false,
                            ),
                        action = ReserveActionState(),
                        onSave = { _, _ -> },
                        onCancel = { _, _ -> },
                    ),
            )
        }

    @Test
    fun reserveDialog() =
        shootDialog("27-reservieren-dialog") {
            ReserveDialog(
                items = reservable,
                action = ReserveActionState(),
                onDismiss = {},
                onSave = {},
            )
        }

    @Test
    fun reserveItemInfo() =
        shootDialog("45-artikel-info") {
            ItemInfoDialog(reservable.first(), onDismiss = {})
        }

    @Test
    fun myReservations() =
        shoot("28-meine-reservierungen") {
            MyReservationsContent(
                state =
                    LoadUiState(
                        data =
                            listOf(
                                ReservationGroupDto(
                                    ReservationGameDto("g1", "2026-12-13T09:00:00Z", "Waldgelände"),
                                    listOf(
                                        ReservationLineDto(
                                            "r1",
                                            ReservedItemDto("i1", "G-01", "M4 Mietwaffe", 1500),
                                            2,
                                            3000,
                                        ),
                                        ReservationLineDto("r2", ReservedItemDto("i3", "S-01", "Vollmaske", 0), 2, 0),
                                    ),
                                    3000,
                                ),
                                ReservationGroupDto(
                                    ReservationGameDto(
                                        "g2",
                                        "2026-12-20T09:00:00Z",
                                        "Halle Nord",
                                        reservationOpen = false,
                                    ),
                                    listOf(
                                        ReservationLineDto(
                                            "r3",
                                            ReservedItemDto("i1", "G-01", "M4 Mietwaffe", 1500),
                                            1,
                                            1500,
                                        ),
                                    ),
                                    1500,
                                ),
                            ),
                        loading = false,
                    ),
                action = ReserveActionState(),
                onBack = {},
                onRetry = {},
                onChange = { _, _, _, _ -> },
                onCancel = { _, _ -> },
                tokens = TokenChipState(4, {}),
            )
        }

    @Test
    fun packingList() =
        shoot("29-reservierungen-je-spiel") {
            PackingListContent(
                state =
                    PackingListUiState(
                        games =
                            listOf(
                                GameDto("g1", "2026-12-13T09:00:00Z", field, signedUpCount = 14),
                                GameDto("g2", "2026-12-20T09:00:00Z", field, signedUpCount = 6),
                            ),
                        gameId = "g1",
                        list =
                            PackingListDto(
                                ReservationGameDto("g1", "2026-12-13T09:00:00Z", "Waldgelände"),
                                listOf(
                                    PackingLineDto(
                                        ReservedItemDto("i1", "G-01", "M4 Mietwaffe", 1500),
                                        3,
                                        listOf(
                                            PackingMemberDto("r1", "m1", "Anna Berger", 2),
                                            PackingMemberDto("r2", "m2", "Ben Huber", 1),
                                        ),
                                    ),
                                    PackingLineDto(
                                        ReservedItemDto("i3", "S-01", "Vollmaske", 0),
                                        2,
                                        listOf(PackingMemberDto("r3", "m1", "Anna Berger", 2)),
                                    ),
                                ),
                                4500,
                            ),
                        loading = false,
                    ),
                onBack = {},
                onRetry = {},
                onSelectGame = {},
                onSave = { _, _, _, _ -> },
                onCancel = { _, _ -> },
                tokens = TokenChipState(4, {}),
            )
        }

    @Test
    fun packingListPerPerson() =
        shoot("30-reservierungen-pro-person") {
            PackingListContent(
                state =
                    PackingListUiState(
                        games =
                            listOf(
                                GameDto("g1", "2026-12-13T09:00:00Z", field, signedUpCount = 14),
                                GameDto("g2", "2026-12-20T09:00:00Z", field, signedUpCount = 6),
                            ),
                        gameId = "g1",
                        list =
                            PackingListDto(
                                ReservationGameDto("g1", "2026-12-13T09:00:00Z", "Waldgelände"),
                                listOf(
                                    PackingLineDto(
                                        ReservedItemDto("i1", "G-01", "M4 Mietwaffe", 1500),
                                        3,
                                        listOf(
                                            PackingMemberDto("r1", "m1", "Anna Berger", 2),
                                            PackingMemberDto("r2", "m2", "Ben Huber", 1),
                                        ),
                                    ),
                                    PackingLineDto(
                                        ReservedItemDto("i3", "S-01", "Vollmaske", 0),
                                        2,
                                        listOf(PackingMemberDto("r3", "m1", "Anna Berger", 2)),
                                    ),
                                ),
                                4500,
                            ),
                        loading = false,
                    ),
                onBack = {},
                onRetry = {},
                onSelectGame = {},
                initialByPerson = true,
                onSave = { _, _, _, _ -> },
                onCancel = { _, _ -> },
                tokens = TokenChipState(4, {}),
            )
        }

    @Test
    fun gameDay() =
        shoot("40-spieltag-ausgabe") {
            GameDayContent(
                state = LoadUiState(data = GameDaySamples.unlocked, loading = false),
                action = GameDayActionState(),
                isVorstand = true,
                onBack = {},
                onRetry = {},
                onUnlock = { _, _ -> },
                onSetPin = { _, _ -> },
                onReopen = {},
                tokens = TokenChipState(4, {}),
            )
        }

    @Test
    fun gameDayPin() =
        shootDialog("41-spieltag-pin") {
            PinDialog(
                title = R.string.gameday_unlock_title,
                text = R.string.gameday_unlock_text,
                confirmLabel = R.string.gameday_unlock_ok,
                saving = false,
                error = R.string.gameday_error_pin_wrong,
                onDismiss = {},
                onConfirm = {},
            )
        }

    @Test
    fun gameDayGameFee() =
        shootDialog("44-spieltag-spielgebuehr") {
            BorrowerDialog(
                borrower = GameDaySamples.carla,
                saving = false,
                error = null,
                callbacks = BorrowerCallbacks({}, { _, _ -> }, {}, { _, _ -> }),
                onDismiss = {},
            )
        }

    @Test
    fun gameDayBorrower() =
        shootDialog("42-spieltag-ausleiher") {
            BorrowerDialog(
                borrower = GameDaySamples.anna,
                saving = false,
                error = null,
                callbacks = BorrowerCallbacks({}, { _, _ -> }, {}, { _, _ -> }),
                onDismiss = {},
            )
        }

    @Test
    fun gameDayReturn() =
        shootDialog("43-spieltag-zuruecknehmen") {
            ReturnDialog(
                itemName = "M4 Mietwaffe",
                quantity = 2,
                saving = false,
                error = null,
                onDismiss = {},
                onConfirm = {},
            )
        }

    private val helfer =
        GameRolesDto(
            orga = listOf(RoleHolderDto("m1", "Anna Berger")),
            aufbau = listOf(RoleHolderDto("m1", "Anna Berger"), RoleHolderDto("m2", "Max Muster")),
        )
    private val pickerMembers =
        listOf(
            PickerMemberDto("m1", "Anna Berger"),
            PickerMemberDto("m2", "Max Muster"),
            PickerMemberDto("m3", "Vera Vorstand"),
        )

    @Test
    fun gameRoles() =
        shoot("46-helfer") {
            GameDetailContent(
                LoadUiState(data = games.first().copy(roles = helfer, rolesEditable = true), loading = false),
                onBack = {},
                onRetry = {},
                tokens = TokenChipState(4, {}),
                roles = RolesUi(RolesUiState(members = pickerMembers), {}, { _, _, _ -> }, {}),
            )
        }

    @Test
    fun gameRolePicker() =
        shootDialog("47-helfer-auswahl") {
            RolePickerDialog(
                role = GameRole.AUFBAU,
                current = helfer.aufbau,
                state = RolesUiState(members = pickerMembers),
                onDismiss = {},
                onSave = {},
            )
        }

    private val financeBookings =
        listOf(
            FinanceBookingDto(
                "f1",
                "INCOME",
                "BARKASSE",
                amountCents = 18000,
                bookedOn = "2026-12-14",
                categoryName = "Spielgebühr",
                note = "Spieltag 14.12.2026",
            ),
            FinanceBookingDto(
                "f2",
                "EXPENSE",
                "VEREINSKONTO",
                amountCents = 25000,
                bookedOn = "2026-12-10",
                categoryName = "Spielfeldmiete",
            ),
            FinanceBookingDto("f3", "TRANSFER", "BARKASSE", "VEREINSKONTO", 10000, "2026-12-08"),
            FinanceBookingDto(
                "f4",
                "EXPENSE",
                "BARKASSE",
                amountCents = 1250,
                bookedOn = "2026-12-05",
                categoryName = "Verpflegung",
                cancelledAt = "2026-12-06T09:00:00Z",
                cancelledByName = "Karl Kassa",
            ),
        )

    @Test
    fun finances() =
        shoot("48-finanzen") {
            FinancesContent(
                FinancesUiState(
                    filter = FinanceFilter(kind = "INCOME"),
                    data =
                        FinancesData(
                            FinanceSummaryDto(FinanceBalancesDto(124550, -2300), 18000, 25000),
                            financeBookings,
                            listOf(FinanceCategoryDto("c1", "INCOME", "Spielgebühr", 1, true, "GAME_FEE")),
                        ),
                    loading = false,
                ),
                onBack = {},
                onRetry = {},
                onFilter = {},
                tokens = TokenChipState(4, {}),
                currentMonth = java.time.YearMonth.of(2026, 12),
            )
        }

    @Test
    fun bookingForm() =
        shoot("49-buchung") {
            BookingFormContent(
                BookingFormUiState(
                    today = java.time.LocalDate.of(2026, 12, 13),
                    input =
                        BookingInput(
                            kind = "EXPENSE",
                            account = "BARKASSE",
                            amount = "45,80",
                            date = java.time.LocalDate.of(2026, 12, 12),
                            categoryId = "e1",
                            note = "Getränke Spieltag",
                        ),
                    categories = listOf(FinanceCategoryDto("e1", "EXPENSE", "Verpflegung", 4, true)),
                    loaded = true,
                ),
                onBack = {},
                onChange = {},
                onSave = {},
                onRetry = {},
                tokens = TokenChipState(4, {}),
            )
        }

    @Test
    fun gameDayIncome() =
        shoot("50-spieltag-einnahmen") {
            FinancesContent(
                FinancesUiState(
                    data =
                        FinancesData(
                            FinanceSummaryDto(FinanceBalancesDto(124550, 8000), 18000, 25000),
                            financeBookings.drop(1),
                            emptyList(),
                            listOf(GameDaySuggestionDto("g1", "2026-12-14T09:00:00Z", "Waldfeld", 18000, 6500)),
                        ),
                    loading = false,
                ),
                onBack = {},
                onRetry = {},
                onFilter = {},
                tokens = TokenChipState(4, {}),
                actions = FinanceActions({}, {}, { _, _ -> }),
                currentMonth = java.time.YearMonth.of(2026, 12),
            )
        }

    @Test
    fun gameDaySplit() =
        shootDialog("52-spieltag-aufteilen") {
            GameDaySplitDialog(
                GameDaySuggestionDto("g1", "2026-12-14T09:00:00Z", "Waldfeld", 18000, 6500),
                onDismiss = {},
                onBook = {},
            )
        }

    @Test
    fun gameDayPayers() =
        shootDialog("53-wer-hat-bezahlt") {
            GameDayPayersDialog(
                PayersView(
                    "g1",
                    "14.12.2026",
                    listOf(
                        GameDayPayerDto("m1", "Bert Borger", 3000, 4500),
                        GameDayPayerDto("m2", "Clara Clever", 1500, 0),
                        GameDayPayerDto("m3", "Dora Dunkel", 1500, 2000),
                    ),
                ),
                onDismiss = {},
            )
        }

    @Test
    fun financeCategories() =
        shoot("51-finanz-kategorien") {
            FinanceCategoriesContent(
                state =
                    FinanceCategoriesUiState(
                        categories =
                            listOf(
                                FinanceCategoryDto("i1", "INCOME", "Mitgliedsbeitrag", 1, true, inUse = true),
                                FinanceCategoryDto("i2", "INCOME", "Spielgebühr", 2, true, "GAME_FEE"),
                                FinanceCategoryDto("i3", "INCOME", "Leihgebühr", 3, true, "LENDING_FEE"),
                                FinanceCategoryDto("i4", "INCOME", "Spende", 4, false),
                            ),
                        loading = false,
                    ),
                onBack = {},
                onType = {},
                actions = FinanceCategoryActions({ true }, { _, _ -> true }, { _, _ -> }, { _, _ -> }, {}),
                tokens = TokenChipState(4, {}),
            )
        }

    @Test
    fun homeGast() =
        shoot("54-start-gast") {
            HomeContent(
                me =
                    me.copy(
                        displayName = "Gina",
                        roles = listOf("GAST"),
                        permissions = listOf("profile.own", "calendar.read", "inventory.reserve"),
                    ),
                onOpen = {},
            )
        }

    @Test
    fun redeemGuest() =
        shoot("55-gast-code-einloesen") {
            RedeemContent(
                RedeemUiState(guest = true, name = "Gina Gast", code = "G7HX2KQM", email = "gina@example.org"),
                {},
                {},
                {},
                {},
                {},
                {},
            )
        }

    @Test
    fun guestCodes() =
        shootDialog("56-gast-codes") {
            GuestCodesDialog(
                codes =
                    listOf(
                        GuestCodeDto(
                            "c1",
                            maxUses = 20,
                            usedCount = 3,
                            expiresAt = "2027-01-31T10:00:00Z",
                            active = true,
                        ),
                        GuestCodeDto(
                            "c2",
                            maxUses = 5,
                            usedCount = 5,
                            expiresAt = "2026-12-20T10:00:00Z",
                            active = false,
                        ),
                    ),
                busy = false,
                error = null,
                onCreate = { _, _ -> true },
                onRevoke = {},
                onDismiss = {},
            )
        }

    private val sampleLegal =
        LegalOverviewDto(
            listOf(
                LegalDocumentDto(
                    "AGB",
                    LegalVersionDto(
                        "a1",
                        "AGB",
                        "# Teilnahme\n- Mindestalter 18 Jahre\n- Schutzbrille ist Pflicht\n# Haftung\nBeispieltext des Vereins.",
                        "2026-12-15T10:00:00Z",
                    ),
                ),
                LegalDocumentDto(
                    "DATENSCHUTZ",
                    LegalVersionDto("d1", "DATENSCHUTZ", "# Daten\nBeispieltext des Vereins.", "2026-12-15T10:00:00Z"),
                ),
                LegalDocumentDto("IMPRESSUM", null),
            ),
            acceptanceRequired = true,
        )

    @Test
    fun legal() =
        shoot("57-rechtliches") {
            LegalContent(
                state =
                    LegalUiState(
                        overview = sampleLegal,
                        stats = LegalStatsDto(41, 23, emptyList()),
                        loading = false,
                    ),
                onBack = {},
                onPublish = { _, _, _ -> },
            )
        }

    @Test
    fun termsAccept() =
        shootDialog("58-agb-akzeptieren") {
            TermsAcceptDialog(TermsUi(sampleLegal, busy = false, error = null) { }, onDismiss = {}, onAccepted = {})
        }

    @Test
    fun legalEdit() =
        shootDialog("59-rechtliches-bearbeiten") {
            LegalEditDialog(
                doc = LegalDoc.AGB,
                initial = sampleLegal.current("AGB")!!.text,
                busy = false,
                error = null,
                onDismiss = {},
                onPublish = {},
            )
        }

    private val agendaSample =
        listOf(
            AgendaItemDto(
                AgendaItemDto.TYPE_EVENT,
                "e1",
                "2026-12-12T18:00:00Z",
                "2026-12-12T20:00:00Z",
                title = "Jahreshauptversammlung",
                kind = "VERSAMMLUNG",
                color = "BLUE",
                place = "Vereinsheim",
            ),
            AgendaItemDto(AgendaItemDto.TYPE_GAME, "g1", "2026-12-14T09:00:00Z", fieldName = "Waldgelände"),
            AgendaItemDto(
                AgendaItemDto.TYPE_EVENT,
                "e2",
                "2026-12-18T17:00:00Z",
                title = "Weihnachtsfeier",
                kind = "FEIER",
                color = "YELLOW",
            ),
            AgendaItemDto(
                AgendaItemDto.TYPE_EVENT,
                "e3",
                "2026-12-21T18:30:00Z",
                title = "Vorstandssitzung",
                kind = "SITZUNG",
                color = "PURPLE",
                vorstandOnly = true,
            ),
        )

    @Test
    fun homeWithCalendar() =
        shoot("60-start-vereinskalender") {
            HomeContent(
                me = me,
                onOpen = {},
                tokens = TokenChipState(25, {}),
                calendar =
                    MonthCalendarUi(
                        state =
                            MonthCalendarUiState(
                                month = java.time.YearMonth.of(2026, 12),
                                items = LoadUiState(data = agendaSample, loading = false),
                            ),
                        onPrevious = {},
                        onNext = {},
                        onOpenItem = {},
                        onOpenAll = {},
                    ),
            )
        }

    @Test
    fun clubCalendar() =
        shoot("61-vereinskalender") {
            ClubCalendarContent(
                state = ClubListUiState(items = LoadUiState(data = agendaSample, loading = false)),
                onBack = {},
                onRetry = {},
                onShowPast = {},
                onOpenItem = {},
                onNewEvent = {},
            )
        }

    private val sampleEvent =
        ClubEventDto(
            "e1",
            "Jahreshauptversammlung",
            "VERSAMMLUNG",
            "BLUE",
            "2026-12-12T18:00:00Z",
            "2026-12-12T20:00:00Z",
            place = "Vereinsheim, Hauptstraße 1",
            description = "Tagesordnung: Berichte, Kassabericht, Neuwahl des Vorstands.",
        )

    @Test
    fun clubEvent() =
        shoot("62-termin") {
            ClubEventDetailContent(LoadUiState(data = sampleEvent, loading = false), onBack = {}, onRetry = {})
        }

    @Test
    fun clubEventForm() =
        shoot("63-termin-formular") {
            ClubEventFormContent(
                state =
                    ClubEventFormUiState(
                        isEdit = true,
                        input = ClubEventInput.from(sampleEvent).withKind(ClubKind.VERSAMMLUNG),
                    ),
                onBack = {},
                onChange = {},
                onSave = {},
                onDelete = {},
            )
        }

    private val samplePosts =
        listOf(
            AnnouncementDto(
                id = "p1",
                title = "Neue Platzregeln",
                body =
                    "Ab Jänner gilt auf allen Feldern Augenschutz ab dem Parkplatz. " +
                        "Details: https://cpa.example/regeln",
                audience = listOf("MITGLIED", "GAST"),
                pinned = true,
                visibleUntil = "2027-01-31",
                authorName = "Benji",
                createdAt = "2026-12-20T18:00:00Z",
            ),
            AnnouncementDto(
                id = "p2",
                title = "Weihnachtsfeier",
                body = "Wir treffen uns am 27.12. ab 18 Uhr im Vereinslokal. Bitte bis 24.12. zusagen.",
                audience = listOf("MITGLIED"),
                visibleUntil = "2026-12-27",
                authorName = "Benji",
                createdAt = "2026-12-22T09:00:00Z",
                isNew = true,
            ),
            AnnouncementDto(
                id = "p3",
                title = "Kassaprüfung",
                body = "Belege bitte bis Monatsende abgeben.",
                audience = listOf("KASSENWART"),
                visibleUntil = "2026-12-15",
                authorName = "Benji",
                createdAt = "2026-12-01T09:00:00Z",
                expired = true,
            ),
        )

    @Test
    fun homeWithNewAnnouncements() =
        shoot("64-start-informationen") {
            HomeContent(me = me, onOpen = {}, tokens = TokenChipState(25, {}), newAnnouncements = 2)
        }

    @Test
    fun announcements() =
        shoot("65-informationen") {
            AnnouncementsContent(
                state = AnnouncementsUiState(items = samplePosts),
                onBack = {},
                onRetry = {},
                onLoadMore = {},
                onOpen = {},
                showAudience = true,
                onNewPost = {},
            )
        }

    @Test
    fun announcement() =
        shoot("66-information") {
            AnnouncementDetailContent(
                state = LoadUiState(data = samplePosts.first()),
                onBack = {},
                onRetry = {},
                showAudience = true,
            )
        }

    @Test
    fun announcementForm() =
        shoot("67-information-formular") {
            AnnouncementFormContent(
                state = AnnouncementFormUiState(isEdit = true, input = AnnouncementInput.from(samplePosts.first())),
                onBack = {},
                onChange = {},
                onSave = {},
                onDelete = {},
            )
        }

    @Test
    fun dashboard() =
        shoot("68-dashboard") {
            DashboardContent(
                state = YearUiState(2026, 2026, data = sampleDashboard(), loading = false),
                onBack = {},
                onYear = {},
                onRetry = {},
                onOpen = {},
            )
        }

    @Test
    fun dashboardBelow() {
        compose.setContent {
            CpaVereinTheme {
                DashboardContent(
                    state = YearUiState(2026, 2026, data = sampleDashboard(), loading = false),
                    onBack = {},
                    onYear = {},
                    onRetry = {},
                    onOpen = {},
                    hidden = setOf("finances"),
                )
            }
        }
        compose.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_members"))
        compose.waitForIdle()
        save("69-dashboard-unten", compose.onRoot().captureToImage().asAndroidBitmap())
    }
}
