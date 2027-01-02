# KeyScribe build and CI notes

## Current CI build

The GitHub Actions workflow in `.github/workflows/android-ci.yml` runs unit tests and builds a debug APK on pushes to `main` and `audit/**`, pull requests targeting `main`, and manual dispatches.

The workflow uses Node.js 24-compatible GitHub Actions releases (checkout v7, setup-java v6, setup-gradle v6, setup-android v4, and upload-artifact v7). It uses Gradle 9.3.1 directly because this repository currently does not contain the Gradle wrapper scripts or wrapper JAR. The build job creates an ephemeral debug keystore; it is not committed or retained as a repository secret.

Android API 37's SDK package is named `platforms;android-37.0` (the minor API level is explicitly pinned to 0 in `app/build.gradle.kts`). Do not use `platforms;android-37`: that package identifier is not published.

## Debug APK version identity

Every CI debug package is labelled with multiple identifiers so that a downloaded file can be traced back to its source:

- Android package `versionName`: `1.3.0-debug` (base SemVer plus the Gradle debug suffix).
- Android `versionCode`: current app version code from `app/build.gradle.kts` (currently `4`).
- APK filename: `KeyScribe-v<SemVer>-debug+ci.<run-number>-<short-commit>.apk`.
- Artifact name: `KeyScribe-v<SemVer>-debug-ci<run-number>-<short-commit>`.
- `build-info.txt` inside the artifact records the full Git SHA, branch/ref, CI run URL, UTC build time, build type, Firebase config status, and signing-key limitation.

Example filename: `KeyScribe-v1.3.0-debug+ci.123-ab6d9cb.apk`.

The CI run number and Git SHA distinguish builds made from different commits or workflow runs even when the product SemVer has not changed. Use the full SHA and run URL in `build-info.txt` as the authoritative traceability references.

**Debug signing warning:** CI creates a new temporary debug key for each run. Therefore, a later CI debug APK generally cannot update an earlier CI debug APK in place; Android may reject it as a signature mismatch. Uninstall the previous CI debug build before installing a new one. This debug key is not a release signing key and must not be used for production distribution.

## Firebase configuration

`app/google-services.json` is intentionally ignored by Git. Both `app/build.gradle.kts` and `.github/workflows/android-ci.yml` treat it as optional: when the repository Actions secret `GOOGLE_SERVICES_JSON` is configured, CI writes it into the ephemeral runner workspace; when absent, CI emits a warning and builds an offline-capable debug APK without the Google Services plugin (recorded in `build-info.txt`).

A successful compile without this secret does **not** prove that Firebase AI or App Check will initialize or work at runtime. Firebase-backed features must be tested on a device with a valid project configuration.

Do not commit:
- `google-services.json`
- `.env` files containing secrets
- release keystores, passwords, or App Check debug tokens

## Local debug build

Install JDK 17 and Android SDK platform 37.0. Android Gradle Plugin will resolve the compatible Android Build Tools version. Generate a local debug keystore at the repository root (or use a secure local signing setup) before invoking the current debug signing configuration:

```bash
 keytool -genkeypair -v -keystore debug.keystore \\
   -storepass android -alias androiddebugkey -keypass android \\
   -keyalg RSA -keysize 2048 -validity 10000 \\
   -dname "CN=Android Debug,O=KeyScribe,C=US"
 gradle testDebugUnitTest
 gradle assembleDebug
```

The current project does not yet include `gradlew` / `gradlew.bat` and `gradle-wrapper.jar`; therefore, a standard wrapper-based local build is not available until those files are added.

## Release signing

A release APK is not produced by the CI workflow. The release signing configuration expects `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD`; the key alias is currently `upload`. Keep the keystore and passwords outside source control. Before enabling release builds, verify the keystore alias and Play App Signing arrangement, then add a protected release job using GitHub Actions secrets.

## Verification boundary

A green CI build proves only that the configured source compiles, the configured unit tests pass, and the APK is packaged. It does not replace device testing of the IME lifecycle, input connections, password/incognito behavior, clipboard permissions, overlays, screen capture, camera/scanner, media downloads, or Firebase calls.
