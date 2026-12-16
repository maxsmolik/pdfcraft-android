# Android build number

`pdfcraft.androidBuild` in `apps/pdfcraft-android/android/gradle.properties` is a monotonic integer used for SMCode builds (debug and release).

## Version fields

| Field | Source |
|---|---|
| `pdfcraft.appVersion` | PapiroForm marketing version (About «Версия» / `versionName`), e.g. `1.0` — **manual only** |
| `pdfcraft.version` | PdfCraft `[workspace.package].version` (kept in sync by `scripts/sync-from-pdfcraft`; About «Движок PdfCraft») |
| `pdfcraft.androidBuild` | Local counter in `gradle.properties` (About «Сборка») — **auto-bumps** |
| `versionName` | `pdfcraft.appVersion` |
| `versionCode` | `androidBuild * 10 + abiDigit` (`armeabi-v7a` 1, `arm64-v8a` 2, `x86_64` 3; `0` for multi-ABI) |
| `applicationId` | `com.smcode.papiroform` (Kotlin namespace stays `io.github.artcraftandroid.pdfcraft`) |

## Auto-bump

On any `assemble*` / `bundle*` / `install*` Gradle task (debug or release), Gradle increments `pdfcraft.androidBuild` in `gradle.properties` unless:

- `-Ppdfcraft.skipBuildBump=true`, or
- `-Ppdfcraft.androidBuild=N` is passed on the CLI (uses `N` and skips the file bump).

`pdfcraft.appVersion` never auto-bumps — change it by hand for marketing releases (e.g. `1.0` → `1.1`).
