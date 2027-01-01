package no.willumsen.bestemormeny;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Hele TV-delen: For deg, Serier og Filmer. For deg begynner med programmene hun holder på med, tre i bredden. Serier og Filmer har ett forslag stort øverst. Under er det rader med bilder.
 * Hun drar opp for flere rader og sidelengs for flere programmer. Ingen andre knapper.
 */
public class OversiktActivity extends Skjerm {
    private static final int NATT = KinoActivity.NATT, KANT = 36, BREDDE = 262, HOYDE = 156;
    private static final class Forslag { Nrk.Program p; String fordi; }
    private final Handler hoved = new Handler(Looper.getMainLooper()); private final ExecutorService bak = Executors.newFixedThreadPool(5);
    private static final String[] NAVN = {"For deg", "Serier", "Filmer"}, TEMA = {"", "drama-serier", "film"}; private static final int[] SYMBOL = {R.drawable.hjerte, R.drawable.serie, R.drawable.film};
    private int valgt, runde, start = -1; private boolean feilet;
    private FrameLayout rot, scene, teppe; private View toppflate; private ScrollView rull; private LinearLayout innhold; private ImageView bakgrunn; private String vistBilde = ""; private LinearLayout helt; private Rad direkte, mine, tips, sendinger; private TextView melding;
    private final List<Nrk.Program> kanaler = new ArrayList<>(); private final List<Runnable> venter = new ArrayList<>(); private List<Forslag> forslag = new ArrayList<>();

    @Override protected void onCreate(Bundle b) { super.onCreate(b); valgt = b != null ? b.getInt("valgt") : getIntent().getIntExtra("valgt", 0); if (b != null) start = b.getInt("rull"); bygg(); }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("valgt", valgt); b.putInt("rull", rull.getScrollY()); }
    @Override protected void onResume() { super.onResume(); KnappService.fremme(this, this); hoved.postDelayed(this::visTips, 2000); if (valgt == 0) { fyllMine(); hoved.removeCallbacks(frisk); hoved.post(frisk); bak.execute(() -> { if (Nrk.finnNeste(this)) hoved.post(() -> { if (!isDestroyed() && valgt == 0) fyllMine(); }); }); } }
    @Override protected void onPause() { hoved.removeCallbacks(frisk); KnappService.borte(this); super.onPause(); }
    @Override protected void onDestroy() { hoved.removeCallbacksAndMessages(null); bak.shutdownNow(); super.onDestroy(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); bygg(); if (valgt == 0) hoved.post(frisk); }

    // --- rammen
    private void bygg() {
        runde++; vistBilde = ""; venter.clear(); forslag = new ArrayList<>(); direkte = mine = tips = sendinger = null; rot = new FrameLayout(this); rot.setBackgroundColor(NATT);
        rull = new ScrollView(this); rull.setVerticalScrollBarEnabled(false); rull.setOverScrollMode(View.OVER_SCROLL_NEVER); scene = new FrameLayout(this); rull.addView(scene, new FrameLayout.LayoutParams(-1, -2)); rot.addView(new Pil(rull, false, NATT, d(112), true), new FrameLayout.LayoutParams(-1, -1));
        teppe = new FrameLayout(this); scene.addView(teppe, new FrameLayout.LayoutParams(-1, d(470))); bakgrunn = new ImageView(this); bakgrunn.setScaleType(ImageView.ScaleType.CENTER_CROP); bakgrunn.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -1); p.leftMargin = d(420); teppe.addView(bakgrunn, p);
        View v = new View(this); GradientDrawable a = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, null), b = new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, null), c = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, null);
        a.setColors(new int[]{NATT, NATT, 0xB824121C, 0x0024121C}, new float[]{0, .34f, .53f, .80f}); b.setColors(new int[]{NATT, 0xE024121C, 0x0024121C}, new float[]{0, .14f, .42f}); c.setColors(new int[]{0xB024121C, 0x0024121C}, new float[]{0, .34f}); v.setBackground(new LayerDrawable(new Drawable[]{a, b, c})); teppe.addView(v, new FrameLayout.LayoutParams(-1, -1));
        innhold = new LinearLayout(this); innhold.setOrientation(LinearLayout.VERTICAL); innhold.setPadding(0, d(valgt == 0 ? 114 : 120), 0, d(110)); scene.addView(innhold, new FrameLayout.LayoutParams(-1, -2));
        helt = new LinearLayout(this); helt.setOrientation(LinearLayout.VERTICAL); helt.setPadding(d(KANT), 0, d(KANT), 0); innhold.addView(helt, new LinearLayout.LayoutParams(-1, d(318)));
        melding = tekst("", 32); melding.setGravity(Gravity.CENTER); melding.setVisibility(View.GONE); innhold.addView(melding, new LinearLayout.LayoutParams(-1, d(200)));
        toppflate = new View(this); toppflate.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{NATT, NATT, NATT, 0x0024121C})); toppflate.setAlpha(0); rot.addView(toppflate, new FrameLayout.LayoutParams(-1, d(136)));
        LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL); topp.setPadding(d(KANT), d(22), d(KANT), 0); for (int i = 0; i < 3; i++) topp.addView(fane(i), fp()); topp.addView(sokeknapp(), fp()); topp.addView(new Space(this), new LinearLayout.LayoutParams(0, 1, 1));
        TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(x -> finish()); topp.addView(til); rot.addView(topp, new FrameLayout.LayoutParams(-1, d(104)));
        rull.setOnScrollChangeListener((x, l, t, ol, ot) -> { toppflate.setAlpha(Math.min(1, t / (float) d(90))); naer(); }); setContentView(rot); getWindow().setNavigationBarColor(NATT); MenyActivity.rent(this);
        if (valgt == 0) forDeg(); else tema();
        if (start > 0) { int s = start; start = -1; hoved.postDelayed(() -> rull.scrollTo(0, s), 400); }
    }
    private LinearLayout.LayoutParams fp() { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, d(80)); p.rightMargin = d(16); return p; }
    private View sokeknapp() {
        LinearLayout k = new LinearLayout(this); k.setGravity(Gravity.CENTER); k.setPadding(d(24), 0, d(30), 0); GradientDrawable g = new GradientDrawable(); g.setCornerRadius(d(Rad.RUND)); g.setColor(0xFF5C3A4A); g.setStroke(d(3), 0xFFBFA0A6); k.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x44FFFFFF), g, null)); k.setElevation(d(5));
        ImageView s = new ImageView(this); s.setImageResource(R.drawable.sok); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(d(36), d(36)); q.rightMargin = d(12); k.addView(s, q); TextView t = tekst("Søk", 35); t.setIncludeFontPadding(false); k.addView(t); k.setOnClickListener(v -> startActivity(new Intent(this, SokActivity.class).putExtra("forst", "tv"))); return k;
    }
    private View fane(int n) {
        boolean paa = n == valgt; LinearLayout k = new LinearLayout(this); k.setGravity(Gravity.CENTER); k.setPadding(d(24), 0, d(30), 0); GradientDrawable g = new GradientDrawable(); g.setCornerRadius(d(Rad.RUND)); g.setColor(paa ? Color.WHITE : 0xFF5C3A4A); if (!paa) g.setStroke(d(3), 0xFFBFA0A6); k.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x44FFFFFF), g, null)); k.setElevation(d(5));
        ImageView s = new ImageView(this); s.setImageResource(SYMBOL[n]); s.setImageTintList(android.content.res.ColorStateList.valueOf(paa ? MenyActivity.PLOMME : Color.WHITE)); s.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(d(38), d(38)); q.rightMargin = d(14); k.addView(s, q);
        TextView t = tekst(NAVN[n], 35); t.setTextColor(paa ? MenyActivity.PLOMME : Color.WHITE); t.setIncludeFontPadding(false); k.addView(t); k.setSelected(paa); k.setContentDescription(NAVN[n] + (paa ? ", valgt" : ""));
        k.setOnClickListener(v -> { if (n == valgt) { rull.smoothScrollTo(0, 0); return; } valgt = n; hoved.removeCallbacks(frisk); hoved.post(() -> { bygg(); scene.setAlpha(0f); scene.animate().alpha(1).setDuration(200); if (valgt == 0) hoved.post(frisk); }); }); return k;
    }
    private Rad rad(String s, int bredde, int hoyde) { Rad r = new Rad(this, bak, s, bredde, hoyde, KANT); r.setVisibility(View.GONE); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.bottomMargin = d(26); innhold.addView(r, p); return r; }
    private List<Rad.Kort> kort(List<Nrk.Program> l) { List<Rad.Kort> r = new ArrayList<>(); for (Nrk.Program p : l) r.add(new Rad.Kort(p.tittel, p.bilde, () -> KinoActivity.apne(this, p))); return r; }
    /** Rader lenger ned hentes først når hun nærmer seg dem, for å spare 4G. */
    private void naer() { if (venter.isEmpty() || innhold.getHeight() - rull.getScrollY() - rull.getHeight() > d(900)) return; venter.remove(0).run(); }

    // --- For deg
    private void forDeg() {
        int r = runde; mine = rad("Fortsett å se", 344, 190); innhold.addView(tilSendeplan(), sp()); direkte = rad("Direkte nå", 344, 190); sendinger = rad("Nyhetssendinger", BREDDE, HOYDE); tips = rad("Forslag til deg", BREDDE, HOYDE); fyllMine(); if (!kanaler.isEmpty()) fyllDirekte();
        bak.execute(() -> { List<Nrk.Program> n = Nrk.nyheter(this); hoved.post(() -> { if (r != runde || isDestroyed()) return; List<Rad.Kort> l = new ArrayList<>(); for (Nrk.Program p : n) { Rad.Kort k = new Rad.Kort(p.navn, p.bilde, () -> KinoActivity.spill(this, p)); k.under = Kalender.stor(p.tittel); l.add(k); } sendinger.sett(l); }); });
        bak.execute(() -> { try { List<Nrk.Program> a = Nrk.aktuelt(this); List<Runnable> v = new ArrayList<>(); for (Nrk.Program p : a) v.add(() -> hentRad(r, p.tittel, p.id)); hoved.post(() -> { if (r != runde || isDestroyed()) return; venter.addAll(0, v); naer(); }); } catch (Exception e) { android.util.Log.w("Meny", "Aktuelt: " + e.getMessage()); } });
        bak.execute(() -> { try { Map<String, List<Nrk.Program>> h = new LinkedHashMap<>(); for (String t : new String[]{"drama-serier", "film", "dokumentar"}) for (Map.Entry<String, List<Nrk.Program>> e : Nrk.hyller(this, t).entrySet()) h.put(t + e.getKey(), e.getValue()); List<Forslag> f = finnForslag(h); hoved.post(() -> { if (r != runde || isDestroyed()) return; forslag = f; fyllTips(f); if (Nrk.fortsett(this, false).isEmpty()) fyllMine(); }); } catch (Exception e) { android.util.Log.w("Meny", "Forslag: " + e.getMessage()); } });
        for (String[] t : Nrk.TEMAER) if (!t[0].equals("drama-serier") && !t[0].equals("film")) venter.add(() -> hentRad(r, t[1], t[0]));
    }
    private LinearLayout.LayoutParams sp() { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, d(92)); p.setMargins(d(KANT), d(4), d(KANT), d(30)); return p; }
    /** Kanalene på selve TV-en, også TV 2 og TVNorge, som ikke finnes her. */
    private View tilSendeplan() { TextView t = tekst("📺  Hva går på TV?", 36); t.setTextColor(MenyActivity.PLOMME); t.setIncludeFontPadding(false); t.setGravity(Gravity.CENTER); t.setPadding(d(40), 0, d(46), 0); t.setBackground(MenyActivity.flate(this, Color.WHITE, 30)); t.setElevation(d(5)); t.setOnClickListener(v -> startActivity(new Intent(this, SendeplanActivity.class))); return t; }
    private void hentRad(int r, String navn, String id) {
        Rad x = rad(navn, BREDDE, HOYDE); bak.execute(() -> { List<Nrk.Program> l = new ArrayList<>(); try { l = Nrk.side(this, id); } catch (Exception e) { android.util.Log.w("Meny", navn + ": " + e.getMessage()); } final List<Nrk.Program> f = l; hoved.post(() -> { if (r != runde || isDestroyed()) return; x.sett(kort(f)); hoved.post(this::naer); }); });
    }
    private void fyllTips(List<Forslag> f) { List<Nrk.Program> l = new ArrayList<>(); for (Forslag x : f) l.add(x.p); tips.sett(l.size() > 3 ? kort(l) : new ArrayList<>()); }
    /** Første gang: en boble som forklarer pilen, om hun ikke alt har brukt den. */
    private void visTips() { if (isDestroyed() || KnappService.egenSkjerm != this || !NyttActivity.apen(this) || NyttActivity.skal(this) || Tips.kjent(this, "pil")) return; for (int i = 0; i < innhold.getChildCount(); i++) if (innhold.getChildAt(i) instanceof Rad) { Rad x = (Rad) innhold.getChildAt(i); if (x.getVisibility() == View.VISIBLE && x.pilen() != null) { Tips.vis(this, x.pilen(), "pil", "Trykk på pilen for å se flere programmer", x::pilTrykk); return; } } }
    private void fyllMine() {
        if (mine == null) return; List<Nrk.Program> f = Nrk.fortsett(this, false); List<Rad.Kort> l = new ArrayList<>();
        for (Nrk.Program p : f) { finnNavn(p); boolean startet = p.sett > 0 && p.sek > 0; Rad.Kort k = new Rad.Kort(p.navn.isEmpty() ? p.tittel : p.navn, p.bilde, () -> KinoActivity.spill(this, p)); k.spill = true; k.under = startet ? Nrk.minutter(Math.max(0, p.sek - p.sett)) + " igjen" : "Neste episode"; if (startet) k.del = p.sett / (float) p.sek; l.add(k); }
        mine.sett(l);
        // Har hun ikke begynt på noe ennå, står det et forslag stort øverst i stedet.
        helt.setVisibility(f.isEmpty() ? View.VISIBLE : View.GONE); teppe.setVisibility(f.isEmpty() ? View.VISIBLE : View.GONE);
        if (f.isEmpty() && !forslag.isEmpty()) foreslaa(dag(forslag.size()));
    }
    private final Set<String> spurt = new HashSet<>();
    private void finnNavn(Nrk.Program p) { if (!p.serie.isEmpty() && p.navn.isEmpty() && spurt.add(p.id)) bak.execute(() -> { if (Nrk.finnNavn(this, p, false)) hoved.post(() -> { if (!isDestroyed() && valgt == 0) fyllMine(); }); }); }
    private final Runnable frisk = new Runnable() { @Override public void run() {
        long na = System.currentTimeMillis(); boolean hent = kanaler.isEmpty(); for (Nrk.Program p : kanaler) if (p.slutt == 0 || p.slutt <= na) hent = true;
        if (!hent) fyllDirekte(); else bak.execute(() -> { List<Nrk.Program> k = new ArrayList<>(); for (String id : Oppsett.les(OversiktActivity.this).kanaler) k.add(Nrk.kanal(OversiktActivity.this, id)); hoved.post(() -> { if (isDestroyed()) return; kanaler.clear(); kanaler.addAll(k); fyllDirekte(); }); }); hoved.removeCallbacks(this); hoved.postDelayed(this, 60_000L); } };
    private void fyllDirekte() {
        if (direkte == null) return; List<Rad.Kort> l = new ArrayList<>(); long na = System.currentTimeMillis();
        for (Nrk.Program p : kanaler) { String s = p.under.split("\n")[0], n = s.replaceFirst("^Klokka [0-9.]+: ", ""); Rad.Kort k = new Rad.Kort(n.isEmpty() ? p.tittel : n, p.bilde, () -> KinoActivity.spill(this, p)); k.merke = p.tittel; k.logo = Oppsett.les(this).logoer.getOrDefault(p.tittel, ""); if (p.slutt > 0) { k.under = "til " + java.time.Instant.ofEpochMilli(p.slutt).atZone(Kalender.NORGE).format(java.time.format.DateTimeFormatter.ofPattern("HH.mm")); k.del = (na - p.start) / (float) Math.max(1, p.slutt - p.start); } else k.under = s.matches("^Klokka [0-9.]+: .*") ? "begynner " + s.substring(7, s.indexOf(':')) : " "; l.add(k); }
        direkte.sett(l);
    }

    // --- Serier og Filmer
    private void tema() {
        int r = runde; String t = TEMA[valgt]; tips = rad("Forslag til deg", BREDDE, HOYDE); hoved.postDelayed(() -> { if (r == runde && innhold.getChildCount() < 4 && !feilet) si("Henter program …"); }, 500);
        bak.execute(() -> {
            LinkedHashMap<String, List<Nrk.Program>> h = null; try { h = Nrk.hyller(this, t); } catch (Exception e) { android.util.Log.w("Meny", "NRK svarte ikke: " + e.getMessage()); } final LinkedHashMap<String, List<Nrk.Program>> x = h;
            hoved.post(() -> { if (r != runde || isDestroyed()) return; feilet = x == null || x.isEmpty(); si(feilet ? "Fikk ikke kontakt med NRK akkurat nå. Prøv igjen litt senere." : ""); if (feilet) return; for (Map.Entry<String, List<Nrk.Program>> e : x.entrySet()) venter.add(() -> { rad(e.getKey(), BREDDE, HOYDE).sett(kort(e.getValue())); hoved.post(this::naer); }); naer(); });
            if (h == null || h.isEmpty()) return; List<Forslag> f = finnForslag(h); if (f.isEmpty()) return; hoved.post(() -> { if (r != runde || isDestroyed()) return; forslag = f; foreslaa(dag(f.size())); });
        });
    }
    private void si(String s) { melding.setText(s); melding.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE); }
    /** Et nytt forslag hver dag. */
    private static int dag(int antall) { return (int) (java.time.LocalDate.now(Kalender.NORGE).toEpochDay() % Math.min(4, antall)); }

    private static String nokkel(Nrk.Program p) { return p.serie.isEmpty() ? p.id : "serie:" + p.serie; }
    /**
     * Forslagene bygger på det hun nylig har sett her på nettbrettet, og NRKs egen liste over hva som ligner. Bare programmer som finnes i dette temaet er med,
     * og aldri noe hun alt har begynt på. Har hun ikke sett noe, brukes det NRK selv løfter fram.
     */
    private List<Forslag> finnForslag(Map<String, List<Nrk.Program>> h) {
        Map<String, Nrk.Program> her = new LinkedHashMap<>(); for (List<Nrk.Program> l : h.values()) for (Nrk.Program p : l) her.putIfAbsent(nokkel(p), p);
        List<Nrk.Program> sett = Nrk.sist(this); Set<String> brukt = new HashSet<>(); for (Nrk.Program p : sett) brukt.add(nokkel(p)); List<List<Forslag>> grupper = new ArrayList<>(); Set<String> kilder = new HashSet<>();
        for (Nrk.Program p : sett) {
            if (grupper.size() >= 3) break; if (!kilder.add(nokkel(p))) continue; List<Forslag> g = new ArrayList<>();
            try { if (!p.serie.isEmpty() && p.navn.isEmpty()) p.navn = Nrk.serie(this, p.serie).tittel; for (Nrk.Program x : Nrk.lignende(this, p.serie.isEmpty() ? p.id : p.serie)) if (her.containsKey(nokkel(x)) && brukt.add(nokkel(x))) { Forslag f = new Forslag(); f.p = x; f.fordi = "Fordi du så " + (p.serie.isEmpty() ? p.tittel : p.navn); g.add(f); if (g.size() == 4) break; } } catch (Exception ignorert) { }
            if (!g.isEmpty()) grupper.add(g);
        }
        List<Forslag> r = new ArrayList<>(); for (int i = 0; i < 4; i++) for (List<Forslag> g : grupper) if (i < g.size()) r.add(g.get(i));
        for (Map.Entry<String, List<Nrk.Program>> e : h.entrySet()) { if (r.size() >= 10) break; int n = 0; for (Nrk.Program p : e.getValue()) if (n < 2 && r.size() < 10 && brukt.add(nokkel(p))) { Forslag f = new Forslag(); f.p = p; f.fordi = e.getKey().toLowerCase(Locale.ROOT).startsWith("mest sett") ? "Mange ser på denne" : "Anbefalt av NRK"; r.add(f); n++; } }
        return r;
    }


    // --- det store øverst
    private void visHelt(String over, String tittel, String om, Nrk.Program framdrift, String knapp, Runnable gjor, Nrk.Program p) {
        helt.removeAllViews(); TextView o = tekst(over, 27), t = tekst(tittel, 52), b = tekst(om, 27); o.setTextColor(KinoActivity.ROSA); o.setMaxLines(1); o.setEllipsize(TextUtils.TruncateAt.END); boolean langt = tittel.length() > 30; t.setMaxLines(langt ? 3 : 1); t.setIncludeFontPadding(false); t.setGravity(Gravity.CENTER_VERTICAL); t.setAutoSizeTextTypeUniformWithConfiguration(24, langt ? 42 : 52, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        b.setMaxLines(4); b.setEllipsize(TextUtils.TruncateAt.END); b.setAutoSizeTextTypeUniformWithConfiguration(18, 27, 1, android.util.TypedValue.COMPLEX_UNIT_SP); helt.addView(o); helt.addView(t, new LinearLayout.LayoutParams(d(800), d(langt ? 96 : 64))); LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(d(660), 0, 1); helt.addView(b, bp);
        if (framdrift != null) { LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); r.addView(KinoActivity.framdrift(this, framdrift.sett, framdrift.sek, 0x55FFFFFF), new LinearLayout.LayoutParams(d(300), d(12))); TextView m = tekst(Nrk.minutter(Math.max(0, framdrift.sek - framdrift.sett)) + " igjen", 26); m.setPadding(d(18), 0, 0, 0); r.addView(m); helt.addView(r, new LinearLayout.LayoutParams(-1, d(42))); }
        LinearLayout k = KinoActivity.knapp(this, knapp, R.drawable.spill, MenyActivity.KORALL); k.setMinimumHeight(0); k.setOnClickListener(v -> gjor.run()); LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(-2, d(82)); kp.topMargin = d(8); kp.bottomMargin = d(24); helt.addView(k, kp); helt.setOnClickListener(v -> KinoActivity.apne(this, p)); helt.setContentDescription(over + ": " + tittel); visBilde(p.bilde); rent(p);
    }
    /** Det store forslaget skal passe å få servert uten å ha bedt om det. Alt er fortsatt å finne i radene. */
    private static boolean passer(Nrk.Info i) { for (String x : i.fakta) if (x.matches("Fra (1[5-9]|[2-9]\\d) år")) return false; return !java.util.regex.Pattern.compile("(?i)\\b(sex|dop|narko|porno|voldt|overgrep|selvmord|rus(en)?\\b|fuck)").matcher(i.tittel + " " + i.om).find(); }
    private void foreslaa(int fra) {
        int r = runde; List<Forslag> l = forslag;
        bak.execute(() -> { for (int k = 0; k < Math.min(6, l.size()); k++) { Forslag f = l.get((fra + k) % l.size()); try {
            Nrk.Info i; Nrk.Program s = null; if (f.p.serie.isEmpty()) { i = Nrk.film(this, f.p.id); if (i.tilgjengelig) s = f.p; } else { Nrk.Serie x = Nrk.serie(this, f.p.serie); i = x.info; if (!x.episoder.isEmpty()) { int n = Nrk.nesteAv(this, x); s = x.episoder.get(Math.max(0, n < 0 ? x.forsteSiste : n)); s.navn = x.tittel; } }
            if (s == null || !passer(i)) continue;
            final Nrk.Program sp = s; hoved.post(() -> { if (r != runde || isDestroyed()) return; visHelt(f.fordi, i.tittel.isEmpty() ? f.p.tittel : i.tittel, i.om, null, "Se nå", () -> KinoActivity.spill(this, sp), f.p); if (valgt != 0) { List<Forslag> resten = new ArrayList<>(l); resten.remove(f); fyllTips(resten); } }); return;
        } catch (Exception e) { android.util.Log.w("Meny", "Forslag: " + e.getMessage()); } } });
    }
    /** Bytter til bildet uten tittelen skrevet i, når NRK har det. */
    private void rent(Nrk.Program p) { int r = runde; bak.execute(() -> { try { String u = p.serie.isEmpty() ? Nrk.film(this, p.id).bakgrunn : Nrk.serie(this, p.serie).info.bakgrunn; if (!u.isEmpty()) hoved.post(() -> { if (r == runde && !isDestroyed()) visBilde(u); }); } catch (Exception ignorert) { } }); }
    private void visBilde(String u) {
        if (u.isEmpty() || u.equals(vistBilde)) return; vistBilde = u;
        bak.execute(() -> { Bitmap b = Nyheter.bilde(u, 900); hoved.post(() -> { if (isDestroyed() || b == null || !vistBilde.equals(u)) return; Drawable for_ = bakgrunn.getDrawable(), ny = new BitmapDrawable(getResources(), b); if (for_ instanceof TransitionDrawable) for_ = ((TransitionDrawable) for_).getDrawable(1); if (for_ == null) { bakgrunn.setImageDrawable(ny); bakgrunn.setAlpha(0f); bakgrunn.animate().alpha(1).setDuration(300); } else { TransitionDrawable t = new TransitionDrawable(new Drawable[]{for_, ny}); t.setCrossFadeEnabled(true); bakgrunn.setImageDrawable(t); t.startTransition(300); } }); });
    }

    private TextView tekst(String x, int st) { TextView t = new TextView(this); t.setText(x); t.setTextSize(st); t.setTextColor(Color.WHITE); t.setTypeface(MenyActivity.skrift(this)); return t; }
    private int d(int v) { return MenyActivity.dp(this, v); }
}
