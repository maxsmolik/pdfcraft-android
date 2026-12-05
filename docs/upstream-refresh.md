# Refresh from storytold/pdfcraft

Keep the Compose app under `apps/pdfcraft-android`; refresh the Rust engine and shared assets from upstream:

```powershell
.\scripts\sync-from-pdfcraft.ps1 -Ref main
# tag or SHA also work: -Ref v0.23.1
```

```bash
./scripts/sync-from-pdfcraft.sh main
```

What it does: replaces `crates/`, `assets/`, `vendor/`, refreshes root Cargo/attribution files, restores Android workspace members, sets `pdfcraft.version` from Cargo. It does not touch the Android UI. After sync, fix compile breaks if the UniFFI surface moved, bump `pdfcraft.androidBuild` when shipping, then build from `apps/pdfcraft-android/android`.

Version shown to users: `<pdfcraft.version> (<pdfcraft.androidBuild>)`, e.g. `0.18.1 (1)`. Application id: `com.smcode.pdf`.
