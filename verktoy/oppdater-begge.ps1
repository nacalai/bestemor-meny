# Legger siste versjon på begge nettbrettene. Prøvenettbrettet først.
# Hopper over bestemors nettbrett hvis det er i bruk eller ikke svarer; kjør da skriptet igjen senere.
$ErrorActionPreference = 'Continue'
$repo = 'nacalai/bestemor-meny'; $mappe = Join-Path $env:TEMP 'bestemor'; New-Item -ItemType Directory -Force $mappe | Out-Null
$nett = [ordered]@{ 'TCL (prøve)' = '100.69.164.111'; 'Bestemor' = '100.118.29.55' }
$siste = gh api "repos/$repo/releases/latest" --jq .tag_name
if (-not $siste) { 'Fikk ikke spurt GitHub.'; exit 1 }
$apk = Join-Path $mappe 'bestemor-meny.apk'
gh release download $siste -R $repo -D $mappe -p 'bestemor-meny.apk' --clobber
if ($LASTEXITCODE) { 'Fikk ikke lastet ned appen.'; exit 1 }
foreach ($navn in $nett.Keys) {
    $ip = $nett[$navn]; $s = "${ip}:5555"
    adb connect $s | Out-Null
    if ("$(adb -s $s get-state 2>&1)".Trim() -ne 'device') { "${navn}: svarer ikke"; continue }
    $har = [regex]::Match("$(adb -s $s shell dumpsys package no.willumsen.bestemormeny)", 'versionCode=(\d+)').Groups[1].Value
    if ("v$har" -eq $siste) { "${navn}: har alt $siste"; continue }
    if ($navn -eq 'Bestemor') {
        try { $t = (Invoke-RestMethod "http://${ip}:8765/status" -TimeoutSec 8).tilstand } catch { $t = 'ukjent' }
        if ($t -ne 'ledig') { "${navn}: venter, tilstand er $t"; continue }
    }
    "${navn}: v$har -> $siste $(adb -s $s install -r $apk 2>&1 | Select-Object -Last 1)"
}
