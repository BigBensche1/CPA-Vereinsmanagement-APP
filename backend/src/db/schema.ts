import { sql } from "drizzle-orm";
import {
  boolean,
  check,
  customType,
  date,
  index,
  integer,
  numeric,
  pgEnum,
  pgTable,
  primaryKey,
  type AnyPgColumn,
  text,
  timestamp,
  unique,
  uuid,
} from "drizzle-orm/pg-core";

const citext = customType<{ data: string }>({ dataType: () => "citext" });

export const roleEnum = pgEnum("role", ["MITGLIED", "KASSENWART", "VORSTAND", "GAST"]);
export const memberStatusEnum = pgEnum("member_status", ["invited", "active", "deactivated"]);
export const accessCodeKindEnum = pgEnum("access_code_kind", ["invite", "reset"]);
export const pointsModeEnum = pgEnum("points_mode", ["NONE", "FLAT", "PER_HOUR"]);
export const tokenBookingKindEnum = pgEnum("token_booking_kind", ["spend", "bonus", "correction"]);
export const financeCategoryTypeEnum = pgEnum("finance_category_type", ["INCOME", "EXPENSE"]);
export const clubEventKindEnum = pgEnum("club_event_kind", [
  "VERSAMMLUNG",
  "SITZUNG",
  "FEIER",
  "TRAINING",
  "SONSTIGES",
]);
/** Palette keys for the calendar marker (SPEC-club-calendar); the app maps them to colours. */
export const clubEventColorEnum = pgEnum("club_event_color", [
  "RED",
  "ORANGE",
  "YELLOW",
  "GREEN",
  "TEAL",
  "BLUE",
  "PURPLE",
  "GREY",
]);
export const legalDocEnum = pgEnum("legal_doc", ["AGB", "DATENSCHUTZ", "IMPRESSUM"]);
export const financeAccountEnum = pgEnum("finance_account", ["VEREINSKONTO", "BARKASSE"]);
export const financeBookingKindEnum = pgEnum("finance_booking_kind", [
  "INCOME",
  "EXPENSE",
  "TRANSFER",
  "OPENING",
]);

const timestamps = {
  createdAt: timestamp("created_at", { withTimezone: true }).notNull().defaultNow(),
  updatedAt: timestamp("updated_at", { withTimezone: true })
    .notNull()
    .defaultNow()
    .$onUpdate(() => new Date()),
};

export const members = pgTable(
  "members",
  {
    id: uuid("id").primaryKey().defaultRandom(),
    email: citext("email").notNull().unique(),
    displayName: text("display_name").notNull(),
    passwordHash: text("password_hash"),
    status: memberStatusEnum("status").notNull().default("invited"),
    /** "Angeworben von": the member who gets the recruiting points (SPEC-token-points). */
    recruitedBy: uuid("recruited_by").references((): AnyPgColumn => members.id, {
      onDelete: "set null",
    }),
    ...timestamps,
  },
  (t) => [check("members_recruited_by_check", sql`${t.recruitedBy} <> ${t.id}`)],
);

export const memberRoles = pgTable(
  "member_roles",
  {
    memberId: uuid("member_id")
      .notNull()
      .references(() => members.id, { onDelete: "cascade" }),
    role: roleEnum("role").notNull(),
  },
  (t) => [primaryKey({ columns: [t.memberId, t.role] })],
);

export const accessCodes = pgTable(
  "access_codes",
  {
    id: uuid("id").primaryKey().defaultRandom(),
    memberId: uuid("member_id")
      .notNull()
      .references(() => members.id, { onDelete: "cascade" }),
    kind: accessCodeKindEnum("kind").notNull(),
    codeHash: text("code_hash").notNull().unique(),
    expiresAt: timestamp("expires_at", { withTimezone: true }).notNull(),
    usedAt: timestamp("used_at", { withTimezone: true }),
    createdBy: uuid("created_by").references(() => members.id, { onDelete: "set null" }),
    createdAt: timestamp("created_at", { withTimezone: true }).notNull().defaultNow(),
  },
  (t) => [index("access_codes_member_idx").on(t.memberId)],
);

/**
 * Multi-use guest codes (SPEC-guest-role): each redeem creates a new member with role GAST, until
 * `maxUses` is reached, the code expires or the Vorstand ends it. Only the hash is stored.
 */
export const guestCodes = pgTable(
  "guest_codes",
  {
    id: uuid("id").primaryKey().defaultRandom(),
    codeHash: text("code_hash").notNull().unique(),
    maxUses: integer("max_uses").notNull(),
    usedCount: integer("used_count").notNull().default(0),
    expiresAt: timestamp("expires_at", { withTimezone: true }).notNull(),
    revokedAt: timestamp("revoked_at", { withTimezone: true }),
    createdBy: uuid("created_by").references(() => members.id, { onDelete: "set null" }),
    createdAt: timestamp("created_at", { withTimezone: true }).notNull().defaultNow(),
  },
  (t) => [
    check("guest_codes_max_uses_check", sql`${t.maxUses} between 1 and 100`),
    check("guest_codes_used_count_check", sql`${t.usedCount} between 0 and ${t.maxUses}`),
  ],
);

export const refreshTokens = pgTable(
  "refresh_tokens",
  {
    id: uuid("id").primaryKey().defaultRandom(),
    memberId: uuid("member_id")
      .notNull()
      .references(() => members.id, { onDelete: "cascade" }),
    tokenHash: text("token_hash").notNull().unique(),
    expiresAt: timestamp("expires_at", { withTimezone: true }).notNull(),
    revokedAt: timestamp("revoked_at", { withTimezone: true }),
    /** True when revoked because it was exchanged for a new token; only then is reuse theft. */
    rotated: boolean("rotated").notNull().default(false),
    createdAt: timestamp("created_at", { withTimezone: true }).notNull().defaultNow(),
  },
  (t) => [index("refresh_tokens_member_idx").on(t.memberId)],
);

export const loginAttempts = pgTable(
  "login_attempts",
  {
    id: uuid("id").primaryKey().defaultRandom(),
    email: citext("email").notNull(),
    success: boolean("success").notNull(),
    attemptedAt: timestamp("attempted_at", { withTimezone: true })
      .notNull()
      .default(sql`now()`),
  },
  (t) => [index("login_attempts_email_time_idx").on(t.email, t.attemptedAt)],
);

/** Activities members can pick for a time entry; maintained by the Vorstand (SPEC-time-tracking). */
export const timeActivities = pgTable(
  "time_activities",
  {
    id: uuid("id").primaryKey().defaultRandom(),
    name: citext("name").notNull().unique(),
    noteRequired: boolean("note_required").notNull().default(false),
    active: boolean("active").notNull().default(true),
    sortOrder: integer("sort_order").notNull(),
    /** Points per entry (FLAT) or per hour (PER_HOUR), in thousandths (SPEC-token-points). */
    pointsMode: pointsModeEnum("points_mode").notNull().default("NONE"),
    pointsMilli: integer("points_milli").notNull().default(0),
    /** FLAT only: an entry gives the points only from this many minutes on. */
    minMinutes: integer("min_minutes"),
    ...timestamps,
  },
  (t) => [
    check("time_activities_points_check", sql`${t.pointsMilli} between 0 and 1000000`),
    check("time_activities_min_minutes_check", sql`${t.minMinutes} between 15 and 1440`),
  ],
);

/** One-row settings for earning tokens (SPEC-token-points). */
export const tokenSettings = pgTable(
  "token_settings",
  {
    id: boolean("id").primaryKey().default(true),
    recruitPointsMilli: integer("recruit_points_milli").notNull().default(5000),
  },
  (t) => [
    check("token_settings_single_row", sql`${t.id}`),
    check("token_settings_recruit_check", sql`${t.recruitPointsMilli} between 0 and 1000000`),
  ],
);

export const timeEntries = pgTable(
  "time_entries",
  {
    id: uuid("id").primaryKey().defaultRandom(),
    memberId: uuid("member_id")
      .notNull()
      .references(() => members.id, { onDelete: "cascade" }),
    /** Calendar day in Europe/Vienna, as "YYYY-MM-DD". */
    workDate: date("work_date", { mode: "string" }).notNull(),
    minutes: integer("minutes").notNull(),
    activityId: uuid("activity_id")
      .notNull()
      .references(() => timeActivities.id, { onDelete: "restrict" }),
    note: text("note"),
    createdBy: uuid("created_by").references(() => members.id, { onDelete: "set null" }),
    updatedBy: uuid("updated_by").references(() => members.id, { onDelete: "set null" }),
    ...timestamps,
  },
  (t) => [
    index("time_entries_member_date_idx").on(t.memberId, t.workDate),
    check(
      "time_entries_minutes_check",
      sql`${t.minutes} between 15 and 1440 and ${t.minutes} % 15 = 0`,
    ),
    check("time_entries_note_length_check", sql`char_length(${t.note}) <= 500`),
  ],
);

/**
 * CPA Token ledger (SPEC-cpa-tokens). Earned tokens are computed from time_entries and never
 * stored; bookings are never deleted, only cancelled.
 */
export const tokenBookings = pgTable(
  "token_bookings",
  {
    id: uuid("id").primaryKey().defaultRandom(),
    memberId: uuid("member_id")
      .notNull()
      .references(() => members.id, { onDelete: "cascade" }),
    kind: tokenBookingKindEnum("kind").notNull(),
    /** Signed: spend < 0, bonus > 0, correction either way. */
    amount: integer("amount").notNull(),
    reason: text("reason").notNull(),
    createdBy: uuid("created_by").references(() => members.id, { onDelete: "set null" }),
    createdAt: timestamp("created_at", { withTimezone: true }).notNull().defaultNow(),
    cancelledAt: timestamp("cancelled_at", { withTimezone: true }),
    cancelledBy: uuid("cancelled_by").references(() => members.id, { onDelete: "set null" }),
  },
  (t) => [
    index("token_bookings_member_idx").on(t.memberId),
    check(
      "token_bookings_amount_check",
      sql`${t.amount} <> 0 and abs(${t.amount}) <= 10000 and (${t.kind} <> 'spend' or ${t.amount} < 0) and (${t.kind} <> 'bonus' or ${t.amount} > 0)`,
    ),
    check("token_bookings_reason_check", sql`char_length(${t.reason}) between 1 and 200`),
  ],
);

/** Playing fields for games (SPEC-calendar), maintained by the Vorstand. */
export const fields = pgTable("fields", {
  id: uuid("id").primaryKey().defaultRandom(),
  name: citext("name").notNull().unique(),
  address: text("address").notNull(),
  notes: text("notes"),
  active: boolean("active").notNull().default(true),
  ...timestamps,
});

/** Planned Airsoft games (Spielkalender). */
export const games = pgTable(
  "games",
  {
    id: uuid("id").primaryKey().defaultRandom(),
    fieldId: uuid("field_id")
      .notNull()
      .references(() => fields.id, { onDelete: "restrict" }),
    startsAt: timestamp("starts_at", { withTimezone: true }).notNull(),
    endsAt: timestamp("ends_at", { withTimezone: true }),
    priceCents: integer("price_cents"),
    maxPlayers: integer("max_players"),
    signupDeadline: timestamp("signup_deadline", { withTimezone: true }),
    notes: text("notes"),
    cancelledAt: timestamp("cancelled_at", { withTimezone: true }),
    createdBy: uuid("created_by").references(() => members.id, { onDelete: "set null" }),
    ...timestamps,
  },
  (t) => [
    index("games_starts_at_idx").on(t.startsAt),
    check("games_price_check", sql`${t.priceCents} between 0 and 99999`),
    check("games_max_players_check", sql`${t.maxPlayers} between 1 and 500`),
    check("games_notes_length_check", sql`char_length(${t.notes}) <= 1000`),
    check("games_ends_after_start_check", sql`${t.endsAt} > ${t.startsAt}`),
    check("games_deadline_check", sql`${t.signupDeadline} <= ${t.startsAt}`),
  ],
);

/** A member's sign-up for a game, with the number of guests they bring. */
export const gameSignups = pgTable(
  "game_signups",
  {
    gameId: uuid("game_id")
      .notNull()
      .references(() => games.id, { onDelete: "cascade" }),
    memberId: uuid("member_id")
      .notNull()
      .references(() => members.id, { onDelete: "cascade" }),
    guests: integer("guests").notNull().default(0),
    createdBy: uuid("created_by").references(() => members.id, { onDelete: "set null" }),
    ...timestamps,
  },
  (t) => [
    primaryKey({ columns: [t.gameId, t.memberId] }),
    check("game_signups_guests_check", sql`${t.guests} between 0 and 10`),
  ],
);

/** Stock categories (SPEC-inventory), maintained by the Vorstand; weapon categories allow joule. */
export const inventoryCategories = pgTable(
  "inventory_categories",
  {
    id: uuid("id").primaryKey().defaultRandom(),
    name: citext("name").notNull().unique(),
    isWeapon: boolean("is_weapon").notNull().default(false),
    sortOrder: integer("sort_order").notNull(),
    active: boolean("active").notNull().default(true),
    ...timestamps,
  },
  (t) => [check("inventory_categories_name_check", sql`char_length(${t.name}) between 1 and 40`)],
);

/**
 * Stock items. Quantities are kept per status; the total is their sum and never stored.
 * Reserved and deducted are set by the later reservation and game-day specs.
 */
export const inventoryItems = pgTable(
  "inventory_items",
  {
    id: uuid("id").primaryKey().defaultRandom(),
    categoryId: uuid("category_id")
      .notNull()
      .references(() => inventoryCategories.id, { onDelete: "restrict" }),
    itemNo: citext("item_no").notNull().unique(),
    name: text("name").notNull(),
    joule: numeric("joule", { precision: 4, scale: 2, mode: "number" }),
    valueCents: integer("value_cents").notNull(),
    lendingPriceCents: integer("lending_price_cents").notNull().default(0),
    notes: text("notes"),
    qtyInStock: integer("qty_in_stock").notNull(),
    qtyInternal: integer("qty_internal").notNull().default(0),
    qtyReserved: integer("qty_reserved").notNull().default(0),
    qtyDeducted: integer("qty_deducted").notNull().default(0),
    archivedAt: timestamp("archived_at", { withTimezone: true }),
    createdBy: uuid("created_by").references(() => members.id, { onDelete: "set null" }),
    ...timestamps,
  },
  (t) => [
    index("inventory_items_category_idx").on(t.categoryId),
    check("inventory_items_item_no_check", sql`char_length(${t.itemNo}) between 1 and 20`),
    check("inventory_items_name_check", sql`char_length(${t.name}) between 1 and 80`),
    check("inventory_items_notes_check", sql`char_length(${t.notes}) <= 1000`),
    check("inventory_items_joule_check", sql`${t.joule} >= 0`),
    check("inventory_items_value_check", sql`${t.valueCents} between 0 and 9999999`),
    check("inventory_items_lending_check", sql`${t.lendingPriceCents} between 0 and 9999999`),
    check(
      "inventory_items_qty_check",
      sql`${t.qtyInStock} >= 0 and ${t.qtyInternal} >= 0 and ${t.qtyReserved} >= 0 and ${t.qtyDeducted} >= 0 and (${t.qtyInStock} + ${t.qtyInternal} + ${t.qtyReserved} + ${t.qtyDeducted} >= 1 or ${t.archivedAt} is not null)`,
    ),
  ],
);

/**
 * Equipment reservations (SPEC-reservations): a member reserves units of an item for one game, for
 * themselves and their guests. Free units per game are computed (In Stock minus that game's
 * reservations); the item counters are not touched until the game day hands units out.
 */
export const inventoryReservations = pgTable(
  "inventory_reservations",
  {
    id: uuid("id").primaryKey().defaultRandom(),
    gameId: uuid("game_id")
      .notNull()
      .references(() => games.id, { onDelete: "cascade" }),
    itemId: uuid("item_id")
      .notNull()
      .references(() => inventoryItems.id, { onDelete: "restrict" }),
    memberId: uuid("member_id")
      .notNull()
      .references(() => members.id, { onDelete: "cascade" }),
    quantity: integer("quantity").notNull(),
    createdBy: uuid("created_by").references(() => members.id, { onDelete: "set null" }),
    ...timestamps,
  },
  (t) => [
    unique("inventory_reservations_game_item_member_unique").on(t.gameId, t.itemId, t.memberId),
    index("inventory_reservations_item_idx").on(t.itemId),
    index("inventory_reservations_member_idx").on(t.memberId),
    check("inventory_reservations_quantity_check", sql`${t.quantity} between 1 and 9999`),
  ],
);

/**
 * Game day of one game (SPEC-game-day): the day PIN the Vorstand set (hash only, with who set it and
 * when) and whether the day was closed. A game day also counts as closed from the end of the day
 * after the game (or after a reopen), computed in src/gameday/service.ts.
 */
export const gameDays = pgTable("game_days", {
  gameId: uuid("game_id")
    .primaryKey()
    .references(() => games.id, { onDelete: "cascade" }),
  pinHash: text("pin_hash"),
  pinSetBy: uuid("pin_set_by").references(() => members.id, { onDelete: "set null" }),
  pinSetAt: timestamp("pin_set_at", { withTimezone: true }),
  closedAt: timestamp("closed_at", { withTimezone: true }),
  closedBy: uuid("closed_by").references(() => members.id, { onDelete: "set null" }),
  reopenedAt: timestamp("reopened_at", { withTimezone: true }),
  ...timestamps,
});

/** A member's PIN unlock for a game day (`grantedAt`), and their wrong tries and lock-out. */
export const gameDayAccess = pgTable(
  "game_day_access",
  {
    gameId: uuid("game_id")
      .notNull()
      .references(() => gameDays.gameId, { onDelete: "cascade" }),
    memberId: uuid("member_id")
      .notNull()
      .references(() => members.id, { onDelete: "cascade" }),
    grantedAt: timestamp("granted_at", { withTimezone: true }),
    failedTries: integer("failed_tries").notNull().default(0),
    lockedUntil: timestamp("locked_until", { withTimezone: true }),
    ...timestamps,
  },
  (t) => [primaryKey({ columns: [t.gameId, t.memberId] })],
);

/**
 * Gear handed out on a game day and its return (SPEC-game-day): Zurück goes back to In Stock,
 * Reparatur to Internal, Verloren leaves the stock.
 */
export const inventoryLendings = pgTable(
  "inventory_lendings",
  {
    id: uuid("id").primaryKey().defaultRandom(),
    gameId: uuid("game_id")
      .notNull()
      .references(() => games.id, { onDelete: "restrict" }),
    memberId: uuid("member_id")
      .notNull()
      .references(() => members.id, { onDelete: "restrict" }),
    itemId: uuid("item_id")
      .notNull()
      .references(() => inventoryItems.id, { onDelete: "restrict" }),
    reservationId: uuid("reservation_id").references(() => inventoryReservations.id, {
      onDelete: "set null",
    }),
    quantity: integer("quantity").notNull(),
    handedOutBy: uuid("handed_out_by").references(() => members.id, { onDelete: "set null" }),
    handedOutAt: timestamp("handed_out_at", { withTimezone: true }).notNull().defaultNow(),
    returnedQty: integer("returned_qty"),
    repairQty: integer("repair_qty"),
    lostQty: integer("lost_qty"),
    returnedBy: uuid("returned_by").references(() => members.id, { onDelete: "set null" }),
    returnedAt: timestamp("returned_at", { withTimezone: true }),
    ...timestamps,
  },
  (t) => [
    index("inventory_lendings_game_idx").on(t.gameId),
    index("inventory_lendings_item_idx").on(t.itemId),
    check("inventory_lendings_quantity_check", sql`${t.quantity} between 1 and 9999`),
    check(
      "inventory_lendings_return_check",
      sql`${t.returnedAt} is null or (${t.returnedQty} >= 0 and ${t.repairQty} >= 0 and ${t.lostQty} >= 0 and ${t.returnedQty} + ${t.repairQty} + ${t.lostQty} = ${t.quantity})`,
    ),
  ],
);

/**
 * "bezahlt" per borrower, game day and item (SPEC-game-day decision 4): the quantity and fee at tick
 * time, for later finances. A line counts as paid while the paid quantity covers what is owed
 * (the reservation, or more if more was handed out).
 */
export const gameDayItemPayments = pgTable(
  "game_day_item_payments",
  {
    gameId: uuid("game_id")
      .notNull()
      .references(() => games.id, { onDelete: "restrict" }),
    memberId: uuid("member_id")
      .notNull()
      .references(() => members.id, { onDelete: "restrict" }),
    itemId: uuid("item_id")
      .notNull()
      .references(() => inventoryItems.id, { onDelete: "restrict" }),
    quantity: integer("quantity").notNull(),
    amountCents: integer("amount_cents").notNull(),
    markedBy: uuid("marked_by").references(() => members.id, { onDelete: "set null" }),
    markedAt: timestamp("marked_at", { withTimezone: true }).notNull().defaultNow(),
    ...timestamps,
  },
  (t) => [
    primaryKey({ columns: [t.gameId, t.memberId, t.itemId] }),
    check("game_day_item_payments_quantity_check", sql`${t.quantity} >= 1`),
    check("game_day_item_payments_amount_check", sql`${t.amountCents} >= 0`),
  ],
);

/**
 * "bezahlt" for the game fee (SPEC-game-day-payments): persons (1 + guests) and amount at tick
 * time. Counts as paid while the paid persons cover the current persons.
 */
export const gameDayGamePayments = pgTable(
  "game_day_game_payments",
  {
    gameId: uuid("game_id")
      .notNull()
      .references(() => games.id, { onDelete: "restrict" }),
    memberId: uuid("member_id")
      .notNull()
      .references(() => members.id, { onDelete: "restrict" }),
    persons: integer("persons").notNull(),
    amountCents: integer("amount_cents").notNull(),
    markedBy: uuid("marked_by").references(() => members.id, { onDelete: "set null" }),
    markedAt: timestamp("marked_at", { withTimezone: true }).notNull().defaultNow(),
    ...timestamps,
  },
  (t) => [
    primaryKey({ columns: [t.gameId, t.memberId] }),
    check("game_day_game_payments_persons_check", sql`${t.persons} >= 1`),
    check("game_day_game_payments_amount_check", sql`${t.amountCents} >= 0`),
  ],
);

/**
 * Who takes over a job for a game (SPEC-game-roles): Orga, Leitung, Aufbau. Any number of members
 * per job; any member may edit while the game day is open.
 */
export const gameRoles = pgTable(
  "game_roles",
  {
    gameId: uuid("game_id")
      .notNull()
      .references(() => games.id, { onDelete: "cascade" }),
    role: text("role").notNull(),
    memberId: uuid("member_id")
      .notNull()
      .references(() => members.id, { onDelete: "restrict" }),
    assignedBy: uuid("assigned_by").references(() => members.id, { onDelete: "set null" }),
    assignedAt: timestamp("assigned_at", { withTimezone: true }).notNull().defaultNow(),
  },
  (t) => [
    primaryKey({ columns: [t.gameId, t.role, t.memberId] }),
    check("game_roles_role_check", sql`${t.role} in ('ORGA', 'LEITUNG', 'AUFBAU')`),
  ],
);

/**
 * Finance categories (SPEC-finances), one list per type, maintained by the Kassenwart like the
 * Bestand categories. `system_key` marks the categories the game-day booking uses; they can be
 * renamed but not deleted or deactivated.
 */
export const financeCategories = pgTable(
  "finance_categories",
  {
    id: uuid("id").primaryKey().defaultRandom(),
    type: financeCategoryTypeEnum("type").notNull(),
    name: citext("name").notNull(),
    sortOrder: integer("sort_order").notNull(),
    active: boolean("active").notNull().default(true),
    systemKey: text("system_key").unique(),
    ...timestamps,
  },
  (t) => [
    unique("finance_categories_type_name_unique").on(t.type, t.name),
    check("finance_categories_name_check", sql`char_length(${t.name}) between 1 and 40`),
    check(
      "finance_categories_system_key_check",
      sql`${t.systemKey} in ('GAME_FEE', 'LENDING_FEE')`,
    ),
  ],
);

/**
 * Bookings on the Vereinskonto or the Barkasse (SPEC-finances). Never deleted: a Storno sets
 * cancelled_at/by and the balance stops counting the row. Balances are computed, never stored.
 */
export const financeBookings = pgTable(
  "finance_bookings",
  {
    id: uuid("id").primaryKey().defaultRandom(),
    kind: financeBookingKindEnum("kind").notNull(),
    account: financeAccountEnum("account").notNull(),
    toAccount: financeAccountEnum("to_account"),
    amountCents: integer("amount_cents").notNull(),
    bookedOn: date("booked_on").notNull(),
    categoryId: uuid("category_id").references(() => financeCategories.id, {
      onDelete: "restrict",
    }),
    note: text("note"),
    gameId: uuid("game_id").references(() => games.id, { onDelete: "set null" }),
    createdBy: uuid("created_by").references(() => members.id, { onDelete: "set null" }),
    createdAt: timestamp("created_at", { withTimezone: true }).notNull().defaultNow(),
    cancelledBy: uuid("cancelled_by").references(() => members.id, { onDelete: "set null" }),
    cancelledAt: timestamp("cancelled_at", { withTimezone: true }),
  },
  (t) => [
    index("finance_bookings_booked_on_idx").on(t.bookedOn),
    index("finance_bookings_category_idx").on(t.categoryId),
    index("finance_bookings_game_idx").on(t.gameId),
    check("finance_bookings_amount_check", sql`${t.amountCents} between 1 and 99999999`),
    check(
      "finance_bookings_transfer_check",
      sql`(${t.kind} = 'TRANSFER') = (${t.toAccount} is not null) and ${t.toAccount} is distinct from ${t.account}`,
    ),
    check(
      "finance_bookings_category_check",
      sql`(${t.kind} in ('INCOME', 'EXPENSE')) = (${t.categoryId} is not null)`,
    ),
    check("finance_bookings_note_check", sql`char_length(${t.note}) <= 500`),
  ],
);

/** Published texts of AGB, Datenschutz and Impressum (SPEC-legal); every version is kept. */
export const legalVersions = pgTable(
  "legal_versions",
  {
    id: uuid("id").primaryKey().defaultRandom(),
    doc: legalDocEnum("doc").notNull(),
    text: text("text").notNull(),
    publishedAt: timestamp("published_at", { withTimezone: true }).notNull(),
    publishedBy: uuid("published_by").references(() => members.id, { onDelete: "set null" }),
  },
  (t) => [index("legal_versions_doc_time_idx").on(t.doc, t.publishedAt)],
);

/** Who accepted which AGB and Datenschutz version when (SPEC-legal); never deleted. */
export const legalAcceptances = pgTable(
  "legal_acceptances",
  {
    id: uuid("id").primaryKey().defaultRandom(),
    memberId: uuid("member_id")
      .notNull()
      .references(() => members.id, { onDelete: "cascade" }),
    agbVersionId: uuid("agb_version_id").references(() => legalVersions.id),
    datenschutzVersionId: uuid("datenschutz_version_id").references(() => legalVersions.id),
    acceptedAt: timestamp("accepted_at", { withTimezone: true }).notNull(),
  },
  (t) => [index("legal_acceptances_member_idx").on(t.memberId, t.acceptedAt)],
);

/** Club dates for the Vereinskalender (SPEC-club-calendar), besides games. */
export const clubEvents = pgTable(
  "club_events",
  {
    id: uuid("id").primaryKey().defaultRandom(),
    title: text("title").notNull(),
    kind: clubEventKindEnum("kind").notNull(),
    color: clubEventColorEnum("color").notNull(),
    startsAt: timestamp("starts_at", { withTimezone: true }).notNull(),
    endsAt: timestamp("ends_at", { withTimezone: true }),
    allDay: boolean("all_day").notNull().default(false),
    place: text("place"),
    description: text("description"),
    vorstandOnly: boolean("vorstand_only").notNull().default(false),
    createdBy: uuid("created_by").references(() => members.id, { onDelete: "set null" }),
    updatedBy: uuid("updated_by").references(() => members.id, { onDelete: "set null" }),
    ...timestamps,
  },
  (t) => [
    index("club_events_starts_at_idx").on(t.startsAt),
    check("club_events_title_check", sql`char_length(${t.title}) between 1 and 100`),
    check("club_events_place_check", sql`char_length(${t.place}) <= 200`),
    check("club_events_description_check", sql`char_length(${t.description}) <= 2000`),
    check("club_events_ends_after_start_check", sql`${t.endsAt} >= ${t.startsAt}`),
  ],
);

/**
 * Informationen (SPEC-announcements): posts by the Vorstand, each visible to the chosen roles
 * until `visible_until` (a Vienna calendar day, inclusive).
 */
export const announcements = pgTable(
  "announcements",
  {
    id: uuid("id").primaryKey().defaultRandom(),
    title: text("title").notNull(),
    body: text("body").notNull(),
    audience: roleEnum("audience").array().notNull(),
    pinned: boolean("pinned").notNull().default(false),
    visibleUntil: date("visible_until", { mode: "string" }).notNull(),
    createdBy: uuid("created_by").references(() => members.id, { onDelete: "set null" }),
    editedAt: timestamp("edited_at", { withTimezone: true }),
    ...timestamps,
  },
  (t) => [
    index("announcements_created_at_idx").on(t.createdAt),
    check("announcements_title_check", sql`char_length(${t.title}) between 1 and 100`),
    check("announcements_body_check", sql`char_length(${t.body}) between 1 and 4000`),
    check("announcements_audience_check", sql`cardinality(${t.audience}) >= 1`),
  ],
);

/** When each member last opened the Informationen list (for the "new" count). */
export const announcementSeen = pgTable("announcement_seen", {
  memberId: uuid("member_id")
    .primaryKey()
    .references(() => members.id, { onDelete: "cascade" }),
  seenAt: timestamp("seen_at", { withTimezone: true }).notNull(),
});
