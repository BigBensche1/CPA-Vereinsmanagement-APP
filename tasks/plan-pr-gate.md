# Implementation Plan: project-profile and pr-gate

Specs: [SPEC-project-profile](../docs/specs/SPEC-project-profile.md), [SPEC-pr-gate](../docs/specs/SPEC-pr-gate.md).
Status: approved by Benji 2026-12-30. Covers both the warehouse app and the club app; the warehouse app goes first.
Progress: [todo-pr-gate.md](todo-pr-gate.md).

## Decisions

- Task 1 proves that GitHub enforces rules on the private warehouse repository before anything is built on it.
- The rule on `main` comes last in each app, after `Gate` has passed at least once.
- One pull request per task. None contains a database migration or changes app behaviour. Benji merges.

## Tasks

| Task | App | Result | Verified by | Needs |
|---|---|---|---|---|
| 1 | Warehouse | Minimal rule: `main` cannot be deleted or force-pushed | Active rule read back from GitHub | none |
| 2 | Warehouse | `CLAUDE.md`, specs and plan | Every command and path checked, at most 150 lines | none |
| 3 | Club | `CLAUDE.md`, specs and plan | The same, including the Android commands | none |
| 4 | Warehouse | `agent-skills` 0.6.22, Supabase skills | Changed skills read in full; source, version, licence recorded | 2 |
| 5 | Club | `agent-skills`, Android testing and permission skills | The same | 3 |
| | | **Checkpoint A:** a fresh session runs all commands and answers the five questions, in each app | | |
| 6 | Warehouse | `Gate` with secret and workflow scan, pinned actions, read-only permissions | Checks pass, no high workflow findings | 2 |
| 7 | Warehouse | Package scan and test notice | Trial with a vulnerable package and a removed test | 6 |
| 8 | Warehouse | Android app file published through a pull request | One full manual run; download link works after the merge | 6 |
| 9 | Warehouse | Trial and full rule on `main` | Failing test, fake key, unpinned action, docs-only change | 1, 7, 8 |
| | | **Checkpoint B:** Benji decides whether the club app gets the same setup | | |
| 10 | Club | Folder-aware `Gate` with all scans | Docs-only, backend-only and Android changes each start the right jobs | 3, B |
| 11 | Club | Trial and full rule on `main` | The same four trials as task 9 | 10 |
| | | **Checkpoint C:** both specs complete | | |

## Risks

| Risk | Response |
|---|---|
| GitHub does not enforce rules on the private repository | Task 1 shows it early; Benji chooses between a paid plan and warnings only |
| `Gate` has a mistake and blocks everything | Benji can switch the rule off in the repository settings |
| Scanner false alarms | Exceptions sit in one file, each with a reason |
