# Joe Sharm Travel — Android app (build mirror)

Public build mirror of the Joe Sharm Travel Android app. It exists so the release build can run on
free GitHub Actions minutes for public repositories. The working copy of the project stays in a
separate private repository.

## What is here

- `app/` — the Android app source (`com.joesharm.travel`, application id `com.joesharmtravel.app`).
- `gradle/`, `gradlew`, `build.gradle`, `settings.gradle`, `gradle.properties` — the Gradle build.
- `.github/workflows/release-build.yml` — manual workflow: signed release APK, emulator smoke test,
  evidence published as a GitHub Release and committed under `evidence/run<N>/`.
- `install-test/run-release-test.sh` — the emulator test the workflow runs.

## Secrets

No key, password or token is stored in this repository. The build reads:

| Name | Used for |
| --- | --- |
| `JS_KS_B64` | release keystore, base64 |
| `JS_KS_PASS` | release keystore password |
| `JS_KS_ALIAS` | release key alias |
| `ZZ_PASS` | password of the test account the emulator script signs in with |

Set them under Settings → Secrets and variables → Actions. Without them the release build cannot
sign, and the emulator test stops with "ZZ_PASS is not set".

## Building

```
./gradlew assembleRelease   # needs JS_KS, JS_KS_PASS, JS_KS_ALIAS
```
