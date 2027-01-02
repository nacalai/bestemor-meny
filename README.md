# Bestemors meny

En knapp over GrandmaCall som åpner en enkel meny, og en «Til bildene»-knapp som alltid fører tilbake.

- **Endre menyen:** https://nacalai.github.io/bestemor-oppsett/ (rekkefølge, navn, farger, skjul/vis)
- **Ny versjon av appen:** push til `main`. GitHub bygger, signerer og publiserer.
- **Installere den:** `adb install -r` fra PC-en gir ingen dialog. Selvinstallering på nettbrettet virker, men utløser Play Protect («installer uten å skanne»). Derfor står «Nye appversjoner» til «Installeres ikke» på styringssiden.
- **Nyheter:** RSS fra kildene i `oppsett.json`. Saker avisen har merket som bare for abonnenter, vises ikke.
- **Koble til nettbrettet:** `verktoy/koble-til.ps1` fra en PC i samme Tailscale-nett. `-Status` viser teknisk status.
- **Teknisk side på nettbrettet:** hold på overskriften i menyen i fem sekunder.

## Regler

- Signeringsnøkkelen ligger i `Dokumenter\bestemor-nokkel` på PC-en og som hemmelighet på GitHub. Mister du begge, kan ikke appen oppdateres. Ta sikkerhetskopi.
- Statussiden (port 8765) svarer bare på Tailscale. Den viser aldri skjerm, kamera, lyd eller hva hun bruker.
- Menyen går tilbake til bildene av seg selv. Åpne apper blir aldri lukket automatisk.
- Knappen skjules under samtaler og når kameraet er i bruk. Den vises igjen senest etter ett minutt hvis det ikke er både bilde og lyd, for GrandmaCall kan la mikrofon og lydmodus stå på etter en samtale. Statussiden viser under `knapp` hvorfor den eventuelt er skjult.
- Knappen er borte mens GrandmaCall viser bilder i full skjerm (30 sekunder uten trykk, `bilderEtterSek` i oppsettet, 0 = alltid synlig). Den kommer tilbake på det samme trykket som henter fram ansiktene.
- Lagringsnøkkelen til styringssiden skal bare ha tilgang til `bestemor-oppsett`, aldri til dette repoet.

## Test og stabil

- Hver endring i appen blir en **testversjon** og havner på prøvenettbrettet (TCL).
- Bestemor får bare **stabile** versjoner. Gå til Actions, «Gjør stabil», «Run workflow». Uten nummer tas den nyeste testversjonen.
- `verktoy/oppdater-begge.ps1` kjøres av PC-en hvert 15. minutt. Bestemors nettbrett oppdateres bare når det er ledig.
- En versjon kan ikke rulles tilbake. Er noe galt, lages en ny versjon med rettelsen.
- `oppsett.json` (fliser, nyhetskilder, tekster) er felles og gjelder begge med en gang.

## Testing på prøvenettbrettet

Med `bestemor_dev` på ligger det en liten 🛠 på alle sidene. Den åpner snarveier: nyheter og «Nytt fra Nicolai» fra start, alle sidene og innstillingene. Den kan dras dit den ikke er i veien, og finnes ikke hos bestemor.

## Nytt til bestemor

Vesentlige endringer vises over hele skjermen med «Vis meg» og «Forstått». Oppskrift, mal og logg ligger i [NYTT.md](NYTT.md).

## TV, radio og musikk

- TV og radio er egne sider med innhold fra NRK. Kanalene står i `tv.kanaler` og `radio.kanaler` i oppsettet.
- Radio og podkast spiller videre når hun går til bildene. Lyden stopper under samtaler og fortsetter etterpå.
- Musikk viser spillelistene i `musikk` og åpner dem i Spotify. Fliser for apper som ikke er installert, vises ikke.
- Adresse, telefonnummer og andre private opplysninger skal aldri inn i disse repoene. De er offentlige.

## Nyheter

`RundeActivity` starter med bilder fra dagens saker og «Hei! Dette har skjedd siden sist» (`Aapning`), uten lyd. Et trykk hopper videre. Så kommer 3 til 10 saker etter hvor mye som har skjedd, én om gangen i kortversjon, og etter den siste kommer resten av nyhetene. «Les hele saken» åpner saken i full bredde. `Runde.java` velger sakene på nettbrettet, bare med faste regler og avisenes egne ord:

- Bare det som er nytt siden hun sist fullførte en runde. Saker hun alt har fått, kommer ikke igjen.
- Hjemme i Vesterålen først, så det viktigste ellers, og noe hyggelig til slutt. Høyst to tunge saker og tre fra samme avis.
- Høyst én sak om rikspolitikk eller storpolitikk, og bare når minst tre kilder har den. Lokale saker slipper alltid til. Store øyeblikk, som et VM-gull, løftes selv om bare én avis har dem. Kilder med `"gruppe": "sport"` bidrar bare med slike, eller det flere skriver om.
- Hver sak står alltid for seg selv, for grupper som bommer, blir synlige feil. Likhet brukes bare til å unngå samme tema to ganger i runden og til å spre lista. «Flere nyheter» har alt, også det hun har sett.

Hver sak vises som en kortversjon med «Les hele saken» ved siden av «Neste sak» (`Kortversjon.java`). Uten nøkkel er det avisens egen ingress. Med en Anthropic-nøkkel, lagt inn på `/styr` og lagret bare på nettbrettet, skriver Claude to setninger. De vises bare når alle tall og navn i dem også står i saken, og aldri flere enn 80 kall i døgnet.

Fornavnet i hilsenen legges inn med `POST /lokalt` (`fornavn`) og ligger bare på nettbrettet.

## Private opplysninger

Avtaler, bursdager, adresse, mobilnummer og bilder ligger bare på nettbrettet. De endres på `http://<tailscale-adressen>:8765/styr`, og bare enheter på Tailscale kommer inn.

## Taxi

Appen fyller ut nettskjemaet til Nordland Taxi (07550.no), og bestemor trykker selv på «Bestill taxi nå». På prøvenettbrettet er bestillingen sperret. Virker ikke skjemaet, får hun beskjed om å ringe 07550.

## Status og styring

`http://<navnet i Tailscale>:8080`, for eksempel `http://bestemor:8080`. Virker bare med Tailscale på. (8765 virker også og brukes av skriptene.)

## Egen hjemskjerm

Slås på med `"hjem": {"eget": true, "bilderEtterSek": 60, "fliser": [...]}` i oppsettet. GrandmaCall er fortsatt Androids hjemskjerm og viser familiebildene. Tar hun på bildene, åpnes vår hjemskjerm. «Ring familien» går til ansiktene i GrandmaCall. `TrykkService` gjør at det holder med ett trykk, og må slås på som tilgjengelighetstjeneste per nettbrett. Uten den må hun ta på bildene først.

## Lading

GrandmaCall ber om lading ved 20 prosent når den er framme, og oppgir at familien får beskjed. I våre egne sider og i andre apper viser `Lading` et eget varsel ved 20, 15 og 10 prosent, deretter for hver prosent og ellers hvert tiende minutt. Det stopper ikke TV eller radio.

## Når det ringer

`RingerService` ser etter anropsvarsel fra GrandmaCall og åpner GrandmaCalls egen ringeskjerm over det hun holder på med. Radio, TV og video tier. Den svarer aldri selv og leser ikke varsler fra andre apper. Slås på én gang per nettbrett:

`adb -s <nettbrett> shell cmd notification allow_listener no.willumsen.bestemormeny/no.willumsen.bestemormeny.RingerService`

## Kamera

Forstørrelsesglasset bruker kameraet bare mens siden vises. Ingenting lagres eller sendes. Siden lukkes når det ringer eller en annen app tar kameraet, slik at GrandmaCall går foran. Appen har ikke tilgang til mikrofonen.

## Videoer

`video` i oppsettet er en liste med temaer. Hvert tema har `kilder`: kanaler (`UC…`) eller spillelister (`PL…`) på YouTube. Hun ser bare videoer derfra, i en egen avspiller uten YouTube-meny.

Nye sidetyper legges i oppsettet med `"type": "app", "pakke": "no.willumsen.ny.<navn>"`. Eldre versjoner av appen hopper da over flisen i stedet for å avvise hele oppsettet.

## Bestemors TV

`tv/` er appen på Google TV-pinnen. Den har samme versjonsnummer og nøkkel som nettbrettet, og henter selv siste stabile versjon om natta.

- **Nettbrettet er fjernkontroll.** `Fjernsyn` i menyappen finner TV-en på hjemmenettet når `tv` er `auto` i de lokale opplysningene (`POST /lokalt {"tv":"auto"}`). Uten det gjør den ingenting. Knappen «Se på TV-en» vises bare når TV-en svarer.
- **Historikken eies av nettbrettet.** TV-en husker det hun har sett til nettbrettet har kvittert.
- **Ringer det, stopper TV-en** og sier fra, både når noen ringer inn og når hun ringer ut. Anropet tas alltid på nettbrettet. Etter en samtale kommer hun tilbake til fjernkontrollen, og TV-en står på pause til hun velger «Fortsett».
- **Bakgrunnen er levende, og ekte:** `Landskap` viser utsikten fra Sortland over sundet. Fjellene er regnet ut av åpne høydedata ([Terrain Tiles](https://registry.opendata.aws/terrain-tiles/), for Norge data fra © Kartverket) med skriptene i `verktoy/landskap`, litt høyere enn i virkeligheten. Lyset følger sola og været der nå. `Skip` henter anløpene til Hurtigruten og Havila fra Entur, og skipet seiler inn når det skal være der, uten tekst.
- **Fjernkontrollen holder seg på bestemors side.** Hold Tilbake i fem sekunder for å komme ut i et kvarter, eller `adb shell settings put global bestemor_fri 1`.

Etter første installasjon: `appops set no.willumsen.bestemortv SYSTEM_ALERT_WINDOW allow`, `settings put secure enabled_accessibility_services no.willumsen.bestemortv/no.willumsen.bestemortv.Hjelper`, og `settings put global low_power_standby_enabled 0` så den kan vekkes fra nettbrettet.

TV-lyden styres over HDMI-CEC. Google slår det av når fjernkontrollen settes opp med IR. Slå det på igjen og start pinnen på nytt: `cmd hdmi_control cec_setting set volume_control_enabled 1` og `settings put system AudioService_DeviceVolumeBehavior_hdmi 1`. Svarer ikke TV-en på CEC, virker verken lyd, av/på eller inngangsbytte fra nettbrettet. Skjul da lydknappene med `POST /lokalt {"tvLyd":"av"}`.

Står noe på TV-en, fører et trykk på familiebildene rett til fjernkontrollen (`FjernActivity`), ikke til hjemskjermen.

## I nærheten

Fly, helikopter og Hurtigruta som er så nær at hun kunne hørt eller sett dem, kommer opp over familiebildene (`Naer`, `NaerActivity`, `Kart`). Bare mellom 9 og 21, når hun ser på bildene, og aldri under en samtale eller mens noe står på TV-en. Høyst tre fly om dagen. Siden lukker seg når det er langt borte.

- **Fly:** [adsb.lol](https://adsb.lol), med [adsb.fi](https://adsb.fi) i reserve. Rute og eier fra [adsbdb](https://www.adsbdb.com). Alle fly og helikoptre er ikke med.
- **Skip:** tidene fra Entur, og posisjonen fra [Kystverkets åpne AIS-strøm](https://www.kystverket.no/en/sea-transport-and-ports/ais/access-to-ais-data/) (NLOD). Skipet vises først når det faktisk er på vei inn. Den kobler seg til i korte støt.
- **Kart:** © Kartverket. **Bilder:** Wikimedia Commons, med fotograf og lisens i `assets/naer/bilder.tsv`. De er gjort mindre. Lunden i quizen: Richard Bartz, CC BY-SA 3.0, beskåret.
- **Quizen:** kart fra [Natural Earth](https://www.naturalearthdata.com) og Kartverket (CC BY 4.0), flagg fra flagcdn.com, og lydeffekter av opptak fra [VSCO 2 Community Edition](https://github.com/sgossner/VSCO-2-CE) (CC0). Bilder og naturlyder hentes fra Wikimedia Commons når de vises.

## Skjer på Sortland

`Skjer` leser programmet til Kulturfabrikken én gang i døgnet. Seniorkino, konserter og lignende velges først, og nevnes på hjemskjermen dagen før og samme dag.

## Spill

Sudoku har 6 × 6 ruter og alltid én løsning. «Dagens kryssord» er nytt hver dag, har hele alfabetet på faste plasser nederst og lages på nettbrettet (`Kryssord`) av ordene i `assets/kryssord-ord.txt`. De tar aldri slutt. Nye ord legges til som `ORD|Hint`. Spillene har små toner, men tier når TV-en eller radioen står på.

## Avspilling fra NRK

- **Høyst 540p**, for å spare mobildata (`Kvalitet`). Det bruker rundt 40 % mindre enn 720p. Full kvalitet: `POST /lokalt {"kvalitet":"720"}` på nettbrettet og `adb shell settings put global bestemor_kvalitet 720` på TV-en.
- **Teksting er alltid på** (`TEKSTING` i `SpillerActivity` og `TvActivity`). Programmer har «på all tale» som standard. Direktekanalene har to spor, og spilleren velger «kun ved annet språk» hvis vi ikke bytter. Noen gamle programmer har ingen teksting hos NRK.
- **Adressen til spilleren må være ny for hvert program** (`?n=…&id=…`). Er bare delen etter `#` ny, blir det gamle programmet stående, og framdriften havner på feil program.
- **Direktesending:** `epgBuffer`-lenken fjernes fra svaret fra NRK, ellers stopper spilleren.
