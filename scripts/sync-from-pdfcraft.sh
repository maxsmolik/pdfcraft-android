#!/usr/bin/env bash
# Sync engine trees from storytold/pdfcraft into this Android checkout.
# Does not overwrite apps/pdfcraft-android. Restores Android workspace members and pdfcraft.version.
# Usage:
#   ./scripts/sync-from-pdfcraft.sh main
#   ./scripts/sync-from-pdfcraft.sh v0.23.2
#   PDFCRAFT_SRC=/path/to/pdfcraft ./scripts/sync-from-pdfcraft.sh
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
REF="${1:-main}"
SRC="${PDFCRAFT_SRC:-}"
TMP=""

cleanup() {
  if [[ -n "${TMP}" && -d "${TMP}" ]]; then rm -rf "${TMP}"; fi
}
trap cleanup EXIT

if [[ -z "${SRC}" ]]; then
  if ! git remote get-url storytold >/dev/null 2>&1; then
    git remote add storytold https://github.com/storytold/pdfcraft.git
  fi
  echo "Fetching storytold ${REF}…"
  git fetch storytold "${REF}"
  TMP="$(mktemp -d)"
  git clone --depth 1 --branch "${REF}" https://github.com/storytold/pdfcraft.git "${TMP}/src"
  SRC="${TMP}/src"
else
  [[ -d "${SRC}" ]] || { echo "Source not found: ${SRC}" >&2; exit 1; }
  echo "Using local source ${SRC}"
fi

for dir in crates assets vendor; do
  if [[ ! -d "${SRC}/${dir}" ]]; then
    echo "Missing ${dir} in source; skipping" >&2
    continue
  fi
  echo "Replacing ${dir}…"
  rm -rf "${ROOT}/${dir}"
  mkdir -p "$(dirname "${ROOT}/${dir}")"
  cp -a "${SRC}/${dir}" "${ROOT}/${dir}"
done

for f in Cargo.toml Cargo.lock rust-toolchain.toml rustfmt.toml clippy.toml \
         ATTRIBUTION.md ATTRIBUTION.toml LICENSE-APACHE LICENSE-MIT NOTICE; do
  if [[ -f "${SRC}/${f}" ]]; then
    cp -a "${SRC}/${f}" "${ROOT}/${f}"
    echo "Updated ${f}"
  fi
done

# Restore Android workspace members if missing after Cargo.toml replace.
if ! grep -q '"apps/pdfcraft-android"' Cargo.toml || ! grep -q '"apps/pdfcraft-android/bindgen"' Cargo.toml; then
  echo "Ensuring Android members in Cargo.toml…"
  python3 - <<'PY'
from pathlib import Path
import re
root = Path(".")
crates = sorted(p.name for p in (root / "crates").iterdir() if p.is_dir())
members = [f"crates/{c}" for c in crates] + ["apps/pdfcraft-android", "apps/pdfcraft-android/bindgen"]
line = "members = [" + ", ".join(f'"{m}"' for m in members) + "]"
text = root.joinpath("Cargo.toml").read_text()
text2, n = re.subn(r"(?m)^members\s*=\s*\[[^\]]*\]", line, text, count=1)
if n != 1:
    raise SystemExit("could not rewrite members = [...] in Cargo.toml")
root.joinpath("Cargo.toml").write_text(text2)
PY
fi

# Align gradle pdfcraft.version with workspace.package version
VER="$(python3 - <<'PY'
from pathlib import Path
in_pkg = False
for line in Path("Cargo.toml").read_text().splitlines():
    if line.strip() == "[workspace.package]":
        in_pkg = True
        continue
    if in_pkg and line.startswith("["):
        break
    if in_pkg:
        import re
        m = re.match(r'\s*version\s*=\s*"([^"]+)"', line)
        if m:
            print(m.group(1))
            break
PY
)"
GP="apps/pdfcraft-android/android/gradle.properties"
if [[ -n "${VER}" && -f "${GP}" ]]; then
  if grep -q '^pdfcraft\.version=' "${GP}"; then
    sed -i.bak -E "s/^pdfcraft\.version=.*/pdfcraft.version=${VER}/" "${GP}"
    rm -f "${GP}.bak"
    echo "Updated gradle pdfcraft.version=${VER}"
  fi
fi

echo "Done. Review UniFFI / Android compile breaks, then rebuild. apps/pdfcraft-android was left untouched."
