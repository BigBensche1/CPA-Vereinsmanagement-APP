package de.cpa.verein.feature.gameday

import de.cpa.verein.core.network.BorrowerDto
import de.cpa.verein.core.network.BorrowerItemDto
import de.cpa.verein.core.network.BorrowerLendingDto
import de.cpa.verein.core.network.GameDayDto
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.core.network.GameFeeDto
import de.cpa.verein.core.network.GameFieldDto
import de.cpa.verein.core.network.PaidDto
import de.cpa.verein.core.network.ReturnedDto
import de.cpa.verein.core.network.SignupMemberDto

/** Game-day test data: a game on 13.12.2026, two borrowers. */
object GameDaySamples {
    val game = GameDto("g1", "2026-12-13T09:00:00Z", GameFieldDto("f1", "Waldgelände", "Waldweg 1"), signedUpCount = 14)

    val anna =
        BorrowerDto(
            memberId = "m1",
            displayName = "Anna Berger",
            items =
                listOf(
                    BorrowerItemDto(
                        "i1",
                        "G-01",
                        "M4 Mietwaffe",
                        1500,
                        reserved = 2,
                        lendings = listOf(BorrowerLendingDto("l1", 2, "2026-12-13T08:00:00Z")),
                        reservationId = "r1",
                        owed = 2,
                        feeCents = 3000,
                    ),
                    BorrowerItemDto(
                        "i3",
                        "S-01",
                        "Vollmaske",
                        0,
                        reserved = 1,
                        lendings = emptyList(),
                        reservationId = "r2",
                        owed = 1,
                    ),
                ),
            feeCents = 3000,
        )

    val ben =
        BorrowerDto(
            memberId = "m2",
            displayName = "Ben Huber",
            items =
                listOf(
                    BorrowerItemDto(
                        "i1",
                        "G-01",
                        "M4 Mietwaffe",
                        1500,
                        reserved = 1,
                        lendings =
                            listOf(
                                BorrowerLendingDto(
                                    "l2",
                                    1,
                                    "2026-12-13T08:10:00Z",
                                    ReturnedDto(1, 0, 0, "2026-12-13T16:00:00Z"),
                                ),
                            ),
                        reservationId = "r3",
                        owed = 1,
                        feeCents = 1500,
                        paid = PaidDto(1500, "2026-12-13T08:11:00Z", "Hanna Helfer"),
                    ),
                ),
            feeCents = 1500,
            paid = PaidDto(1500, "2026-12-13T08:11:00Z", "Hanna Helfer"),
            status = "done",
        )

    /** Signed up with 2 guests, no gear: only the game fee. */
    val carla =
        BorrowerDto(
            memberId = "m3",
            displayName = "Carla Wimmer",
            items = emptyList(),
            feeCents = 4500,
            gameFee = GameFeeDto(persons = 3, priceCents = 1500, feeCents = 4500),
        )

    /** As a member without the PIN sees it on the game day. */
    val locked =
        GameDayDto(
            game = game,
            isGameDay = true,
            closed = false,
            closesAt = "2026-12-14T23:00:00Z",
            pinSet = true,
            unlocked = false,
        )

    /** After unlocking (or as Vorstand). */
    val unlocked =
        locked.copy(
            unlocked = true,
            pinSetBy = "Benji",
            pinSetAt = "2026-12-12T15:04:00Z",
            borrowers = listOf(anna, carla, ben),
            signedUp = listOf(SignupMemberDto("m1", "Anna Berger"), SignupMemberDto("m2", "Ben Huber")),
        )
}
