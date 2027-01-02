package no.willumsen.bestemormeny;

import android.content.*;
import java.time.LocalDate;
import java.util.*;

/** Det hun har samlet i quizen: poeng, tittel, stjernedager, rekord og premier. Ingenting tas bort igjen. */
final class QuizPremier {
    private final SharedPreferences s; QuizPremier(Context c) { s = c.getSharedPreferences("quizpremier", Context.MODE_PRIVATE); }
    static final int[] TRINN = {10, 40, 120}; static final String[] TRINN_NAVN = {"Bronse", "Sølv", "Gull"}; static final int GULLRUNDE = 7;
    enum Premie {
        KART("🗺️", "Kartmester", "Finn steder og land på kartet", "Kart", "Avstander", "Land", "Verden rundt", "Kommunevåpen"), FUGL("🐦", "Fuglekjenner", "Kjenn igjen fugler og fuglesang", "Fugler", "Fuglelyder"), MUSIKK("🎵", "Musikkøre", "Kjenn igjen låter og musikk", "Låter", "Norske låter", "Musikk", "Klassisk", "Instrumenter", "Kjenningsmelodier"), VERDEN("🌍", "Verdensvant", "Flagg, hovedsteder og kjente steder", "Flagg", "Hovedsteder", "Naboland", "Verdensdeler", "Kjente steder", "Nasjonalsanger", "Verden", "Norge", "Sport"),
        NORD("🌌", "Nordlending", "Alt om Nord-Norge", QuizBank.NORD), TID("🕰️", "Husker godt", "Gamle dager, biler, TV og gåter", "NRK", "Gamle klipp", "Gamle ting", "Hva skjedde?", "Fyll inn", "Lurespørsmål", "Hører ikke hjemme", "Når var det?", "Hva skjedde først?", "Før i tiden", "Film og TV", "Bøker", "Ordtak", "Hvor lenge siden?", "Hva er eldst?", "Hoderegning", "Logoer", "Hvem sa det?", "Hvor er dette fra?", "Hvem er jeg?", "Bildegåter", "Biler", "Motor og verktøy", "Maskiner og håndverk"), NATUR("🌲", "Natur og mat", "Dyr, planter, mat og kroppen", "Natur", "Dyr", "Mat", "Dyrelyder", "Vær og natur", "Kroppen"), RASK("⚡", "Lynrask", "Svar riktig innen fire sekunder");
        final String tegn, navn, hva; final Set<String> tema; Premie(String tegn, String navn, String hva, String... tema) { this.tegn = tegn; this.navn = navn; this.hva = hva; this.tema = new HashSet<>(Arrays.asList(tema)); }
    }
    private static final int[] GRENSER = {0, 400, 1500, 4000, 10_000, 25_000}; private static final String[] TITLER = {"Quizvenn", "Quizkjenner", "Quizekspert", "Quizmester", "Stormester", "Quizlegende"};
    int antall(Premie p) { return s.getInt(p.name(), 0); } static int trinn(int antall) { int t = 0; while (t < TRINN.length && antall >= TRINN[t]) t++; return t; }
    /** Teller et riktig svar. Gir premien hvis den nettopp nådde et nytt trinn. */
    List<Premie> riktig(String tema, boolean raskt) { List<Premie> ny = new ArrayList<>(); SharedPreferences.Editor e = s.edit(); for (Premie p : Premie.values()) if (p.tema.contains(tema) || p == Premie.RASK && raskt) { int n = antall(p) + 1; e.putInt(p.name(), n); if (trinn(n) > trinn(n - 1)) ny.add(p); } e.apply(); return ny; }
    int mal(Premie p) { int t = trinn(antall(p)); return TRINN[Math.min(t, TRINN.length - 1)]; } int igjen(Premie p) { return Math.max(0, mal(p) - antall(p)); }
    /** Den hun er nærmest å vinne. Null når alt er gull. */
    Premie nest() { Premie b = null; for (Premie p : Premie.values()) if (igjen(p) > 0 && antall(p) > 0 && (b == null || igjen(p) < igjen(b))) b = p; return b; }
    int poeng() { return s.getInt("poeng", 0); } int rekord() { return s.getInt("rekord", 0); } int runder() { return s.getInt("runder", 0); }
    private int niva() { int n = 0; while (n + 1 < GRENSER.length && poeng() >= GRENSER[n + 1]) n++; return n; }
    String tittel() { return TITLER[niva()]; } String neste() { int n = niva(); return n + 1 < GRENSER.length ? GRENSER[n + 1] - poeng() + " poeng til " + TITLER[n + 1] : "Høyere går det ikke an å komme!"; } float framgang() { int n = niva(); return n + 1 < GRENSER.length ? (poeng() - GRENSER[n]) / (float) (GRENSER[n + 1] - GRENSER[n]) : 1; }
    /** Runden er ferdig. Sant hvis det ble rekord. */
    boolean ferdig(int poeng, int riktige, LocalDate dag) { boolean r = poeng > rekord(); String d = String.valueOf(dag.toEpochDay()); Set<String> alle = new HashSet<>(s.getStringSet("dager", Collections.emptySet())), gull = new HashSet<>(s.getStringSet("gull", Collections.emptySet())); alle.add(d); if (riktige >= GULLRUNDE) gull.add(d); SharedPreferences.Editor e = s.edit().putInt("poeng", poeng() + poeng).putInt("runder", runder() + 1).putStringSet("dager", alle).putStringSet("gull", gull); if (r) e.putInt("rekord", poeng); e.apply(); return r; }
    Set<Long> dager(String hva) { Set<Long> r = new HashSet<>(); for (String d : s.getStringSet(hva, Collections.emptySet())) r.add(Long.parseLong(d)); return r; }
    /** Dager på rad. I dag teller når hun har spilt, og i går holder rekka i live. */
    static int rad(Set<Long> dager, long idag) { long d = dager.contains(idag) ? idag : idag - 1; int n = 0; while (dager.contains(d)) { n++; d--; } return n; }
}
