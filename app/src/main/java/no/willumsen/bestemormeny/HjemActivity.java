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
    private static String[] vaer, borte; private static long vaerHentet;
    private static org.json.JSONObject tomming; private static long tommingHentet;
    private final Map<String, Bitmap> bilder = new HashMap<>(); private final Set<String> spurt = new HashSet<>();
    private final Runnable minutt = new Runnable() { @Override public void run() { tegn(); hoved.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000); } };

    @Override protected void onCreate(Bundle b) { super.onCreate(b); overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0); }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); }
    @Override protected void onResume() {
        super.onResume(); hentTomming(); hentSjakk(); hoved.removeCallbacks(bytt); hoved.postDelayed(bytt, BYTT); bak.execute(() -> { if (Nrk.finnNeste(this)) hoved.post(this::tegn); }); hoved.removeCallbacks(minutt); hoved.postDelayed(minutt, 60_000 - System.currentTimeMillis() % 60_000);
        if (vaer == null || SystemClock.elapsedRealtime() - vaerHentet > 15 * 60_000) bak.execute(() -> { String[] v = VaerActivity.naa(this), b = VaerActivity.naa(this, 1); if (v != null) hoved.post(() -> { vaer = v; borte = b; vaerHentet = SystemClock.elapsedRealtime(); tegn(); }); });
    }
    private void hentTomming() { if (tomming == null || SystemClock.elapsedRealtime() - tommingHentet > 3600_000) bak.execute(() -> { org.json.JSONObject t = Lokalt.tomming(this); hoved.post(() -> { tomming = t; tommingHentet = SystemClock.elapsedRealtime(); if (t.length() > 0) tegn(); }); }); }
    @Override protected void onPause() { hoved.removeCallbacks(minutt); hoved.removeCallbacks(bytt); super.onPause(); }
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
    @Override void tegn() {
        if (trykker) { venter = true; return; } // tegnes siden på nytt midt i et trykk, forsvinner trykket
        if (isDestroyed()) return; Oppsett o = Oppsett.les(this); LocalDate dag = LocalDate.now(Kalender.NORGE);
        LinearLayout rot = new LinearLayout(this); rot.setOrientation(LinearLayout.VERTICAL); rot.setPadding(d(24), d(20), d(24), d(20)); rot.setClipChildren(false);
        LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL); topp.setPadding(d(18), 0, d(18), 0);
        TextView n = tekst(Kalender.stor(Kalender.dag(dag)) + " " + Kalender.dato(dag), 40); n.setMaxLines(1); n.setAutoSizeTextTypeUniformWithConfiguration(26, 40, 1, android.util.TypedValue.COMPLEX_UNIT_SP); n.setOnClickListener(x -> startActivity(new Intent(this, VaerActivity.class))); topp.addView(n, new LinearLayout.LayoutParams(0, d(76), 1)); n.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < 2; i++) { String[] w = i == 0 ? vaer : borte; if (w == null || i >= o.steder.size()) continue; final int nr = i;
            LinearLayout v = new LinearLayout(this); v.setGravity(Gravity.CENTER_VERTICAL); v.setPadding(d(14), 0, d(i == 0 && borte != null ? 12 : 30), 0); if (borte != null) { TextView sn = tekst(o.steder.get(i).navn, 24); sn.setTextColor(0xFF6E5560); sn.setPadding(0, 0, d(8), 0); v.addView(sn); }
            v.addView(tekst(w[0] + " " + w[1], borte != null ? 34 : 42)); v.setOnClickListener(x -> startActivity(new Intent(this, VaerActivity.class).putExtra("sted", nr))); topp.addView(v, new LinearLayout.LayoutParams(-2, d(76))); }
        topp.addView(tekst(LocalTime.now(Kalender.NORGE).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")), 50)); rot.addView(topp);

        boolean staende = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT;
        LinearLayout midt = new LinearLayout(this); midt.setOrientation(staende ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); midt.setClipChildren(false);
        LinearLayout ring = ark(LinearLayout.VERTICAL); ring.setBackground(flate(this, KORALL, 44)); ImageView tlf = new ImageView(this); tlf.setImageResource(R.drawable.telefon); tlf.setScaleType(ImageView.ScaleType.CENTER); tlf.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); tlf.setBackground(flate(this, 0x33FFFFFF, 90)); ring.addView(tlf, new LinearLayout.LayoutParams(d(168), d(168)));
        TextView r1 = tekst("Ring familien", 46); r1.setTextColor(Color.WHITE); r1.setGravity(Gravity.CENTER); r1.setPadding(0, d(22), 0, 0); ring.addView(r1); ring.setOnClickListener(v -> KnappService.ringFamilien(this));
        // Under Ring familien: radioen når den spiller, og feltet med det som er nytt.
        LinearLayout venstre = new LinearLayout(this); venstre.setOrientation(LinearLayout.VERTICAL); venstre.setClipChildren(false); venstre.addView(ring, lp(-1, 0, 1));
        if (RadioService.spiller() && RadioService.naa != null) venstre.addView(radio(RadioService.naa), lp(-1, d(116), 0));
        finnNytt(); felt = null; if (!nytt.isEmpty()) { felt = new FrameLayout(this); felt.setBackground(kort(this)); felt.setElevation(d(5)); felt.setClipToOutline(true); felt.setOutlineSpotShadowColor(0x66B08060); felt.setOutlineAmbientShadowColor(0x44B08060); visNytt(false); venstre.addView(felt, lp(-1, d(166), 0)); }
        midt.addView(venstre, staende ? new LinearLayout.LayoutParams(-1, 0, 5) : new LinearLayout.LayoutParams(0, -1, 36));

        List<Oppsett.Flis> vis = new ArrayList<>(); for (String id : o.hjemFliser) for (Oppsett.Flis f : o.fliser) if (f.type.equals(id) && vis.size() < 5) vis.add(f);
        for (Oppsett.Flis f : o.fliser) if (vis.size() < 5 && !vis.contains(f) && !f.type.equals("app") && !f.type.equals("taxi") && !f.type.equals("soppel")) vis.add(f);
        LinearLayout nett = new LinearLayout(this); nett.setOrientation(LinearLayout.VERTICAL); nett.setClipChildren(false);
        for (int r = 0; r < 2; r++) { LinearLayout rad = new LinearLayout(this); rad.setClipChildren(false); for (int k = 0; k < 3; k++) { int i = r * 3 + k; rad.addView(i < vis.size() ? flis(vis.get(i), false) : i == 5 ? mer() : new Space(this), lp(0, -1, 1)); } nett.addView(rad, new LinearLayout.LayoutParams(-1, 0, 1)); }
        List<Nrk.Program> f = Nrk.fortsett(this, false); // lading går foran det hun holder på å se
        if (Lading.lavt()) { LinearLayout l = Lading.lag(this, "Sett meg til lading, er du snill", "Batteriet er på " + Lading.prosent + " %.", 0xFFD9363E); l.setElevation(d(5)); nett.addView(l, lp(-1, d(146), 0)); }
        else if (!f.isEmpty()) nett.addView(fortsett(f.get(0)), lp(-1, d(166), 0));
        midt.addView(nett, staende ? new LinearLayout.LayoutParams(-1, 0, 6) : new LinearLayout.LayoutParams(0, -1, 64)); rot.addView(midt, new LinearLayout.LayoutParams(-1, 0, 1));

        setContentView(rot); rent(this);
    }
    private View radio(Nrk.Program p) {
        LinearLayout s = ark(LinearLayout.HORIZONTAL); s.setPadding(d(24), 0, d(14), 0); ImageView w = new ImageView(this); w.setImageDrawable(new Bolge(d(48), KORALL)); w.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); s.addView(w);
        TextView t = tekst(p.tittel, 30); t.setPadding(d(16), 0, d(8), 0); t.setMaxLines(1); t.setEllipsize(TextUtils.TruncateAt.END); s.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); TextView st = pille(this, "Stopp radio", 28, 0); st.setPadding(d(24), 0, d(24), 0); st.setBackground(flate(this, PLOMME, 20)); st.setOnClickListener(v -> { RadioService.stopp(this); hoved.postDelayed(this::tegn, 200); }); s.addView(st);
        s.setOnClickListener(v -> startActivity(new Intent(this, LydActivity.class))); return s;
    }
    /** Feltet under Ring familien. Bytter rolig mellom det som er nytt. Er det ingenting, er feltet borte. */
    private static List<String> sjakk = new ArrayList<>(); private static long sjakkHentet; private static int nr, sjakkNr = -1; private static final long BYTT = 14_000; private FrameLayout felt; private List<Nytt> nytt = new ArrayList<>();
    private final Runnable bytt = new Runnable() { @Override public void run() { if (felt != null && nytt.size() > 1 && !trykker) { nr++; if (nytt.get(nr % nytt.size()).lang) sjakkNr++; finnNytt(); visNytt(true); } hoved.removeCallbacks(this); hoved.postDelayed(this, BYTT); } };
    private void hentSjakk() { if (sjakkHentet == 0 || SystemClock.elapsedRealtime() - sjakkHentet > 3600_000) bak.execute(() -> { List<String> s = Sjakk.nytt(this); hoved.post(() -> { sjakkHentet = SystemClock.elapsedRealtime(); boolean ny = !s.equals(sjakk); sjakk = s; if (ny) tegn(); }); }); }
    private void finnNytt() { Oppsett o = Oppsett.les(this); nytt = Nytt.finn(this, LocalDate.now(Kalender.NORGE), tomming, o.soppelDager, sjakk, sjakkNr, () -> { sjakkNr++; finnNytt(); visNytt(true); hoved.removeCallbacks(bytt); hoved.postDelayed(bytt, BYTT); }); }
    private void visNytt(boolean mykt) {
        if (felt == null || nytt.isEmpty()) return; Nytt n = nytt.get(nr % nytt.size()); View gammel = felt.getChildAt(felt.getChildCount() - 1); LinearLayout s = new LinearLayout(this); s.setGravity(Gravity.CENTER_VERTICAL); s.setPadding(d(16), d(8), d(16), d(8));
        TextView i = tekst(n.ikon, 48); i.setIncludeFontPadding(false); i.setGravity(Gravity.CENTER); s.addView(i, new LinearLayout.LayoutParams(d(68), -2)); LinearLayout h = new LinearLayout(this); h.setOrientation(LinearLayout.VERTICAL); h.setGravity(Gravity.CENTER_VERTICAL); h.setPadding(d(12), 0, 0, 0);
        TextView t = tekst(n.tittel, n.lang ? 26 : 32); t.setGravity(Gravity.CENTER_VERTICAL); t.setMaxLines(n.lang ? 4 : 2); t.setAutoSizeTextTypeUniformWithConfiguration(19, n.lang ? 26 : 32, 1, android.util.TypedValue.COMPLEX_UNIT_SP); if (n.haster) t.setTextColor(0xFFA63A2E); h.addView(t, new LinearLayout.LayoutParams(-1, 0, 58));
        if (!n.under.isEmpty()) { t.setGravity(Gravity.BOTTOM); TextView u = tekst(n.under, 23); u.setTextColor(0xFF6E5560); u.setMaxLines(1); u.setGravity(Gravity.TOP); u.setPadding(0, d(2), 0, 0); u.setAutoSizeTextTypeUniformWithConfiguration(17, 23, 1, android.util.TypedValue.COMPLEX_UNIT_SP); h.addView(u, new LinearLayout.LayoutParams(-1, 0, 42)); }
        s.addView(h, new LinearLayout.LayoutParams(0, -1, 1)); s.setOnClickListener(v -> n.klikk.run()); felt.addView(s, new FrameLayout.LayoutParams(-1, -1)); if (gammel == null) return;
        if (!mykt) { felt.removeView(gammel); return; } gammel.setOnClickListener(null); gammel.setClickable(false); s.setAlpha(0); gammel.animate().alpha(0).setDuration(350).withEndAction(() -> { felt.removeView(gammel); s.animate().alpha(1).setDuration(450); });
    }
    private View mer() {
        LinearLayout v = ark(LinearLayout.VERTICAL); v.setBackground(flate(this, PLOMME, 40)); ImageView i = new ImageView(this); i.setImageResource(R.drawable.rutenett); i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); v.addView(i, new LinearLayout.LayoutParams(d(74), d(88)));
        TextView t = tekst("Mer", 30); t.setTextColor(Color.WHITE); t.setGravity(Gravity.CENTER); t.setPadding(0, d(12), 0, 0); v.addView(t); v.setOnClickListener(x -> startActivity(new Intent(this, MenyActivity.class))); return v;
    }
    private View fortsett(Nrk.Program p) {
        LinearLayout s = ark(LinearLayout.HORIZONTAL); s.setBackground(flate(this, PLOMME, 40)); s.setGravity(Gravity.CENTER_VERTICAL); ImageView i = new ImageView(this); i.setScaleType(ImageView.ScaleType.CENTER_CROP); i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); s.addView(i, new LinearLayout.LayoutParams(d(212), -1));
        Bitmap b = bilder.get(p.bilde); if (b != null) i.setImageBitmap(b); else if (!p.bilde.isEmpty() && spurt.add(p.bilde)) bak.execute(() -> { Bitmap x = Nyheter.bilde(p.bilde); if (x != null) hoved.post(() -> { bilder.put(p.bilde, x); if (!isDestroyed()) i.setImageBitmap(x); }); });
        if (p.navn.isEmpty() && !p.serie.isEmpty() && spurt.add(p.id)) bak.execute(() -> { if (Nrk.finnNavn(this, p, false)) hoved.post(this::tegn); });
        LinearLayout h = new LinearLayout(this); h.setOrientation(LinearLayout.VERTICAL); h.setGravity(Gravity.CENTER_VERTICAL); h.setPadding(d(24), 0, d(18), 0);
        TextView o = tekst(p.neste ? "Se neste episode" : "Fortsett å se", 40); o.setTextColor(Color.WHITE); o.setIncludeFontPadding(false); h.addView(o);
        TextView t = tekst(p.navn.isEmpty() ? p.tittel : p.neste ? p.navn + ": " + p.tittel : p.navn, 26); t.setTextColor(0xFFF3E3D6); t.setMaxLines(1); t.setEllipsize(TextUtils.TruncateAt.END); t.setGravity(Gravity.CENTER_VERTICAL); t.setAutoSizeTextTypeUniformWithConfiguration(20, 27, 1, android.util.TypedValue.COMPLEX_UNIT_SP); h.addView(t, new LinearLayout.LayoutParams(-1, d(42)));
        LinearLayout l = new LinearLayout(this); l.setBackground(flate(this, 0x66FFFFFF, 8)); l.setClipToOutline(true); View fylt = new View(this); fylt.setBackgroundColor(KORALL); l.addView(fylt, new LinearLayout.LayoutParams(0, -1, Math.max(p.sett, p.sek / 40f))); l.addView(new Space(this), new LinearLayout.LayoutParams(0, -1, Math.max(0, p.sek - p.sett))); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-1, d(16)); q.topMargin = d(10); if (p.sett > 0) h.addView(l, q); s.addView(h, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView k = new ImageView(this); k.setImageResource(R.drawable.spill); k.setScaleType(ImageView.ScaleType.CENTER); k.setBackground(flate(this, KORALL, 50)); k.setClickable(false); k.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(d(96), d(96)); kp.rightMargin = d(24); s.addView(k, kp);
        s.setContentDescription("Fortsett å se " + (p.navn.isEmpty() ? p.tittel : p.navn)); s.setOnClickListener(v -> { try { startActivity(new Intent(this, SpillerActivity.class).putExtra("program", p.json().toString())); } catch (org.json.JSONException ignorert) { } }); return s;
    }
}
