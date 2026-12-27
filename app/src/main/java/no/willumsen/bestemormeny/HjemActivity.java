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
    private final Map<String, Bitmap> bilder = new HashMap<>(); private final Set<String> spurt = new HashSet<>();
    private final Runnable minutt = new Runnable() { @Override public void run() { tegn(); hoved.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000); } };

    @Override protected void onCreate(Bundle b) { super.onCreate(b); overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0); }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); }
    @Override protected void onResume() {
        super.onResume(); hoved.removeCallbacks(minutt); hoved.postDelayed(minutt, 60_000 - System.currentTimeMillis() % 60_000);
        if (vaer == null || SystemClock.elapsedRealtime() - vaerHentet > 15 * 60_000) bak.execute(() -> { String[] v = VaerActivity.naa(this); if (v != null) hoved.post(() -> { vaer = v; vaerHentet = SystemClock.elapsedRealtime(); tegn(); }); });
    }
    @Override protected void onPause() { hoved.removeCallbacks(minutt); super.onPause(); }
    @Override protected void onDestroy() { bak.shutdownNow(); super.onDestroy(); }
    @Override long ventMs() { return Oppsett.les(this).hjemSek * 1000L; }
    @Override public void onBackPressed() { bilder(this); }

    private int d(float v) { return dp(this, v); }
    private TextView tekst(String s, int st) { TextView t = new TextView(this); t.setText(s); t.setTextSize(st); t.setTextColor(PLOMME); t.setTypeface(skrift(this)); return t; }
    private LinearLayout.LayoutParams lp(int b, int h, float vekt) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(b, h, vekt); p.setMargins(d(10), d(10), d(10), d(10)); return p; }
    private LinearLayout ark(int retning) { LinearLayout v = new LinearLayout(this); v.setOrientation(retning); v.setGravity(Gravity.CENTER); v.setBackground(kort(this)); v.setElevation(d(5)); v.setClipToOutline(true); v.setOutlineSpotShadowColor(0x66B08060); v.setOutlineAmbientShadowColor(0x44B08060); return v; }

    @Override void tegn() {
        if (isDestroyed()) return; Oppsett o = Oppsett.les(this); LocalDate dag = LocalDate.now(Kalender.NORGE);
        LinearLayout rot = new LinearLayout(this); rot.setOrientation(LinearLayout.VERTICAL); rot.setPadding(d(24), d(20), d(24), d(20)); rot.setClipChildren(false);
        LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL); topp.setPadding(d(18), 0, d(18), 0);
        TextView n = tekst(Kalender.stor(Kalender.dag(dag)) + " " + Kalender.dato(dag), 42); n.setMaxLines(1); topp.addView(n, new LinearLayout.LayoutParams(0, d(76), 1)); n.setGravity(Gravity.CENTER_VERTICAL);
        if (vaer != null) { TextView v = tekst(vaer[0] + " " + vaer[1], 42); v.setPadding(d(20), 0, d(34), 0); v.setOnClickListener(x -> startActivity(new Intent(this, VaerActivity.class))); topp.addView(v); }
        topp.addView(tekst(LocalTime.now(Kalender.NORGE).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")), 50)); rot.addView(topp);

        boolean staende = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT;
        LinearLayout midt = new LinearLayout(this); midt.setOrientation(staende ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); midt.setClipChildren(false);
        LinearLayout ring = ark(LinearLayout.VERTICAL); ring.setBackground(flate(this, KORALL, 44)); ImageView tlf = new ImageView(this); tlf.setImageResource(R.drawable.telefon); tlf.setScaleType(ImageView.ScaleType.CENTER); tlf.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); tlf.setBackground(flate(this, 0x33FFFFFF, 90)); ring.addView(tlf, new LinearLayout.LayoutParams(d(168), d(168)));
        TextView r1 = tekst("Ring familien", 46); r1.setTextColor(Color.WHITE); r1.setGravity(Gravity.CENTER); r1.setPadding(0, d(22), 0, 0); ring.addView(r1); ring.setOnClickListener(v -> KnappService.ringFamilien(this)); midt.addView(ring, staende ? lp(-1, 0, 4) : lp(0, -1, 36));

        List<Oppsett.Flis> vis = new ArrayList<>(); for (String id : o.hjemFliser) for (Oppsett.Flis f : o.fliser) if (f.type.equals(id) && vis.size() < 5) vis.add(f);
        for (Oppsett.Flis f : o.fliser) if (vis.size() < 5 && !vis.contains(f) && !f.type.equals("app") && !f.type.equals("taxi") && !f.type.equals("soppel")) vis.add(f);
        LinearLayout nett = new LinearLayout(this); nett.setOrientation(LinearLayout.VERTICAL); nett.setClipChildren(false);
        for (int r = 0; r < 2; r++) { LinearLayout rad = new LinearLayout(this); rad.setClipChildren(false); for (int k = 0; k < 3; k++) { int i = r * 3 + k; rad.addView(i < vis.size() ? flis(vis.get(i), false) : i == 5 ? mer() : new Space(this), lp(0, -1, 1)); } nett.addView(rad, new LinearLayout.LayoutParams(-1, 0, 1)); }
        midt.addView(nett, staende ? new LinearLayout.LayoutParams(-1, 0, 6) : new LinearLayout.LayoutParams(0, -1, 64)); rot.addView(midt, new LinearLayout.LayoutParams(-1, 0, 1));

        // Nederst: det som spilles nå, og det hun holder på å se. Er det ingenting, får resten plassen.
        LinearLayout bunn = new LinearLayout(this); bunn.setClipChildren(false); Nrk.Program p = RadioService.naa;
        if (RadioService.spiller() && p != null) {
            LinearLayout s = ark(LinearLayout.HORIZONTAL); s.setPadding(d(28), 0, d(16), 0); ImageView w = new ImageView(this); w.setImageDrawable(new Bolge(d(52), KORALL)); w.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); s.addView(w);
            TextView t = tekst(p.tittel, 32); t.setPadding(d(20), 0, d(12), 0); t.setMaxLines(1); t.setEllipsize(TextUtils.TruncateAt.END); s.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); TextView st = pille(this, "Stopp radio", 30, 0); st.setBackground(flate(this, PLOMME, 36)); st.setOnClickListener(v -> { RadioService.stopp(this); hoved.postDelayed(this::tegn, 200); }); s.addView(st);
            s.setOnClickListener(v -> startActivity(new Intent(this, LydActivity.class))); bunn.addView(s, lp(0, -1, 1));
        }
        List<Nrk.Program> f = Nrk.fortsett(this, false); if (!f.isEmpty() && !Lading.lavt()) bunn.addView(fortsett(f.get(0)), lp(0, -1, 1));
        if (Lading.lavt()) { LinearLayout l = Lading.lag(this, bunn.getChildCount() > 0 ? "Sett meg til lading" : "Sett meg til lading, er du snill", "Batteriet er på " + Lading.prosent + " %.", 0xFFD9363E); l.setElevation(d(5)); bunn.addView(l, lp(0, -1, 1)); } // går foran det hun holder på å se
        if (bunn.getChildCount() > 0) rot.addView(bunn, new LinearLayout.LayoutParams(-1, d(136)));
        setContentView(rot); rent(this);
    }
    private View mer() {
        LinearLayout v = ark(LinearLayout.VERTICAL); v.setBackground(flate(this, PLOMME, 40)); ImageView i = new ImageView(this); i.setImageResource(R.drawable.rutenett); i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); v.addView(i, new LinearLayout.LayoutParams(d(74), d(88)));
        TextView t = tekst("Mer", 30); t.setTextColor(Color.WHITE); t.setGravity(Gravity.CENTER); t.setPadding(0, d(12), 0, 0); v.addView(t); v.setOnClickListener(x -> startActivity(new Intent(this, MenyActivity.class))); return v;
    }
    private View fortsett(Nrk.Program p) {
        LinearLayout s = ark(LinearLayout.HORIZONTAL); s.setGravity(Gravity.CENTER_VERTICAL); ImageView i = new ImageView(this); i.setScaleType(ImageView.ScaleType.CENTER_CROP); i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); s.addView(i, new LinearLayout.LayoutParams(d(190), -1));
        Bitmap b = bilder.get(p.bilde); if (b != null) i.setImageBitmap(b); else if (!p.bilde.isEmpty() && spurt.add(p.bilde)) bak.execute(() -> { Bitmap x = Nyheter.bilde(p.bilde); if (x != null) hoved.post(() -> { bilder.put(p.bilde, x); tegn(); }); });
        if (p.navn.isEmpty() && !p.serie.isEmpty() && spurt.add(p.id)) bak.execute(() -> { if (Nrk.finnNavn(this, p, false)) hoved.post(this::tegn); });
        LinearLayout h = new LinearLayout(this); h.setOrientation(LinearLayout.VERTICAL); h.setGravity(Gravity.CENTER_VERTICAL); h.setPadding(d(22), 0, d(16), 0);
        TextView t = tekst("Fortsett: " + (p.navn.isEmpty() ? p.tittel : p.navn), 29); t.setMaxLines(1); t.setEllipsize(TextUtils.TruncateAt.END); h.addView(t); TextView m = tekst(Nrk.minutter(Math.max(0, p.sek - p.sett)) + " igjen", 23); m.setTextColor(0xFF6E5560); h.addView(m);
        LinearLayout l = new LinearLayout(this); l.setBackground(flate(this, 0xFFE6D3C6, 7)); l.setClipToOutline(true); View fylt = new View(this); fylt.setBackgroundColor(KORALL); l.addView(fylt, new LinearLayout.LayoutParams(0, -1, Math.max(p.sett, p.sek / 40f))); l.addView(new Space(this), new LinearLayout.LayoutParams(0, -1, Math.max(0, p.sek - p.sett))); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-1, d(14)); q.topMargin = d(6); h.addView(l, q); s.addView(h, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView k = new ImageView(this); k.setImageResource(R.drawable.spill); k.setScaleType(ImageView.ScaleType.CENTER); k.setBackground(flate(this, KORALL, 45)); k.setClickable(false); k.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(d(84), d(84)); kp.rightMargin = d(20); s.addView(k, kp);
        s.setOnClickListener(v -> { try { startActivity(new Intent(this, SpillerActivity.class).putExtra("program", p.json().toString())); } catch (org.json.JSONException ignorert) { } }); return s;
    }
}
