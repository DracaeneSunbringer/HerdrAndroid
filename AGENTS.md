# HerdrAndroid Developer & Agent Guide

This repository contains four Gradle modules (`:app`, `:connection`, `:hc-protocol`, `:zerotier-android`). Use the bundled Gradle Wrapper (`./gradlew`, pinned to Gradle `8.13` with SHA-256 verification) for all builds and checks.

## Prerequisites

- **JDK**: JDK 17 (required by Kotlin `jvmToolchain(17)` and Android `compileOptions`/`compilerOptions`)
- **Android SDK** (required for `:app` and `:zerotier-android`):
  - Platform: `platforms;android-35` (`compileSdk = 35`)
  - Build Tools: `build-tools;35.0.0`
  - NDK: `ndk;28.2.13676358`
  - CMake: `cmake;3.22.1`
- **Pre-commit** (optional for local Git hooks): `pre-commit`

## Native `libzt` Dependency Setup

`third_party/` is ignored by Git. Before running any Android or NDK tasks (`:zerotier-android` or `:app`), populate the pinned `zerotier/libzt` source tree (including required submodules `ext/ZeroTierOne`, `ext/lwip`, `ext/lwip-contrib`):

```bash
./scripts/fetch-libzt.sh
```

The exact commit SHA is pinned in `scripts/libzt.pin`. The script is idempotent and leaves `git status` clean.

## Local Verification Commands (CI Parity)

### Fast Pure-JVM Tests (No Android SDK / NDK / `libzt` required)

```bash
./gradlew :hc-protocol:test :connection:test
```

### Kotlin Formatting & Static Analysis

```bash
./gradlew spotlessCheck
./gradlew spotlessApply
./gradlew detekt
```

### Full Android Build, Unit Tests & Android Lint (Requires `scripts/fetch-libzt.sh`)

```bash
./gradlew :zerotier-android:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug
./gradlew :zerotier-android:lintDebug :app:lintDebug
```

### Pre-commit Guardrails

```bash
pre-commit install
pre-commit run --all-files
```

## Release Signing & Automated Releases

Release builds (`:app:assembleRelease`) enforce **fail-fast signing** and never fall back to the debug keystore.

### Local Signed Release Build

Set the four required signing environment variables before running `:app:assembleRelease`:

```bash
export ANDROID_KEYSTORE_PATH="/path/to/release.keystore"
export ANDROID_KEYSTORE_PASSWORD="..."
export ANDROID_KEY_ALIAS="..."
export ANDROID_KEY_PASSWORD="..."
./gradlew :app:assembleRelease
```

### GitHub Actions Release Secrets

The `.github/workflows/release.yml` workflow triggers on `v*` tag pushes (and manual `workflow_dispatch`) and requires the following repository secrets:

- `ANDROID_KEYSTORE_BASE64`: Base64-encoded release keystore file
- `ANDROID_KEYSTORE_PASSWORD`: Keystore password
- `ANDROID_KEY_ALIAS`: Signing key alias
- `ANDROID_KEY_PASSWORD`: Signing key password

Each tagged release verifies the APK signature with `apksigner verify`, generates `SHA256SUMS.txt`, creates a SLSA build provenance attestation via `actions/attest-build-provenance`, and publishes the signed `.apk` and `SHA256SUMS.txt` to GitHub Releases.
