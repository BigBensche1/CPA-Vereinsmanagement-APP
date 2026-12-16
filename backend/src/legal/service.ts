import { and, desc, eq, inArray, sql } from "drizzle-orm";
import type { Db } from "../db/client.js";
import { legalAcceptances, legalVersions, members } from "../db/schema.js";
import { ApiError } from "../errors.js";

/** SPEC-legal: AGB, Datenschutz and Impressum, versioned; AGB + Datenschutz must be accepted. */
export const LEGAL_DOCS = ["AGB", "DATENSCHUTZ", "IMPRESSUM"] as const;
export type LegalDoc = (typeof LEGAL_DOCS)[number];
/** Readable without login (login-screen link). */
export const PUBLIC_DOCS = ["IMPRESSUM", "DATENSCHUTZ"] as const;

export const LEGAL_TEXT_MAX = 100_000;

export const termsNotAccepted = () =>
  new ApiError(
    409,
    "TERMS_NOT_ACCEPTED",
    "Bitte zuerst die AGBs und die Datenschutzerklärung akzeptieren.",
  );
const notPublished = () => new ApiError(404, "NOT_FOUND", "Dieser Text ist noch nicht verfügbar.");

type VersionRow = typeof legalVersions.$inferSelect;
const toView = (v: VersionRow) => ({
  id: v.id,
  doc: v.doc,
  text: v.text,
  publishedAt: v.publishedAt,
});

/** Latest published version of a document, or null. */
export async function currentVersion(db: Db, doc: LegalDoc) {
  const [row] = await db
    .select()
    .from(legalVersions)
    .where(eq(legalVersions.doc, doc))
    .orderBy(desc(legalVersions.publishedAt), desc(legalVersions.id))
    .limit(1);
  return row ?? null;
}

async function currentTerms(db: Db) {
  const [agb, datenschutz] = await Promise.all([
    currentVersion(db, "AGB"),
    currentVersion(db, "DATENSCHUTZ"),
  ]);
  return { agb, datenschutz };
}

/** Whether a member accepted the current AGB and Datenschutz. Nothing published → true. */
async function hasAccepted(
  db: Db,
  memberId: string,
  terms: Awaited<ReturnType<typeof currentTerms>>,
) {
  if (!terms.agb && !terms.datenschutz) return true;
  const [row] = await db
    .select({ id: legalAcceptances.id })
    .from(legalAcceptances)
    .where(
      and(
        eq(legalAcceptances.memberId, memberId),
        terms.agb
          ? eq(legalAcceptances.agbVersionId, terms.agb.id)
          : sql`${legalAcceptances.agbVersionId} is null`,
        terms.datenschutz
          ? eq(legalAcceptances.datenschutzVersionId, terms.datenschutz.id)
          : sql`${legalAcceptances.datenschutzVersionId} is null`,
      ),
    )
    .limit(1);
  return row !== undefined;
}

/** Throws 409 TERMS_NOT_ACCEPTED unless the member accepted the current terms. */
export async function assertTermsAccepted(db: Db, memberId: string) {
  if (!(await hasAccepted(db, memberId, await currentTerms(db)))) throw termsNotAccepted();
}

/** All current texts plus whether the caller still has to accept (GET /legal). */
export async function legalOverview(db: Db, memberId: string) {
  const versions = await Promise.all(LEGAL_DOCS.map((d) => currentVersion(db, d)));
  const terms = { agb: versions[0] ?? null, datenschutz: versions[1] ?? null };
  return {
    documents: LEGAL_DOCS.map((doc, i) => ({
      doc,
      current: versions[i] ? toView(versions[i]) : null,
    })),
    acceptanceRequired: !(await hasAccepted(db, memberId, terms)),
  };
}

export async function publicText(db: Db, doc: LegalDoc) {
  const v = await currentVersion(db, doc);
  if (!v) throw notPublished();
  return toView(v);
}

/** Publishes a new version; old versions stay (proof of what someone accepted). */
export async function publish(db: Db, doc: LegalDoc, text: string, by: string, now: Date) {
  const [row] = await db
    .insert(legalVersions)
    .values({ doc, text, publishedAt: now, publishedBy: by })
    .returning();
  return toView(row!);
}

/** Records acceptance; the ids must name the current versions (stale app → 409). */
export async function accept(
  db: Db,
  memberId: string,
  ids: { agbVersionId: string | null; datenschutzVersionId: string | null },
  now: Date,
) {
  const terms = await currentTerms(db);
  if (
    (terms.agb?.id ?? null) !== ids.agbVersionId ||
    (terms.datenschutz?.id ?? null) !== ids.datenschutzVersionId
  ) {
    throw new ApiError(
      409,
      "TERMS_CHANGED",
      "Die Texte wurden inzwischen geändert. Bitte neu laden.",
    );
  }
  if (!(await hasAccepted(db, memberId, terms))) {
    await db.insert(legalAcceptances).values({
      memberId,
      agbVersionId: ids.agbVersionId,
      datenschutzVersionId: ids.datenschutzVersionId,
      acceptedAt: now,
    });
  }
  return { acceptanceRequired: false };
}

/** For the Vorstand: how many active people accepted the current terms, and who when. */
export async function legalStats(db: Db) {
  const terms = await currentTerms(db);
  const active = await db
    .select({ id: members.id, displayName: members.displayName })
    .from(members)
    .where(eq(members.status, "active"))
    .orderBy(members.displayName);
  const latest = new Map<string, { acceptedAt: Date; current: boolean }>();
  if (active.length > 0) {
    const rows = await db
      .select()
      .from(legalAcceptances)
      .where(
        inArray(
          legalAcceptances.memberId,
          active.map((m) => m.id),
        ),
      )
      .orderBy(desc(legalAcceptances.acceptedAt));
    for (const r of rows) {
      const current =
        r.agbVersionId === (terms.agb?.id ?? null) &&
        r.datenschutzVersionId === (terms.datenschutz?.id ?? null);
      const seen = latest.get(r.memberId);
      if (!seen) latest.set(r.memberId, { acceptedAt: r.acceptedAt, current });
      else if (current && !seen.current) seen.current = true;
    }
  }
  const people = active.map((m) => ({
    memberId: m.id,
    displayName: m.displayName,
    acceptedAt: latest.get(m.id)?.acceptedAt ?? null,
    acceptedCurrent: latest.get(m.id)?.current ?? false,
  }));
  return {
    agbVersionId: terms.agb?.id ?? null,
    datenschutzVersionId: terms.datenschutz?.id ?? null,
    active: active.length,
    acceptedCurrent: people.filter((p) => p.acceptedCurrent).length,
    members: people,
  };
}
