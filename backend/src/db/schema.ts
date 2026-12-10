import { sql } from "drizzle-orm";
import {
  boolean,
  check,
  customType,
  date,
  index,
  integer,
  pgEnum,
  pgTable,
  primaryKey,
  text,
  timestamp,
  uuid,
} from "drizzle-orm/pg-core";

const citext = customType<{ data: string }>({ dataType: () => "citext" });

export const roleEnum = pgEnum("role", ["MITGLIED", "KASSENWART", "VORSTAND"]);
export const memberStatusEnum = pgEnum("member_status", ["invited", "active", "deactivated"]);
export const accessCodeKindEnum = pgEnum("access_code_kind", ["invite", "reset"]);
export const tokenBookingKindEnum = pgEnum("token_booking_kind", ["spend", "bonus", "correction"]);

const timestamps = {
  createdAt: timestamp("created_at", { withTimezone: true }).notNull().defaultNow(),
  updatedAt: timestamp("updated_at", { withTimezone: true })
    .notNull()
    .defaultNow()
    .$onUpdate(() => new Date()),
};

export const members = pgTable("members", {
  id: uuid("id").primaryKey().defaultRandom(),
  email: citext("email").notNull().unique(),
  displayName: text("display_name").notNull(),
  passwordHash: text("password_hash"),
  status: memberStatusEnum("status").notNull().default("invited"),
  ...timestamps,
});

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
export const timeActivities = pgTable("time_activities", {
  id: uuid("id").primaryKey().defaultRandom(),
  name: citext("name").notNull().unique(),
  noteRequired: boolean("note_required").notNull().default(false),
  active: boolean("active").notNull().default(true),
  sortOrder: integer("sort_order").notNull(),
  ...timestamps,
});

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
