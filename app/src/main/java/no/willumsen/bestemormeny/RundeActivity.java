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
        super.onCreate(b); levende++; Nyheter.klargjor(this); long na = System.currentTimeMillis(); forste = !lager().contains("siden"); siden = siden(this, na);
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
            if (rettTilLista && Dev.pa(this)) { rettTilLista = false; utenFilm(); resten(); return; } for (Plass p : new ArrayList<>(runde)) { smakebit(p); prov(p); } if (utenBilder && Dev.pa(this)) { utenFilm(); hoved.postDelayed(() -> { Sted s = new Sted(SAK); gaa(s); }, 3000); } if (her.slag == HILSEN) { tegn(); for (int ms : new int[]{2600, 6100}) hoved.postDelayed(() -> { if (!isDestroyed() && her.slag == HILSEN) tegn(); }, ms); }
        });
    }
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
    private void neste() { int n = her.slag == SAK ? her.nr + 1 : 0; if (n < igjen().size()) { Sted s = new Sted(SAK); s.nr = n; gaa(s); } else { lager().edit().putLong("siden", laget).remove("vist").apply(); siden = laget; resten(); } }
    /** Etter den siste saken kommer alle de andre. Tilbake går da ut av nyhetene, ikke gjennom hele runden en gang til. */
    private void resten() { forlat(); List<Nyheter.Sak> sist = new ArrayList<>(); Set<String> sett = new HashSet<>(); for (Plass p : igjen()) sett.add(p.sak.lenke); List<Nyheter.Sak> l = new ArrayList<>(); for (Nyheter.Sak s : flere) (sett.contains(s.lenke) ? sist : l).add(s); l.addAll(sist); flere = l; nettopp.clear(); nettopp.addAll(sett); vei.clear(); her = new Sted(LISTE); apnet = SystemClock.elapsedRealtime(); tegn(); View v = avis; v.setAlpha(0); v.animate().alpha(1).setDuration(450).setInterpolator(new android.view.animation.DecelerateInterpolator()); }
    private final Set<String> nettopp = new HashSet<>();
    /** Overskriften saken hører under i «Flere nyheter». */
    private String del(Nyheter.Sak s) {
        if (nettopp.contains(s.lenke)) return "Du har nettopp sett"; if (Runde.politikk(s)) return "Politikk"; java.time.LocalDate i = java.time.LocalDate.now(Kalender.NORGE), d = java.time.Instant.ofEpochMilli(s.tid).atZone(Kalender.NORGE).toLocalDate(); return !d.isBefore(i) ? "I dag" : d.equals(i.minusDays(1)) ? "I går" : Kalender.stor(Kalender.dag(d)) + " " + Kalender.dato(d);
    }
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
        if (film == null || henter) return; if (midt == null || midt.borte) { midt = null; for (Plass p : igjen()) if (p.bilde != null && !p.emne.tungt && !vises(p, false)) { midt = p; break; } } velgForst(); if (forst != null) midt = forst;
        if (midt != null && midt.bilde != null && !vises(midt, false)) film.midten(midt.bilde); for (Plass p : igjen()) if (p != midt && p.bilde != null && rundt.size() < KORT_I_AAPNING - 1 && !vises(p, true)) { rundt.add(p); film.bilde(rundt.size(), p.bilde); } if (forst != null) film.klar();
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
        if (forst != null && !forst.borte) return; forst = null; List<Plass> l = igjen(); long gaatt = SystemClock.elapsedRealtime() - Math.max(filmFra, lagt); for (int i = 0; i < l.size() && forst == null; i++) { Plass p = l.get(i); if (p.tekst != null && p.bilde != null && !p.emne.tungt && !vises(p, false) && (p == midt || gaatt > 2500)) forst = p; }
        for (boolean lett : new boolean[]{true, false}) if (forst == null && gaatt > (lett ? 5000 : 7000)) for (Plass p : l) if (p.tekst != null && !(lett && p.emne.tungt)) { forst = p; break; } if (forst != null) { runde.remove(forst); runde.add(0, forst); }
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
        LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL); TextView hvem = tekst(s.kilde + ", " + Nyheter.naar(s.tid), 26); hvem.setTextColor(ROD); hvem.setPadding(d(side), 0, d(20), 0); topp.addView(hvem, new LinearLayout.LayoutParams(0, -2, 1)); TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(v -> onBackPressed()); topp.addView(til); rot.addView(topp);
        rull = new ScrollView(this); rull.setVerticalScrollBarEnabled(false); rull.setOverScrollMode(View.OVER_SCROLL_NEVER); LinearLayout t = kol(); t.setPadding(d(side), d(8), d(side), d(90)); rull.addView(t); bildet = null;
        if (harBilde) { Utsnitt u = new Utsnitt(this); u.setBackground(MenyActivity.flate(this, 0xFFFFE3D6, 28)); u.setClipToOutline(true); u.liggende = HODEROM; if (b != null) u.setImageBitmap(b); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, d(440)); p.bottomMargin = d(26); t.addView(u, p); bildet = u; }
        TextView over = tekst(pent(ok ? o.optString("tittel") : s.tittel), 48); over.setLineSpacing(0, .98f); t.addView(over);
        if (o == null) { TextView v = dus("Henter …", 30); v.setPadding(0, d(26), 0, 0); t.addView(v); } else if (!ok) { TextView v = tekst("Denne saken går det ikke an å lese her.\n\nTrykk på Tilbake for å lese noe annet.", 32); v.setPadding(0, d(26), 0, 0); t.addView(v); }
        else { String ing = o.optString("ingress"); if (!ing.isEmpty()) { TextView i = tekst(pent(ing), 33); i.setLineSpacing(0, 1.14f); i.setPadding(0, d(18), 0, 0); t.addView(i); } brodtekst(t, o.optString("html")); String bt = o.optString("bildetekst"); if (!bt.isEmpty() && harBilde) { TextView x = dus("Bildet øverst: " + bt, 21); x.setPadding(0, d(26), 0, 0); t.addView(x); } }
        if (her.runde) { boolean siste = her.nr >= igjen().size() - 1; LinearLayout ned = new LinearLayout(this); ned.setGravity(Gravity.CENTER); ned.setPadding(0, d(44), 0, 0); knapp(ned, lys(siste ? "Flere nyheter" : "Neste sak", 40, v -> { forlat(); if (!vei.isEmpty()) her = vei.pop(); neste(); }), 460); t.addView(ned); }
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
        TextView hvem = tekst(s.kilde + ", " + Nyheter.naar(s.tid), 22); hvem.setTextColor(ROD); hvem.setPadding(0, d(12), 0, 0); t.addView(hvem);
        if (o == null) { TextView v = dus("Henter …", 30); v.setPadding(0, d(26), 0, 0); t.addView(v); } else if (!ok) { TextView v = tekst("Denne saken går det ikke an å lese her.\n\nTrykk på Tilbake for å lese noe annet.", 32); v.setPadding(0, d(26), 0, 0); t.addView(v); }
        else if (kort != null) { TextView i = tekst(pent(kort), kort.length() + tit.length() > 230 ? 28 : 32); i.setLineSpacing(0, 1.14f); i.setPadding(0, d(18), 0, 0); t.addView(i); if (ki) { TextView x = dus("Kort fortalt av KI", 20); x.setPadding(0, d(14), 0, 0); t.addView(x); } }
        else { String ing = o.optString("ingress"); if (!ing.isEmpty()) { TextView i = tekst(pent(ing), 30); i.setLineSpacing(0, 1.12f); i.setPadding(0, d(16), 0, 0); t.addView(i); } brodtekst(t, o.optString("html")); String bt = o.optString("bildetekst"); if (!bt.isEmpty() && harBilde) { TextView x = dus("Bildet øverst: " + bt, 21); x.setPadding(0, d(26), 0, 0); t.addView(x); } }
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 0, 1); rp.topMargin = d(6); h.addView(new Pil(rull, false, bunn, 0, false), rp); int til2 = her.rull; if (til2 > 0) { ScrollView r = rull; r.post(() -> r.scrollTo(0, til2)); }
        if (neste != null) { LinearLayout ned = new LinearLayout(this); ned.setBaselineAligned(false); ned.setPadding(0, d(16), 0, 0); if (hele != null) { TextView m = mork("Les hele saken", 28, v -> hele.run()); m.setPadding(d(12), 0, d(12), 0); m.setGravity(Gravity.CENTER); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, d(108), 1); p.rightMargin = d(18); ned.addView(m, p); } TextView n = lys(videre, 38, v -> neste.run()); n.setPadding(d(16), 0, d(16), 0); n.setGravity(Gravity.CENTER); ned.addView(n, new LinearLayout.LayoutParams(0, d(108), 1)); h.addView(ned); }
        rot.addView(h, st ? new LinearLayout.LayoutParams(-1, 0, 7) : new LinearLayout.LayoutParams(0, -1, 54)); vis(rot);
    }
    /** Saker uten bilde får avisa si flate på samme plass: logoen stort og navnet under. Da ser alle sakene like ut. */
    private View avisa(Nyheter.Sak s) {
        LinearLayout v = kol(); v.setGravity(Gravity.CENTER); v.setBackgroundColor(0xFFFFE3D6); v.setPadding(d(40), d(40), d(40), d(40)); if (!s.logo.isEmpty()) v.addView(logo(s, 44), new LinearLayout.LayoutParams(d(230), d(230)));
        TextView n = tekst(s.kilde, 46); n.setGravity(Gravity.CENTER); n.setPadding(0, d(26), 0, 0); v.addView(n); return v;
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
    private static final Pattern DEL = Pattern.compile("<(p|h[1-6]|li|figcaption|footer)\\b[^>]*>(.*?)</\\1>|<img\\b[^>]*?\\bsrc=\"(https://[^\"]+)\"[^>]*>|<(/?)blockquote\\b[^>]*>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
    /** Artikkelen er alt renset for reklame og skript. Her tegnes avsnitt, mellomtitler, lister, sitater og bilder rett på skjermen. */
    private void brodtekst(LinearLayout t, String html) {
        Matcher m = DEL.matcher(html); boolean sitat = false; int bredt = 0;
        while (m.find()) {
            if (m.group(3) != null) { if (bredt++ > 5) continue; String u = m.group(3).replace("&amp;", "&"); Utsnitt i = new Utsnitt(this); i.setBackground(MenyActivity.flate(this, 0xFFFFE3D6, 24)); i.setClipToOutline(true); i.liggende = HODEROM; LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, d(440)); p.topMargin = d(28); t.addView(i, p); if (!bak.isShutdown()) bak.execute(() -> { Bitmap b = Nyheter.bilde(u, 640); hoved.post(() -> { if (b == null) i.setVisibility(View.GONE); else i.setImageBitmap(b); }); }); continue; }
            if (m.group(1) == null) { sitat = m.group(4).isEmpty(); continue; }
            String slag = m.group(1).toLowerCase(Locale.ROOT), x = Html.fromHtml(m.group(2).replaceAll("(?i)<img[^>]*>", ""), Html.FROM_HTML_MODE_COMPACT).toString().replace('\ufffc', ' ').trim(); if (x.isEmpty()) continue;
            boolean over = slag.startsWith("h"), lite = slag.equals("figcaption") || slag.equals("footer"); TextView v = lite ? dus(x, 22) : tekst(pent(slag.equals("li") ? "•  " + x : x), over ? 33 : sitat ? 31 : 28); if (!over && !lite && !sitat) v.setTypeface(Typeface.create(v.getTypeface(), 600, false)); if (sitat && !lite) v.setTextColor(ROD); v.setLineSpacing(0, over ? 1 : 1.2f); v.setPadding(sitat ? d(26) : 0, d(over ? 34 : lite ? 8 : slag.equals("li") ? 12 : 22), 0, 0); t.addView(v);
        }
    }

    // --- alt det andre, som en avis hun blar i
    private static final int ARK = 0xFFFFF9F2, LINJE = 0xFFD9C6B8, KANT = 44, TOPP = 136, BUNN = 122, LUFT = 40, MEST = 5, SMAL_TITTEL = 58; private Blaing avis; private List<Nyheter.Sak> delt; private final List<Oppslag> sider = new ArrayList<>();
    /** Hva slags plass en sak får på siden. */
    private enum Plassering { STOR, SPALTE, RAD, SMAA, PLAKAT, ALENE }
    private enum Form { HOVEDSAK, SPALTER, PLAKAT }
    /** En side i avisa. Sakene ligger i den rekkefølgen oppsettet bruker dem. */
    private static final class Oppslag { final Form form; final List<Nyheter.Sak> saker; final String tittel; Oppslag(Form f, List<Nyheter.Sak> s, String t) { form = f; saker = s; tittel = t; } }
    private String bolk(Nyheter.Sak s) { return nettopp.contains(s.lenke) || Runde.politikk(s) ? del(s) : ""; }
    /** Fire eller fem saker per side, med tre oppsett som veksler. Sidene går fra nyest til eldst, men på hver side får en lett sak med bilde den største plassen. */
    private void del() {
        if (delt == flere) return; delt = flere; sider.clear();
        for (int i = 0; i < flere.size(); ) {
            String b = bolk(flere.get(i)); int igjen = 1; while (igjen <= MEST + 1 && i + igjen < flere.size() && bolk(flere.get(i + igjen)).equals(b)) igjen++;
            Form form = Form.values()[sider.size() % 3]; int n = form == Form.SPALTER ? MEST : MEST - 1; if (igjen <= MEST) n = igjen; else if (igjen - n == 1) n = n == MEST ? MEST - 1 : MEST; if (n == MEST || n == 3) form = Form.SPALTER; else if (form == Form.SPALTER) form = Form.HOVEDSAK;
            List<Nyheter.Sak> l = new ArrayList<>(flere.subList(i, i + n)); i += n; String fra = del(l.get(0)), til = del(l.get(n - 1)), tittel = fra.equals(til) ? fra : fra.replaceAll(" \\d.*", "") + " og " + til.replaceAll(" \\d.*", "").toLowerCase(new Locale("nb", "NO")); sider.add(new Oppslag(form, ordne(l, form), tittel));
        }
    }
    private static List<Nyheter.Sak> ordne(List<Nyheter.Sak> l, Form form) {
        List<Nyheter.Sak> r = new ArrayList<>(); if (l.size() < 3) return l;
        if (form == Form.SPALTER) { List<Nyheter.Sak> igjen = new ArrayList<>(l), med = new ArrayList<>(); List<Nyheter.Sak> korte = new ArrayList<>(); for (Nyheter.Sak s : l) if (s.tittel.length() <= SMAL_TITTEL) korte.add(s); for (int k = 0; k < 3; k++) { Nyheter.Sak s = ta(korte.isEmpty() ? igjen : korte); igjen.remove(s); med.add(s); } /* lange titler blir små i en smal spalte */ for (Nyheter.Sak s : l) if (med.contains(s)) r.add(s); r.addAll(igjen); return r; }
        r.add(ta(l)); if (form == Form.PLAKAT) { Nyheter.Sak smaa = ta(l), plakat = l.get(0); for (Nyheter.Sak s : l) if (s.bilde.isEmpty()) { plakat = s; break; } l.remove(plakat); r.add(plakat); r.add(smaa); } r.addAll(l); return r;
    }
    /** Den nyeste lette saken med bilde, ellers en med bilde, ellers den nyeste. */
    private static Nyheter.Sak ta(List<Nyheter.Sak> l) { Nyheter.Sak v = null; for (Nyheter.Sak s : l) if (!s.bilde.isEmpty() && !Runde.tungt(s)) { v = s; break; } if (v == null) for (Nyheter.Sak s : l) if (!s.bilde.isEmpty()) { v = s; break; } if (v == null) v = l.get(0); l.remove(v); return v; }
    private void visListe() {
        del(); FrameLayout rot = new FrameLayout(this); rot.setBackgroundColor(ARK); LinearLayout ned = new LinearLayout(this); ned.setGravity(Gravity.CENTER_VERTICAL); TextView forrige = MenyActivity.pille(this, "Forrige side", 34, R.drawable.tilbake), neste = MenyActivity.pille(this, "Neste side", 34, 0); forrige.setBackground(MenyActivity.flate(this, MenyActivity.PLOMME, 24)); neste.setBackground(MenyActivity.flate(this, MenyActivity.KORALL, 24)); neste.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.fram, 0); neste.setPadding(d(34), 0, d(28), 0);
        Runnable knapper = () -> { forrige.setVisibility(avis.kan(-1) ? View.VISIBLE : View.INVISIBLE); neste.setVisibility(avis.kan(1) ? View.VISIBLE : View.INVISIBLE); };
        avis = new Blaing(this, her.nr, new Blaing.Kilde() { @Override public int antall() { return sider.size(); } @Override public View side(int n) { return avisside(n); } @Override public void framme(int n) { her.nr = n; knapper.run(); } }); rot.addView(avis, new FrameLayout.LayoutParams(-1, -1));
        forrige.setOnClickListener(v -> avis.bla(-1)); neste.setOnClickListener(v -> avis.bla(1)); ned.addView(forrige, new LinearLayout.LayoutParams(-2, d(84))); ned.addView(new Space(this), new LinearLayout.LayoutParams(0, 1, 1)); ned.addView(neste, new LinearLayout.LayoutParams(-2, d(84))); FrameLayout.LayoutParams np = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM); np.setMargins(d(KANT), 0, d(KANT), d(20)); rot.addView(ned, np);
        TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(v -> onBackPressed()); FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END); tp.setMargins(0, d(32), d(32), 0); rot.addView(til, tp); knapper.run(); vis(rot);
    }
    private View avisside(int n) {
        FrameLayout ark = new FrameLayout(this); ark.setBackgroundColor(ARK); ark.setClickable(false); Oppslag side = sider.get(n); List<Nyheter.Sak> l = side.saker; boolean st = staende(); String navn = Lokalt.les(this).optString("fornavn"); java.time.LocalDate i = java.time.LocalDate.now(Kalender.NORGE);
        LinearLayout hode = new LinearLayout(this); hode.setGravity(Gravity.BOTTOM); hode.setBaselineAligned(true); TextView o = tekst(n > 0 ? side.tittel : navn.isEmpty() ? "Dagens avis" : "Avisa til " + navn, 54); o.setIncludeFontPadding(false); hode.addView(o); if (n == 0 && !st) { TextView dato = tekst(Kalender.stor(Kalender.dag(i)) + " " + Kalender.dato(i), 27); dato.setTextColor(ROD); dato.setPadding(d(28), 0, 0, 0); hode.addView(dato); }
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-1, d(76)); hp.setMargins(d(KANT), d(34), d(KANT), 0); ark.addView(hode, hp); View strek = new View(this); strek.setBackgroundColor(MenyActivity.PLOMME); FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(-1, d(4)); sp.setMargins(d(KANT), d(113), d(KANT), 0); ark.addView(strek, sp);
        FrameLayout.LayoutParams rp = new FrameLayout.LayoutParams(-1, -1); rp.setMargins(d(KANT), d(TOPP), d(KANT), d(BUNN)); ark.addView(innhold(side.form, l, st), rp); return ark;
    }
    private View innhold(Form form, List<Nyheter.Sak> l, boolean st) {
        LinearLayout r = new LinearLayout(this); r.setBaselineAligned(false); int n = l.size(); if (n == 1 && !st) return avissak(l.get(0), Plassering.ALENE);
        if (st) { r.setOrientation(LinearLayout.VERTICAL); r.addView(avissak(l.get(0), Plassering.STOR), new LinearLayout.LayoutParams(-1, 0, 11)); for (int k = 1; k < n; k++) { linje(r, false, 14); r.addView(avissak(l.get(k), Plassering.RAD), new LinearLayout.LayoutParams(-1, 0, 3)); } return r; }
        if (n == 2) { for (int k = 0; k < 2; k++) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1); if (k > 0) p.leftMargin = d(LUFT); r.addView(avissak(l.get(k), Plassering.STOR), p); } return r; }
        if (form == Form.SPALTER) {
            r.setOrientation(LinearLayout.VERTICAL); LinearLayout over = new LinearLayout(this); over.setBaselineAligned(false); for (int k = 0; k < 3; k++) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1); if (k > 0) p.leftMargin = d(34); over.addView(avissak(l.get(k), Plassering.SPALTE), p); } r.addView(over, new LinearLayout.LayoutParams(-1, 0, 382)); if (n == 3) return r;
            linje(r, false, 13); LinearLayout under = new LinearLayout(this); under.setBaselineAligned(false); for (int k = 3; k < n; k++) { if (k > 3) linje(under, true, 20); under.addView(avissak(l.get(k), Plassering.RAD), new LinearLayout.LayoutParams(0, -1, Math.max(34, l.get(k).tittel.length()))); /* den lengste tittelen får mest bredde */ } r.addView(under, new LinearLayout.LayoutParams(-1, 0, 138)); return r;
        }
        LinearLayout side = kol(); boolean plakat = form == Form.PLAKAT; for (int k = 1; k < n; k++) { Plassering p = !plakat || k > 2 ? Plassering.RAD : k == 1 ? Plassering.PLAKAT : Plassering.SMAA; if (k > 1) linje(side, false, k == 2 && plakat ? 0 : 14); side.addView(avissak(l.get(k), p), new LinearLayout.LayoutParams(-1, 0, p == Plassering.PLAKAT ? 12 : 10)); }
        View stor = avissak(l.get(0), Plassering.STOR); LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, -1, 600), b = new LinearLayout.LayoutParams(0, -1, 550); (plakat ? a : b).leftMargin = d(LUFT); r.addView(plakat ? side : stor, plakat ? b : a); r.addView(plakat ? stor : side, plakat ? a : b); return r;
    }
    /** Tynn strek mellom sakene, som i en papiravis. */
    private void linje(LinearLayout i, boolean ned, int luft) { View v = new View(this); v.setBackgroundColor(LINJE); LinearLayout.LayoutParams p = ned ? new LinearLayout.LayoutParams(d(2), -1) : new LinearLayout.LayoutParams(-1, luft == 0 ? 0 : d(2)); if (ned) { p.leftMargin = p.rightMargin = d(luft); } else { p.topMargin = p.bottomMargin = d(luft == 0 ? 10 : luft); } i.addView(v, p); }
    /** Bildet har samme form som avisene bruker (16:9), så det ikke kuttes. Saker i tekstform henter ikke bildet. */
    private View avissak(Nyheter.Sak s, Plassering plass) {
        boolean lest = Nyheter.lest(this, s.lenke), ved = plass == Plassering.ALENE || plass == Plassering.SMAA, mork = plass == Plassering.PLAKAT; int mest = switch (plass) { case STOR -> 42; case SPALTE -> 34; case RAD, SMAA -> 33; case PLAKAT -> 40; case ALENE -> 54; }; LinearLayout k = new LinearLayout(this), h = ved ? kol() : k; k.setBaselineAligned(false); k.setOrientation(ved ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL); k.setContentDescription(s.tittel); if (mork) { k.setBackground(MenyActivity.flate(this, MenyActivity.PLOMME, 8)); k.setPadding(d(26), d(20), d(26), d(16)); }
        if (plass != Plassering.RAD && !mork) { LinearLayout.LayoutParams p = ved ? new LinearLayout.LayoutParams(0, -2, plass == Plassering.ALENE ? 64 : 46) : new LinearLayout.LayoutParams(-1, -2); p.gravity = plass == Plassering.ALENE ? Gravity.CENTER_VERTICAL : Gravity.TOP; k.addView(avisbilde(s, lest, plass == Plassering.SMAA ? 96 : 150), p); }
        if (ved) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, plass == Plassering.ALENE ? 36 : 54); p.leftMargin = d(plass == Plassering.ALENE ? LUFT : 22); k.addView(h, p); }
        TextView t = tekst(pent(s.tittel), mest); t.setLineSpacing(0, .86f); t.setIncludeFontPadding(false); t.setGravity(plass == Plassering.ALENE ? Gravity.BOTTOM : Gravity.TOP); t.setAutoSizeTextTypeUniformWithConfiguration(24, mest, 1, android.util.TypedValue.COMPLEX_UNIT_SP); /* lange titler blir litt mindre, aldri kuttet */ if (mork) t.setTextColor(lest ? 0xFFBFA9B2 : ARK); else if (lest) t.setTextColor(0xFF7D6972); LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, 0, 1); tp.topMargin = d(ved || mork || plass == Plassering.RAD ? 0 : 14); tp.bottomMargin = d(8); h.addView(t, tp);
        LinearLayout hvem = new LinearLayout(this); hvem.setGravity(Gravity.CENTER_VERTICAL); int logo = plass == Plassering.STOR || plass == Plassering.ALENE ? 44 : 36; if (!s.logo.isEmpty()) { ImageView l = logo(s, 9); if (lest) l.setAlpha(.55f); l.setAdjustViewBounds(true); l.setMinimumWidth(d(logo)); l.setMaxWidth(d(logo * 5 / 2)); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, d(logo)); lp.rightMargin = d(12); hvem.addView(l, lp); } String naar = lest ? "lest" : Nyheter.naar(s.tid); TextView x = dus(s.logo.isEmpty() ? s.kilde + ", " + naar : Kalender.stor(naar), 24); x.setIncludeFontPadding(false); if (mork) x.setTextColor(0xFFE7CFC6); hvem.addView(x); h.addView(hvem); if (plass == Plassering.ALENE) h.addView(new Space(this), new LinearLayout.LayoutParams(1, 0, .55f));
        k.setOnClickListener(v -> apne(s)); return k;
    }
    private View avisbilde(Nyheter.Sak s, boolean lest, int merke) {
        FrameLayout felt = new FrameLayout(this) { @Override protected void onMeasure(int b, int h) { super.onMeasure(b, MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(b) * 9 / 16, MeasureSpec.EXACTLY)); } }; felt.setBackground(MenyActivity.flate(this, 0xFFFFE3D6, 8)); felt.setClipToOutline(true); String kjent = Nyheter.kjentBilde(s);
        Runnable uten = () -> { felt.removeAllViews(); if (!s.logo.isEmpty()) { ImageView l = logo(s, 30); if (lest) l.setAlpha(.55f); felt.addView(l, new FrameLayout.LayoutParams(d(merke), d(merke), Gravity.CENTER)); } else { TextView x = tekst(s.kilde, 34); x.setGravity(Gravity.CENTER); felt.addView(x, new FrameLayout.LayoutParams(-1, -1)); } };
        if (kjent != null && kjent.isEmpty()) { uten.run(); return felt; } Utsnitt i = new Utsnitt(this); if (lest) MenyActivity.ferdig(i); felt.addView(i, new FrameLayout.LayoutParams(-1, -1)); Bitmap alt = kjent == null ? null : Nyheter.iMinnet(kjent); if (alt != null) i.setImageBitmap(alt); else if (!bak.isShutdown()) bak.execute(() -> { String u = Nyheter.finnBilde(s); Bitmap b = u.isEmpty() ? null : Nyheter.kortBilde(u); hoved.post(() -> { if (b == null) uten.run(); else i.setImageBitmap(b); }); }); return felt;
    }
}
