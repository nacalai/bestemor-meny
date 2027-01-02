package no.willumsen.bestemormeny;

import android.content.*;
import android.graphics.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import org.json.JSONObject;

/**
 * Nyhetene: én sak om gangen i kortversjon med bildet ved siden av. Etter den siste kommer resten av nyhetene.
 * En hel sak leses i full bredde: bildet ligger øverst og ruller bort med teksten.
 */
public class RundeActivity extends Side {
    private static final int HILSEN = 0, SAK = 1, LISTE = 3, ENKEL = 4;
    private static final class Sted { final int slag; int nr, rull; boolean runde; Nyheter.Sak sak; Sted(int s) { slag = s; } }
    /** Én plass i runden. Lar saken seg ikke lese, prøves en annen om det samme, og så en reserve. */
    private static final class Plass { Runde.Emne emne; Nyheter.Sak sak; JSONObject tekst; Bitmap bilde; String kort; boolean ki, laast; int prove; boolean borte; }

    /** Hvor mye av det som kuttes i høyden, som tas øverst. Lite, så hodene blir med. */
    private static final float HODEROM = .2f; private static final int BRED_NOK = 900, KORT_I_AAPNING = Aapning.STRIPER; private final ExecutorService bak = Executors.newFixedThreadPool(4), raske = Executors.newFixedThreadPool(KORT_I_AAPNING); private final ArrayDeque<Sted> vei = new ArrayDeque<>(); private Sted her = new Sted(HILSEN);
    private List<Nyheter.Sak> flere; private final List<Plass> runde = new ArrayList<>(); private final ArrayDeque<Runde.Emne> reserver = new ArrayDeque<>();
    private boolean henter = true, forste; private long siden, laget, lagt, apnet; private View bildet; private ScrollView rull; private final Map<String, JSONObject> lest = new HashMap<>(); private final Map<String, Bitmap> bilder = new HashMap<>();

    /** For testing: som om hun sist var innom for 20 timer siden. */
    static void paaNytt(Context c) { c.getSharedPreferences("runde", MODE_PRIVATE).edit().clear().putLong("siden", System.currentTimeMillis() - 20 * 3600_000L).apply(); c.getSharedPreferences("lest", MODE_PRIVATE).edit().clear().apply(); }
    private final long start = SystemClock.elapsedRealtime(); private void tid(String hva) { if (android.util.Log.isLoggable("MenyTid", android.util.Log.DEBUG)) android.util.Log.d("MenyTid", hva + " etter " + (SystemClock.elapsedRealtime() - start) + " ms"); }
    private SharedPreferences lager() { return getSharedPreferences("runde", MODE_PRIVATE); }
    @Override protected void onCreate(Bundle b) {
        Nyheter.Sak en = rett; rett = null; if (en != null) { her = new Sted(ENKEL); her.sak = en; apnet = SystemClock.elapsedRealtime(); Bitmap alt = Nyheter.iMinnet(en.bilde); if (alt != null) bilder.put(en.lenke, alt); }
        super.onCreate(b); levende++; Nyheter.klargjor(this); if (en != null) return; /* tegnes i onResume */ long na = System.currentTimeMillis(); forste = !lager().contains("siden"); siden = siden(this, na);
        boolean ferskt = na - Nyheter.lagret(this) < 10 * 60_000L; bak.execute(() -> {
            List<Nyheter.Sak> gamle = Nyheter.fraLager(this); if (ferskt && !gamle.isEmpty()) { lag(gamle); return; }
            if (!gamle.isEmpty()) hoved.postDelayed(() -> { if (henter) bak.execute(() -> lag(gamle)); }, 9000); // tregt nett: hun får det vi har
            try { lag(Nyheter.felles(this).get()); } catch (InterruptedException | ExecutionException e) { lag(gamle); }
        });
        Leser.hos(this); // leseren bruker litt tid på å starte, så den varmes opp mens avisene hentes
    }
    private static long siden(Context c, long na) { return Math.max(na - 3 * 86_400_000L, c.getSharedPreferences("runde", MODE_PRIVATE).getLong("siden", na - 86_400_000L)); }
    private static Set<String> vist(Context c, List<Nyheter.Sak> l) { Set<String> v = new HashSet<>(c.getSharedPreferences("runde", MODE_PRIVATE).getStringSet("vist", Collections.emptySet())); for (Nyheter.Sak s : l) if (Nyheter.lest(c, s.lenke)) v.add(s.lenke); return v; }
    /** De første sakene i runden slik den ville blitt nå. */
    static List<Nyheter.Sak> forste(Context c, List<Nyheter.Sak> l, int antall) { Runde.Valg v = Runde.velg(l, siden(c, System.currentTimeMillis()), vist(c, l)); List<Nyheter.Sak> r = new ArrayList<>(); for (int i = 0; i < Math.min(antall, v.antall); i++) r.add(v.emner.get(i).valgt); return r; }
    @Override protected void onDestroy() { bak.shutdownNow(); raske.shutdownNow(); if (--levende == 0 && isFinishing()) { Leser.slipp(); new Thread(() -> { Leser.rydd(getApplicationContext()); Kortversjon.rydd(getApplicationContext()); Nyheter.ryddKort(getApplicationContext()); }).start(); } super.onDestroy(); }

    /** Velger sakene. Kjøres utenfor hovedtråden. */
    private void lag(List<Nyheter.Sak> l) {
        long fra = SystemClock.elapsedRealtime(); if (utenBilder && Dev.pa(this)) for (Nyheter.Sak s : l) { s.bilde = ""; utenBilde.add(s.lenke); } Runde.Valg valg = Runde.velg(l, siden, vist(this, l)); List<Runde.Emne> v = valg.emner; List<Nyheter.Sak> f = Runde.rekke(l); Nyheter.tid("valg av saker", fra);
        hoved.post(() -> {
            if (isDestroyed() || !henter) return; tid("lista klar"); henter = false; laget = System.currentTimeMillis(); lagt = SystemClock.elapsedRealtime(); flere = f;
            for (int i = 0; i < v.size(); i++) if (i < valg.antall) { Plass p = new Plass(); p.emne = v.get(i); p.sak = p.emne.valgt; runde.add(p); } else reserver.add(v.get(i));
            if (rettTilLista && Dev.pa(this)) { rettTilLista = false; utenFilm(); resten(); return; } for (Plass p : new ArrayList<>(runde)) { smakebit(p); prov(p); } if (utenBilder && Dev.pa(this)) { utenFilm(); hoved.postDelayed(() -> { Sted s = new Sted(SAK); gaa(s); }, 3000); } if (her.slag == HILSEN) { pynt(); tegn(); hoved.postDelayed(vakt, VAKT_MS); }
        });
    }
    private static final int VAKT_MS = 700, GI_OPP_MS = 9000;
    /** Ser etter til den første saken er framme. Kommer den aldri, går hun videre til lista, så hilsenen ikke blir stående. */
    private final Runnable vakt = new Runnable() { @Override public void run() {
        if (isDestroyed() || her.slag != HILSEN || igjen().isEmpty()) return; tegn(); if (forst == null && SystemClock.elapsedRealtime() - Math.max(filmFra, lagt) > GI_OPP_MS) { android.util.Log.w("Meny", "Ingen av sakene i runden ble klare"); utenFilm(); resten(); return; } if (film != null) hoved.postDelayed(this, VAKT_MS);
    } };
    private final List<Plass> pynt = new ArrayList<>();
    /** Er runden kort, låner stripene i åpningen bilder fra andre saker, så ingen står tomme. */
    private void pynt() { if (runde.size() >= KORT_I_AAPNING + 1) return; Set<String> i = new HashSet<>(); for (Plass p : runde) i.add(p.sak.lenke); for (Nyheter.Sak s : flere) if (pynt.size() < KORT_I_AAPNING && !s.bilde.isEmpty() && !i.contains(s.lenke) && !Runde.tungt(s) && !Runde.politikk(s)) { Plass p = new Plass(); p.sak = s; pynt.add(p); smakebit(p); } }
    /** Tunge saker åpner ikke runden, med mindre det ikke finnes noe annet. */
    private boolean kanApne(Plass p) { if (!p.emne.tungt) return true; for (Plass x : igjen()) if (!x.emne.tungt) return false; return true; }
    /** Bildet fra avisas egen liste vises med en gang, mens saken hentes og leses. Det skarpe kommer etterpå. */
    private void smakebit(Plass p) { Nyheter.Sak s = p.sak; if (s.bilde.isEmpty() || raske.isShutdown()) return; raske.execute(() -> { Bitmap b = Nyheter.bilde(s.bilde, 800); hoved.post(() -> { if (b == null || isDestroyed() || p.sak != s || p.bilde != null) return; tid("smakebit"); p.bilde = b; if (her.slag == HILSEN || her.slag == SAK && plass() == p) tegn(); }); }); }
    private void prov(Plass p) {
        Nyheter.Sak s = p.sak; Leser.hos(this).les(s.lenke, o -> {
            if (isDestroyed() || p.sak != s) return;
            if (o != null && o.optBoolean("ok")) { p.tekst = o; p.kort = Kortversjon.egen(o, s.ingress); if (Kortversjon.paa(this) && !bak.isShutdown()) bak.execute(() -> { String k = Kortversjon.lag(this, s.lenke, o); hoved.post(() -> { if (k != null && !p.laast && p.sak == s) { p.kort = k; p.ki = true; } }); }); if (utenBilder) { } else if (p.bilde != null && p.bilde.getWidth() >= BRED_NOK) bilder.put(s.lenke, p.bilde); else hentBilde(s, o, x -> { p.bilde = x; if (her.slag == HILSEN || her.slag == SAK && plass() == p) tegn(); }); if (her.slag == HILSEN || her.slag == SAK && plass() == p) tegn(); return; }
            if (o != null) Nyheter.merkLast(this, s.lenke); p.prove++; Nyheter.Sak ny = null; if (p.prove < 4) for (Nyheter.Sak x : p.emne.saker) if (x != s && !x.lenke.equals(s.lenke) && !provd.contains(x.lenke)) { ny = x; break; }
            provd.add(s.lenke); if (ny == null && !reserver.isEmpty()) { p.emne = reserver.poll(); p.prove = 0; ny = p.emne.valgt; }
            if (ny != null) { p.sak = ny; p.bilde = null; smakebit(p); prov(p); } else { int i = igjen().indexOf(p); p.borte = true; if (her.slag == SAK && i >= 0 && i < her.nr) her.nr--; if (her.slag == HILSEN || her.slag == SAK) tegn(); }
        });
    }
    /** Åpner én sak rett fra hjemskjermen. Tilbake går hjem igjen. */
    static void aapne(Context c, Nyheter.Sak s) { rett = s; c.startActivity(new Intent(c, RundeActivity.class)); }
    private static Nyheter.Sak rett;
    static boolean rettTilLista, utenBilder; // bare testnettbrettet, se Verktoy
    private static int levende; // en ny side kan være startet før den gamle er borte
    private final Set<String> provd = new HashSet<>();
    private final Set<String> utenBilde = new HashSet<>();
    private interface Faar { void bilde(Bitmap b); }
    private void hentBilde(Nyheter.Sak s, JSONObject o, Faar f) {
        Bitmap k = bilder.get(s.lenke); if (k != null) { f.bilde(k); return; } String a = o.optString("bilde"); if (bak.isShutdown()) return;
        bak.execute(() -> { String u = a.startsWith("https://") ? a : Nyheter.finnBilde(s); Bitmap x = u.isEmpty() ? null : Nyheter.bilde(u, 800); if (x == null && !s.bilde.isEmpty()) x = Nyheter.bilde(s.bilde, 800); Bitmap y = x; hoved.post(() -> { if (isDestroyed()) return; if (y == null) { utenBilde.add(s.lenke); if (her.slag == SAK && plass() != null && plass().sak == s) tegn(); return; } bilder.put(s.lenke, y); tid("bilde"); f.bilde(y); }); });
    }
    private List<Plass> igjen() { List<Plass> r = new ArrayList<>(); for (Plass p : runde) if (!p.borte) r.add(p); return r; }
    private Plass plass() { List<Plass> l = igjen(); return her.nr < l.size() ? l.get(her.nr) : null; }

    // --- veien fram og tilbake
    private void gaa(Sted s) { forlat(); vei.push(her); her = s; apnet = SystemClock.elapsedRealtime(); tegn(); }
    @Override public void onBackPressed() { forlat(); while (!vei.isEmpty()) { her = vei.pop(); if (her.slag == HILSEN) break; apnet = SystemClock.elapsedRealtime(); tegn(); return; } finish(); }
    /** Har hun vært nederst, og hatt den framme en stund, er saken lest. */
    private void forlat() {
        if (rull == null) return; her.rull = rull.getScrollY(); Nyheter.Sak s = her.slag == ENKEL ? her.sak : null; if (s == null || rull.getChildCount() == 0) return;
        if (SystemClock.elapsedRealtime() - apnet > 8000 && rull.getChildAt(0).getHeight() - rull.getHeight() - rull.getScrollY() < d(160)) Nyheter.merkLest(this, s.lenke);
    }
    private void neste() { int n = her.slag == SAK ? her.nr + 1 : 0; if (n < igjen().size()) { Sted s = new Sted(SAK); s.nr = n; gaa(s); } else { lager().edit().putLong("siden", laget).putStringSet("vist", fortsattAktuelle()).apply(); siden = laget; resten(); } }
    /** Etter den siste saken kommer alle de andre. Tilbake går da ut av nyhetene, ikke gjennom hele runden en gang til. */
    private void resten() { forlat(); List<Nyheter.Sak> sist = new ArrayList<>(); Set<String> sett = new HashSet<>(); for (Plass p : igjen()) sett.add(p.sak.lenke); List<Nyheter.Sak> l = new ArrayList<>(); for (Nyheter.Sak s : flere) (sett.contains(s.lenke) ? sist : l).add(s); l.addAll(sist); flere = l; nettopp.clear(); nettopp.addAll(sett); vei.clear(); her = new Sted(LISTE); apnet = SystemClock.elapsedRealtime(); tegn(); View v = rull; v.setAlpha(0); v.animate().alpha(1).setDuration(450).setInterpolator(new android.view.animation.DecelerateInterpolator()); }
    private final Set<String> nettopp = new HashSet<>();
    /** Overskriften saken hører under i «Flere nyheter». */
    private String del(Nyheter.Sak s) {
        if (nettopp.contains(s.lenke)) return "Du har nettopp sett"; if (Runde.politikk(s)) return "Politikk"; java.time.LocalDate i = java.time.LocalDate.now(Kalender.NORGE), d = java.time.Instant.ofEpochMilli(s.tid).atZone(Kalender.NORGE).toLocalDate(); return !d.isBefore(i) ? "I dag" : d.equals(i.minusDays(1)) ? "I går" : Kalender.stor(Kalender.dag(d)) + " " + Kalender.dato(d);
    }
    /** Det hun har sett, huskes så lenge saken er i lista. Ellers kunne den kommet i runden en gang til. */
    private Set<String> fortsattAktuelle() { Set<String> sett = lager().getStringSet("vist", Collections.emptySet()), r = new HashSet<>(); if (flere != null) for (Nyheter.Sak s : flere) if (sett.contains(s.lenke)) r.add(s.lenke); return r; }
    private void vist(Nyheter.Sak s) { Set<String> v = new HashSet<>(lager().getStringSet("vist", Collections.emptySet())); if (v.add(s.lenke)) lager().edit().putStringSet("vist", v).putLong("siden", siden).apply(); }
    private void apne(Nyheter.Sak s) { if (s.abonnement) { startActivity(new Intent(this, NettActivity.class).putExtra("adresse", s.lenke).putExtra("tekst", s.kilde).putExtra("les", true).putExtra("abonnement", true).putExtra("bilde", s.bilde).putExtra("tid", s.tid)); return; } Sted n = new Sted(ENKEL); n.sak = s; gaa(n); }

    @Override void tegn() {
        rull = null; if (her.slag == HILSEN) hilsen(); else if (her.slag == LISTE) visListe(); else if (her.slag == SAK) {
            Plass p = plass(); if (p == null) { resten(); return; } if (p.tekst != null) { vist(p.sak); p.laast = true; /* teksten byttes aldri mens hun leser */ } List<Plass> l = igjen(); boolean siste = her.nr == l.size() - 1; 
            sak(p.sak, p.tekst, p.bilde, (her.nr + 1) + " av " + l.size(), p.tekst == null ? null : p.kort, p.ki, p.tekst == null || p.tekst.optInt("ord", 999) < p.kort.split("\\s+").length + 15 ? null : () -> { lest.put(p.sak.lenke, p.tekst); Sted n = new Sted(ENKEL); n.sak = p.sak; n.runde = true; n.nr = her.nr; Bitmap x = p.bilde; View fra = bildet; gaa(n); if (x != null && fra != null) flytt(x, fra.getWidth(), fra.getHeight()); }, siste ? "Flere nyheter" : "Neste sak", this::neste);
        } else enkel();
    }
    private LinearLayout stortKort() { LinearLayout rot = kol(), k = kort(); rot.setPadding(d(32), d(32), d(32), d(32)); k.setGravity(Gravity.CENTER_HORIZONTAL); k.setPadding(d(44), d(20), d(44), d(34)); k.addView(new Space(this), new LinearLayout.LayoutParams(-1, 0, 1)); rot.addView(k, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot); return k; }
    private void midt(LinearLayout k, TextView t, int over) { t.setGravity(Gravity.CENTER); t.setPadding(0, d(over), 0, 0); k.addView(t); }

    private void hilsen() {
        String navn = Lokalt.les(this).optString("fornavn"), hei = navn.isEmpty() ? "Hei!" : "Hei, " + navn + "!"; boolean tomt = !henter && igjen().isEmpty(); if (!tomt) { aapning(hei); return; }
        utenFilm(); LinearLayout k = stortKort(); midt(k, tekst("☕", 96), 0); TextView h = tekst(hei, 66); h.setTextColor(ROD); midt(k, h, 18); midt(k, tekst("Du har sett det nyeste.", 38), 8); k.addView(new Space(this), new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout ned = new LinearLayout(this); ned.setBaselineAligned(false); ned.setGravity(Gravity.CENTER); knapp(ned, mork("Tilbake", 34, v -> finish()), 270); if (flere != null && !flere.isEmpty()) knapp(ned, lys("Flere nyheter", 42, v -> gaa(new Sted(LISTE))), 480); k.addView(ned, new LinearLayout.LayoutParams(-1, -2));
    }
    private final Set<Plass> rundt = new LinkedHashSet<>(); private Aapning film; private boolean filmStartet; private Plass forst; private long filmFra;
    /** Bildene ligger over siden, så den første saken kan legges klar under dem. Et trykk hopper rett dit. */
    private void aapning(String hei) {
        if (!filmStartet) {
            filmStartet = true; filmFra = SystemClock.elapsedRealtime(); View bak = new View(this); bak.setBackgroundColor(getColor(R.color.bunn)); vis(bak); boolean nylig = System.currentTimeMillis() - lager().getLong("vignett", 0) < 2 * 3600_000L; if (!nylig) lager().edit().putLong("vignett", System.currentTimeMillis()).apply();
            java.time.LocalDate i = java.time.LocalDate.now(Kalender.NORGE); TextView h = tekst(hei, staende() ? 84 : 104), u = tekst(forste ? "Dette er det viktigste i dag" : "Dette har skjedd siden sist", 44), dato = tekst(Kalender.stor(Kalender.dag(i)) + " " + Kalender.dato(i), 36); h.setIncludeFontPadding(false); u.setTextColor(ROD);
            film = new Aapning(this, h, u, dato, staende(), nylig ? 2f : 3f, this::videre); film.setElevation(d(20)); film.setOutlineProvider(null); film.setOnClickListener(v -> { if (film != null) film.hopp(); }); ((ViewGroup) getWindow().getDecorView()).addView(film, new FrameLayout.LayoutParams(-1, -1));
        }
        if (film == null || henter) return; if (midt == null || midt.borte) { midt = null; for (Plass p : igjen()) if (p.bilde != null && kanApne(p) && !vises(p, false)) { midt = p; break; } } velgForst(); if (forst != null) midt = forst;
        if (midt != null && midt.bilde != null && !vises(midt, false)) film.midten(midt.bilde); for (Plass p : igjen()) if (p != midt && p.bilde != null && rundt.size() < KORT_I_AAPNING - 1 && !vises(p, true)) { rundt.add(p); film.bilde(rundt.size(), p.bilde); } if (midt != null) for (Plass p : pynt) if (p.bilde != null && rundt.size() < KORT_I_AAPNING - 1 && !vises(p, true)) { rundt.add(p); film.bilde(rundt.size(), p.bilde); } if (forst != null) film.klar();
    }
    private Plass midt; private static final int PRIKKER = 64, RUTER = 8, LIKT = 14;
    /** Er bildet alt med i åpningen? Avisene bruker ofte samme bilde i flere saker, med ulik adresse og størrelse. */
    private boolean vises(Plass p, boolean ogMidten) { if (rundt.contains(p)) return true; for (Plass r : rundt) if (like(r.bilde, p.bilde)) return true; return ogMidten && midt != null && like(midt.bilde, p.bilde); }
    private static boolean like(Bitmap a, Bitmap b) { if (a == null || b == null) return false; if (a == b) return true; int[] x = avtrykk(a), y = avtrykk(b); long sum = 0; for (int i = 0; i < x.length; i++) sum += Math.abs(x[i] - y[i]); return sum / x.length < LIKT; }
    /** Snittfargen i 8 x 8 ruter. Nok til å kjenne igjen et bilde i en annen størrelse. */
    private static int[] avtrykk(Bitmap b) {
        int[] p = new int[PRIKKER * PRIKKER], r = new int[RUTER * RUTER * 3]; Bitmap.createScaledBitmap(b, PRIKKER, PRIKKER, true).getPixels(p, 0, PRIKKER, 0, 0, PRIKKER, PRIKKER); int side = PRIKKER / RUTER;
        for (int i = 0; i < p.length; i++) { int n = (i / PRIKKER / side * RUTER + i % PRIKKER / side) * 3; r[n] += p[i] >> 16 & 255; r[n + 1] += p[i] >> 8 & 255; r[n + 2] += p[i] & 255; } for (int i = 0; i < r.length; i++) r[i] /= side * side; return r;
    }
    /** Den første saken bør ha bilde. Har den ikke fått det etter en stund, tar vi en som har. */
    private void velgForst() {
        if (forst != null && !forst.borte) return; forst = null; List<Plass> l = igjen(); long gaatt = SystemClock.elapsedRealtime() - Math.max(filmFra, lagt); for (int i = 0; i < l.size() && forst == null; i++) { Plass p = l.get(i); if (p.tekst != null && p.bilde != null && kanApne(p) && !vises(p, false) && (p == midt || gaatt > 2500)) forst = p; }
        for (boolean lett : new boolean[]{true, false}) if (forst == null && gaatt > (lett ? 5000 : 7000)) for (Plass p : l) if (p.tekst != null && !(lett && !kanApne(p))) { forst = p; break; } if (forst != null) { runde.remove(forst); runde.add(0, forst); }
    }
    private void videre() { if (!isDestroyed() && her.slag == HILSEN && forst != null) { tid("første sak vises"); film = null; neste(); } }
    private void utenFilm() { Aapning x = film; film = null; if (x != null) x.fjern(); }
    private void knapp(LinearLayout l, TextView t, int bredde) { t.setGravity(Gravity.CENTER); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(d(bredde), d(112)); p.setMargins(d(12), 0, d(12), 0); l.addView(t, p); }

    // --- én sak: kortversjonen har bildet til venstre, hele saken leses i full bredde
    private void enkel() {
        Nyheter.Sak s = her.sak; JSONObject o = lest.get(s.lenke); if (o == null) Leser.hos(this).les(s.lenke, x -> { if (isDestroyed()) return; JSONObject y = x; if (y == null || !y.optBoolean("ok")) { if (y != null) Nyheter.merkLast(this, s.lenke); y = new JSONObject(); } lest.put(s.lenke, y); if (y.optBoolean("ok")) hentBilde(s, y, b -> { if (her.sak == s) tegn(); }); if (her.sak == s) tegn(); });
        o = lest.get(s.lenke); hel(s, o, bilder.get(s.lenke));
    }
    private void hel(Nyheter.Sak s, JSONObject o, Bitmap b) {
        boolean ok = o != null && o.optBoolean("ok"), harBilde = b != null || (o == null || ok) && (o != null && o.optString("bilde").startsWith("https://") || !s.bilde.isEmpty()); LinearLayout rot = kol(); rot.setPadding(d(32), d(28), d(32), 0); int side = staende() ? 12 : 118;
        LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL); View hvem = avsender(s, 48, 28); hvem.setPadding(d(side), 0, d(20), 0); topp.addView(hvem, new LinearLayout.LayoutParams(0, -2, 1)); TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(v -> onBackPressed()); topp.addView(til); rot.addView(topp);
        rull = new ScrollView(this); rull.setVerticalScrollBarEnabled(false); rull.setOverScrollMode(View.OVER_SCROLL_NEVER); LinearLayout t = kol(); t.setPadding(d(side), d(8), d(side), d(90)); rull.addView(t); bildet = null;
        if (harBilde) { Utsnitt u = new Utsnitt(this); u.setBackground(MenyActivity.flate(this, 0xFFFFE3D6, 28)); u.setClipToOutline(true); u.liggende = HODEROM; if (b != null) u.setImageBitmap(b); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, d(430)); p.bottomMargin = d(26); t.addView(u, p); bildet = u; String bt = ok ? o.optString("bildetekst") : "", fo = ok ? o.optString("fotograf") : ""; if (!bt.isEmpty() || !fo.isEmpty()) { p.bottomMargin = d(10); if (!bt.isEmpty()) { TextView x = dus(bt, 24); x.setPadding(d(6), 0, d(6), 0); t.addView(x); } if (!fo.isEmpty()) { TextView x = dus(fo, 17); x.setTextColor(0xFF9A8790); x.setPadding(d(6), d(4), d(6), 0); t.addView(x); } t.addView(new Space(this), new LinearLayout.LayoutParams(1, d(18))); } }
        TextView over = tekst(pent(ok ? o.optString("tittel") : s.tittel), 48); over.setLineSpacing(0, .98f); over.setAccessibilityHeading(true); t.addView(over);
        if (o == null) { TextView v = dus("Henter …", 30); v.setPadding(0, d(26), 0, 0); t.addView(v); } else if (!ok) { TextView v = tekst("Denne saken går det ikke an å lese her.\n\nTrykk på Tilbake for å lese noe annet.", 32); v.setPadding(0, d(26), 0, 0); t.addView(v); }
        else { String ing = o.optString("ingress"); if (!ing.isEmpty()) { TextView i = tekst(pent(ing), 33); i.setLineSpacing(0, 1.14f); i.setPadding(0, d(18), 0, 0); t.addView(i); } brodtekst(t, o.optString("html")); }
        if (her.runde) { boolean siste = her.nr >= igjen().size() - 1; LinearLayout ned = new LinearLayout(this); ned.setGravity(Gravity.CENTER); ned.setPadding(0, d(44), 0, 0); knapp(ned, lys(siste ? "Flere nyheter" : "Neste sak", 40, v -> { forlat(); if (!vei.isEmpty()) her = vei.pop(); neste(); }), 460); t.addView(ned); }
        if (ok) { LinearLayout mer = kol(); t.addView(mer); merOmDette(s, mer); }
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 0, 1); rp.topMargin = d(14); rot.addView(new Pil(rull, false, getColor(R.color.bunn), 0, false), rp); int til2 = her.rull; if (til2 > 0) { ScrollView r = rull; r.post(() -> r.scrollTo(0, til2)); } vis(rot);
    }
    /** Bildet glir fra siden og opp på plassen sin øverst, mens teksten kommer til syne under. */
    private void flytt(Bitmap b, int fraB, int fraH) {
        View maal = bildet; if (maal == null || rull == null || fraB == 0) return; View innhold = ((ViewGroup) findViewById(android.R.id.content)).getChildAt(0); ViewGroup dekor = (ViewGroup) getWindow().getDecorView(); innhold.setAlpha(0); maal.setAlpha(0); Utsnitt u = new Utsnitt(this); float[] rund = {0}; u.liggende = HODEROM; u.setImageBitmap(b); u.setClipToOutline(true); u.setElevation(d(16)); u.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), rund[0]); o.setAlpha(0); } }); dekor.addView(u, new FrameLayout.LayoutParams(fraB, fraH));
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0, 1); a.setDuration(520); a.setStartDelay(40); a.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator()); int[] p = new int[2];
        a.addUpdateListener(x -> { float f = (float) x.getAnimatedValue(); maal.getLocationInWindow(p); if (maal.getWidth() == 0) return; FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) u.getLayoutParams(); l.width = Math.round(fraB + (maal.getWidth() - fraB) * f); l.height = Math.round(fraH + (maal.getHeight() - fraH) * f); u.setLayoutParams(l); u.setTranslationX(p[0] * f); u.setTranslationY(p[1] * f); rund[0] = d(28) * f; u.invalidateOutline(); innhold.setAlpha(Math.max(0, (f - .35f) / .65f)); });
        a.addListener(new android.animation.AnimatorListenerAdapter() { @Override public void onAnimationEnd(android.animation.Animator x) { innhold.setAlpha(1); maal.setAlpha(1); dekor.removeView(u); } }); a.start();
    }
    private void sak(Nyheter.Sak s, JSONObject o, Bitmap b, String merke, String kort, boolean ki, Runnable hele, String videre, Runnable neste) {
        boolean st = staende(), ok = o != null && o.optBoolean("ok"), harBilde = b != null || !utenBilde.contains(s.lenke) && (o == null || o.optString("bilde").startsWith("https://") || !s.bilde.isEmpty()); int bunn = getColor(R.color.bunn);
        LinearLayout rot = new LinearLayout(this); rot.setOrientation(st ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        bildet = null; if (harBilde) { Utsnitt u = new Utsnitt(this); bildet = u; u.setBackgroundColor(0xFFFFE3D6); if (b != null) u.setImageBitmap(b); rot.addView(u, st ? new LinearLayout.LayoutParams(-1, 0, 4) : new LinearLayout.LayoutParams(0, -1, 46)); } else rot.addView(avisa(s), st ? new LinearLayout.LayoutParams(-1, 0, 4) : new LinearLayout.LayoutParams(0, -1, 46));
        LinearLayout h = kol(); h.setPadding(d(44), d(32), d(36), d(32)); LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL); topp.addView(dus(merke, 28), new LinearLayout.LayoutParams(0, -2, 1)); TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(v -> onBackPressed()); topp.addView(til); h.addView(topp);
        rull = new ScrollView(this); rull.setVerticalScrollBarEnabled(false); rull.setOverScrollMode(View.OVER_SCROLL_NEVER); LinearLayout t = kol(); t.setPadding(0, d(22), d(6), d(70)); rull.addView(t);
        String tit = ok ? o.optString("tittel") : s.tittel; TextView over = tekst(pent(tit), tit.length() > 55 ? 37 : 42); over.setLineSpacing(0, .96f); t.addView(over);
        View hvem = avsender(s, 44, 26); hvem.setPadding(0, d(16), 0, d(4)); t.addView(hvem);
        if (o == null) { TextView v = dus("Henter …", 30); v.setPadding(0, d(26), 0, 0); t.addView(v); } else if (!ok) { TextView v = tekst("Denne saken går det ikke an å lese her.\n\nTrykk på Tilbake for å lese noe annet.", 32); v.setPadding(0, d(26), 0, 0); t.addView(v); }
        else if (kort != null) { TextView i = tekst(pent(kort), kort.length() + tit.length() > 230 ? 28 : 32); i.setLineSpacing(0, 1.14f); i.setPadding(0, d(18), 0, 0); t.addView(i); if (ki) { TextView x = dus("Kort fortalt av KI", 20); x.setPadding(0, d(14), 0, 0); t.addView(x); } }
        else { String ing = o.optString("ingress"); if (!ing.isEmpty()) { TextView i = tekst(pent(ing), 30); i.setLineSpacing(0, 1.12f); i.setPadding(0, d(16), 0, 0); t.addView(i); } brodtekst(t, o.optString("html")); }
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 0, 1); rp.topMargin = d(6); h.addView(new Pil(rull, false, bunn, 0, false), rp); int til2 = her.rull; if (til2 > 0) { ScrollView r = rull; r.post(() -> r.scrollTo(0, til2)); }
        if (neste != null) { LinearLayout ned = new LinearLayout(this); ned.setBaselineAligned(false); ned.setPadding(0, d(16), 0, 0); if (hele != null) { TextView m = mork("Les hele saken", 28, v -> hele.run()); m.setPadding(d(12), 0, d(12), 0); m.setGravity(Gravity.CENTER); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, d(108), 1); p.rightMargin = d(18); ned.addView(m, p); } TextView n = lys(videre, 38, v -> neste.run()); n.setPadding(d(16), 0, d(16), 0); n.setGravity(Gravity.CENTER); ned.addView(n, new LinearLayout.LayoutParams(0, d(108), 1)); h.addView(ned); }
        rot.addView(h, st ? new LinearLayout.LayoutParams(-1, 0, 7) : new LinearLayout.LayoutParams(0, -1, 54)); vis(rot);
    }
    /** Saker uten bilde får avisa si flate på samme plass: logoen stort og navnet under. Da ser alle sakene like ut. */
    private View avisa(Nyheter.Sak s) {
        LinearLayout v = kol(); v.setGravity(Gravity.CENTER); v.setBackgroundColor(0xFFFFE3D6); v.setPadding(d(40), d(40), d(40), d(40)); if (!s.logo.isEmpty()) v.addView(logo(s, 44), new LinearLayout.LayoutParams(d(230), d(230)));
        TextView n = tekst(s.kilde, 46); n.setGravity(Gravity.CENTER); n.setPadding(0, d(26), 0, 0); v.addView(n); return v;
    }
    /** Logoen til avisa og når saken kom. Navnet i tekst bare når logoen mangler. */
    private View avsender(Nyheter.Sak s, int merke, int skrift) {
        LinearLayout v = new LinearLayout(this); v.setGravity(Gravity.CENTER_VERTICAL); if (!s.logo.isEmpty()) { ImageView l = logo(s, 10); l.setAdjustViewBounds(true); l.setMinimumWidth(d(merke)); l.setMaxWidth(d(merke * 5 / 2)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, d(merke)); p.rightMargin = d(14); v.addView(l, p); }
        TextView t = tekst(s.logo.isEmpty() ? s.kilde + ", " + Nyheter.naar(s.tid) : Kalender.stor(Nyheter.naar(s.tid)), skrift); t.setTextColor(ROD); t.setIncludeFontPadding(false); v.addView(t); return v;
    }
    /** Avisas egen logo på hvit flate. Vises først når den er hentet, så det aldri står en tom rute. */
    private ImageView logo(Nyheter.Sak s, int runding) {
        ImageView i = new ImageView(this); i.setContentDescription(s.kilde); i.setScaleType(ImageView.ScaleType.FIT_CENTER); i.setBackground(MenyActivity.flate(this, 0xFFFFFFFF, runding)); i.setClipToOutline(true); Bitmap alt = Nyheter.iMinnet(s.logo); if (alt != null) { i.setImageBitmap(utenKant(alt)); return i; }
        i.setVisibility(View.INVISIBLE); if (!raske.isShutdown()) raske.execute(() -> { Bitmap b = Nyheter.kortBilde(s.logo); if (b != null) { Bitmap ren = utenKant(b); hoved.post(() -> { i.setImageBitmap(ren); i.setVisibility(View.VISIBLE); }); } }); return i;
    }
    private static final Map<Bitmap, Bitmap> SKAARET = Collections.synchronizedMap(new WeakHashMap<>());
    /** Noen logoer er en bred skrift midt i en stor hvit rute. Uten kanten blir de lesbare i liten størrelse. */
    private static Bitmap utenKant(Bitmap b) {
        Bitmap ferdig = SKAARET.get(b); if (ferdig != null) return ferdig; int w = b.getWidth(), h = b.getHeight(), v = w, o = h, r = -1, n = -1; int[] p = new int[w * h]; b.getPixels(p, 0, w, 0, 0, w, h);
        for (int i = 0; i < p.length; i++) if ((p[i] >>> 24) > 30 && ((p[i] >> 16 & 255) < 235 || (p[i] >> 8 & 255) < 235 || (p[i] & 255) < 235)) { v = Math.min(v, i % w); r = Math.max(r, i % w); o = Math.min(o, i / w); n = Math.max(n, i / w); }
        int luft = w / 30; v = Math.max(0, v - luft); r = Math.min(w - 1, r + luft); Bitmap ut = r < v || (r - v) < 2 * (n - o) ? b : Bitmap.createBitmap(b, v, o, r - v + 1, n - o + 1); SKAARET.put(b, ut.sameAs(b) ? b : ut); return ut;
    }
    private static String pent(String s) { return s.replace("– ", "–\u00a0").replaceAll("\\s+$", ""); }
    private static final Pattern DEL = Pattern.compile("<(p|h[1-6]|li|figcaption|cite|footer)\\b[^>]*>(.*?)</\\1>|(<img\\b[^>]*>)|<(/?)blockquote\\b[^>]*>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
    /** Artikkelen er alt renset for reklame og skript. Her tegnes avsnitt, mellomtitler, lister, sitater og bilder rett på skjermen. */
    private static final int FLEST_BILDER = 14;
    private static String egenskap(String tag, String navn) { Matcher m = Pattern.compile("\\b" + navn + "=\"([^\"]*)\"").matcher(tag); return m.find() ? Html.fromHtml(m.group(1).replace("<", "&lt;"), Html.FROM_HTML_MODE_LEGACY).toString() : ""; }
    private void brodtekst(LinearLayout t, String html) {
        Matcher m = DEL.matcher(html); boolean sitat = false; int bredt = 0; Artikkelbilde sist = null;
        while (m.find()) {
            if (m.group(3) != null) { String u = egenskap(m.group(3), "src"); sist = null; if (bredt++ >= FLEST_BILDER || !u.startsWith("https://")) continue; sist = new Artikkelbilde(this, u, egenskap(m.group(3), "alt"), bak); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = d(30); p.bottomMargin = d(10); t.addView(sist, p); continue; }
            if (m.group(1) == null) { sitat = m.group(4).isEmpty(); continue; }
            String slag = m.group(1).toLowerCase(Locale.ROOT), x = Html.fromHtml(m.group(2).replaceAll("(?i)<img[^>]*>", ""), Html.FROM_HTML_MODE_COMPACT).toString().replace('\ufffc', ' ').trim(); if (x.isEmpty()) continue;
            if (slag.equals("figcaption") || slag.equals("cite")) { if (sist != null) sist.tekst(x, slag.equals("cite")); continue; } sist = null; boolean over = slag.startsWith("h"), lite = slag.equals("footer"); TextView v = lite ? dus(x, 22) : tekst(pent(slag.equals("li") ? "•  " + x : x), over ? 33 : sitat ? 31 : 28); if (!over && !lite && !sitat) v.setTypeface(Typeface.create(v.getTypeface(), 600, false)); if (sitat && !lite) v.setTextColor(ROD); v.setAccessibilityHeading(over); v.setLineSpacing(0, over ? 1 : 1.2f); v.setPadding(sitat ? d(26) : 0, d(over ? 34 : lite ? 8 : slag.equals("li") ? 12 : 22), 0, 0); t.addView(v);
        }
    }

    // --- alt det andre: én side hun blar nedover. Kortene har ulik høyde og legges som en steinmur (masonry), så siden ikke blir stiv
    private static final int KOLONNER = 3, BUNKE = 9, RELATERTE = 4, LUFT = 9, KORTPUTE = 22; private static final float BREDT = 16 / 9f, LOGOBREDT = 2.5f, HOYEST = 1, LAVEST = 2.1f;
    private void visListe() {
        LinearLayout rot = ramme("Flere nyheter", null); ScrollView s = rull = new ScrollView(this); s.setVerticalScrollBarEnabled(false); s.setOverScrollMode(View.OVER_SCROLL_NEVER); s.setClipToPadding(false); LinearLayout l = kol(); l.setPadding(0, d(6), 0, d(110)); s.addView(l); List<Nyheter.Sak> e = flere; int[] n = {0}; String[] sist = {""}; Mur[] mur = {null}; float[] ferdig = {0}; int til = her.rull, kol = staende() ? KOLONNER - 1 : KOLONNER;
        // en bunke om gangen: det er over hundre saker, og bildene hentes først når hun nærmer seg
        Runnable fyll = () -> { for (int k = 0; k < BUNKE && n[0] < e.size(); k++) { Nyheter.Sak x = e.get(n[0]++); String del = del(x); if (!del.equals(sist[0])) { if (mur[0] != null) ferdig[0] += mur[0].hoyde(); TextView o = tekst(del, 38); o.setAccessibilityHeading(true); o.setPadding(d(16), d(sist[0].isEmpty() ? 0 : 30), 0, d(4)); l.addView(o); l.addView((mur[0] = new Mur(kol, bredde())).rad); sist[0] = del; } mur[0].legg(x); } };
        fyll.run(); while (n[0] < e.size() && ferdig[0] + mur[0].hoyde() < til + d(1400)) fyll.run(); s.setOnScrollChangeListener((v, x, y, a, c) -> { if (n[0] < e.size() && l.getHeight() - s.getHeight() - y < d(1200)) fyll.run(); }); if (til > 0) s.post(() -> s.scrollTo(0, til));
        rot.addView(new Pil(s, false, getColor(R.color.bunn), 0, true), new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot);
    }
    private int bredde() { return getResources().getDisplayMetrics().widthPixels - d(64); }
    /** Hver sak legges i den korteste kolonnen, så de nyeste fortsatt ligger øverst. */
    private final class Mur {
        final LinearLayout rad = new LinearLayout(RundeActivity.this); private final LinearLayout[] kol; private final float[] h; private final int bredde;
        Mur(int antall, int plass) { rad.setBaselineAligned(false); rad.setClipChildren(false); kol = new LinearLayout[antall]; h = new float[antall]; bredde = plass / antall - 2 * d(LUFT); for (int i = 0; i < antall; i++) rad.addView(kol[i] = kol(), new LinearLayout.LayoutParams(0, -2, 1)); }
        float hoyde() { float m = 0; for (float x : h) m = Math.max(m, x); return m; }
        void legg(Nyheter.Sak s) {
            int k = 0; for (int i = 1; i < h.length; i++) if (h[i] < h[k] - d(4)) k = i; View v = sakskort(s); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(d(LUFT), d(LUFT), d(LUFT), d(LUFT)); kol[k].addView(v, p);
            v.measure(View.MeasureSpec.makeMeasureSpec(bredde, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); h[k] += v.getMeasuredHeight() + 2 * d(LUFT);
        }
    }
    /** Hvitt, hevet kort med bilde og tittel. Hele kortet kan trykkes på, og det er så høyt som tittelen trenger. */
    private View sakskort(Nyheter.Sak s) {
        boolean lest = Nyheter.lest(this, s.lenke); LinearLayout k = kort(); k.setClipToOutline(true); k.setContentDescription(s.tittel); Kortbilde felt = new Kortbilde(s, lest); if (lest) { TextView m = MenyActivity.ferdigMerke(this, "Lest"); m.setElevation(d(6)); felt.addView(m, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)); } k.addView(felt, new LinearLayout.LayoutParams(-1, -2)); String tittel = pent(s.tittel);
        TextView t = tekst(tittel, tittel.length() <= 60 ? 33 : 30); t.setLineSpacing(0, .88f); t.setIncludeFontPadding(false); t.setPadding(d(KORTPUTE), d(18), d(KORTPUTE - 4), 0); if (lest) t.setTextColor(0xFF7D6972); k.addView(t);
        LinearLayout ned = new LinearLayout(this); ned.setGravity(Gravity.CENTER_VERTICAL); ned.setPadding(d(KORTPUTE), d(16), d(14), d(20)); if (!s.logo.isEmpty()) { ImageView l = logo(s, 9); if (lest) l.setAlpha(.55f); l.setAdjustViewBounds(true); l.setMinimumWidth(d(38)); l.setMaxWidth(d(98)); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, d(38)); lp.rightMargin = d(12); ned.addView(l, lp); } String naar = Nyheter.naar(s.tid); ned.addView(dus(s.logo.isEmpty() ? s.kilde + ", " + naar : Kalender.stor(naar), 23), new LinearLayout.LayoutParams(0, -2, 1));
        k.addView(ned); k.setOnClickListener(v -> apne(s)); return k;
    }
    /** Bildet får sin egen form, så det ikke kuttes. Saker uten bilde får en lavere flate med avisas logo. */
    private final class Kortbilde extends FrameLayout {
        private float form = BREDT;
        Kortbilde(Nyheter.Sak s, boolean lest) {
            super(RundeActivity.this); setBackgroundColor(0xFFFFE3D6); String kjent = Nyheter.kjentBilde(s); Runnable uten = () -> { View merke = lest && getChildCount() > 1 ? getChildAt(getChildCount() - 1) : null; removeAllViews(); form = LOGOBREDT; if (!s.logo.isEmpty()) { ImageView l = logo(s, 24); if (lest) l.setAlpha(.55f); addView(l, new LayoutParams(d(104), d(104), Gravity.CENTER)); } else { TextView x = tekst(s.kilde, 36); x.setGravity(Gravity.CENTER); addView(x, new LayoutParams(-1, -1)); } if (merke != null) addView(merke); };
            if (kjent != null && kjent.isEmpty()) { uten.run(); return; } Utsnitt i = new Utsnitt(RundeActivity.this); i.liggende = HODEROM; if (lest) MenyActivity.ferdig(i); addView(i, new LayoutParams(-1, -1)); java.util.function.Consumer<Bitmap> sett = b -> { form = Math.max(HOYEST, Math.min(LAVEST, b.getWidth() / (float) b.getHeight())); i.setImageBitmap(b); requestLayout(); }; Bitmap alt = kjent == null ? null : Nyheter.iMinnet(kjent);
            if (alt != null) sett.accept(alt); else if (!bak.isShutdown()) bak.execute(() -> { String u = Nyheter.finnBilde(s); Bitmap b = u.isEmpty() ? null : Nyheter.kortBilde(u); hoved.post(() -> { if (b == null) uten.run(); else sett.accept(b); }); });
        }
        @Override protected void onMeasure(int b, int h) { super.onMeasure(b, MeasureSpec.makeMeasureSpec(Math.round(MeasureSpec.getSize(b) / form), MeasureSpec.EXACTLY)); }
    }

    // --- relaterte saker under en artikkel
    private final Map<String, List<Nyheter.Sak>> relatert = new HashMap<>(); private final Set<String> leter = new HashSet<>();
    private void merOmDette(Nyheter.Sak s, LinearLayout plass) {
        List<Nyheter.Sak> l = relatert.get(s.lenke); if (l != null) { visMer(l, plass); return; } plass.setTag(s.lenke); if (!leter.add(s.lenke) || bak.isShutdown()) return; List<Nyheter.Sak> alle = flere;
        bak.execute(() -> { List<Nyheter.Sak> r = Runde.omDetSamme(s, alle == null ? Nyheter.fraLager(this) : alle, RELATERTE); hoved.post(() -> { relatert.put(s.lenke, r); if (isDestroyed() || rull == null) return; View v = rull.findViewWithTag(s.lenke); if (v != null) visMer(r, (LinearLayout) v); }); });
    }
    private void visMer(List<Nyheter.Sak> l, LinearLayout plass) {
        if (l.isEmpty() || plass.getChildCount() > 0) return; TextView o = tekst("Relaterte saker", 40); o.setAccessibilityHeading(true); o.setPadding(d(10), d(54), 0, d(8)); plass.addView(o); Mur m = new Mur(staende() ? 1 : KOLONNER - 1, bredde() - 2 * d(staende() ? 12 : 118)); plass.addView(m.rad); for (Nyheter.Sak s : l) m.legg(s);
    }
}
