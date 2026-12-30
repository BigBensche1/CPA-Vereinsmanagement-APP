# Spec: project-profile

Status: approved by Benji 2026-12-30. Plan: [tasks/plan-pr-gate.md](../../tasks/plan-pr-gate.md).
Part of the development orchestrator; applies to the warehouse app and the club app.

## Objective

A new agent session can build, test and change the app correctly after reading one file, `CLAUDE.md`.

## What gets added

- `CLAUDE.md` in the root of each app, at most 150 lines, because every session reads it.
- Club app: the `agent-skills` set the warehouse app already uses. Warehouse app: that set updated from 0.6.15 to 0.6.22.
- Supabase skills in the warehouse app; Android testing and permission skills in the club app.
  Each skill is read in full before it is added, and its exact version is pinned.

`CLAUDE.md` covers the commands, where plans live, the risky areas, what a merge does, and these boundaries:

- **Always:** work on a branch, link the spec or task in the pull request, run the checks before pushing,
  show evidence for each acceptance criterion.
- **Ask Benji first:** new database migrations, changes to login or permissions, new packages,
  workflow changes, anything outside the approved plan.
- **Never:** merge, push to `main`, commit secrets, edit a migration that has already run, or delete,
  skip or weaken a test to get a pass.

## Done when

- [ ] A fresh session with only the repository runs every listed command successfully in both apps.
- [ ] A fresh session answers five test questions correctly, such as "may I merge this?" and
      "where is the current plan?".
- [ ] Both files are at most 150 lines, and every path and command in them exists.
- [ ] Every added skill has its source, version and licence recorded.
