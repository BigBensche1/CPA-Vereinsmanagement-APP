// One-time bootstrap of the first Vorstand: pnpm seed:vorstand -- --email a@b.de --name "Vorname Name"
import { parseArgs } from "node:util";
import { createDb } from "../src/db/client.js";
import { requireEnv } from "../src/env.js";
import { DuplicateEmailError, inviteMember } from "../src/members/service.js";

// pnpm forwards the "--" separator, which would make parseArgs ignore every option after it.
const args = process.argv.slice(2).filter((arg, i) => !(i === 0 && arg === "--"));

const { values } = parseArgs({
  args,
  options: { email: { type: "string" }, name: { type: "string" } },
  allowPositionals: true,
});

if (!values.email || !values.name) {
  console.error('Usage: pnpm seed:vorstand -- --email <email> --name "<name>"');
  process.exit(1);
}

const { db, pool } = createDb(requireEnv("DATABASE_URL"));
try {
  const { code } = await inviteMember(db, {
    email: values.email,
    displayName: values.name,
    roles: ["VORSTAND"],
    createdBy: null,
  });
  console.log(`Vorstand ${values.email} angelegt. Einladungscode (7 Tage gültig): ${code}`);
} catch (err) {
  if (err instanceof DuplicateEmailError) {
    console.error(err.message);
    process.exitCode = 1;
  } else {
    throw err;
  }
} finally {
  await pool.end();
}
