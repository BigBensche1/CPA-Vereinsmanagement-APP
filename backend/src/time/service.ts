import { aliasedTable, and, desc, eq, gte, lte, sql } from "drizzle-orm";
import type { Db } from "../db/client.js";
import { members, timeActivities, timeEntries } from "../db/schema.js";
import { ApiError } from "../errors.js";
import { findActivity } from "./activities.js";
import { memberWindowStart, monthRange, todayInVienna, yearRange } from "./dates.js";

/** Who is acting. `canWriteAll` = has `time.all.write` (Vorstand): no window, any member's entries. */
export interface Actor {
  id: string;
  canWriteAll: boolean;
}

export interface EntryInput {
  workDate: string;
  minutes: number;
  activityId: string;
  note?: string | null | undefined;
}

const notFound = () => new ApiError(404, "NOT_FOUND", "Eintrag nicht gefunden.");

/** True if a member (not the Vorstand) may still create/change entries for this day. */
export function insideMemberWindow(workDate: string, now: Date): boolean {
  return workDate >= memberWindowStart(todayInVienna(now));
}

function normalizeNote(note: string | null | undefined): string | null {
  const trimmed = note?.trim();
  return trimmed ? trimmed : null;
}

/**
 * Checks an entry's final values. `previousActivityId`: an entry may keep an activity that was
 * deactivated after it was saved, but nobody can newly choose an inactive one.
 */
async function checkEntry(
  db: Db,
  actor: Actor,
  entry: EntryInput,
  now: Date,
  previousActivityId?: string,
) {
  const today = todayInVienna(now);
  if (entry.workDate > today) {
    throw new ApiError(400, "DATE_IN_FUTURE", "Das Datum liegt in der Zukunft.");
  }
  if (!actor.canWriteAll && entry.workDate < memberWindowStart(today)) {
    throw new ApiError(
      400,
      "DATE_OUTSIDE_WINDOW",
      "Einträge sind nur für die letzten 2 Monate möglich.",
    );
  }
  const activity = await findActivity(db, entry.activityId);
  if (!activity || (!activity.active && activity.id !== previousActivityId)) {
    throw new ApiError(400, "ACTIVITY_INACTIVE", "Diese Tätigkeit kann nicht gewählt werden.");
  }
  if (activity.noteRequired && !normalizeNote(entry.note)) {
    throw new ApiError(400, "NOTE_REQUIRED", `Bei „${activity.name}“ bitte eine Notiz angeben.`);
  }
}

const creator = aliasedTable(members, "creator");
const updater = aliasedTable(members, "updater");

/** Entries of one member in [from, to], newest first, with names for display. */
export async function listEntries(
  db: Db,
  memberId: string,
  range: { from: string; to: string },
  actor: Actor,
  now: Date,
) {
  const rows = await db
    .select({
      id: timeEntries.id,
      memberId: timeEntries.memberId,
      workDate: timeEntries.workDate,
      minutes: timeEntries.minutes,
      activityId: timeEntries.activityId,
      activityName: timeActivities.name,
      note: timeEntries.note,
      createdBy: timeEntries.createdBy,
      createdByName: creator.displayName,
      updatedBy: timeEntries.updatedBy,
      updatedByName: updater.displayName,
    })
    .from(timeEntries)
    .innerJoin(timeActivities, eq(timeActivities.id, timeEntries.activityId))
    .leftJoin(creator, eq(creator.id, timeEntries.createdBy))
    .leftJoin(updater, eq(updater.id, timeEntries.updatedBy))
    .where(
      and(
        eq(timeEntries.memberId, memberId),
        gte(timeEntries.workDate, range.from),
        lte(timeEntries.workDate, range.to),
      ),
    )
    .orderBy(desc(timeEntries.workDate), desc(timeEntries.createdAt));

  return rows.map(({ createdBy, createdByName, updatedBy, updatedByName, ...row }) => ({
    ...row,
    // Only set when someone else (the Vorstand) entered or changed it.
    createdByName: createdBy && createdBy !== row.memberId ? createdByName : null,
    updatedByName: updatedBy && updatedBy !== row.memberId ? updatedByName : null,
    editable: actor.canWriteAll || insideMemberWindow(row.workDate, now),
  }));
}

export async function summary(db: Db, memberId: string, now: Date) {
  const today = todayInVienna(now);
  const month = monthRange(today);
  const year = yearRange(Number(today.slice(0, 4)));
  const between = (r: { from: string; to: string }) =>
    sql<number>`coalesce(sum(${timeEntries.minutes}) filter (where ${timeEntries.workDate} between ${r.from} and ${r.to}), 0)::int`;
  const [row] = await db
    .select({
      monthMinutes: between(month),
      yearMinutes: between(year),
      totalMinutes: sql<number>`coalesce(sum(${timeEntries.minutes}), 0)::int`,
    })
    .from(timeEntries)
    .where(eq(timeEntries.memberId, memberId));
  return row ?? { monthMinutes: 0, yearMinutes: 0, totalMinutes: 0 };
}

export async function createEntry(
  db: Db,
  actor: Actor,
  memberId: string,
  input: EntryInput,
  now: Date,
) {
  await checkEntry(db, actor, input, now);
  const [created] = await db
    .insert(timeEntries)
    .values({
      memberId,
      workDate: input.workDate,
      minutes: input.minutes,
      activityId: input.activityId,
      note: normalizeNote(input.note),
      createdBy: actor.id,
      updatedBy: actor.id,
    })
    .returning({ id: timeEntries.id });
  return created!.id;
}

/** Loads an entry the actor may change; others' entries look like they don't exist. */
async function loadForChange(db: Db, actor: Actor, id: string, now: Date) {
  const [entry] = await db.select().from(timeEntries).where(eq(timeEntries.id, id));
  if (!entry || (!actor.canWriteAll && entry.memberId !== actor.id)) throw notFound();
  if (!actor.canWriteAll && !insideMemberWindow(entry.workDate, now)) {
    throw new ApiError(
      409,
      "ENTRY_LOCKED",
      "Einträge älter als 2 Monate können nicht mehr geändert werden.",
    );
  }
  return entry;
}

export async function updateEntry(
  db: Db,
  actor: Actor,
  id: string,
  changes: Partial<EntryInput>,
  now: Date,
) {
  const entry = await loadForChange(db, actor, id, now);
  const next: EntryInput = {
    workDate: changes.workDate ?? entry.workDate,
    minutes: changes.minutes ?? entry.minutes,
    activityId: changes.activityId ?? entry.activityId,
    note: changes.note === undefined ? entry.note : changes.note,
  };
  await checkEntry(db, actor, next, now, entry.activityId);
  await db
    .update(timeEntries)
    .set({ ...next, note: normalizeNote(next.note), updatedBy: actor.id })
    .where(eq(timeEntries.id, id));
  return entry.memberId;
}

export async function deleteEntry(db: Db, actor: Actor, id: string, now: Date) {
  await loadForChange(db, actor, id, now);
  await db.delete(timeEntries).where(eq(timeEntries.id, id));
}
