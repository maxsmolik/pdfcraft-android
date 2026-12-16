# Sync engine trees from storytold/pdfcraft into this Android checkout.
# Does not overwrite apps/pdfcraft-android. Restores Android workspace members and pdfcraft.version.
# Usage:
#   .\scripts\sync-from-pdfcraft.ps1 -Ref main
#   .\scripts\sync-from-pdfcraft.ps1 -Ref v0.23.2
#   .\scripts\sync-from-pdfcraft.ps1 -Source D:\src\pdfcraft
param(
    [string]$Ref = "main",
    [string]$Source = ""
)
$ErrorActionPreference = "Stop"
$Root = Split-Path $PSScriptRoot -Parent
Set-Location $Root

$androidMembers = @("apps/pdfcraft-android", "apps/pdfcraft-android/bindgen")
$tmp = $null

function Copy-Tree([string]$from, [string]$to) {
    if (Test-Path $to) { Remove-Item -LiteralPath $to -Recurse -Force }
    $parent = Split-Path $to -Parent
    if ($parent -and -not (Test-Path $parent)) {
        New-Item -ItemType Directory -Path $parent -Force | Out-Null
    }
    Copy-Item -LiteralPath $from -Destination $to -Recurse -Force
}

function Ensure-AndroidMembers {
    $cargo = Join-Path $Root "Cargo.toml"
    $text = Get-Content $cargo -Raw
    $needMembers = ($text -notmatch '"apps/pdfcraft-android"') -or ($text -notmatch '"apps/pdfcraft-android/bindgen"')
    if ($needMembers) {
        Write-Host "Ensuring Android members in Cargo.toml…"
        $crateDirs = Get-ChildItem (Join-Path $Root "crates") -Directory | ForEach-Object { "crates/$($_.Name)" }
        $members = @($crateDirs) + $androidMembers | ForEach-Object { "`"$_`"" }
        $memberLine = "members = [" + ($members -join ", ") + "]"
        $text = [regex]::Replace($text, '(?m)^members\s*=\s*\[[^\]]*\]', $memberLine, 1)
        if ($text -notmatch '"apps/pdfcraft-android"') { throw "could not rewrite members = [...] in Cargo.toml" }
    }
    # storytold lists desktop apps that this Android fork does not ship
    $defaultLine = 'default-members = ["apps/pdfcraft-android", "apps/pdfcraft-android/bindgen"]'
    if ($text -match '(?m)^default-members\s*=') {
        $text = [regex]::Replace($text, '(?m)^default-members\s*=\s*\[[^\]]*\]', $defaultLine, 1)
    } else {
        $text = [regex]::Replace($text, '(?m)^(exclude\s*=\s*\[[^\]]*\])', "`$1`n$defaultLine", 1)
    }
    Set-Content -Path $cargo -Value $text -NoNewline
}

function Sync-GradleVersion {
    $cargo = Join-Path $Root "Cargo.toml"
    $ver = $null
    $inPkg = $false
    foreach ($line in Get-Content $cargo) {
        if ($line -match '^\[workspace\.package\]') { $inPkg = $true; continue }
        if ($inPkg -and $line -match '^\[') { break }
        if ($inPkg -and $line -match '^\s*version\s*=\s*"([^"]+)"') { $ver = $Matches[1]; break }
    }
    $gp = Join-Path $Root "apps/pdfcraft-android/android/gradle.properties"
    if (-not ((Test-Path $gp) -and $ver)) { return }
    $gpText = Get-Content $gp -Raw
    $updated = [regex]::Replace($gpText, '(?m)^pdfcraft\.version=.*$', "pdfcraft.version=$ver")
    if ($updated -ne $gpText) {
        Set-Content $gp $updated -NoNewline
        Write-Host "Updated gradle pdfcraft.version=$ver"
    } else {
        Write-Host "pdfcraft.version already $ver"
    }
}

try {
    if ($Source) {
        if (-not (Test-Path $Source)) { throw "Source not found: $Source" }
        $src = (Resolve-Path $Source).Path
        Write-Host "Using local source $src"
    } else {
        if (-not (git remote get-url storytold 2>$null)) {
            git remote add storytold https://github.com/storytold/pdfcraft.git
        }
        Write-Host "Fetching storytold $Ref…"
        git fetch storytold $Ref
        $tmp = Join-Path $env:TEMP ("pdfcraft-sync-" + [guid]::NewGuid().ToString("n"))
        New-Item -ItemType Directory -Path $tmp | Out-Null
        git clone --depth 1 --branch $Ref https://github.com/storytold/pdfcraft.git (Join-Path $tmp "src")
        $src = Join-Path $tmp "src"
    }

    foreach ($dir in @("crates", "assets", "vendor")) {
        $from = Join-Path $src $dir
        if (-not (Test-Path $from)) {
            Write-Warning "Missing $dir in source; skipping"
            continue
        }
        Write-Host "Replacing $dir…"
        Copy-Tree $from (Join-Path $Root $dir)
    }

    foreach ($f in @(
        "Cargo.toml", "Cargo.lock", "rust-toolchain.toml", "rustfmt.toml", "clippy.toml",
        "ATTRIBUTION.md", "ATTRIBUTION.toml", "LICENSE-APACHE", "LICENSE-MIT", "NOTICE"
    )) {
        $from = Join-Path $src $f
        if (Test-Path $from) {
            Copy-Item -LiteralPath $from -Destination (Join-Path $Root $f) -Force
            Write-Host "Updated $f"
        }
    }

    Ensure-AndroidMembers
    Sync-GradleVersion

    Write-Host "Done. Review UniFFI / Android compile breaks, then rebuild. apps/pdfcraft-android was left untouched."
}
finally {
    if ($tmp -and (Test-Path $tmp)) {
        Remove-Item -LiteralPath $tmp -Recurse -Force -ErrorAction SilentlyContinue
    }
}
