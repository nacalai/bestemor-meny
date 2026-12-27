package no.willumsen.bestemormeny;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Hvor er de nå? Ord i stedet for kart: hvem, hvor, hvor langt unna og været der. */
public class StedActivity extends Side {
    private static final int[] FARGE = {0xFF136A6F, 0xFF8A5A0B, 0xFF5D4A8A, 0xFF1F5E8C}; private final ExecutorService bak = Executors.newSingleThreadExecutor(); private final Map<String, String[]> vaer = new HashMap<>();
    private final Runnable igjen = new Runnable() { @Override public void run() { tegn(); hentVaer(); hoved.postDelayed(this, 60_000); } };
    @Override protected void onResume() { super.onResume(); hentVaer(); hoved.postDelayed(igjen, 60_000); }
    @Override protected void onPause() { hoved.removeCallbacks(igjen); super.onPause(); }
    @Override protected void onDestroy() { bak.shutdownNow(); super.onDestroy(); }
    private void hentVaer() { for (Sted.Person p : Sted.alle(this)) bak.execute(() -> { String[] v = VaerActivity.ved(this, p.id, p.lat, p.lon); if (v != null) hoved.post(() -> { if (!Arrays.equals(vaer.put(p.id, v), v) && !isDestroyed()) tegn(); }); }); }
    @Override void tegn() {
        List<Sted.Person> l = Sted.alle(this); LinearLayout rot = ramme(l.size() == 1 ? "Hvor er " + l.get(0).navn + " nå?" : "Hvor er de nå?", null); LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 0, 1); rp.topMargin = d(14); rp.bottomMargin = d(10);
        if (l.isEmpty()) { TextView t = dus("Ingen deler hvor de er akkurat nå.", 34); t.setGravity(Gravity.CENTER); rot.addView(t, rp); vis(rot); return; }
        LinearLayout rad = new LinearLayout(this); rad.setOrientation(staende() ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); rad.setGravity(Gravity.CENTER); rad.setClipChildren(false); int n = 0;
        for (Sted.Person p : l.subList(0, Math.min(3, l.size()))) {
            LinearLayout k = kort(); k.setGravity(Gravity.CENTER_HORIZONTAL); k.setPadding(d(30), d(28), d(30), d(26)); TextView a = tekst(p.navn.substring(0, 1), 88); a.setTextColor(Color.WHITE); a.setGravity(Gravity.CENTER); a.setIncludeFontPadding(false); android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setShape(android.graphics.drawable.GradientDrawable.OVAL); g.setColor(FARGE[n++ % FARGE.length]); a.setBackground(g); k.addView(a, new LinearLayout.LayoutParams(d(176), d(176)));
            TextView navn = tekst(p.navn, 42), s = tekst(p.ikon + "  " + p.status, 36); navn.setGravity(Gravity.CENTER); s.setGravity(Gravity.CENTER); navn.setPadding(0, d(12), 0, 0); s.setPadding(0, d(8), 0, 0); s.setMaxLines(2); k.addView(navn); k.addView(s); if (p.gammelt) { TextView t = dus(Sted.naar(p.t), 28); t.setGravity(Gravity.CENTER); k.addView(t); }
            k.addView(new Space(this), new LinearLayout.LayoutParams(1, 0, 1)); LinearLayout u = kol(); u.setGravity(Gravity.CENTER); u.setBackground(MenyActivity.flate(this, 0xFFFFE9DC, 22)); u.setClickable(false); u.setPadding(d(16), d(14), d(16), d(14)); String[] v = p.gammelt ? null : vaer.get(p.id); if (v != null) { TextView t = tekst(v[0] + "  " + v[1] + "  " + v[2].split(",")[0].toLowerCase(Locale.ROOT), 30); t.setGravity(Gravity.CENTER); u.addView(t); } TextView av = tekst(p.avstand, 30); av.setGravity(Gravity.CENTER); u.addView(av); k.addView(u, new LinearLayout.LayoutParams(-1, -2));
            rad.addView(k, staende() ? lp(-1, 0, 1, 12) : l.size() == 1 ? lp(d(640), -1, 0, 12) : lp(0, -1, 1, 12));
        }
        rot.addView(rad, rp); vis(rot);
    }
}
