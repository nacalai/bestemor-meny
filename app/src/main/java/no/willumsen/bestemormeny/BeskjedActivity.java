package no.willumsen.bestemormeny;

import android.os.Bundle;
import android.view.*;
import android.widget.*;

/** «Begynner om 5 minutter». Tenner skjermen, og lukker seg selv når programmet er godt i gang. */
public class BeskjedActivity extends Side {
    private static final long LUKKES_MS = 10 * 60_000L, FRISK_MS = 20_000L; private boolean lyd;
    private final Runnable frisk = new Runnable() { @Override public void run() { if (System.currentTimeMillis() > fra() + LUKKES_MS) { finish(); return; } tegn(); hoved.postDelayed(this, FRISK_MS); } };
    private long fra() { return getIntent().getLongExtra("fra", 0); }
    @Override protected void onCreate(Bundle b) { super.onCreate(b); setShowWhenLocked(true); setTurnScreenOn(true); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); lyd = b == null; }
    @Override protected void onResume() { super.onResume(); hoved.removeCallbacks(frisk); hoved.postDelayed(frisk, FRISK_MS); if (lyd) { lyd = false; Spillyd.paaminnelse(); } }
    @Override protected void onPause() { hoved.removeCallbacks(frisk); super.onPause(); }
    @Override void tegn() {
        long min = Math.round((fra() - System.currentTimeMillis()) / 60_000.0); String tittel = getIntent().getStringExtra("tittel"), kanal = getIntent().getStringExtra("kanal"); if (tittel == null || kanal == null) { finish(); return; }
        LinearLayout v = kol(); v.setGravity(Gravity.CENTER); v.setBackgroundColor(MenyActivity.PLOMME); v.setPadding(d(60), d(30), d(60), d(30)); TextView i = tekst("📺", 72), n = tekst(min > 1 ? "Begynner om " + min + " minutter" : min == 1 ? "Begynner om ett minutt" : "Har begynt nå", 34), t = tekst(tittel, tittel.length() > 26 ? 52 : 68), h = tekst("Slå på " + kanal + " med fjernkontrollen til TV-en", 36), l = lys("Lukk", 40, x -> finish());
        n.setTextColor(0xFFFFB3A6); t.setTextColor(0xFFFFFFFF); h.setTextColor(0xFFF7E9DD); t.setMaxLines(3); l.setGravity(Gravity.CENTER); for (TextView x : new TextView[]{i, n, t, h}) { x.setGravity(Gravity.CENTER); v.addView(x, new LinearLayout.LayoutParams(-1, -2)); } n.setPadding(0, d(12), 0, d(8)); h.setPadding(0, d(16), 0, d(40)); v.addView(l, new LinearLayout.LayoutParams(d(320), d(110))); vis(v);
    }
}
