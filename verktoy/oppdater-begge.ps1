# TCL-en får alltid nyeste testversjon, og bestemor bare versjoner som er gjort stabile. Ingen av dem byttes mens de er i bruk.
# Kjøres av en planlagt oppgave. Kontakter ikke et nettbrett som alt har riktig versjon.
$ErrorActionPreference = 'Continue'
$repo = 'nacalai/bestemor-meny'; $app = 'no.willumsen.bestemormeny'
$mappe = Join-Path $env:LOCALAPPDATA 'bestemor'; New-Item -ItemType Directory -Force $mappe | Out-Null
$logg = Join-Path $mappe 'logg.txt'; $husk = Join-Path $mappe 'versjoner.json'
function Logg($t) { $l = "$(Get-Date -Format 'yyyy-MM-dd HH:mm') $t"; $l; Add-Content $logg $l -Encoding UTF8 }
if ((Test-Path $logg) -and (Get-Item $logg).Length -gt 200KB) { Get-Content $logg -Tail 300 | Set-Content "$logg.ny" -Encoding UTF8; Move-Item "$logg.ny" $logg -Force }

$test = gh api "repos/$repo/releases" --jq '[.[]|select(.draft|not)|.tag_name|ltrimstr(\"v\")|tonumber]|max' 2>$null
$stabil = gh api "repos/$repo/releases/latest" --jq '.tag_name|ltrimstr(\"v\")' 2>$null
if ("$test" -notmatch '^\d+$' -or "$stabil" -notmatch '^\d+$') { Logg 'Fikk ikke spurt GitHub'; exit 1 }
$har = @{}; if (Test-Path $husk) { (Get-Content $husk -Raw | ConvertFrom-Json).PSObject.Properties | ForEach-Object { $har[$_.Name] = $_.Value } }

foreach ($n in @(@{navn='TCL'; ip='100.69.164.111'; skal=[int]$test; vent=$true}, @{navn='Bestemor'; ip='100.118.29.55'; skal=[int]$stabil; vent=$true})) {
    if ([int]($har[$n.navn]) -ge $n.skal) { continue }
    $s = "$($n.ip):5555"; adb connect $s | Out-Null
    if ("$(adb -s $s get-state 2>&1)".Trim() -ne 'device') { # etter omstart: appen slår på trådløs feilsøking og sier hvilken port
        try { $porter = (Invoke-RestMethod "http://$($n.ip):8765/adb" -Method Post -TimeoutSec 45).porter } catch { $porter = @() }
        foreach ($p in $porter) { if ("$(adb connect "$($n.ip):$p" 2>&1)" -match '^(already )?connected') { Start-Sleep 1; adb -s "$($n.ip):$p" tcpip 5555 | Out-Null; Start-Sleep 4; adb disconnect "$($n.ip):$p" | Out-Null; adb connect $s | Out-Null; Start-Sleep 1; break } }
    }
    if ("$(adb -s $s get-state 2>&1)".Trim() -ne 'device') { Logg "$($n.navn): svarer ikke, prøver igjen senere"; continue }
    $na = [int][regex]::Match("$(adb -s $s shell dumpsys package $app)", 'versionCode=(\d+)').Groups[1].Value
    if ($na -eq 0) { Logg "$($n.navn): appen er ikke installert"; continue }
    if ($na -lt $n.skal) {
        if ($n.vent) {
            try { $t = (Invoke-RestMethod "http://$($n.ip):8765/status" -TimeoutSec 10).tilstand } catch { $t = 'ukjent' }
            if ($t -eq 'ukjent') { # statussiden svarer ikke: spør nettbrettet direkte
                $kraft = "$(adb -s $s shell dumpsys power)"; $lyd = "$(adb -s $s shell dumpsys audio)"; $kamera = "$(adb -s $s shell dumpsys media.camera)"
                $rort = [regex]::Match($kraft, 'lastUserActivityTime=\d+ \((\d+) ms ago')
                $stille = $kraft -match 'mWakefulness=Asleep' -or ($rort.Success -and [long]$rort.Groups[1].Value -gt 300000)
                if ($stille -and $lyd -match 'Actual mode = MODE_NORMAL' -and $kamera -match 'Active Camera Clients:\s*\[\]') { $t = 'ledig' }
            }
            if ($t -ne 'ledig') { Logg "$($n.navn): v$($n.skal) venter, tilstand er $t"; continue }
        }
        $til = Join-Path $mappe "v$($n.skal)"
        gh release download "v$($n.skal)" -R $repo -D $til --clobber 2>$null
        $apk = Join-Path $til 'bestemor-meny.apk'; $info = Join-Path $til 'versjon.json'
        if (-not (Test-Path $apk) -or -not (Test-Path $info) -or (Get-FileHash $apk).Hash -ne (Get-Content $info -Raw | ConvertFrom-Json).sha256) { Logg "$($n.navn): nedlastingen stemmer ikke"; continue }
        $svar = (adb -s $s install -r -i $app $apk 2>&1 | Out-String).Trim() # -i: appen står som sin egen installatør, og kan oppdatere seg selv uten å spørre
        if ($svar -notmatch 'Success') { Logg "$($n.navn): feilet: $svar"; continue }
        Logg "$($n.navn): v$na -> v$($n.skal)"
        $na = $n.skal
    }
    $har[$n.navn] = $na; $har | ConvertTo-Json | Set-Content $husk -Encoding UTF8
}
Get-ChildItem $mappe -Directory -Filter 'v*' | Where-Object { $_.Name -notin "v$test", "v$stabil" } | Remove-Item -Recurse
