import { z } from "zod";
import { requirePermission } from "../permissions.js";
import { securedRouter } from "../router.js";
import { validate } from "../validation.js";
import {
  createResetCode,
  inviteMember,
  listMembers,
  setRecruiter,
  setRoles,
  setStatus,
} from "./service.js";

/** Extra roles; `["GAST"]` alone makes a guest (checked in fullRoles). */
const ExtraRoles = z.array(z.enum(["KASSENWART", "VORSTAND", "GAST"])).max(2);
const IdParam = z.object({ id: z.uuid() });

/** Member management for the Vorstand (`members.manage`). */
export const memberRoutes = securedRouter()
  .use(requirePermission("members.manage"))
  .get("/", async (c) => c.json(await listMembers(c.var.db)))
  .post(
    "/",
    validate(
      "json",
      z.object({
        email: z.email(),
        displayName: z.string().trim().min(1).max(100),
        roles: ExtraRoles.default([]),
        recruitedBy: z.uuid().nullable().optional(),
      }),
    ),
    async (c) => {
      const input = c.req.valid("json");
      const { memberId, code, expiresAt } = await inviteMember(c.var.db, {
        ...input,
        createdBy: c.var.member.id,
        now: c.var.config.now(),
      });
      return c.json({ id: memberId, code, expiresAt }, 201);
    },
  )
  .put(
    "/:id/roles",
    validate("param", IdParam),
    validate("json", z.object({ roles: ExtraRoles })),
    async (c) => {
      const roles = await setRoles(c.var.db, c.req.valid("param").id, c.req.valid("json").roles);
      return c.json({ roles });
    },
  )
  .put(
    "/:id/status",
    validate("param", IdParam),
    validate("json", z.object({ status: z.enum(["active", "deactivated"]) })),
    async (c) => {
      const status = await setStatus(
        c.var.db,
        c.req.valid("param").id,
        c.req.valid("json").status,
        c.var.config.now(),
      );
      return c.json({ status });
    },
  )
  .put(
    "/:id/recruiter",
    validate("param", IdParam),
    // Missing or null clears it (the app leaves null fields out).
    validate("json", z.object({ recruitedBy: z.uuid().nullable().optional() })),
    async (c) => {
      const recruitedBy = await setRecruiter(
        c.var.db,
        c.req.valid("param").id,
        c.req.valid("json").recruitedBy ?? null,
      );
      return c.json({ recruitedBy });
    },
  )
  .post("/:id/reset-code", validate("param", IdParam), async (c) => {
    const result = await createResetCode(
      c.var.db,
      c.req.valid("param").id,
      c.var.member.id,
      c.var.config.now(),
    );
    return c.json(result, 201);
  });
