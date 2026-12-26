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
- Knappen skjules under samtaler og når kameraet er i bruk.
- Lagringsnøkkelen til styringssiden skal bare ha tilgang til `bestemor-oppsett`, aldri til dette repoet.
