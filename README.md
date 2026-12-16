<p align="center">
  <img src="assets/app-icon/pdfcraft-1024.png" alt="PapiroForm" width="128">
</p>

<h1 align="center">PapiroForm</h1>

<p align="center">
  <b>Android PDF reader and editor</b> — Jetpack Compose UI on the open-source
  <a href="https://github.com/storytold/pdfcraft">PdfCraft</a> Rust engine,
  with UI customizations based on
  <a href="https://github.com/bearcraft-studios/pdfcraft-android">bearcraft-studios/pdfcraft-android</a>.
</p>

<p align="center">
  <img alt="applicationId" src="https://img.shields.io/badge/id-com.smcode.papiroform-teal?style=flat">
  <img alt="Rust engine" src="https://img.shields.io/badge/engine-Rust%20(PdfCraft)-lightblue?style=flat&logo=rust&logoColor=white">
  <img alt="Kotlin and Jetpack Compose" src="https://img.shields.io/badge/UI-Kotlin%20%C2%B7%20Jetpack%20Compose-blue?style=flat">
  <img alt="Minimum: Android 10 (API 29)" src="https://img.shields.io/badge/min-Android%2010%20%28API%2029%29-blue?style=flat">
  <img alt="License: MIT OR Apache-2.0" src="https://img.shields.io/badge/license-MIT%20OR%20Apache--2.0-blue?style=flat">
</p>

<p align="center">
  Fork: <a href="https://github.com/maxsmolik/pdfcraft-android">maxsmolik/pdfcraft-android</a>
  · branch <code>smcode-ru-identity</code>
</p>

---

## What this is

| | |
|---|---|
| **Product name** | PapiroForm |
| **Play / store id** | `com.smcode.papiroform` |
| **Kotlin package** | `io.github.artcraftandroid.pdfcraft` (unchanged from upstream layout) |
| **Engine** | PdfCraft (`crates/*`, UniFFI → Kotlin) from [storytold/pdfcraft](https://github.com/storytold/pdfcraft) |
| **Android UI lineage** | [bearcraft-studios/pdfcraft-android](https://github.com/bearcraft-studios/pdfcraft-android) Compose app, with SMCode / PapiroForm branding and settings |

Native stack only: **Rust engine + Jetpack Compose**. No WebView shell, no Flutter.

Credits to [storytold](https://github.com/storytold) (engine) and [bearcraft-studios](https://github.com/bearcraft-studios) (Android UI baseline).

---

## Features (high level)

Reading (continuous / single / two-page, Reading Mode, Night Mode, E-ink), find and text selection, bookmarks and outline, comments (notes, voice, markup, draw), forms and Fill & Sign, digital signatures, Edit PDF, page organize/crop, compress/combine/password/create/scan/OCR, office and image export, customizable toolbar, mouse/keyboard support.

**Settings extras in this fork**

- **Language** — system default or a shipped locale (EN, RU, DE, ES, FR, IT, PT-BR, SK, AR, CS, KO), via AppCompat per-app locales
- **Theme** — Follow system / Light / Dark (persisted; Compose + DayNight)

See About → Open-source licences for full OSS attribution shipped in the APK.

---

## Versioning

Configured in `apps/pdfcraft-android/android/gradle.properties`. Details: [`docs/android-build-number.md`](docs/android-build-number.md).

| Field | Role |
|---|---|
| `pdfcraft.appVersion` | Marketing `versionName` (About «Version») — **manual only** (e.g. `1.0`) |
| `pdfcraft.androidBuild` | About «Build» — **auto-bumps** on `assemble*` / `bundle*` / `install*` |
| `pdfcraft.version` | Engine semver from Cargo — refreshed by the sync script |
| `versionCode` | `androidBuild * 10 + abiDigit` (armeabi-v7a `1`, arm64-v8a `2`, x86_64 `3`; multi-ABI `0`) |

Skip a bump with `-Ppdfcraft.skipBuildBump=true`, or pin with `-Ppdfcraft.androidBuild=N`.

---

## Sync engine from PdfCraft

Pull a newer [storytold/pdfcraft](https://github.com/storytold/pdfcraft) tree into this checkout **without** overwriting `apps/pdfcraft-android`:

```powershell
.\scripts\sync-from-pdfcraft.ps1 -Ref main
.\scripts\sync-from-pdfcraft.ps1 -Ref v0.23.2
.\scripts\sync-from-pdfcraft.ps1 -Source D:\src\pdfcraft
```

```bash
./scripts/sync-from-pdfcraft.sh main
PDFCRAFT_SRC=/path/to/pdfcraft ./scripts/sync-from-pdfcraft.sh
```

The script replaces `crates/`, `assets/`, and `vendor/`, refreshes root Cargo/attribution files, restores Android workspace members, and updates `pdfcraft.version`. Expect compile fixes when upstream APIs move.

---

## Building

Prereqs: Rust (see `rust-toolchain.toml`) + Android targets, [cargo-ndk](https://github.com/bbqsrc/cargo-ndk) `4.1.2`, Android SDK API 37 + NDK `29.0.14206865`, JDK 17+.

```powershell
cd apps\pdfcraft-android\android
.\gradlew.bat installDebug "-Ppdfcraft.abis=x86_64"       # emulator
.\gradlew.bat installDebug "-Ppdfcraft.abis=arm64-v8a"    # phone
.\gradlew.bat assembleRelease "-Ppdfcraft.abis=arm64-v8a"
.\gradlew.bat bundleRelease "-Ppdfcraft.abis=arm64-v8a"
```

Or open `apps/pdfcraft-android/android` in Android Studio and Run.

More detail: [`apps/pdfcraft-android/README.md`](apps/pdfcraft-android/README.md).

**Release signing** uses a local PKCS12 under `apps/pdfcraft-android/android/keystore/` and properties in gitignored `local.properties` (or CI env `PDFCRAFT_KEYSTORE*`). Do not commit keystores or passwords.

---

## Architecture

<p align="center">
  <img src="docs/images/architecture.png" alt="Compose UI talks to the PdfCraft Rust engine through the Android UniFFI bridge" width="700">
</p>

Compose screens → `AppViewModel` → UniFFI `MobileSession` → PdfCraft automation/render crates.

---

## Screenshots

<p align="center">
  <img src="docs/images/viewer.png" alt="Viewer" width="220">
  <img src="docs/images/light-home.png" alt="Home (light)" width="220">
  <img src="docs/images/forms.png" alt="Forms" width="220">
</p>

---

## Translating

App strings live in
[`apps/pdfcraft-android/android/app/src/main/res/values/strings.xml`](apps/pdfcraft-android/android/app/src/main/res/values/strings.xml).
Copy to `values-<lang>/` (e.g. `values-es`, `values-pt-rBR`), keep `name`s and placeholders.
Users can also pick a language in **Settings → Appearance → Language** (and under system App languages on Android 13+).

---

## License

[MIT](LICENSE-MIT) OR [Apache-2.0](LICENSE-APACHE), at your option.

PapiroForm / this fork is not affiliated with Adobe; Acrobat is a trademark of Adobe Inc.
PdfCraft is a trademark of its respective owners. Engine and UI attribution: see About → Open-source licences and root `NOTICE` / `ATTRIBUTION.toml`.
