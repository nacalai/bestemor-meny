# Finner nettbrettet over Tailscale og kobler til adb paa fast port 5555.
# Bruk:  .\koble-til.ps1          koble til
#        .\koble-til.ps1 -Status  vis batteri, versjon og manglende apper
param([string]$Navn = 'bestemortablet', [switch]$Status)
$ip = (tailscale ip -4 $Navn | Select-Object -First 1).Trim()
if (-not $ip) { throw "Finner ikke $Navn i Tailscale" }
$rot = "http://${ip}:8765"
if ($Status) { Invoke-RestMethod "$rot/status" -TimeoutSec 15 | ConvertTo-Json; return }
function Klar { (adb devices) -match [regex]::Escape("${ip}:5555") + '\s+device$' }
adb disconnect "${ip}:5555" 2>$null | Out-Null
adb connect "${ip}:5555" | Out-Null; Start-Sleep 1
if (Klar) { "Tilkoblet ${ip}:5555"; return }
"Fast port er stengt. Ber nettbrettet finne en annen vei inn ..."
$svar = Invoke-RestMethod "$rot/adb" -Method Post -TimeoutSec 180
foreach ($p in $svar.porter) {
    if ((adb connect "${ip}:$p") -match '^(already )?connected') {
        Start-Sleep 1
        adb -s "${ip}:$p" tcpip 5555 2>$null | Out-Null
        Start-Sleep 4
        adb connect "${ip}:5555" | Out-Null; Start-Sleep 1
        if (Klar) { adb disconnect "${ip}:$p" 2>$null | Out-Null; "Tilkoblet ${ip}:5555 (via $p)"; return }
    }
}
throw "Kom ikke inn. Porter: $($svar.porter -join ', '). Sjekk at Traadlos feilsoking er paa og at PC-en er paret."
