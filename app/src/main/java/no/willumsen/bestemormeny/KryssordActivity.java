package no.willumsen.bestemormeny;

import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

/** Dagens kryssord: ett spørsmål om gangen, og hele alfabetet nederst, alltid på samme sted. Bokstavene blir stående til ordet er fullt. Da forsvinner bare de gale, så det lønner seg å tenke, men ingenting straffes. Står hun fast, kan hun bla til et annet ord eller trykke rett på det. En ramme som glir ut langs ordet, viser hvor det er og hvilken vei det går. Nytt hver dag, men har hun begynt på et, får hun noen dager på å bli ferdig. Lages på nettbrettet ({@link Kryssord}) av ordene i kryssord-ord.txt. */
public class KryssordActivity extends Side {
    private static final int RADER = Kryssord.RADER, KOL = Kryssord.KOL, BEHOLD_DAGER = 4; private static final float KANT = .2f /* luft rundt brettet, så rammen får plass */, NAERT = 1.6f /* ruter: så langt unna et ord kan hun treffe */; private static final long FEIR_ETTER = 1600 /* så hun får se det ferdige brettet først */, GLI = 320, GLI_RUTE = 60, SKIMMER = 700; private static final String ALFABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZÆØÅ"; private static final int LOST = 0xFFDDEFE2, BLYANT = 0xFF7A626C, STJERNE = 0xFF6FA8CF; private static final long VIDERE = 1100, EKSTRA = 100_003; /* «Ta et til» henter et fra en dag langt fram i tid */
    private static final class Ord { int r, k; boolean bort; String ord, hint; int rute(int i) { return (r + (bort ? 0 : i)) * KOL + k + (bort ? i : 0); } }
    private final List<String[]> alle = new ArrayList<>(); private String linje = ""; private final List<Ord> ord = new ArrayList<>(); private final char[] fylt = new char[RADER * KOL]; private int naa, pos = -1 /* ruta hun selv har valgt i ordet, ellers første ledige */; private Ord sistVist; private boolean feir; /* løst, og feiringen er framme */ private LocalDate dag; /* bokstaver hun har prøvd, men som ikke er sjekket */ private final char[] utkast = new char[RADER * KOL], borte = new char[RADER * KOL]; private long bortFra; private static final long BORT_VENT = 450, BORT_TID = 700;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); try (BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open("kryssord-ord.txt"), StandardCharsets.UTF_8))) { for (String l; (l = r.readLine()) != null; ) { String[] p = l.split("\\|"); if (p.length == 2) alle.add(p); } } catch (IOException e) { finish(); return; } hent();
    }
    /** Alt fra start, også stjernene. Bare fra 🛠 på testnettbrettet. */
    static void paaNytt(Context c) { if (Dev.pa(c)) c.getSharedPreferences("kryssord", MODE_PRIVATE).edit().clear().commit(); }
    private SharedPreferences lager() { return getSharedPreferences("kryssord", MODE_PRIVATE); }
    private void hent() {
        ord.clear(); Arrays.fill(fylt, ' '); Arrays.fill(utkast, ' '); Arrays.fill(borte, ' '); SharedPreferences p0 = lager(); LocalDate idag = LocalDate.now(Kalender.NORGE); dag = idag; String f = p0.getString("fylt", ""), ut = p0.getString("utkast", ""); long fra = p0.getLong("dag", 0); boolean paabegynt = f.length() == fylt.length && !(f + ut).trim().isEmpty(), samme = fra == idag.toEpochDay(); if (paabegynt && p0.getBoolean("ferdig", false)) husk(fra);
        if (paabegynt && (samme || !p0.getBoolean("ferdig", false) && fra < idag.toEpochDay() && idag.toEpochDay() - fra <= BEHOLD_DAGER)) { dag = LocalDate.ofEpochDay(fra); f.getChars(0, f.length(), fylt, 0); if (ut.length() == utkast.length) ut.getChars(0, ut.length(), utkast, 0); } else p0.edit().remove("linje").remove("utkast").putLong("tid", 0).putBoolean("hjelp", false).apply();
        linje = lager().getString("linje", ""); if (linje.isEmpty()) linje = Kryssord.lag(alle, dag.toEpochDay() + p0.getInt("ekstra", 0) * EKSTRA); // det hun har begynt på, endrer seg ikke om ordlista gjør det
        for (String x : linje.split(";")) { String[] p = x.split(",", 5); Ord o = new Ord(); o.r = Integer.parseInt(p[0]); o.k = Integer.parseInt(p[1]); o.bort = p[2].equals("V"); o.ord = p[3]; o.hint = p[4]; ord.add(o); }
        ord.sort(Comparator.<Ord>comparingInt(o -> o.r).thenComparingInt(o -> o.k).thenComparing(o -> !o.bort)); gaaTil(lettest()); feir = alt(); // ovenfra og ned, som man leser, så «Neste ord» ikke hopper tilfeldig
    }
    private void lagre() { lager().edit().putString("fylt", new String(fylt)).putString("utkast", new String(utkast)).putLong("dag", dag.toEpochDay()).putString("linje", linje).putBoolean("ferdig", alt()).apply(); }
    /** Alle hun har løst, som dag:nummer. Slettes aldri. */
    private void husk(long d) { Set<String> s = new HashSet<>(lager().getStringSet("loste", Collections.emptySet())); String n = d + ":" + lager().getInt("ekstra", 0); if (!s.add(n)) return; tell(); SharedPreferences.Editor e = lager().edit().putStringSet("loste", s); long tid = lager().getLong("tid", -1); if (tid > 0) e.putLong("tid:" + n, tid); if (!lager().getBoolean("hjelp", true)) { Set<String> g = new HashSet<>(lager().getStringSet("gull", Collections.emptySet())); g.add(n); e.putStringSet("gull", g); } e.apply(); }
    /** Tiden hun har hatt kryssordet framme, i millisekunder. Mangler for et hun begynte på før dette ble målt. */
    private long framme; private void tell() { long na = SystemClock.elapsedRealtime(), tid = lager().getLong("tid", -1); if (framme > 0 && tid >= 0 && !talt(lager())) lager().edit().putLong("tid", tid + na - framme).apply(); if (framme > 0) framme = na; }
    private static boolean talt(SharedPreferences p) { return p.getStringSet("loste", Collections.emptySet()).contains(p.getLong("dag", 0) + ":" + p.getInt("ekstra", 0)); } // løst og talt ferdig
    @Override protected void onResume() { super.onResume(); framme = SystemClock.elapsedRealtime(); }
    @Override protected void onPause() { tell(); framme = 0; super.onPause(); }
    private boolean ferdig(Ord o) { for (int i = 0; i < o.ord.length(); i++) if (fylt[o.rute(i)] == ' ') return false; return true; }
    /** Første tomme rute i ordet, eller -1. */
    private int ledig(Ord o) { for (int i = 0; i < o.ord.length(); i++) if (tom(o.rute(i))) return i; return -1; }
    private boolean tom(int q) { return fylt[q] == ' ' && utkast[q] == ' '; }
    private boolean alt() { for (Ord o : ord) if (!ferdig(o)) return false; return true; }
    /** Neste (1) eller forrige (-1) ord som ikke er løst. */
    private void bla(int vei) { for (int i = 1; i <= ord.size(); i++) { int n = Math.floorMod(naa + i * vei, ord.size()); if (!ferdig(ord.get(n))) { gaaTil(n); return; } } }
    private void gaaTil(int n) { naa = n; pos = -1; }
    /** Hvilken bokstav i ordet ruta er, eller -1. */
    private static int plass(Ord o, int rute) { for (int i = 0; i < o.ord.length(); i++) if (o.rute(i) == rute) return i; return -1; }
    /** Bokstaven som skal fylles ut nå. */
    private int her(Ord o) { return pos >= 0 && pos < o.ord.length() && fylt[o.rute(pos)] == ' ' ? pos : ledig(o); }
    /** Det uløste ordet der hun alt har fått mest hjelp av ordene som krysser. */
    private int lettest() { int best = 0; double mest = -1; for (int n = 0; n < ord.size(); n++) { Ord o = ord.get(n); if (ferdig(o)) continue; int f = 0; for (int i = 0; i < o.ord.length(); i++) if (fylt[o.rute(i)] != ' ') f++; double del = f / (double) o.ord.length(); if (del > mest) { mest = del; best = n; } } return best; }

    private Brett brett; private TextView hintet; private final List<TextView> taster = new ArrayList<>();
    private static int storrelse(Ord o) { return o.hint.length() > 24 ? 44 : 50; }
    /** Bare det som endret seg, så siden ikke bygges opp på nytt for hvert trykk. Gli: rammen glir ut når ordet kommer av seg selv eller med knappene. Trykker hun på brettet, vet hun alt hvor hun er, og da står alt i ro. */
    private void oppdater(boolean gli) {
        if (brett == null || feir) { tegn(); return; } Ord o = ord.get(naa); boolean svart = ferdig(o); if (!hintet.getText().toString().equals(o.hint)) { hintet.setTextSize(storrelse(o)); hintet.setText(o.hint); } for (TextView t : taster) t.setAlpha(svart ? .35f : 1); brett.vis(gli);
    }
    @Override void tegn() {
        if (feir) { brett = null; feiring(); return; } taster.clear(); brett = new Brett(this);
        LinearLayout rot = ramme("Dagens kryssord", dus(Kalender.stor(Kalender.dag(dag)) + " " + Kalender.dato(dag), 26)), to = new LinearLayout(this), v = kol(); to.setOrientation(staende() ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); to.addView(brett, staende() ? new LinearLayout.LayoutParams(-1, 0, 6) : new LinearLayout.LayoutParams(0, -1, 63)); v.setPadding(d(staende() ? 0 : 20), 0, 0, 0); Ord o = ord.get(naa);
        {
            LinearLayout k = kort(); k.setGravity(Gravity.CENTER_VERTICAL); k.setPadding(d(30), d(12), d(26), d(14)); TextView h = hintet = tekst(o.hint, storrelse(o)); h.setMaxLines(4); h.setLineSpacing(0, .95f); k.addView(h); v.addView(k, lp(-1, 0, 5, 8));
            LinearLayout l = new LinearLayout(this); l.addView(hvit("← Forrige ord", 25, x -> { bla(-1); oppdater(true); }), lp(0, -1, 1, 8)); l.addView(hvit("Neste ord →", 25, x -> { bla(1); oppdater(true); }), lp(0, -1, 1, 8)); v.addView(l, new LinearLayout.LayoutParams(-1, 0, 2)); v.addView(hvit("💡 Hjelp, gi meg én bokstav", 27, x -> hint()), lp(-1, 0, 1.8f, 8));
        }
        to.addView(v, staende() ? new LinearLayout.LayoutParams(-1, 0, 5) : new LinearLayout.LayoutParams(0, -1, 37)); rot.addView(to, new LinearLayout.LayoutParams(-1, 0, 1)); alfabet(rot, ferdig(o)); vis(rot);
    }
    /** Stas når det er løst: en stjerne for hver dag denne måneden, hvor mange hun har løst og hvor lang tid det tok. Dager uten stjerne sies det ingenting om. */
    private void feiring() {
        LocalDate idag = LocalDate.now(Kalender.NORGE); boolean gammelt = dag.isBefore(idag); SharedPreferences l = lager(); Set<String> loste = l.getStringSet("loste", Collections.emptySet()); Set<Long> dager = new HashSet<>(); for (String s : loste) dager.add(Long.parseLong(s.substring(0, s.indexOf(':')))); Set<String> gull = l.getStringSet("gull", Collections.emptySet()); boolean gullNaa = gull.contains(dag.toEpochDay() + ":" + l.getInt("ekstra", 0)); Set<Long> gulldager = new HashSet<>(); for (String s : gull) gulldager.add(Long.parseLong(s.substring(0, s.indexOf(':')))); int rad = Kryssord.paaRad(dager, idag.toEpochDay());
        LinearLayout rot = ramme("Dagens kryssord", dus(Kalender.stor(Kalender.dag(dag)) + " " + Kalender.dato(dag), 26)), to = new LinearLayout(this), v = kol(); to.setOrientation(staende() ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); to.addView(maaned(idag, dager, gulldager), staende() ? new LinearLayout.LayoutParams(-1, 0, 6) : new LinearLayout.LayoutParams(0, -1, 58)); v.setGravity(Gravity.CENTER); v.setPadding(d(staende() ? 0 : 24), 0, 0, 0);
        FrameLayout topp = new FrameLayout(this); LinearLayout t = kol(); t.setGravity(Gravity.CENTER); for (TextView x : new TextView[]{tekst(gullNaa ? "⭐" : "🎉", 56), tekst(gullNaa ? "Gullstjerne!" : "Du klarte det!", 50), dus(gullNaa ? "Du klarte det helt uten hjelp" : "", 28), dus(tid(l.getLong("tid:" + dag.toEpochDay() + ":" + l.getInt("ekstra", 0), 0)), 28)}) { if (x.length() == 0) continue; x.setGravity(Gravity.CENTER); t.addView(x, new LinearLayout.LayoutParams(-1, -2)); } topp.addView(new Konfetti(this), new FrameLayout.LayoutParams(-1, -1)); topp.addView(t, new FrameLayout.LayoutParams(-1, -1)); v.addView(topp, new LinearLayout.LayoutParams(-1, 0, 5));
        LinearLayout tall = new LinearLayout(this); tall.addView(tall(loste.size(), "kryssord løst"), lp(0, -1, 1, 8)); if (rad > 1) tall.addView(tall(rad, "dager på rad"), lp(0, -1, 1, 8)); v.addView(tall, new LinearLayout.LayoutParams(-1, 0, 4));
        TextView u = dus(gammelt ? "Dagens kryssord er også klart." : "I morgen kommer det et nytt.", 26); u.setGravity(Gravity.CENTER); u.setPadding(0, d(14), 0, d(14)); v.addView(u, new LinearLayout.LayoutParams(-1, -2));
        TextView n = lys(gammelt ? "Ta dagens kryssord" : "Ta et til nå", 36, x -> { lager().edit().putInt("ekstra", lager().getInt("ekstra", 0) + (gammelt ? 0 : 1)).remove("fylt").remove("utkast").remove("linje").remove("ferdig").apply(); hent(); tegn(); }); n.setGravity(Gravity.CENTER); v.addView(n, lp(-1, 0, 2.6f, 8));
        to.addView(v, staende() ? new LinearLayout.LayoutParams(-1, 0, 6) : new LinearLayout.LayoutParams(0, -1, 42)); rot.addView(to, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot);
    }
    private View tall(int n, String hva) { LinearLayout k = kort(); k.setGravity(Gravity.CENTER); k.setPadding(d(8), d(8), d(8), d(8)); TextView a = tekst(String.valueOf(n), 60), b = dus(hva, 24); a.setGravity(Gravity.CENTER); b.setGravity(Gravity.CENTER); k.addView(a); k.addView(b); return k; }
    private static String tid(long ms) { if (ms <= 0) return ""; long m = Math.max(1, Math.round(ms / 60_000.0)), t = m / 60, r = m % 60; String min = r + (r == 1 ? " minutt" : " minutter"); return "Du brukte " + (t == 0 ? min : t + (t == 1 ? " time" : " timer") + (r == 0 ? "" : " og " + min)); }
    private View maaned(LocalDate idag, Set<Long> dager, Set<Long> gull) {
        LinearLayout k = kort(); k.setPadding(d(22), d(14), d(22), d(16)); TextView n = tekst(Kalender.stor(idag.getMonth().getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, Locale.forLanguageTag("nb"))), 32); n.setGravity(Gravity.CENTER); k.addView(n, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout u = new LinearLayout(this); for (String s : new String[]{"ma", "ti", "on", "to", "fr", "lø", "sø"}) { TextView t = dus(s, 22); t.setGravity(Gravity.CENTER); u.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); } k.addView(u, new LinearLayout.LayoutParams(-1, -2));
        LocalDate forste = idag.withDayOfMonth(1); int tomme = forste.getDayOfWeek().getValue() - 1, antall = idag.lengthOfMonth();
        for (int p = 0; p < tomme + antall; p += 7) { LinearLayout l = new LinearLayout(this); for (int i = p; i < p + 7; i++) { int nr = i - tomme + 1; if (nr < 1 || nr > antall) { l.addView(new View(this), lp(0, -1, 1, 4)); continue; } LocalDate x = forste.withDayOfMonth(nr); boolean stjerne = dager.contains(x.toEpochDay()); FrameLayout f = new FrameLayout(this); TextView t = dus(String.valueOf(nr), stjerne ? 17 : 26);
            if (stjerne) { boolean g = gull.contains(x.toEpochDay()); TextView s = tekst(g ? "⭐" : "★", g ? 38 : 42); if (!g) s.setTextColor(STJERNE); s.setGravity(Gravity.CENTER); f.addView(s, new FrameLayout.LayoutParams(-1, -1)); f.setBackground(MenyActivity.flate(this, x.equals(idag) ? 0xFFFFC9B8 : g ? 0xFFFFF0D6 : 0xFFEAF3F9, 20)); t.setPadding(d(10), d(4), 0, 0); } else { t.setGravity(Gravity.CENTER); if (x.isAfter(idag)) t.setAlpha(.5f); } f.addView(t, new FrameLayout.LayoutParams(-1, -1)); l.addView(f, lp(0, -1, 1, 4)); } k.addView(l, new LinearLayout.LayoutParams(-1, 0, 1)); }
        return k;
    }
    /** Konfetti som drysser ned én gang, bak teksten. */
    private static final class Konfetti extends View {
        private static final int BITER = 46; private static final long VARER = 3200; private static final int[] FARGER = {0xFFFF6B57, 0xFFF5B841, 0xFF2F6B45, 0xFF8EC5E8};
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final float[][] bit = new float[BITER][4]; private long fra; Konfetti(Context c) { super(c); Random r = new Random(); for (float[] b : bit) for (int i = 0; i < b.length; i++) b[i] = r.nextFloat(); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
        @Override protected void onDraw(Canvas c) {
            long na = SystemClock.uptimeMillis(); if (fra == 0) fra = na; float t = (na - fra) / (float) VARER; if (t >= 1) return; float s = getWidth() / 34f;
            for (int i = 0; i < BITER; i++) { float[] b = bit[i]; float y = (t * (1.1f + b[1]) - b[2] * .5f) * getHeight(), x = b[0] * getWidth() + (float) Math.sin(t * 9 + b[3] * 6) * s; p.setColor(FARGER[i % FARGER.length]); p.setAlpha((int) (255 * Math.min(1, (1 - t) * 3))); c.save(); c.rotate(t * 500 * (b[3] - .5f), x, y); if (i % 2 == 0) c.drawCircle(x, y, s / 2, p); else c.drawRect(x - s / 2, y - s / 2, x + s / 2, y + s / 2, p); c.restore(); } postInvalidateOnAnimation();
        }
    }
    /** Hele alfabetet i fast rekkefølge, så hver bokstav alltid er på samme sted. */
    private void alfabet(LinearLayout rot, boolean svart) {
        int bredde = staende() ? 10 : 15; for (int fra = 0; fra < ALFABET.length(); fra += bredde) {
            LinearLayout l = new LinearLayout(this); int til = Math.min(ALFABET.length(), fra + bredde); float luft = (bredde - til + fra) / 2f; if (luft > 0) l.addView(new View(this), new LinearLayout.LayoutParams(0, 1, luft));
            for (int i = fra; i < til; i++) { char c = ALFABET.charAt(i); TextView t = mork(String.valueOf(c), 50, x -> velg(c)); t.setGravity(Gravity.CENTER); t.setPadding(0, 0, 0, 0); if (svart) t.setAlpha(.35f); taster.add(t); l.addView(t, lp(0, -1, 1, 3)); }
            if (luft > 0) l.addView(new View(this), new LinearLayout.LayoutParams(0, 1, luft)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, d(90)); if (fra == 0) p.topMargin = d(14); /* så hun ikke treffer bokstavene når hun vil ha hjelp */ rot.addView(l, p);
        }
    }
    private void velg(char c) { Ord o = ord.get(naa); int i = her(o); if (i < 0) return; int q = o.rute(i); utkast[q] = c; videre(o, i); }
    /** Gir én riktig bokstav. Dager på rad og stjerna er de samme, men gullstjerna er for dem som klarer det uten. */
    private void hint() { Ord o = ord.get(naa); int i = her(o); if (i < 0) return; int q = o.rute(i); fylt[q] = o.ord.charAt(i); utkast[q] = ' '; lager().edit().putBoolean("hjelp", true).apply(); videre(o, i); }
    /** En bokstav er satt inn: sjekk ordene som ble fulle, og gå til neste tomme rute. */
    private void videre(Ord o, int i) {
        List<int[]> ruter = new ArrayList<>(); List<String> fasit = new ArrayList<>(); for (Ord x : ord) { int[] r = new int[x.ord.length()]; for (int j = 0; j < r.length; j++) r[j] = x.rute(j); ruter.add(r); fasit.add(x.ord); }
        char[] for0 = utkast.clone(); int losteFor = antallLost(); List<Integer> gale = Kryssord.sjekk(fylt, utkast, ruter, fasit); pos = -1; if (gale != null && !gale.isEmpty()) { Arrays.fill(borte, ' '); for (int q : gale) borte[q] = for0[q]; bortFra = SystemClock.uptimeMillis(); } else for (int j = i + 1; j < o.ord.length() && pos < 0; j++) if (tom(o.rute(j))) pos = j;
        lagre(); if (alt()) { husk(dag.toEpochDay()); Spillyd.spill(Spillyd.FERDIG); hoved.postDelayed(() -> { if (alt() && !feir) { feir = true; tegn(); } }, FEIR_ETTER); } else if (antallLost() > losteFor) Spillyd.spill(Spillyd.RIKTIG);
        if (ferdig(o) && !alt()) hoved.postDelayed(() -> { if (ord.contains(o) && ferdig(ord.get(naa)) && !alt()) { gaaTil(lettest()); oppdater(true); } }, VIDERE); oppdater(false);
    }
    private int antallLost() { int n = 0; for (Ord o : ord) if (ferdig(o)) n++; return n; }
    /** Trykk i brettet. y og x er i ruter, med desimaler. Der to ord krysser, bytter et nytt trykk mellom dem. Et bomtrykk velger det nærmeste ordet. */
    private void trykk(float y, float x) {
        int r = (int) Math.floor(y), k = (int) Math.floor(x), q = r < 0 || k < 0 || r >= RADER || k >= KOL ? -1 : r * KOL + k; Ord o = ord.get(naa); int i = q < 0 ? -1 : plass(o, q), valgt = -1;
        if (q >= 0) for (int n = 0; n < ord.size(); n++) { Ord a = ord.get(n); int p = plass(a, q); if (n == naa || p < 0 || ferdig(a)) continue; if (valgt < 0 || p == 0 && plass(ord.get(valgt), q) != 0) valgt = n; }
        if (valgt < 0 && i >= 0) { if (fylt[q] == ' ') { pos = i; oppdater(false); } return; } // en annen rute i samme ord
        if (valgt < 0) { float best = NAERT; for (int n = 0; n < ord.size(); n++) { Ord a = ord.get(n); if (!ferdig(a)) for (int j = 0; j < a.ord.length(); j++) { float av = (float) Math.hypot(a.rute(j) / KOL + .5f - y, a.rute(j) % KOL + .5f - x); if (av < best) { best = av; valgt = n; } } } }
        if (valgt >= 0 && valgt != naa) { gaaTil(valgt); if (q >= 0) pos = plass(ord.get(valgt), q); oppdater(false); } // ruta hun traff, blir markert. Er den fylt eller bommet hun, tar her() første ledige
    }
    private final class Brett extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private long start; private float s, ox, oy;
        Brett(Context c) { super(c); setContentDescription("Kryssord"); Ord o = ord.get(naa); start = o == sistVist ? 0 : SystemClock.uptimeMillis(); sistVist = o; }
        void vis(boolean gli) { Ord o = ord.get(naa); start = gli && o != sistVist ? SystemClock.uptimeMillis() : 0; sistVist = o; invalidate(); }
        private void felt(Canvas c, int q, int farge) { float x = ox + q % KOL * s + d(1.5f), y = oy + q / KOL * s + d(1.5f); p.setColor(farge); c.drawRoundRect(x, y, x + s - d(3), y + s - d(3), d(6), d(6), p); }
        private void bokstav(Canvas c, int q, char b) { c.drawText(String.valueOf(b), ox + (q % KOL + .5f) * s, oy + q / KOL * s + d(1.5f) + (s - d(3)) * .71f, p); }
        @Override protected void onDraw(Canvas c) {
            s = Math.min(getWidth() / (KOL + KANT), getHeight() / (RADER + KANT)); ox = (getWidth() - s * KOL) / 2; oy = (getHeight() - s * RADER) / 2; p.setTypeface(MenyActivity.skrift(getContext())); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(s * .56f);
            boolean alt = alt(); Ord o = ord.get(naa); Set<Integer> ruter = new HashSet<>(), lost = new HashSet<>(); for (Ord x : ord) { boolean f = ferdig(x); for (int i = 0; i < x.ord.length(); i++) { ruter.add(x.rute(i)); if (f) lost.add(x.rute(i)); } }
            for (int q = 0; q < RADER * KOL; q++) felt(c, q, !ruter.contains(q) ? MenyActivity.PLOMME : lost.contains(q) ? LOST : 0xFFFFFFFF);
            int l = alt ? -1 : her(o), her = l < 0 ? -1 : o.rute(l); long gatt = SystemClock.uptimeMillis() - start;
            if (!alt) { // nytt ord: en myk ramme glir ut langs ordet, i retningen det skrives, og skimrer én gang når den er framme
                int n = o.ord.length(), q0 = o.rute(0); long gli = GLI + n * GLI_RUTE; float u = Math.min(1, gatt / (float) gli), v = u * u * (3 - 2 * u), lengde = s * (1 + (n - 1) * v), x = ox + q0 % KOL * s, y = oy + q0 / KOL * s; RectF ramme = new RectF(x, y, x + (o.bort ? lengde : s), y + (o.bort ? s : lengde));
                c.save(); c.clipRect(ramme); for (int i = 0; i < n; i++) felt(c, o.rute(i), o.rute(i) == her ? 0xFFFFFFFF : 0xFFFFD9CB); c.restore();
                p.setStyle(Paint.Style.STROKE); p.setColor(MenyActivity.KORALL); p.setStrokeWidth(d(3.5f)); c.drawRoundRect(ramme, d(9), d(9), p);
                float g = (gatt - gli) / (float) SKIMMER; if (g > 0 && g < 1) { float ut = d(9) * g; ramme.inset(-ut, -ut); p.setAlpha((int) (150 * (1 - g))); p.setStrokeWidth(d(5)); c.drawRoundRect(ramme, d(9) + ut, d(9) + ut, p); } p.setStyle(Paint.Style.FILL); p.setAlpha(255);
                if (her >= 0 && u == 1) { // ruta hun skriver i: hvit med tykk kant. En fylt rute så ut som om den var sperret
                    float hx = ox + her % KOL * s, hy = oy + her / KOL * s; p.setStyle(Paint.Style.STROKE); p.setColor(MenyActivity.KORALL); p.setStrokeWidth(d(5.5f)); c.drawRoundRect(hx + d(1), hy + d(1), hx + s - d(1), hy + s - d(1), d(9), d(9), p); p.setStyle(Paint.Style.FILL);
                }
                if (g < 1) postInvalidateOnAnimation();
            }
            p.setColor(alt ? GRONN : MenyActivity.PLOMME); for (int q : ruter) if (fylt[q] != ' ') bokstav(c, q, fylt[q]);
            p.setColor(BLYANT); for (int q : ruter) if (fylt[q] == ' ' && utkast[q] != ' ') bokstav(c, q, utkast[q]);
            float b = (SystemClock.uptimeMillis() - bortFra - BORT_VENT) / (float) BORT_TID; if (b < 1) { p.setAlpha((int) (255 * Math.min(1, 1 - b))); for (int q : ruter) if (borte[q] != ' ' && tom(q)) bokstav(c, q, borte[q]); p.setAlpha(255); postInvalidateOnAnimation(); } // de gale toner rolig bort
        }
        @Override public boolean onTouchEvent(MotionEvent e) { if (e.getAction() == MotionEvent.ACTION_UP && s > 0 && !alt()) trykk((e.getY() - oy) / s, (e.getX() - ox) / s); return true; }
    }
}
