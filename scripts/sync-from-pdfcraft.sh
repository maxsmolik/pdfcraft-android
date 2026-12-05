#!/usr/bin/env bash
# Refresh this Android tree's engine from storytold/pdfcraft.
# Usage: ./scripts/sync-from-pdfcraft.sh [ref]   # default: main
#        PDFCRAFT_SRC=/path/to/pdfcraft ./scripts/sync-from-pdfcraft.sh
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
REF="${1:-main}"
UPSTREAM_URL="https://github.com/storytold/pdfcraft.git"
SRC="${PDFCRAFT_SRC:-}"
TEMP=""

cleanup() {
  if [[ -n "$TEMP" && -d "$TEMP" ]]; then rm -rf "$TEMP"; fi
}
trap cleanup EXIT

if [[ -n "$SRC" ]]; then
  SRC="$(cd "$SRC" && pwd)"
  echo "Using local PdfCraft at $SRC"
else
  TEMP="$(mktemp -d "${TMPDIR:-/tmp}/pdfcraft-sync.XXXXXX")"
  echo "Cloning $UPSTREAM_URL @ $REF …"
  if ! git clone --depth 1 --branch "$REF" "$UPSTREAM_URL" "$TEMP"; then
    git clone "$UPSTREAM_URL" "$TEMP"
    git -C "$TEMP" checkout "$REF"
  fi
  SRC="$TEMP"
fi

echo "Syncing crates/, assets/, vendor/ …"
rm -rf "$ROOT/crates" "$ROOT/assets"
cp -a "$SRC/crates" "$ROOT/crates"
cp -a "$SRC/assets" "$ROOT/assets"
if [[ -d "$SRC/vendor" ]]; then
  rm -rf "$ROOT/vendor"
  cp -a "$SRC/vendor" "$ROOT/vendor"
fi

for name in Cargo.toml Cargo.lock ATTRIBUTION.toml ATTRIBUTION.md NOTICE clippy.toml rustfmt.toml; do
  if [[ -f "$SRC/$name" ]]; then cp -a "$SRC/$name" "$ROOT/$name"; fi
done

python3 - <<'PY' "$ROOT"
import re, sys
from pathlib import Path
root = Path(sys.argv[1])
cargo_path = root / "Cargo.toml"
text = cargo_path.read_text(encoding="utf-8")
members = '''members = ["crates/a11y", "crates/annot", "crates/audit", "crates/automation", "crates/compare", "crates/content", "crates/cos", "crates/create", "crates/crypt", "crates/edit", "crates/engine", "crates/export", "crates/filters", "crates/fonts", "crates/forms", "crates/geom", "crates/js", "crates/measure", "crates/model", "crates/ocr", "crates/optimize", "crates/oracle", "crates/organize", "crates/platform", "crates/preflight", "crates/print", "crates/redact", "crates/render", "crates/sign", "crates/testkit", "crates/xfa", "crates/xfdf", "apps/pdfcraft-android", "apps/pdfcraft-android/bindgen"]
exclude = ["vendor"]'''
text = re.sub(r"(?ms)^members\s*=\s*\[[^\]]*\]\s*^exclude\s*=\s*\[[^\]]*\]", members, text, count=1)
text = re.sub(r"(?m)^default-members\s*=\s*\[[^\]]*\]\n", "", text)
cargo_path.write_text(text, encoding="utf-8")
block = re.search(r"(?s)\[workspace\.package\](.*?)(\n\[|\Z)", text)
if not block:
    raise SystemExit("missing [workspace.package]")
m = re.search(r'(?m)^version\s*=\s*"([^"]+)"', block.group(1))
if not m:
    raise SystemExit("missing workspace version")
ver = m.group(1)
props = root / "apps/pdfcraft-android/android/gradle.properties"
p = props.read_text(encoding="utf-8")
p = re.sub(r"(?m)^pdfcraft\.version=.*$", f"pdfcraft.version={ver}", p)
props.write_text(p, encoding="utf-8")
print(ver)
PY

VER="$(python3 - <<'PY' "$ROOT"
import re, sys
from pathlib import Path
text = (Path(sys.argv[1]) / "Cargo.toml").read_text(encoding="utf-8")
block = re.search(r"(?s)\[workspace\.package\](.*?)(\n\[|\Z)", text).group(1)
print(re.search(r'(?m)^version\s*=\s*"([^"]+)"', block).group(1))
PY
)"

echo
echo "Synced PdfCraft engine to version $VER (ref $REF)."
echo "gradle.properties pdfcraft.version set to $VER."
echo "Next: fix any Android-only compile breaks, bump pdfcraft.androidBuild if shipping, then build."
