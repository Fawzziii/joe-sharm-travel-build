# Joe Sharm Travel for Android

Joe Sharm Travel is a native Android app for browsing and booking Sharm El Sheikh excursions. Travelers can choose a departure, find pickup information, see their bookings and show their ticket. Staff can manage trips, departures, bookings and payment records. The interface supports English, Arabic, Russian and Italian.

This is the public build repository. The original private repository is separate. The GitHub repository owner maintains access, signing credentials and release approval. Source visibility does not grant permission to reuse the app, branding or trip imagery.

## Requirements

- JDK 17, Android SDK Platform 36 and Android Build Tools 34.0.0.
- Gradle 8.7 via the checked-in wrapper. Set `ANDROID_HOME` or provide an untracked `local.properties`.
- An emulator or Android phone on Android 7.0 (API 24) or later for install checks.

## Build and test

```sh
bash ./gradlew :app:assembleDebug
```

CI compiles the debug app without signing credentials. The older Robolectric suite (`bash ./gradlew :app:testDebugUnitTest`) needs maintenance before it can be used as a release gate.

On Windows run the commands from WSL. Debug builds have a `.demo` application ID suffix; the signed release uses `com.joesharmtravel.app`. A different app ID is not a guarantee of a different backend. Use an isolated Firebase test project and test accounts for any flow that creates, changes or cancels bookings. Do not run the historical script in `install-test/` against production: it writes bookings and is no longer used by CI. Never attach customer screenshots, raw logs, or data exports to a public issue, commit or build artifact.

For read-only device review, check Arabic RTL, navigation, currency and trip-card layout, booking form, and version in the profile. Keep new QA evidence private and outside Git. Historical evidence and releases are retained for reference; they are not the current test workflow.

## Signed APK and releases

1. In GitHub Actions, manually run **Android signed APK (review)** from `main`. It builds one APK and stores it as a GitHub Actions artifact for seven days. It does not publish a Release or send files elsewhere. Because this repository is public, treat Actions artifacts as potentially downloadable by signed-in GitHub users. Put no customer/test data or credentials in artifacts.
2. Check the package name, version name/code, signing identity and SHA-256 in the verification report. Test that exact APK. Keep the tested artifact and source commit together.
3. Wait for the project owner's approval of the version and its distribution. If a public GitHub Release is approved, use **Draft a new release** with a new fixed tag matching the version (for example, `v1.18`), targeting the exact tested source commit. Attach the verified APK and checksum, copy the relevant change notes, and publish once. Verify the resulting download independently. Do not move a tag, replace a released APK or reuse a mutable download link.

Local signed builds require the owner-managed signing key and environment variables `JS_KS` (keystore path), `JS_KS_PASS` and `JS_KS_ALIAS`:

```sh
bash ./gradlew :app:assembleRelease
```

GitHub Actions takes `JS_KS_B64`, `JS_KS_PASS` and `JS_KS_ALIAS` from Actions secrets. Never commit a signing key, service account credentials, passwords or tokens. Android Firebase client configuration is not a privileged credential; keep authorization in Firebase rules and role checks.

Version changes are in [CHANGELOG.md](CHANGELOG.md).
