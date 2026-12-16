# PapiroForm (Android)

Native Android frontend for **PapiroForm** (`com.smcode.papiroform`): the PdfCraft Rust engine
(`crates/engine` and below) as a UniFFI native library, with a Jetpack Compose UI.

This tree is Max Smolik’s fork of the Android app layout that originated as
[bearcraft-studios/pdfcraft-android](https://github.com/bearcraft-studios/pdfcraft-android),
rebranded and extended for SMCode. The engine itself is synced from
[storytold/pdfcraft](https://github.com/storytold/pdfcraft) via
[`scripts/sync-from-pdfcraft`](../../scripts/sync-from-pdfcraft.ps1) at the repo root
(that script does **not** overwrite this `apps/pdfcraft-android` folder).

Kotlin package namespace remains `io.github.artcraftandroid.pdfcraft` for less churn against
upstream; only `applicationId` / product name are PapiroForm.

## Layout

| Path | What |
|---|---|
| `src/lib.rs` | `pdfcraft-android` crate: `MobileSession` wraps `pdfcraft_automation::Automation` for UniFFI |
| `src/tests.rs` | Host tests (`cargo test -p pdfcraft-android`) |
| `uniffi.toml` | Kotlin package `io.github.artcraftandroid.pdfcraft.core` |
| `bindgen/` | UniFFI bindgen pinned to the crate’s UniFFI release |
| `android/` | Android Studio / Gradle project (Compose UI) |

## Versioning

In `android/gradle.properties` (see also [`docs/android-build-number.md`](../../docs/android-build-number.md)):

| Property | Meaning |
|---|---|
| `pdfcraft.appVersion` | Marketing `versionName` / About «Version» — **set by hand** |
| `pdfcraft.androidBuild` | About «Build» — **auto-increments** on `assemble*` / `bundle*` / `install*` |
| `pdfcraft.version` | Engine semver (from Cargo; sync script updates it) |

`versionCode` = `androidBuild * 10 + abiDigit`. Use `-Ppdfcraft.skipBuildBump=true` or
`-Ppdfcraft.androidBuild=N` when you must not bump.

## Settings in this fork

Under **Settings → Appearance**:

- **Language** — system default, or EN / RU / DE / ES / FR / IT / PT-BR / SK / AR / CS / KO
- **Theme** — Follow system / Light / Dark

Both persist in app prefs and apply through AppCompat (`setApplicationLocales` / DayNight) plus Compose.

## Build and run

You need:

- Rust ≥ 1.90 with Android targets: `rustup target add aarch64-linux-android x86_64-linux-android`
- [cargo-ndk](https://github.com/bbqsrc/cargo-ndk): `cargo install cargo-ndk --version 4.1.2 --locked`
- Android SDK with NDK `29.0.14206865`
- JDK 17+
- OCR models in repo-root `assets/models/` (or `./fetch-models.sh` from this folder)

```sh
cd apps/pdfcraft-android/android
./gradlew installDebug -Ppdfcraft.abis=arm64-v8a
./gradlew installDebug -Ppdfcraft.abis=x86_64
./gradlew assembleRelease -Ppdfcraft.abis=arm64-v8a
./gradlew bundleRelease -Ppdfcraft.abis=arm64-v8a
```

PowerShell: quote properties, e.g. `.\gradlew.bat installDebug "-Ppdfcraft.abis=x86_64"`.

Gradle always builds the Rust engine in **release** profile via cargo-ndk, then generates Kotlin
bindings. First ABI compile is slow; later builds are incremental.

### Release signing (local)

Put a PKCS12 under `android/keystore/` (gitignored) and point at it from gitignored
`android/local.properties` (`pdfcraft.keystore`, `pdfcraft.keyAlias`, passwords). CI can instead
set `PDFCRAFT_KEYSTORE` / `PDFCRAFT_KEYSTORE_PASSWORD` / `PDFCRAFT_KEY_ALIAS` / `PDFCRAFT_KEY_PASSWORD`.
Never commit keystores or passwords.

## How it works

- **One session per process.** `PdfcraftApplication` loads the engine once; `AppViewModel` holds
  the open document.
- **Files.** `content://` URIs are copied into app storage; saves write back when allowed, else
  Save a copy. Incremental saves keep prior signature revisions valid.
- **Threads.** UniFFI calls are blocking — off the main thread; tools share one serial dispatcher.
- **Page view.** Continuous or single page; tiled zoom renders; LRU image budget.
- **Tools.** Comments, Fill & Sign, forms, text/image edit go through automation APIs and stay undoable.
- **Never crash.** No `unwrap`/`expect`/`panic` outside tests in the Rust crate; failures surface as
  `MobileException` / `InternalException`.

## Licences of what the app adds

- UniFFI (MPL-2.0), JNA (Apache-2.0), AndroidX / Compose / coroutines (Apache-2.0)
- Lucide (ISC), Inter (OFL-1.1), ocrs models (CC-BY-SA-4.0)
- Full texts are packaged into the APK and listed under About → Open-source licences

No Adobe code, icon, image, font or string is in the app.

## Not done yet

- Cropping a picture in Edit PDF (engine limitation)
- Word 97 (`.doc`) export; document language for some exports
- OCR beyond the Latin model currently shipped
