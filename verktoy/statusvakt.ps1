# Statussiden som alltid svarer. Kjoeres paa en PC som alltid er paa, og deles bare paa Tailscale.
# Er nettbrettet paa nett, sendes du rett til den vanlige siden. Er det borte, vises siste kjente utgave med beskjed om naar den er fra.
#   .\statusvakt.ps1 -Installer    legger den inn, starter den, og starter den igjen ved innlogging
#   .\statusvakt.ps1 -Fjern        tar den bort igjen
param([string]$Nettbrett='bestemor',[int]$Port=8099,[switch]$Installer,[switch]$Fjern,[string]$Mappe="$env:USERPROFILE\BestemorStatus")
$ErrorActionPreference='Stop'; $oppgave='Bestemor statusside'; $ts="$env:ProgramFiles\Tailscale\tailscale.exe"
if($Fjern){ Stop-ScheduledTask $oppgave -ErrorAction SilentlyContinue; Unregister-ScheduledTask $oppgave -Confirm:$false -ErrorAction SilentlyContinue; & $ts serve --http=80 off; 'Statussiden er tatt bort.'; return }
New-Item -ItemType Directory -Force $Mappe | Out-Null
if($Installer){
  $fil="$Mappe\statusvakt.ps1"; if($PSCommandPath -and $PSCommandPath -ne $fil){ Copy-Item $PSCommandPath $fil -Force }
  $a=New-ScheduledTaskAction -Execute 'powershell.exe' -Argument "-NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File `"$fil`" -Nettbrett $Nettbrett -Port $Port"
  $v=New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries -StartWhenAvailable -RestartCount 99 -RestartInterval (New-TimeSpan -Minutes 1) -ExecutionTimeLimit ([TimeSpan]::Zero)
  Stop-ScheduledTask $oppgave -ErrorAction SilentlyContinue
  Register-ScheduledTask $oppgave -Action $a -Trigger (New-ScheduledTaskTrigger -AtLogOn -User "$env:USERDOMAIN\$env:USERNAME") -Settings $v -Force | Out-Null; Start-ScheduledTask $oppgave
  & $ts serve --bg --http=80 $Port | Out-Null; if($LASTEXITCODE){ throw 'Tailscale ville ikke dele siden' }
  $ok=$false; for($i=0;$i -lt 20 -and !$ok;$i++){ Start-Sleep -Milliseconds 500; try { $ok=(Invoke-WebRequest "http://127.0.0.1:$Port/paanett" -UseBasicParsing -TimeoutSec 4).StatusCode -eq 200 } catch {} }
  if(!$ok){ throw 'Siden startet ikke' }; $navn=((& $ts status --json | Out-String | ConvertFrom-Json).Self.DNSName -split '\.')[0]; "Ferdig. Adressen er http://$navn/"; return
}

# --- henteren: spoer hvert minutt, og tar bare vare paa hele, gyldige svar
$delt=[hashtable]::Synchronized(@{ Sist=[long]0; Kjor=$true })
$merke="$Mappe\sist.txt"; if(Test-Path $merke){ $delt.Sist=[long](Get-Content $merke -Raw) }
$rs=[runspacefactory]::CreateRunspace(); $rs.Open(); $ps=[powershell]::Create(); $ps.Runspace=$rs
[void]$ps.AddScript({ param($delt,$Nettbrett,$Mappe,$merke)
  function Hent($sti,$fil){ $ny="$Mappe\$fil.ny"; & curl.exe -s -f -m 25 -o $ny "http://${Nettbrett}:8080$sti" 2>$null; if($LASTEXITCODE -or !(Test-Path $ny) -or (Get-Item $ny).Length -lt 2){ return $false }
    if($fil -like '*.json'){ try { [void](ConvertFrom-Json ([IO.File]::ReadAllText($ny))) } catch { return $false } }; Move-Item $ny "$Mappe\$fil" -Force; $true }
  $n=0; while($delt.Kjor){
    try { if(Hent '/status' 'status.json'){ $delt.Sist=[DateTimeOffset]::Now.ToUnixTimeMilliseconds(); [IO.File]::WriteAllText($merke,"$($delt.Sist)"); [void](Hent '/logg' 'logg.json'); if($n % 60 -eq 0 -or !(Test-Path "$Mappe\panel.html")){ [void](Hent '/' 'panel.html') }; $n++ } } catch { }
    Start-Sleep 60 }
}).AddArgument($delt).AddArgument($Nettbrett).AddArgument($Mappe).AddArgument($merke); [void]$ps.BeginInvoke()

function Naa { [DateTimeOffset]::Now.ToUnixTimeMilliseconds() }
function PaaNett { if((Naa)-$delt.Sist -lt 180000){ return $true }; $c=New-Object Net.Sockets.TcpClient; try { $c.ConnectAsync($Nettbrett,8080).Wait(2500) -and $c.Connected } catch { $false } finally { $c.Close() } }
function Klokke([long]$ms){ $t=[DateTimeOffset]::FromUnixTimeMilliseconds($ms).LocalDateTime; $d=$t.Date; $k=$t.ToString('HH.mm'); if($d -eq (Get-Date).Date){ "i dag kl. $k" } elseif($d -eq (Get-Date).Date.AddDays(-1)){ "i g&aring;r kl. $k" } else { $t.ToString('d. MMMM',[Globalization.CultureInfo]'nb-NO')+" kl. $k" } }
function Siden([long]$ms){ $m=[math]::Floor(((Naa)-$ms)/60000); if($m -lt 60){ "$m minutter" } elseif($m -lt 2880){ $t=[math]::Floor($m/60); if($t -eq 1){'1 time'}else{"$t timer"} } else { "$([math]::Floor($m/1440)) d&oslash;gn" } }
# Foer vi har sett nettbrettet selv, vet Tailscale naar det sist var paa nett.
function SistTailscale { try { $j=& $ts status --json | Out-String | ConvertFrom-Json; $p=$j.Peer.PSObject.Properties.Value | Where-Object { $_.HostName -eq $Nettbrett -or $_.DNSName -like "$Nettbrett.*" } | Select-Object -First 1; $t=[DateTimeOffset]$p.LastSeen; if($t.Year -gt 2000){ return $t.ToUnixTimeMilliseconds() } } catch { }; 0 }
function Batteri { try { $s=ConvertFrom-Json ([IO.File]::ReadAllText("$Mappe\status.json")); "Batteriet var p&aring; $($s.batteriProsent) %$(if($s.lader){', til lading'}else{', ikke til lading'})." } catch { '' } }
$igjen='<script>setInterval(()=>fetch("/paanett").then(r=>r.json()).then(x=>{if(x.paa)location.reload()}).catch(()=>{}),20000)</script>'
function Side {
  $kjent=$delt.Sist -gt 0 -and (Test-Path "$Mappe\panel.html"); $sist=if($kjent){ $delt.Sist } else { SistTailscale }
  $tekst=if($sist){ "<b style=`"display:block;font-size:24px;line-height:1.25`">Nettbrettet er ikke p&aring; nett</b>Sist p&aring; nett $(Klokke $sist), for $(Siden $sist) siden. $(if($kjent){Batteri})" } else { '<b style="display:block;font-size:24px">Nettbrettet er ikke p&aring; nett</b>Vet ikke n&aring;r det sist var p&aring;.' }
  $hjelp=if($kjent){'Alt under er slik det var da.'}else{'Det er ikke lagret noe &aring; vise enn&aring;. Det skjer f&oslash;rste gang nettbrettet er p&aring; nett.'}
  $boks="<div role=`"status`" style=`"background:#b3261e;color:#fff;border-radius:22px;padding:16px 18px;margin-bottom:14px`">$tekst<br>$hjelp Det kan v&aelig;re sl&aring;tt av, tomt for str&oslash;m eller uten nett. Siden bytter selv n&aring;r det er tilbake.</div>"
  if(!$kjent){ return "<!doctype html><html lang=`"no`"><meta charset=`"utf-8`"><meta name=`"viewport`" content=`"width=device-width,initial-scale=1`"><title>Bestemor</title><body style=`"margin:0 auto;max-width:700px;padding:20px 16px;font:600 17px/1.5 system-ui;background:#fff4ea;color:#3c1f2d`"><h1 style=`"font-size:27px`">Bestemor</h1>$boks$igjen</html>" }
  $h=[IO.File]::ReadAllText("$Mappe\panel.html"); $i=$h.IndexOf('<header>'); if($i -lt 0){ throw 'Ukjent side' }
  # Klokka i siden stilles til da svaret kom, saa batterikurven og "for ... siden" stemmer. Knapper som trenger nettbrettet, skjules.
  $h.Insert($i,"<style>#sk,.kn,#m,#andre{display:none!important}</style>$boks<script>{const n=$($delt.Sist);Date.now=()=>n}</script>$igjen")
}
function Svar($s,[int]$kode,[string]$type,[string]$tekst,[string]$mer=''){ $b=[Text.Encoding]::UTF8.GetBytes($tekst); $h=[Text.Encoding]::ASCII.GetBytes("HTTP/1.1 $kode OK`r`nContent-Type: $type; charset=utf-8`r`nContent-Length: $($b.Length)`r`nCache-Control: no-store`r`nX-Frame-Options: DENY`r`nX-Content-Type-Options: nosniff`r`n${mer}Connection: close`r`n`r`n"); $s.Write($h,0,$h.Length); $s.Write($b,0,$b.Length); $s.Flush() }

# --- siden: lytter bare paa denne PC-en, og Tailscale deler den videre
$l=New-Object Net.Sockets.TcpListener([Net.IPAddress]::Loopback,$Port); $l.Start()
try { while($true){
  $k=$l.AcceptTcpClient(); try {
    $k.ReceiveTimeout=3000; $k.SendTimeout=8000; $s=$k.GetStream(); $r=New-Object IO.StreamReader($s,[Text.Encoding]::ASCII); $forste=$r.ReadLine(); $vert=''; for($i=0;$i -lt 60;$i++){ $x=$r.ReadLine(); if(!$x){ break }; if($x -match '^host:\s*(\S+)'){ $vert=$Matches[1] } }
    # Andre nettsider skal ikke kunne lese dette. Bare navn Tailscale deler ut, og PC-en selv, slipper til.
    if($vert -notmatch '^([a-z0-9-]{1,63}(\.[a-z0-9-]{1,63}\.ts\.net)?|127\.0\.0\.1)(:\d+)?$'){ Svar $s 403 'text/plain' 'avvist' }
    elseif($forste -notmatch '^GET (/[^ ?]*)'){ Svar $s 405 'text/plain' 'bare lesing' }
    else { switch($Matches[1]){
      '/' { if(PaaNett){ Svar $s 302 'text/plain' '' "Location: http://${Nettbrett}:8080/`r`n" } else { Svar $s 200 'text/html' (Side) } }
      '/paanett' { Svar $s 200 'application/json' "{`"paa`":$((PaaNett).ToString().ToLower()),`"sist`":$($delt.Sist)}" }
      '/status' { Svar $s 200 'application/json' ([IO.File]::ReadAllText("$Mappe\status.json")) }
      '/logg' { Svar $s 200 'application/json' ([IO.File]::ReadAllText("$Mappe\logg.json")) }
      '/andre/status' { Svar $s 200 'application/json' '{}' }
      default { Svar $s 404 'text/plain' 'finnes ikke' } } }
  } catch { try { Svar $s 500 'text/plain' 'Noe gikk galt. Last siden paa nytt.' } catch { } } finally { $k.Close() }
} } finally { $l.Stop(); $delt.Kjor=$false }
