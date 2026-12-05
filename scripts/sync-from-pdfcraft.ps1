<#
.SYNOPSIS
  Refresh this Android tree's engine from storytold/pdfcraft.

.DESCRIPTION
  Copies crates/, assets/, and vendor/ from a pinned PdfCraft ref into this repo,
  then aligns apps/pdfcraft-android/android/gradle.properties pdfcraft.version
  with Cargo.toml [workspace.package] version. Does not touch apps/pdfcraft-android
  UI code. Bump pdfcraft.androidBuild yourself when you ship an APK.

.PARAMETER Ref
  Git ref of storytold/pdfcraft (branch, tag, or SHA). Default: main.

.PARAMETER Source
  Existing local checkout of storytold/pdfcraft. Skips clone when set.

.EXAMPLE
  .\scripts\sync-from-pdfcraft.ps1 -Ref v0.23.1
  .\scripts\sync-from-pdfcraft.ps1 -Source D:\src\pdfcraft
#>
[CmdletBinding()]
param(
    [string]$Ref = "main",
    [string]$Source = ""
)

$ErrorActionPreference = "Stop"
$Root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$UpstreamUrl = "https://github.com/storytold/pdfcraft.git"

function Copy-Tree([string]$From, [string]$To) {
    if (-not (Test-Path $From)) { throw "Missing source path: $From" }
    if (Test-Path $To) { Remove-Item -Recurse -Force $To }
    New-Item -ItemType Directory -Force -Path (Split-Path $To) | Out-Null
    Copy-Item -Recurse -Force $From $To
}

$temp = $null
try {
    if ($Source) {
        $src = (Resolve-Path $Source).Path
        Write-Host "Using local PdfCraft at $src"
    } else {
        $temp = Join-Path ([System.IO.Path]::GetTempPath()) ("pdfcraft-sync-" + [guid]::NewGuid().ToString("n"))
        Write-Host "Cloning $UpstreamUrl @ $Ref …"
        git clone --depth 1 --branch $Ref $UpstreamUrl $temp
        if ($LASTEXITCODE -ne 0) {
            # shallow clone by branch fails for arbitrary SHAs; fall back
            git clone $UpstreamUrl $temp
            Push-Location $temp
            git checkout $Ref
            Pop-Location
        }
        $src = $temp
    }

    Write-Host "Syncing crates/, assets/, vendor/ …"
    Copy-Tree (Join-Path $src "crates") (Join-Path $Root "crates")
    Copy-Tree (Join-Path $src "assets") (Join-Path $Root "assets")
    if (Test-Path (Join-Path $src "vendor")) {
        Copy-Tree (Join-Path $src "vendor") (Join-Path $Root "vendor")
    }

    # Root cargo / lock / attribution: take upstream versions, then restore Android workspace members.
    $androidCargoMembers = @'
members = ["crates/a11y", "crates/annot", "crates/audit", "crates/automation", "crates/compare", "crates/content", "crates/cos", "crates/create", "crates/crypt", "crates/edit", "crates/engine", "crates/export", "crates/filters", "crates/fonts", "crates/forms", "crates/geom", "crates/js", "crates/measure", "crates/model", "crates/ocr", "crates/optimize", "crates/oracle", "crates/organize", "crates/platform", "crates/preflight", "crates/print", "crates/redact", "crates/render", "crates/sign", "crates/testkit", "crates/xfa", "crates/xfdf", "apps/pdfcraft-android", "apps/pdfcraft-android/bindgen"]
exclude = ["vendor"]
'@

    foreach ($name in @("Cargo.toml", "Cargo.lock", "ATTRIBUTION.toml", "ATTRIBUTION.md", "NOTICE", "clippy.toml", "rustfmt.toml")) {
        $from = Join-Path $src $name
        if (Test-Path $from) { Copy-Item -Force $from (Join-Path $Root $name) }
    }

    $cargoPath = Join-Path $Root "Cargo.toml"
    $cargo = Get-Content $cargoPath -Raw
    # Replace workspace members block with the Android app's known set (desktop apps/* are not in this repo).
    $cargo = [regex]::Replace(
        $cargo,
        '(?ms)^members\s*=\s*\[[^\]]*\]\s*^exclude\s*=\s*\[[^\]]*\]',
        $androidCargoMembers.Trim()
    )
    # Drop default-members that name desktop apps missing here.
    $cargo = [regex]::Replace($cargo, '(?m)^default-members\s*=\s*\[[^\]]*\]\r?\n', '')
    [System.IO.File]::WriteAllText($cargoPath, $cargo)

    $block = [regex]::Match($cargo, '(?s)\[workspace\.package\](.*?)(\n\[|\z)').Groups[1].Value
    $ver = [regex]::Match($block, '(?m)^version\s*=\s*"([^"]+)"').Groups[1].Value
    if (-not $ver) { throw "Could not read [workspace.package] version from Cargo.toml" }

    $props = Join-Path $Root "apps/pdfcraft-android/android/gradle.properties"
    $p = Get-Content $props -Raw
    $p = [regex]::Replace($p, '(?m)^pdfcraft\.version=.*$', "pdfcraft.version=$ver")
    [System.IO.File]::WriteAllText($props, $p)

    Write-Host ""
    Write-Host "Synced PdfCraft engine to version $ver (ref $Ref)."
    Write-Host "gradle.properties pdfcraft.version set to $ver."
    Write-Host "Next: fix any Android-only compile breaks, bump pdfcraft.androidBuild if shipping, then build."
}
finally {
    if ($temp -and (Test-Path $temp)) { Remove-Item -Recurse -Force $temp }
}
