# Oppskrift: nytt til bestemor

Når appen får en vesentlig endring, skal Claude **foreslå en nyhet uten å bli bedt om det**, samtidig med at testversjonen er klar på TCL-en. Familien godkjenner teksten. Uten godkjenning vises ingenting hos bestemor.

## Trengs det en nyhet?

| Endring | Hva hun får |
| --- | --- |
| Noe hun bruker har flyttet seg, ser annerledes ut eller virker på en ny måte. En helt ny ting hun kan ha glede av. | **Nyhet over hele skjermen** |
| En liten, synlig ting på én side, som en ny knapp | **Boble** som peker på den (`Tips.java`) |
| Feilretting, fart, utseende hun ikke merker, fjernstyring og alt under panseret | **Ingenting** |

- Høyst én nyhet i uka. Er det flere endringer, samles de.
- Høyst tre steg. Er det mer, velg det viktigste.
- Venter en godkjent nyhet fortsatt på å bli vist, slås den sammen med den neste. Nyheter vi har valgt bort, tas ikke opp igjen. Hun skal aldri få to på rad.

## Slik ser den ut

1. **Hilsen:** «Hei, bestemor! Jeg har lagt til noe nytt på nettbrettet ditt.» + hvor mange ting + «Hilsen Nicolai». Knapp: **Vis meg**.
2. **Ett steg per ting:** bilde til venstre med ring rundt det nye, tekst til høyre. Knapp: **Forstått**, alltid på samme sted.
3. Etter siste «Forstått» er hun på hjemskjermen.

Ingen øving, ingen «Hopp over», ingen «Ikke nå», ingen lyd. Det ble prøvd og var for mye.

## Slik skrives teksten

- Tittel: det hun kan gjøre, 2–4 ord. «Fortsett der du slapp».
- Så to korte avsnitt: hva det er, og hva hun trykker på. Høyst 12 ord i hver setning.
- Bruk de samme ordene som står på skjermen hennes.
- Ikke skriv «oppdatering», «versjon», «funksjon», «app» eller «meny».
- Nevn bare det hun kan se.

## Forslaget til familien

Kopier og fyll ut:

> **Forslag til nyhet: `<id>`**
> **Hvorfor:** `<hva hun ellers ville lurt på>`
> **Hilsen:** Hei, bestemor! Jeg har lagt til noe nytt på nettbrettet ditt. Det er `<antall>` ting.
> 1. **`<Tittel>`:** `<Hva det er.>` `<Hva hun trykker på.>` Ring rundt: `<hva>`

## Slik bygges den

1. `NyttActivity.java`: ny `ID` (for eksempel `radio-1`, aldri brukt før), `ANTALL`, `TITTEL` og `TEKST`. Rett antallet i `hilsen()`.
2. Bildet til hvert steg: `brett()` tegner et lite nettbrett med hjemskjermen, `piler()` en ekte rad. Lag en ny metode for andre sider. `pek(visning, runding)` setter ringen.
3. Det samme `id` settes i `oppsett.json`, med `"klar": false`, i både `bestemor-oppsett` og `app/src/main/assets`.
4. Se på alle stegene på TCL-en. «Vis nyheten på nytt» i Menyoppsett starter den om igjen. TCL-en viser den selv om `klar` er false.
5. Send skjermbilder og tekst til godkjenning.
6. Etter ja: gjør versjonen stabil, vent til bestemor har den, og sett `"klar": true` i `bestemor-oppsett`.

Hun ser nyheten neste gang hun kommer til hjemskjermen, aldri under en samtale, og høyst tre ganger hvis hun ikke fullfører.

## Loggen

| ID | Innhold | Status |
| --- | --- | --- |
| `forsiden-1` | Fortsett der du slapp, Ring familien, Se flere programmer | Laget 28.12.2026. **Ikke vist** (`klar: false`). Vi valgte å ikke vise den. |
