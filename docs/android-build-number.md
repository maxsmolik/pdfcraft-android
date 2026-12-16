# Android build number

`pdfcraft.androidBuild` in `apps/pdfcraft-android/android/gradle.properties` is a monotonic integer used for SMCode releases.

## Version fields

| Field | Source |
|---|---|
| `pdfcraft.appVersion` | PapiroForm marketing version (About «Версия» / `versionName`), e.g. `1.0` |
| `pdfcraft.version` | PdfCraft `[workspace.package].version` (kept in sync by `scripts/sync-from-pdfcraft`; About «Движок PdfCraft») |
| `pdfcraft.androidBuild` | Local counter in `gradle.properties` (About «Сборка») |
| `versionName` | `pdfcraft.appVersion` |
| `versionCode` | `androidBuild * 10 + abiDigit` (`armeabi-v7a` 1, `arm64-v8a` 2, `x86_64` 3; `0` for multi-ABI) |
| `applicationId` | `com.smcode.papiroform` (Kotlin namespace stays `io.github.artcraftandroid.pdfcraft`) |

## Auto-bump

On `assembleRelease` / `bundleRelease` / `installRelease`, Gradle increments `pdfcraft.androidBuild` in `gradle.properties` unless:

- `-Ppdfcraft.skipBuildBump=true`, or
- `-Ppdfcraft.androidBuild=N` is passed on the CLI (uses `N` and skips the file bump).

Debug builds never bump. Bump `pdfcraft.appVersion` manually for marketing releases (e.g. `1.0` → `1.1`).
