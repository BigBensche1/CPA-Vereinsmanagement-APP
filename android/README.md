# Android app

Kotlin, Jetpack Compose, Material 3, Hilt, Retrofit. Min SDK 26.

```
./gradlew assembleDebug testDebugUnitTest lintDebug ktlintCheck
./gradlew ktlintFormat
```

- Debug builds call the local API at `http://10.0.2.2:3000/api/v1/` (the host machine from the emulator; start it with `pnpm dev` in `backend/`).
- Release builds take the API URL from a Gradle property: `./gradlew assembleRelease -PcpaApiUrl=https://<project>.vercel.app/api/v1/`
- Every PR is built and unit-tested by GitHub Actions. The emulator UI tests run on PRs into `main` and on manual runs (Actions → Android → Run workflow, optionally with screenshots). The live APK (`app-live`) is attached only to runs on `main` and manual runs, kept 7 days.
