package no.willumsen.bestemormeny;

import android.graphics.Typeface;
import android.os.*;
import android.view.*;
import android.widget.*;

/** Byggeklosser for sidene i menyen: overskrift, Tilbake og kort. */
abstract class Side extends Skjerm {
    static final int DUS = 0xFF6E5560, GRONN = 0xFF2F6B45, ROD = 0xFFA63A2E;
    final Handler hoved = new Handler(Looper.getMainLooper());
    abstract void tegn();
    @Override protected void onResume() { super.onResume(); KnappService.fremme(this, this); tegn(); }
    @Override protected void onPause() { KnappService.borte(this); super.onPause(); }
    @Override protected void onDestroy() { hoved.removeCallbacksAndMessages(null); super.onDestroy(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); tegn(); }
    boolean staende() { return getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT; }
    int d(float v) { return MenyActivity.dp(this, v); }
    TextView tekst(String s, int st) { TextView t = new TextView(this); t.setText(s); t.setTextSize(st); t.setTextColor(MenyActivity.PLOMME); t.setTypeface(MenyActivity.skrift(this)); return t; }
    TextView dus(String s, int st) { TextView t = tekst(s, st); t.setTextColor(DUS); return t; }
    LinearLayout kol() { LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setClipChildren(false); return v; }
    LinearLayout kort() { LinearLayout v = kol(); v.setBackground(MenyActivity.kort(this)); v.setElevation(d(5)); v.setOutlineSpotShadowColor(0x66B08060); v.setOutlineAmbientShadowColor(0x44B08060); return v; }
    TextView mork(String s, int st, View.OnClickListener v) { TextView t = MenyActivity.pille(this, s, st, 0); t.setPadding(d(34), 0, d(34), 0); t.setBackground(MenyActivity.flate(this, MenyActivity.PLOMME, 20)); t.setOnClickListener(v); return t; }
    TextView lys(String s, int st, View.OnClickListener v) { TextView t = MenyActivity.pille(this, s, st, 0); t.setPadding(d(40), 0, d(40), 0); t.setOnClickListener(v); return t; }
    /** Hvit knapp i spillene, ved siden av de mørke. */
    TextView hvit(String s, int st, View.OnClickListener v) { TextView t = mork(s, st, v); t.setTextColor(MenyActivity.PLOMME); t.setBackground(MenyActivity.flate(this, 0xFFFFFFFF, 28)); t.setGravity(Gravity.CENTER); t.setPadding(0, 0, 0, 0); return t; }
    LinearLayout.LayoutParams lp(int b, int h, float vekt, int marg) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(b, h, vekt); p.setMargins(d(marg), d(marg), d(marg), d(marg)); return p; }
    /** Hele siden med overskrift og Tilbake. Innholdet legges i det som returneres. */
    LinearLayout ramme(String tittel, View ekstra) {
        LinearLayout rot = kol(); int l = d(32); rot.setPadding(l, l, l, d(20));
        LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL);
        TextView n = tekst(tittel, 44); n.setPadding(d(14), 0, d(16), 0); n.setMaxLines(1); topp.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
        if (ekstra != null) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.rightMargin = d(20); topp.addView(ekstra, p); }
        TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(v -> onBackPressed()); topp.addView(til); rot.addView(topp);
        return rot;
    }
    void vis(View v) { setContentView(v); MenyActivity.rent(this); }
}
