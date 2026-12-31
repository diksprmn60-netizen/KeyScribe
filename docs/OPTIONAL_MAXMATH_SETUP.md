# Optional MaxMath Engine — User Preparation Guide

Status: preparation guide only. The KeyScribe MaxMath provider and automated import/build task are not implemented yet.
Default behavior: KeyScribe works without MaxMath. Do not copy MaxMath binaries into the KeyScribe project until the provider contract, license review and validation pipeline are implemented.

## 1. Choose your situation

### A. You only installed the MaxMath APK

- Keep MaxMath as a separate application.
- Use manual copy/paste to transfer an expression and result between apps.
- KeyScribe cannot currently bind to MaxMath's internal engine service. Upstream declares `EngineService` with `android:exported="false"`, so it is not a public cross-app API.
- Do not attempt to call private services, access the other app's private data directory, or extract/repackage its APK.

### B. You have the MaxMath source repository and are entitled to build/use it

Upstream repository: https://github.com/ParuhParhat/MaxMath

The upstream build guide currently documents:
- Linux x86_64 build host
- JDK 17
- Android SDK 36
- Android NDK 27.2.12479018
- CMake 3.22
- Python 3.10 for Chaquopy dependencies
- Native build dependencies: build-essential, autoconf, automake, libtool, pkg-config, curl, libgmp-dev, libgc-dev, libffi-dev

Ubuntu/Debian prerequisite command (review upstream instructions before execution):

```bash
sudo apt update
sudo apt install build-essential autoconf automake libtool pkg-config \
  curl libgmp-dev libgc-dev libffi-dev
```

Set environment variables according to the upstream guide:

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_SDK_ROOT=/path/to/android-sdk
export NDK_VERSION=27.2.12479018
export NDK_PATH="$ANDROID_SDK_ROOT/ndk/$NDK_VERSION"
```

Clone and build MaxMath using its own documented process:

```bash
git clone https://github.com/ParuhParhat/MaxMath.git
cd MaxMath
./gradlew :parser:test
./gradlew -Pmaxmath.buildNative=false :engine:testDebugUnitTest :app:testDebugUnitTest
```

For the native runtime, upstream currently documents the following sequence:

```bash
cd native
./download-sources.sh
./build-host-ecl.sh
./build-ecl-android.sh arm64-v8a
./build-maxima-android.sh arm64-v8a
./package-engine.sh arm64-v8a
cd ..
./gradlew :app:assembleDebug
```

This builds MaxMath itself; it does not yet configure KeyScribe. The native toolchain workflow is currently documented for Linux x86_64 and arm64-v8a output. Do not assume x86_64 emulator support.

## 2. Prepare a handoff bundle for a future KeyScribe provider

Keep a separate, user-controlled directory. Do not commit generated binaries into the KeyScribe Git repository.

Suggested inventory:

```text
maxmath-handoff/
  source/
    repository-url.txt
    git-commit.txt
  runtime/
    arm64-v8a/
      libmaxima.so
      libecl.so
      [other exact outputs required by upstream packaging]
    assets/
      engine/
        [generated Maxima/ECL runtime assets]
  licenses/
    LICENSE
    THIRD_PARTY_NOTICES.md
    [all upstream third-party license texts]
  manifest/
    versions.txt
    sha256sums.txt
    build-environment.txt
```

Important: this is an inventory proposal, not a confirmed KeyScribe import layout. Exact required files must be derived from the pinned MaxMath revision and a future adapter implementation. Do not rename libraries or move files based only on this example.

Record provenance and checksums:

```bash
git -C MaxMath rev-parse HEAD > maxmath-handoff/source/git-commit.txt
sha256sum path/to/each/generated/file > maxmath-handoff/manifest/sha256sums.txt
```

Keep the complete upstream license and third-party notices alongside every redistributed binary. Do not provide a binary unless you have rights to redistribute it.

## 3. What KeyScribe will validate before enabling it

The future optional setup flow must check:
- User explicitly enabled the optional provider.
- Upstream source commit and engine versions are recorded.
- Every required file exists and matches its checksum.
- Native ABI matches the device (initial target: arm64-v8a).
- Android API/minSdk and runtime loading requirements pass.
- License manifest and required notices are present.
- Engine self-test passes with a harmless expression.
- Computation runs off the UI thread with bounded input, timeout and cancellation.
- Provider failure falls back to KeyScribe's built-in capabilities without crashing the app.

## 4. Current integration limitation

The standalone MaxMath application is not currently an external engine provider. Its manifest marks its internal EngineService as non-exported. Direct app-to-app binding is therefore not supported by the inspected upstream implementation. A future KeyScribe integration must use a reviewed source/native-engine integration or a documented public interface if upstream adds one.

Until that work is implemented and tested, the supported choices are:
- KeyScribe's built-in math features without MaxMath; or
- manual copy/paste with the separately installed MaxMath app.

## 5. License and redistribution warning

MaxMath's own MIT license applies only to original project code without separate notices. Its published third-party notice lists GNU Maxima under GPL, jlatexmath-android under GPL-2.0, ECL under LGPL-2.1-or-later, and other components under their respective licenses. Bundling or redistributing the complete engine may trigger source-code, notice and other obligations. Review the exact pinned revision and all dependency licenses before distribution. This guide is not legal advice.
