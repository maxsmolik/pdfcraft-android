# Android build number

`pdfcraft.androidBuild` in `apps/pdfcraft-android/android/gradle.properties` is a monotonic integer used for SMCode releases.

## Version fields

| Field | Source |
|---|---|
| `pdfcraft.version` | PdfCraft `[workspace.package].version` (kept in sync by `scripts/sync-from-pdfcraft`) |
| `pdfcraft.androidBuild` | Local counter in `gradle.properties` |
| `versionName` | `{pdfcraft.version} ({androidBuild})`, e.g. `0.18.1 (1)` |
| `versionCode` | `androidBuild * 10 + abiDigit` (`armeabi-v7a` 1, `arm64-v8a` 2, `x86_64` 3; `0` for multi-ABI) |
| `applicationId` | `com.smcode.papiroform` (Kotlin namespace stays `io.github.artcraftandroid.pdfcraft`) |

## Auto-bump

On `assembleRelease` / `bundleRelease` / `installRelease`, Gradle increments `pdfcraft.androidBuild` in `gradle.properties` unless:

- `-Ppdfcraft.skipBuildBump=true`, or
- `-Ppdfcraft.androidBuild=N` is passed on the CLI (uses `N` and skips the file bump).

Debug builds never bump.
