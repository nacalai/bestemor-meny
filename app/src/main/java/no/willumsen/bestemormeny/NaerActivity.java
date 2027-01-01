package no.willumsen.bestemormeny;

import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

/** Det som er i nærheten akkurat nå: bilde, kart og noen få tall. Lukker seg selv når det er langt borte, og viker straks for et anrop. */
public class NaerActivity extends Side {
    private static final long OPPDATER = 12_000, ETTERPAA = 2 * 60_000L, LENGST = 45 * 60_000L; private static final double VED_KAI_KM = 1.2, STILLE_KMT = 2;
    private final ExecutorService bak = Executors.newSingleThreadExecutor(); private Naer.Ting t; private Kart kart; private TextView over, tittel, linje; private final TextView[] tall = new TextView[3], hva = new TextView[3]; private long apnet, sistNaer; private boolean henter, vedKai; private int sek;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); t = Naer.naa; if (t == null) { finish(); return; } getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); apnet = sistNaer = SystemClock.elapsedRealtime(); bygg();
    }
    @Override protected void onResume() { super.onResume(); hoved.removeCallbacks(puls); hoved.post(puls); }
    @Override protected void onPause() { hoved.removeCallbacks(puls); super.onPause(); if (isFinishing()) return; if (!getSystemService(PowerManager.class).isInteractive() && !KnappService.samtale) MenyActivity.bilder(this); finish(); } // noe annet kom foran. Da er dette ikke viktig lenger
    @Override protected void onDestroy() { bak.shutdownNow(); if (kart != null) kart.slipp(); super.onDestroy(); }
    @Override public void onBackPressed() { lukk(); }
    private void lukk() { MenyActivity.bilder(this); finish(); }
    /** Det ringer: gå bare vekk. En ny beskjed om å vise bildene kunne lagt seg foran ringeskjermen. */
    void vik() { moveTaskToBack(true); finish(); }
    private final Runnable puls = new Runnable() { @Override public void run() {
        if (isFinishing()) return; long na = SystemClock.elapsedRealtime(); if (KnappService.anrop()) { vik(); return; } boolean framme = t.skip && t.km < VED_KAI_KM && t.fart < STILLE_KMT; if (!t.borte() && !framme && sekSiden(na) < 60) sistNaer = na; vedKai = framme; if (na - sistNaer > ETTERPAA || na - apnet > LENGST) { lukk(); return; }
        if (sek++ % (OPPDATER / 1000) == 0 && !henter) { henter = true; bak.execute(() -> { boolean ok = Naer.oppdater(NaerActivity.this, t); hoved.post(() -> { henter = false; if (ok) { sett = SystemClock.elapsedRealtime(); if (kart != null) kart.flytt(t); } }); }); } tekster(); hoved.postDelayed(this, 1000);
    } };
    private long sett; private long sekSiden(long na) { return (na - (sett == 0 ? apnet : sett)) / 1000; }

    @Override void tegn() { if (t != null && kart == null) bygg(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { if (kart != null) kart.slipp(); kart = null; super.onConfigurationChanged(k); }
    private void bygg() {
        LinearLayout rot = kol(), topp = new LinearLayout(this), n = kol(), midt = new LinearLayout(this), ned = kort(); int l = d(32); rot.setPadding(l, d(22), l, d(24)); topp.setGravity(Gravity.CENTER_VERTICAL); over = tekst("", 27); over.setTextColor(ROD); tittel = tekst("", 44); tittel.setMaxLines(1); tittel.setAutoSizeTextTypeUniformWithConfiguration(26, 44, 1, android.util.TypedValue.COMPLEX_UNIT_SP); n.setPadding(d(12), 0, d(16), 0); n.addView(over); n.addView(tittel, new LinearLayout.LayoutParams(-1, d(60))); topp.addView(n, new LinearLayout.LayoutParams(0, -2, 1)); TextView x = MenyActivity.pille(this, "Lukk", 32, R.drawable.lukk); x.setOnClickListener(v -> lukk()); topp.addView(x); rot.addView(topp);
        midt.setOrientation(staende() ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); midt.setClipChildren(false); midt.addView(bilde(), staende() ? lp(-1, 0, 1, 10) : lp(0, -1, 53, 10)); Oppsett.Sted s = Oppsett.les(this).steder.get(0); kart = new Kart(this, s.lat, s.lon, t.skip ? R.drawable.naer_skip : t.heli ? R.drawable.naer_heli : R.drawable.naer_fly, !t.skip && !t.heli); kart.flytt(t); midt.addView(kart, staende() ? lp(-1, 0, 1, 10) : lp(0, -1, 47, 10)); rot.addView(midt, new LinearLayout.LayoutParams(-1, 0, 1));
        ned.setOrientation(LinearLayout.HORIZONTAL); ned.setGravity(Gravity.CENTER_VERTICAL); ned.setPadding(d(32), 0, d(20), 0); linje = tekst("", 32); linje.setMaxLines(2); linje.setLineSpacing(0, .95f); ned.addView(linje, new LinearLayout.LayoutParams(0, -2, 1.5f)); for (int i = 0; i < 3; i++) { LinearLayout k = kol(); k.setGravity(Gravity.CENTER); tall[i] = tekst("", 36); hva[i] = dus("", 22); for (TextView q : new TextView[]{tall[i], hva[i]}) { q.setGravity(Gravity.CENTER); q.setMaxLines(1); k.addView(q); } ned.addView(k, new LinearLayout.LayoutParams(0, -2, 1)); } rot.addView(ned, lp(-1, d(128), 0, 10)); tekster(); vis(rot);
    }
    /** Et fritt bilde med navnet på fotografen. Har vi ikke et, tegnes det. */
    private View bilde() {
        FrameLayout f = new FrameLayout(this); f.setBackground(MenyActivity.flate(this, 0xFF9CCBE6, 32)); f.setClipToOutline(true); f.setClickable(false); String navn = t.bilde, av = kreditt(navn);
        if (!av.isEmpty()) try (InputStream i = getAssets().open("naer/" + navn + ".jpg")) { Utsnitt u = new Utsnitt(this); u.liggende = .5f; u.setImageBitmap(BitmapFactory.decodeStream(i)); f.addView(u, new FrameLayout.LayoutParams(-1, -1)); TextView k = tekst(av, 13); k.setTextColor(0xFFFFFFFF); k.setShadowLayer(d(4), 0, d(1), 0xFF000000); k.setPadding(d(12), 0, d(14), d(8)); k.setMaxLines(1); f.addView(k, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.RIGHT)); return f; } catch (IOException ignorert) { }
        ImageView i = new ImageView(this); i.setImageResource(t.skip ? R.drawable.naer_skip : t.heli ? R.drawable.naer_heli : R.drawable.naer_fly); i.setScaleType(ImageView.ScaleType.FIT_CENTER); i.setClickable(false); int l = d(90); i.setPadding(l, l, l, l); f.addView(i, new FrameLayout.LayoutParams(-1, -1)); return f;
    }
    private String kreditt(String navn) { try (BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open("naer/bilder.tsv"), StandardCharsets.UTF_8))) { for (String l; (l = r.readLine()) != null; ) { String[] p = l.split("\t"); if (p.length == 2 && p[0].equals(navn)) return p[1]; } } catch (IOException ignorert) { } return ""; }

    private void sett(int i, String a, String b) { tall[i].setText(a); hva[i].setText(b); }
    private void tekster() {
        long km = Math.round(t.km); String avstand = t.km < 1 ? "Under 1 km" : km + " km", fart = Math.max(0, Math.round(t.fart / 5) * 5) + " km/t"; linje.setText(t.linje);
        if (t.skip) {
            boolean kai = vedKai; long min = Math.max(1, Math.round(t.km / Math.max(5, t.fart) * 60)); tittel.setText(t.tittel + (kai ? " ligger til kai" : " er snart på Sortland")); over.setText(kai ? "Akkurat nå" : min == 1 ? "Legger til kai om et minutt" : "Legger til kai om " + min + " minutter"); ZonedDateTime a = Instant.ofEpochMilli(t.avgang).atZone(Kalender.NORGE);
            sett(0, fart, "så fort går det"); if (kai) sett(1, "Framme", "ved kaia"); else sett(1, avstand, "igjen til kaia"); sett(2, Kalender.stor(SkjerActivity.klokka(a.toLocalDateTime())), "går den videre");
        } else { boolean borte = t.borte() || sekSiden(SystemClock.elapsedRealtime()) >= 60; tittel.setText(t.tittel); over.setText(borte ? "Fløy forbi for litt siden" : t.km < 3 ? "Akkurat nå, nesten rett over deg" : "Akkurat nå, like ved deg"); sett(0, Math.round(t.hoyde / 50) * 50 + " meter", "over havet"); sett(1, fart, "så fort går det"); sett(2, avstand, "fra deg"); }
    }
}
