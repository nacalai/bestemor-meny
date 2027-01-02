package no.willumsen.bestemormeny;

import android.content.Intent;
import android.graphics.*;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Hjemskjermen hennes. GrandmaCall er fortsatt Androids hjemskjerm og ligger alltid under, så anrop kommer fram som før,
 * og stopper denne appen, står hun igjen med ansiktene. Etter litt ro går den tilbake til familiebildene.
 */
public class HjemActivity extends MenyActivity {
    private final ExecutorService bak = Executors.newFixedThreadPool(2);
    private static String[] vaer; private static long vaerHentet;
    private static org.json.JSONObject tomming; private static long tommingHentet;
    private final Map<String, Bitmap> bilder = new HashMap<>(); private final Set<String> spurt = new HashSet<>();
    private final Runnable minutt = new Runnable() { @Override public void run() { hentStort(); hentDagen(); tegn(); hoved.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000); } };

    @Override protected void onCreate(Bundle b) { super.onCreate(b); overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0); }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); }
    @Override protected void onResume() {
        super.onResume(); if (NyttActivity.skal(this)) hoved.postDelayed(() -> { if (KnappService.egenSkjerm == this && NyttActivity.skal(this)) til(NyttActivity.class); }, 700); hentTomming(); hentSkjer(); hentVidere(); hentDagen(); hentNyhet(); Nyheter.varm(this, () -> hoved.post(this::hentNyhet)); bak.execute(() -> { if (Nrk.finnNeste(this)) hoved.post(this::hentVidere); }); hoved.removeCallbacks(minutt); hoved.postDelayed(minutt, 60_000 - System.currentTimeMillis() % 60_000);
        if (vaer == null || SystemClock.elapsedRealtime() - vaerHentet > 15 * 60_000) bak.execute(() -> { String[] v = VaerActivity.naa(this); if (v != null) hoved.post(() -> { vaer = v; vaerHentet = SystemClock.elapsedRealtime(); tegn(); }); });
    }
    private static long skjerSjekket; private void hentSkjer() { if (skjerSjekket != 0 && SystemClock.elapsedRealtime() - skjerSjekket < 3600_000) return; skjerSjekket = SystemClock.elapsedRealtime(); bak.execute(() -> { SkjerActivity.hent(getApplicationContext()); hoved.post(() -> { if (!isDestroyed()) tegn(); }); }); }
    private void hentTomming() { if (tomming == null || SystemClock.elapsedRealtime() - tommingHentet > 3600_000) bak.execute(() -> { org.json.JSONObject t = Lokalt.tomming(this); hoved.post(() -> { tomming = t; tommingHentet = SystemClock.elapsedRealtime(); if (t.length() > 0) tegn(); }); }); }
    private final Runnable fjern = () -> { if (!isDestroyed()) { hentVidere(); tegn(); } };
    @Override protected void onStart() { super.onStart(); Fjernsyn.lytt(fjern, true); }
    @Override protected void onStop() { Fjernsyn.lytt(fjern, false); super.onStop(); }
    @Override protected void onPause() { hoved.removeCallbacks(minutt); super.onPause(); }
    @Override protected void onDestroy() { bak.shutdownNow(); super.onDestroy(); }
    @Override long ventMs() { return Oppsett.les(this).hjemSek * 1000L; }
    @Override public void onBackPressed() { bilder(this); }

    private int d(float v) { return dp(this, v); }
    private TextView tekst(String s, int st) { TextView t = new TextView(this); t.setText(s); t.setTextSize(st); t.setTextColor(PLOMME); t.setTypeface(skrift(this)); return t; }
    private LinearLayout.LayoutParams lp(int b, int h, float vekt) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(b, h, vekt); p.setMargins(d(10), d(10), d(10), d(10)); return p; }
    private LinearLayout ark(int retning) { LinearLayout v = new LinearLayout(this); v.setOrientation(retning); v.setGravity(Gravity.CENTER); v.setBackground(kort(this)); v.setElevation(d(5)); v.setClipToOutline(true); v.setOutlineSpotShadowColor(0x66B08060); v.setOutlineAmbientShadowColor(0x44B08060); return v; }

    private boolean trykker, venter;
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) trykker = true; boolean r = super.dispatchTouchEvent(e);
        if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) hoved.postDelayed(() -> { trykker = false; if (venter) { venter = false; tegn(); } }, 250); return r;
    }
    private long sistTrykket; /** To raske trykk åpner bare én side. */
    private void trykk(View v, Runnable r) { v.setOnClickListener(x -> { if (SystemClock.elapsedRealtime() - sistTrykket < 1200) return; sistTrykket = SystemClock.elapsedRealtime(); r.run(); }); }
    private void til(Class<?> k) { startActivity(new Intent(this, k)); }

    /** De fire knappene ved siden av «Ring familien». De står ikke under «Mer» også. */
    static List<Oppsett.Flis> paaHjem(Oppsett o) {
        List<Oppsett.Flis> vis = new ArrayList<>(); for (String id : o.hjemFliser) for (Oppsett.Flis f : o.fliser) if (f.type.equals(id.equals("kryssord") ? "spill" : id) /* kryssordet ligger under Spill. Oppsettet er felles med eldre versjoner, så det byttes her */ && vis.size() < 4) vis.add(f);
        for (Oppsett.Flis f : o.fliser) if (vis.size() < 4 && !vis.contains(f) && Arrays.asList("tv", "radio", "nyheter", "vaer", "video").contains(f.type)) vis.add(f); return vis;
    }
    @Override void tegn() {
        if (trykker) { venter = true; return; } // tegnes siden på nytt midt i et trykk, forsvinner trykket
        if (isDestroyed()) return; Oppsett o = Oppsett.les(this); LocalDate dag = LocalDate.now(Kalender.NORGE); boolean st = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT;
        LinearLayout rot = new LinearLayout(this); rot.setOrientation(LinearLayout.VERTICAL); rot.setPadding(d(26), d(14), d(26), d(20)); rot.setClipChildren(false);
        LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL); topp.setPadding(d(18), 0, d(18), 0);
        TextView n = tekst(Kalender.stor(Kalender.dag(dag)) + " " + Kalender.dato(dag), 40); n.setMaxLines(1); n.setGravity(Gravity.CENTER_VERTICAL); n.setAutoSizeTextTypeUniformWithConfiguration(26, 40, 1, android.util.TypedValue.COMPLEX_UNIT_SP); trykk(n, () -> til(KalenderActivity.class)); topp.addView(n, new LinearLayout.LayoutParams(0, d(72), 1));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, d(72)); bp.rightMargin = d(14); topp.addView(new Batteri(this), bp);
        if (vaer != null) { TextView v = tekst(vaer[0] + " " + vaer[1], 50); v.setGravity(Gravity.CENTER); v.setIncludeFontPadding(false); v.setBackground(flate(this, Color.WHITE, 30)); v.setPadding(d(22), 0, d(26), 0); v.setContentDescription("Været: " + vaer[1] + ", " + vaer[2]); trykk(v, () -> til(VaerActivity.class)); LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-2, d(72)); vp.rightMargin = d(28); topp.addView(v, vp); }
        topp.addView(tekst(LocalTime.now(Kalender.NORGE).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")), 52)); rot.addView(topp);

        LinearLayout midt = new LinearLayout(this); midt.setOrientation(st ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); midt.setClipChildren(false); midt.addView(stort(), st ? lp(-1, 0, 5) : lp(0, -1, 59));
        LinearLayout h = new LinearLayout(this); h.setOrientation(LinearLayout.VERTICAL); h.setClipChildren(false); List<View> linjer = linjer(o, dag); Dagen.Dag dd = Dagen.dag(this, Dev.dag(this)); boolean nytt = nyhet != null; if (nytt) h.addView(sisteNytt(), lp(-1, 0, 1)); if (!dd.hendt.isEmpty()) { if (!nytt) h.addView(dagen(dd.hendt.get(0), linjer.size() > 1), lp(-1, 0, 1)); else if (linjer.size() < 2) h.addView(dagenSmal(dd.hendt.get(0)), lp(-1, d(136), 0)); } for (View l : linjer) h.addView(l, lp(-1, d(92), 0));
        midt.addView(h, st ? new LinearLayout.LayoutParams(-1, 0, 5) : new LinearLayout.LayoutParams(0, -1, 41)); rot.addView(midt, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout ned = new LinearLayout(this); ned.setClipChildren(false); View ring = ring(st); if (st) rot.addView(ring, lp(-1, d(124), 0)); else ned.addView(ring, lp(0, -1, 2.35f));
        for (Oppsett.Flis f : paaHjem(o)) ned.addView(knapp(f), lp(0, -1, 1)); ned.addView(mer(), lp(0, -1, 1)); rot.addView(ned, new LinearLayout.LayoutParams(-1, d(st ? 180 : 188)));
        setContentView(rot); rent(this);
    }

    // --- det store kortet: det hun holder på med, ellers det som går nå, ellers et forslag
    private static Nrk.Program naa, tips; private static long tipsHentet; private boolean henter;
    /** Det som står på det store kortet nå, til øvingen i nyhetene. */
    static Nrk.Program detStore() { return videre != null ? videre.p : naa != null ? naa : tips; }
    private static Nrk.Videre videre; private static boolean vet; private int leter;
    /** Leser historikken på nytt. Kortet byttes når svaret er klart, så hun ikke ser feil program først. */
    private void hentVidere() { if (bak.isShutdown()) return; int n = ++leter; bak.execute(() -> { Nrk.Videre v = Dev.prove(this, "stort").isEmpty() ? Nrk.videre(this) : null; hoved.post(() -> { if (n != leter) return; videre = v; vet = true; hentStort(); if (!isDestroyed()) tegn(); }); }); }
    private boolean gaar() { long t = System.currentTimeMillis(); return naa != null && naa.start <= t && naa.slutt > t + 3 * 60_000L; }
    private void hentStort() {
        if (bak.isShutdown() || henter || !vet || videre != null || gaar() && Dev.prove(this, "stort").isEmpty()) return; henter = true;
        bak.execute(() -> { Nrk.Program k = null, f = tips; List<String> l = Oppsett.les(this).kanaler; String pr = Dev.prove(this, "stort"); if (!l.isEmpty()) k = Nrk.kanal(this, pr.startsWith("nrk") ? pr : l.get(0)); if (k != null && pr.startsWith("nrk")) { long na = System.currentTimeMillis(); if (k.start > na || k.slutt < na) { k.start = na - 20 * 60_000L; k.slutt = na + 40 * 60_000L; } } /* prøving om natta, når ingenting sendes */
            if (f == null || SystemClock.elapsedRealtime() - tipsHentet > 3 * 3600_000L) try { List<Nrk.Program> a = new ArrayList<>(); for (Nrk.Program p : Nrk.side(this, "frontpage")) if (!p.bilde.isEmpty() && a.size() < 12) a.add(p); if (!a.isEmpty()) f = a.get((int) Math.floorMod(System.currentTimeMillis() / (6 * 3600_000L), (long) a.size())); } catch (java.io.IOException | org.json.JSONException | RuntimeException e) { android.util.Log.w("Meny", "Forslag: " + e.getMessage()); }
            final Nrk.Program k1 = k, f1 = f; hoved.post(() -> { henter = false; if (k1 != null) naa = k1; if (f1 != null && f1 != tips) { tips = f1; tipsHentet = SystemClock.elapsedRealtime(); } tegn(); }); });
    }
    private void bilde(ImageView i, String adr) {
        Bitmap b = bilder.get(adr); if (b != null) i.setImageBitmap(b); else if (!adr.isEmpty() && spurt.add(adr)) bak.execute(() -> { Bitmap x = Nyheter.bilde(adr, 700); hoved.post(() -> { if (x == null) { spurt.remove(adr); return; } bilder.put(adr, x); if (!isDestroyed()) tegn(); }); });
    }
    private View stort() {
        Nrk.Videre f = videre; Nrk.Program p; String over, navn, under = ""; float del = 0; Runnable apne; boolean tv = Fjernsyn.viser();
        if (tv) { p = Fjernsyn.program; over = Fjernsyn.gar || Fjernsyn.venter() ? "📺 Står på TV-en" : "📺 På pause på TV-en"; navn = p.navn.isEmpty() ? p.tittel : p.navn; long igjen = Fjernsyn.lengde - Fjernsyn.pos; if (!Fjernsyn.direkte(p) && Fjernsyn.lengde > 0) { under = Nrk.minutter(igjen).replace("min", igjen < 90 ? "minutt" : "minutter").replace(" t", igjen < 7200 ? " time" : " timer") + " igjen"; del = Math.max(.03f, Fjernsyn.pos / (float) Fjernsyn.lengde); } apne = () -> FjernActivity.vis(this); }
        else if (f != null) {
            p = f.p; if (p.navn.isEmpty() && !p.serie.isEmpty() && spurt.add(p.id)) bak.execute(() -> { if (Nrk.finnNavn(this, p, false)) hoved.post(this::tegn); });
            boolean mer = f.over.startsWith("Mer fra"); over = f.over; navn = mer || p.navn.isEmpty() ? p.tittel : p.navn; long igjen = p.sek - p.sett; under = mer ? p.sek > 0 ? Nrk.minutter(p.sek).replace("min", p.sek < 90 ? "minutt" : "minutter").replace(" t", p.sek < 7200 ? " time" : " timer") : "" : p.neste ? p.tittel : p.sek > 0 && igjen > 0 ? Nrk.minutter(igjen).replace("min", igjen < 90 ? "minutt" : "minutter").replace(" t", igjen < 7200 ? " time" : " timer") + " igjen" : p.navn.isEmpty() ? "" : p.tittel; if (!p.neste && p.sek > 0) del = Math.max(.03f, p.sett / (float) p.sek); apne = () -> KinoActivity.spill(this, p);
        } else if (!vet) { p = null; over = ""; navn = "TV"; apne = () -> til(OversiktActivity.class); }
        else if (gaar() && !Dev.prove(this, "stort").equals("tips")) { p = naa; over = "Nå på " + p.tittel; navn = p.under.split("\n")[0]; long t = System.currentTimeMillis(); del = (t - p.start) / (float) Math.max(1, p.slutt - p.start); under = "Til klokka " + klokka(p.slutt); apne = () -> KinoActivity.spill(this, p); }
        else if (tips != null) { p = tips; over = "Kanskje noe for deg"; navn = p.tittel; apne = () -> KinoActivity.apne(this, p); }
        else { p = null; over = "TV"; navn = "Se på TV"; apne = () -> til(OversiktActivity.class); }
        // Knappen sier hva som skjer. Det den alt sier, står ikke en gang til over tittelen.
        boolean lyd = p != null && Fjernsyn.lyd(p); String knapp; boolean direkte = false; if (tv) knapp = Fjernsyn.gar ? "Pause" : "Fortsett"; else if (f != null && !over.startsWith("Mer fra")) { knapp = lyd ? over.replace("å se", "å høre").replace("Se ", "Hør ") : over; over = ""; } else if (f != null) knapp = lyd ? "Hør episoden" : "Se episoden"; else if (p == null) { knapp = "Se på TV"; over = ""; navn = "Hva vil du se på?"; } else if (p == naa) { knapp = "Se direkte"; over = ""; under = "Til klokka " + klokka(p.slutt); direkte = true; } else knapp = "Vis programmet";
        FrameLayout s = new FrameLayout(this); s.setBackground(flate(this, PLOMME, 40)); s.setElevation(d(5)); s.setClipToOutline(true); s.setOutlineSpotShadowColor(0x66B08060); s.setOutlineAmbientShadowColor(0x44B08060); Utsnitt i = new Utsnitt(this); i.liggende = .35f; if (p != null) bilde(i, p.bilde); s.addView(i, new FrameLayout.LayoutParams(-1, -1)); s.addView(tone(), new FrameLayout.LayoutParams(-1, -1));
        LinearLayout h = new LinearLayout(this); h.setOrientation(LinearLayout.VERTICAL); h.setPadding(d(34), 0, d(30), d(32)); if (direkte) { TextView m = tekst(p.tittel, 30); m.setTextColor(Color.WHITE); m.setIncludeFontPadding(false); m.setGravity(Gravity.CENTER); LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-2, d(58)); mp.bottomMargin = d(14); h.addView(m, mp); Logo.paa(m, Oppsett.les(this).logoer.get(p.tittel), d(58), bak); }
        if (!over.isEmpty()) { TextView a = tekst(over, 25); a.setTextColor(0xFFFFEDE4); a.setIncludeFontPadding(false); a.setPadding(d(14), d(6), d(14), d(7)); android.graphics.drawable.GradientDrawable lapp = new android.graphics.drawable.GradientDrawable(); lapp.setColor(0x4DFFFFFF); lapp.setCornerRadius(d(10)); a.setBackground(lapp); LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-2, -2); ap.bottomMargin = d(11); h.addView(a, ap); }
        TextView b = tekst(navn, navn.length() <= 30 ? 47 : navn.length() <= 52 ? 40 : navn.length() <= 85 ? 33 : 27); b.setTextColor(Color.WHITE); b.setIncludeFontPadding(false); b.setLineSpacing(0, .88f); b.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED); h.addView(b);
        if (del > 0 || !under.isEmpty()) { LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(0, d(12), 0, 0); if (del > 0) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(d(210), d(10)); lp.rightMargin = d(18); r.addView(framdrift(del), lp); } TextView c = tekst(under, 26); c.setTextColor(0xFFF6E8DE); c.setIncludeFontPadding(false); r.addView(c, new LinearLayout.LayoutParams(0, -2, 1)); h.addView(r); }
        TextView k = pille(this, knapp, 38, tv && Fjernsyn.gar ? R.drawable.pause : R.drawable.spill); k.setBackground(flate(this, KORALL, 28)); k.setPadding(d(34), 0, d(42), 0); k.setCompoundDrawablePadding(d(18)); k.setElevation(d(8)); k.setOutlineSpotShadowColor(0xAA000000); if (tv) trykk(k, () -> Fjernsyn.si(Fjernsyn.gar ? "pause" : "fortsett")); else { k.setClickable(false); k.setFocusable(false); } LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(-2, d(90)); kp.topMargin = d(22); h.addView(k, kp); h.setClipChildren(false); h.setClipToPadding(false);
        s.addView(h, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)); s.setContentDescription(knapp + ": " + navn + ". " + under); trykk(s, apne); return s;
    }
    /** Skyggen under teksten. Plomme i stedet for svart, og bare der teksten står, så bildet beholder fargene. */
    private View tone() {
        View v = new View(this); android.graphics.drawable.GradientDrawable ned = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x002A1019, 0x0A2A1019, 0x8C2A1019, 0xF22A1019}), side = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0x662A1019, 0x1A2A1019, 0x002A1019}); v.setBackground(new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{side, ned})); return v;
    }
    /** Hvor langt hun er kommet, som en tynn, avrundet linje. */
    private View framdrift(float del) {
        LinearLayout l = new LinearLayout(this); l.setBackground(flate(this, 0x59FFFFFF, 5)); l.setClipToOutline(true); View fylt = new View(this); fylt.setBackground(flate(this, KORALL, 5)); l.addView(fylt, new LinearLayout.LayoutParams(0, -1, Math.min(1, del))); l.addView(new Space(this), new LinearLayout.LayoutParams(0, -1, Math.max(0, 1 - del))); return l;
    }
    private static String klokka(long ms) { LocalTime t = Instant.ofEpochMilli(ms).atZone(Kalender.NORGE).toLocalTime(); return t.getMinute() == 0 ? String.valueOf(t.getHour()) : String.format(Locale.ROOT, "%d.%02d", t.getHour(), t.getMinute()); }

    // --- på denne dagen
    private static Bitmap dagbilde; private static LocalDate dagbildeFor; private boolean henterDagen;
    private void hentDagen() { LocalDate i = Dev.dag(this); if (i.equals(dagbildeFor) || henterDagen) return; Dagen.Dag g = Dagen.dag(this, i); if (g.hendt.isEmpty()) return; henterDagen = true; bak.execute(() -> { Bitmap b = Dagen.bilde(this, g.hendt.get(0)); hoved.post(() -> { henterDagen = false; if (b == null) return; dagbilde = b; dagbildeFor = i; tegn(); }); }); }
    private View dagen(Dagen.Hendelse x, boolean lite) {
        LinearLayout v = ark(LinearLayout.VERTICAL); v.setGravity(Gravity.CENTER_VERTICAL); if (Dev.dag(this).equals(dagbildeFor)) { Utsnitt i = new Utsnitt(this); i.setImageBitmap(dagbilde); v.addView(i, new LinearLayout.LayoutParams(-1, 0, 1)); }
        LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL); t.setPadding(d(26), d(12), d(22), d(14)); TextView a = tekst(siden(x.aar), 24), b = tekst(x.tekst, 28); a.setTextColor(0xFFA63A2E); a.setIncludeFontPadding(false); b.setMaxLines(lite ? 3 : 4); b.setLineSpacing(0, .95f); b.setPadding(0, d(5), 0, 0); if (x.tekst.length() > 62) b.setTextSize(x.tekst.length() > 95 ? 21 : 25); b.setEllipsize(TextUtils.TruncateAt.END); t.addView(a); t.addView(b); v.addView(t, new LinearLayout.LayoutParams(-1, -2)); trykk(v, () -> til(DagenActivity.class)); return v;
    }

    private String siden(int aar) { int n = Dev.dag(this).getYear() - aar; return n < 1 ? "På denne dagen" : n == 1 ? "For ett år siden" : "For " + n + " år siden"; }
    /** Samme hendelse som smalt kort, når nyheten har den store plassen. */
    private View dagenSmal(Dagen.Hendelse x) {
        LinearLayout v = ark(LinearLayout.HORIZONTAL); v.setGravity(Gravity.CENTER_VERTICAL); if (Dev.dag(this).equals(dagbildeFor)) { Utsnitt i = new Utsnitt(this); i.setImageBitmap(dagbilde); v.addView(i, new LinearLayout.LayoutParams(d(126), -1)); }
        LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL); t.setPadding(d(18), d(10), d(14), d(6)); TextView a = tekst(siden(x.aar), 23), b = tekst(x.tekst, 26); a.setTextColor(0xFFA63A2E); a.setIncludeFontPadding(false); b.setIncludeFontPadding(false); b.setGravity(Gravity.CENTER_VERTICAL); b.setLineSpacing(0, .88f); b.setAutoSizeTextTypeUniformWithConfiguration(18, 26, 1, android.util.TypedValue.COMPLEX_UNIT_SP); t.addView(a); t.addView(b, new LinearLayout.LayoutParams(-1, 0, 1)); v.addView(t, new LinearLayout.LayoutParams(0, -1, 1)); trykk(v, () -> til(DagenActivity.class)); return v;
    }

    // --- siste nytt: én lett sak, med tittelen på bildet
    private static Nyheter.Sak nyhet; private static Bitmap nyhetsbilde, nyhetslogo; private boolean henterNyhet;
    private void hentNyhet() {
        if (henterNyhet || bak.isShutdown()) return; henterNyhet = true; bak.execute(() -> {
            Nyheter.klargjor(this); Nyheter.Sak s = Nyheter.forHjem(this); boolean samme = s != null && nyhet != null && s.lenke.equals(nyhet.lenke); Bitmap b = s == null || samme ? null : Nyheter.kortBilde(s.bilde), l = s == null || samme || s.logo.isEmpty() ? null : Nyheter.kortBilde(s.logo);
            hoved.post(() -> { henterNyhet = false; if (isDestroyed() || samme || s != null && b == null) return; /* uten nett beholdes den hun har */ nyhet = s; nyhetsbilde = b; nyhetslogo = l; tegn(); });
        });
    }
    private View sisteNytt() {
        Nyheter.Sak s = nyhet; FrameLayout v = new FrameLayout(this); v.setBackground(kort(this)); v.setElevation(d(5)); v.setClipToOutline(true); v.setOutlineSpotShadowColor(0x66B08060); v.setOutlineAmbientShadowColor(0x44B08060); v.setContentDescription("Siste nytt: " + s.tittel);
        Utsnitt i = new Utsnitt(this); i.liggende = .2f; /* hodene skal med */ i.setImageBitmap(nyhetsbilde); v.addView(i, new FrameLayout.LayoutParams(-1, -1)); v.addView(tone(), new FrameLayout.LayoutParams(-1, -1));
        LinearLayout t = new LinearLayout(this), o = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL); t.setPadding(d(26), 0, d(24), d(18)); o.setGravity(Gravity.CENTER_VERTICAL); if (nyhetslogo != null) { ImageView l = new ImageView(this); l.setImageBitmap(nyhetslogo); l.setScaleType(ImageView.ScaleType.FIT_CENTER); l.setBackground(flate(this, Color.WHITE, 9)); l.setClipToOutline(true); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(d(38), d(38)); p.rightMargin = d(12); o.addView(l, p); }
        TextView a = tekst("Siste nytt", 24), b = tekst(s.tittel, s.tittel.length() <= 48 ? 36 : s.tittel.length() <= 70 ? 31 : 27); a.setTextColor(Color.WHITE); b.setTextColor(Color.WHITE); a.setIncludeFontPadding(false); b.setIncludeFontPadding(false); b.setLineSpacing(0, .88f); b.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED); b.setPadding(0, d(10), 0, 0); o.addView(a); t.addView(o); t.addView(b); v.addView(t, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)); trykk(v, () -> RundeActivity.aapne(this, s)); return v;
    }

    // --- små linjer, bare når det gjelder noe nå. Aldri mer enn to.
    private List<View> linjer(Oppsett o, LocalDate dag) {
        List<View> r = new ArrayList<>(); if (Lading.lavt()) r.add(linje("🪫", "Sett meg til lading", "", true, null)); if (RadioService.spiller() && RadioService.naa != null) r.add(radio(RadioService.naa));
        for (Nytt n : Nytt.finn(this, dag, tomming, o.soppelDager)) if (r.size() < 2) r.add(linje(n.ikon, n.tittel, n.under, n.haster, n.klikk)); return r;
    }
    private View linje(String ikon, String s, String hoyre, boolean haster, Runnable r) {
        LinearLayout v = ark(LinearLayout.HORIZONTAL); v.setGravity(Gravity.CENTER_VERTICAL); v.setPadding(d(22), 0, d(24), 0); TextView i = tekst(ikon, 38); i.setIncludeFontPadding(false); v.addView(i);
        TextView t = tekst(s, 28); t.setMaxLines(2); t.setGravity(Gravity.CENTER_VERTICAL); t.setPadding(d(16), 0, d(12), 0); t.setAutoSizeTextTypeUniformWithConfiguration(18, 28, 1, android.util.TypedValue.COMPLEX_UNIT_SP); v.addView(t, new LinearLayout.LayoutParams(0, d(78), 1)); TextView h = tekst(hoyre, 27); h.setTextColor(haster ? 0xFFA63A2E : 0xFF6E5560); v.addView(h); if (r != null) trykk(v, r); else v.setClickable(false); return v;
    }
    private View radio(Nrk.Program p) {
        LinearLayout s = ark(LinearLayout.HORIZONTAL); s.setGravity(Gravity.CENTER_VERTICAL); s.setPadding(d(22), 0, d(12), 0); ImageView w = new ImageView(this); w.setImageDrawable(new Bolge(d(42), KORALL)); w.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); s.addView(w);
        TextView t = tekst(p.tittel, 28); t.setPadding(d(14), 0, d(8), 0); if (p.tittel.length() > 18) t.setTextSize(22); t.setMaxLines(2); t.setEllipsize(TextUtils.TruncateAt.END); s.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); TextView st = pille(this, "Stopp", 28, 0); st.setMinHeight(d(68)); st.setPadding(d(28), 0, d(28), 0); st.setBackground(flate(this, PLOMME, 20)); st.setContentDescription("Stopp radioen"); st.setOnClickListener(v -> { RadioService.stopp(this); hoved.postDelayed(this::tegn, 200); }); s.addView(st);
        trykk(s, () -> til(LydActivity.class)); return s;
    }

    // --- knappene nederst
    private View ring(boolean bred) {
        LinearLayout v = ark(bred ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL); v.setBackground(flate(this, KORALL, 40)); ImageView t = new ImageView(this); t.setImageResource(R.drawable.telefon); t.setScaleType(ImageView.ScaleType.FIT_CENTER); t.setPadding(d(20), d(20), d(20), d(20)); t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); t.setBackground(flate(this, 0x33FFFFFF, 60)); t.setClickable(false); v.addView(t, new LinearLayout.LayoutParams(d(80), d(80)));
        TextView r = tekst("Ring familien", 42); r.setTextColor(Color.WHITE); r.setGravity(Gravity.CENTER); r.setIncludeFontPadding(false); if (bred) r.setPadding(d(24), 0, 0, 0); else r.setPadding(0, d(10), 0, 0); v.addView(r); trykk(v, () -> KnappService.ringFamilien(this)); return v;
    }
    private View knapp(Oppsett.Flis f) {
        LinearLayout v = ark(LinearLayout.VERTICAL); TextView i = tekst(f.type.equals("vaer") ? "🌦️" : f.ikon, 62); i.setIncludeFontPadding(false); i.setGravity(Gravity.CENTER); i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); v.addView(i); String s = f.type.equals("tv") ? "TV" : f.type.equals("radio") ? "Radio" : f.type.equals("video") ? "Videoer" : f.tekst;
        TextView t = tekst(s, 30); t.setGravity(Gravity.CENTER); t.setMaxLines(1); t.setIncludeFontPadding(false); t.setPadding(0, d(12), 0, 0); v.addView(t); v.setContentDescription(s); trykk(v, () -> apne(f)); return v;
    }
    private View mer() {
        LinearLayout v = ark(LinearLayout.VERTICAL); v.setBackground(flate(this, PLOMME, 40)); ImageView i = new ImageView(this); i.setImageResource(R.drawable.rutenett); i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); v.addView(i, new LinearLayout.LayoutParams(d(70), d(72)));
        TextView t = tekst("Mer", 30); t.setTextColor(Color.WHITE); t.setGravity(Gravity.CENTER); t.setIncludeFontPadding(false); t.setPadding(0, d(12), 0, 0); v.addView(t); trykk(v, () -> til(MenyActivity.class)); return v;
    }
}
