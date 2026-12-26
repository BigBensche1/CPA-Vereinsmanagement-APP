# Spec: iOS version of the app (module `ios`)

Status: PARKED 2026-12-22. Benji chose option A (Compose Multiplatform), then decided to stay Android-only for now and do iOS later. Questions 2–5 are still open for when it resumes.

## Objective

Members with an iPhone can use the same CPA app as Android members: same screens, same roles, same backend.
The backend (Hono on Vercel) is already platform-neutral and stays unchanged.

## Today's app: what is Android-only

128 Kotlin files, about 19,000 lines. Checked 2026-12-22:

| Part | Today | Works on iOS? | What it needs |
|---|---|---|---|
| UI (all screens) | Jetpack Compose + Material 3 | Yes, via Compose Multiplatform (stable for iOS since 1.8, May 2025) | Move code to a shared module; mostly unchanged |
| ViewModels, lifecycle, navigation | androidx lifecycle / navigation-compose | Yes (multiplatform versions exist) | Swap dependencies |
| Dependency injection | Hilt (about 29 files) | No | Replace with Koin or plain constructors |
| Network | Retrofit + OkHttp (10 API interfaces) | No | Replace with Ktor client (same JSON models) |
| Dates/times | java.time (25 files) | No | Replace with kotlinx-datetime |
| Texts | Android strings.xml (623 strings, 87 files) | No | Move to Compose Resources (mechanical) |
| Login storage | DataStore + Android Keystore cipher | DataStore yes, Keystore no | iOS Keychain for the token |
| Maps / share links | Android Intents (4 files) | No | Small platform function per OS |
| Push | not built yet | – | Later: FCM on Android, APNs on iOS |
| Logo, icons, theme | Android resources | Partly | Move to Compose Resources |

## Options

**A. Compose Multiplatform (recommended).** Turn the Android app into a Kotlin Multiplatform project.
- Screens and logic are shared, so one codebase serves both platforms and new features land on both at once.
- Done in steps, and the Android app keeps working after every step.

**B. Web app (PWA).** Rebuild the UI as a web page that members install on the home screen.
- Works on any phone.
- But it is a full rewrite of 19,000 lines in another technology, and it would replace or duplicate the Android app.

**C. Separate native iOS app (SwiftUI).** A second app written from scratch.
- This means two codebases, and every feature is built twice. It is the most effort.

## What a real iOS app always needs (options A and C)

- **A Mac to build.** Apple only builds iOS apps with Xcode on macOS.
  - Options: Benji's own Mac, or GitHub's macOS runners.
  - GitHub's macOS minutes cost about 10x Linux minutes on a private repo, so the iOS build runs only on manual dispatch or on main, never on every PR push.
- **An Apple Developer Program membership** (99 USD per year).
  - It is needed to install the app on iPhones through TestFlight (up to 10,000 testers by link) or the App Store, and later for push (APNs).
  - Without it, only a Mac with a cable can install the app, and the install expires after 7 days.

## Plan sketch for option A (details after approval)

1. **Shared module, Android only.**
   - Replace Hilt → Koin, Retrofit → Ktor, java.time → kotlinx-datetime and strings.xml → Compose Resources.
   - The Android app looks and works the same, and all existing tests stay green. Several PRs.
2. **iOS target.**
   - iOS entry point, Keychain token storage, and maps/share links.
   - Build on a macOS runner via manual dispatch.
3. **Distribution.**
   - App icon and name, signing with the Apple account, and a first TestFlight build for testers.
4. **Later:** push via APNs, once push is specified.

## Success criteria

- The Android app behaves exactly as before step 1, and all unit and UI tests pass.
- The iOS app logs in against the live backend and shows the same tiles per role.
- Calendar, sign-up, reservations, game day, time tracking, tokens and finances work on an iPhone.
- An iPhone user can install the app from a TestFlight link.
- CI cost: the iOS build doesn't run on every PR push.

## Boundaries

- Backend: no changes expected. If one is needed, it gets its own PR.
- Never: add Apple signing keys or certificates to the repo. They go in GitHub secrets, entered by Benji.
- Ask first: the App Store release (store listing, privacy details, Apple review).

## Open questions

1. Which option: A (Compose Multiplatform), B (web app) or C (separate iOS app)?
2. Will you (or the club) get an Apple Developer Program membership (99 USD/year)?
3. Do you have access to a Mac? If not, iOS builds run on GitHub's macOS runners (billed at about 10x).
4. Distribution: TestFlight link only for members (no App Store review needed for internal testers), or a public App Store release later?
5. Is there an iPhone you can test on yourself?
