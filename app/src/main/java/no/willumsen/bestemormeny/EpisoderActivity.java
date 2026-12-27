package no.willumsen.bestemormeny;

import android.graphics.*;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Alle episodene i en serie: sesongene til venstre, fire episoder om gangen til høyre. Den hun skal se nå, er rammet inn. */
public class EpisoderActivity extends Skjerm {
    private static final int PER_SIDE = 4, SESONGER = 5, DUS = 0xFF6E5560;
    private final Handler hoved = new Handler(Looper.getMainLooper());
    private final ExecutorService bak = Executors.newFixedThreadPool(4);
    private String id, tittel, nesteId = ""; private Nrk.Serie s; private boolean feilet; private int sesong = -1, side, sesongside;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); id = getIntent().getStringExtra("serie"); tittel = getIntent().getStringExtra("tittel"); if (id == null) { finish(); return; }
        if (b != null) { sesong = b.getInt("sesong", -1); side = b.getInt("side"); sesongside = b.getInt("sesongside"); }
        bak.execute(() -> { Nrk.Serie x = null; try { x = Nrk.serie(this, id); } catch (Exception e) { android.util.Log.w("Meny", "NRK svarte ikke: " + e.getMessage()); } final Nrk.Serie y = x; hoved.post(() -> { if (isDestroyed()) return; s = y; feilet = y == null; finn(sesong < 0); tegn(); }); });
        hoved.postDelayed(() -> { if (s == null) tegn(); }, 300);
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("sesong", sesong); b.putInt("side", side); b.putInt("sesongside", sesongside); }
    @Override protected void onResume() { super.onResume(); KnappService.fremme(this, this); if (s != null) { String for_ = nesteId; finn(false); if (!for_.equals(nesteId)) finn(true); tegn(); } }
    @Override protected void onPause() { KnappService.borte(this); super.onPause(); }
    @Override protected void onDestroy() { hoved.removeCallbacksAndMessages(null); bak.shutdownNow(); super.onDestroy(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); tegn(); }

    /** Finner episoden hun skal se nå. Med hopp vises sesongen og siden den står på. */
    private void finn(boolean hopp) {
        if (s == null || s.episoder.isEmpty()) return; int i = Nrk.nesteAv(this, s); nesteId = i < 0 ? "" : s.episoder.get(i).id; if (!hopp) return;
        Nrk.Program p = s.episoder.get(i < 0 ? s.forsteSiste : i); sesong = p.sesong; side = i(sesong).indexOf(p) / PER_SIDE; sesongside = Math.max(0, s.sesonger().indexOf(sesong)) / SESONGER;
    }
    private List<Nrk.Program> i(int nr) { List<Nrk.Program> r = new ArrayList<>(); for (Nrk.Program p : s.episoder) if (p.sesong == nr) r.add(p); return r; }

    private void tegn() {
        LinearLayout rot = kol(); rot.setPadding(d(32), d(26), d(32), d(18)); LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL);
        TextView n = tekst(tittel == null || tittel.isEmpty() ? s == null ? "" : s.tittel : tittel, 46); n.setPadding(d(14), 0, d(16), 0); n.setMaxLines(1); n.setGravity(Gravity.CENTER_VERTICAL); n.setEllipsize(TextUtils.TruncateAt.END); n.setAutoSizeTextTypeUniformWithConfiguration(32, 46, 1, android.util.TypedValue.COMPLEX_UNIT_SP); topp.addView(n, new LinearLayout.LayoutParams(0, d(72), 1));
        TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(v -> finish()); topp.addView(til); rot.addView(topp);
        if (s == null || s.episoder.isEmpty()) { TextView t = tekst(feilet || s != null ? "Fikk ikke kontakt akkurat nå. Prøv igjen litt senere." : "Henter episoder …", 34); t.setGravity(Gravity.CENTER); rot.addView(t, new LinearLayout.LayoutParams(-1, 0, 1)); setContentView(rot); MenyActivity.rent(this); return; }

        List<Integer> alle = s.sesonger(); List<Nrk.Program> ep = i(sesong); int sider = Math.max(1, (ep.size() + PER_SIDE - 1) / PER_SIDE); side = Math.max(0, Math.min(side, sider - 1)); boolean flere = alle.size() > 1;
        LinearLayout midt = new LinearLayout(this); midt.setClipChildren(false); LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, 0, 1); mp.topMargin = d(12);
        if (flere) midt.addView(sesonger(alle), new LinearLayout.LayoutParams(d(236), -1));
        LinearLayout h = kol(); for (int k = side * PER_SIDE; k < (side + 1) * PER_SIDE; k++) { LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-1, 0, 1); q.setMargins(d(10), d(8), d(10), d(8)); h.addView(k < ep.size() ? episode(ep.get(k)) : new Space(this), q); }
        midt.addView(h, new LinearLayout.LayoutParams(0, -1, 1)); rot.addView(midt, mp);

        FrameLayout bunn = new FrameLayout(this); bunn.setPadding(flere ? d(246) : d(12), d(4), d(12), 0);
        TextView forrige = MenyActivity.pille(this, "Forrige", 30, R.drawable.tilbake), neste = MenyActivity.pille(this, "Neste", 30, 0); neste.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.fram, 0); neste.setPadding(d(34), 0, d(28), 0);
        forrige.setOnClickListener(v -> { side--; tegn(); }); neste.setOnClickListener(v -> { side++; tegn(); });
        if (side > 0) bunn.addView(forrige, new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.CENTER_VERTICAL)); if (side < sider - 1) bunn.addView(neste, new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL));
        if (sider > 1) { TextView t = tekst("Side " + (side + 1) + " av " + sider, 26); bunn.addView(t, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)); }
        bunn.setMinimumHeight(d(76)); rot.addView(bunn); setContentView(rot); MenyActivity.rent(this);
    }
    private View sesonger(List<Integer> alle) {
        LinearLayout v = kol(); int sider = (alle.size() + SESONGER - 1) / SESONGER; sesongside = Math.max(0, Math.min(sesongside, sider - 1)); boolean bla = sider > 1; int plasser = bla ? SESONGER : SESONGER + 1;
        if (alle.size() <= SESONGER + 1) { bla = false; sesongside = 0; plasser = SESONGER + 1; }
        for (int k = 0; k < plasser; k++) { int nr = sesongside * SESONGER + k; LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-1, 0, 1); q.setMargins(d(10), d(8), d(10), d(8)); if (nr >= alle.size()) { v.addView(new Space(this), q); continue; }
            int x = alle.get(nr); boolean valgt = x == sesong; TextView t = tekst("Sesong " + x, 30); t.setGravity(Gravity.CENTER); t.setBackground(valgt ? MenyActivity.flate(this, MenyActivity.PLOMME, 28) : MenyActivity.kort(this)); if (valgt) t.setTextColor(Color.WHITE); else t.setElevation(d(3)); t.setSelected(valgt); t.setOnClickListener(w -> { sesong = x; side = 0; tegn(); }); v.addView(t, q); }
        if (bla) { LinearLayout r = new LinearLayout(this); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-1, 0, 1); q.setMargins(d(10), d(8), d(10), d(8));
            for (int ret : new int[]{-1, 1}) { boolean kan = ret < 0 ? sesongside > 0 : sesongside < sider - 1; if (!kan) continue; TextView t = tekst(ret < 0 ? "Nyere" : "Eldre", 28); t.setGravity(Gravity.CENTER); t.setTextColor(0xFFB23A28); t.setBackground(MenyActivity.flate(this, 0xFFFFDDD3, 28)); t.setOnClickListener(w -> { sesongside += ret; tegn(); }); LinearLayout.LayoutParams z = new LinearLayout.LayoutParams(0, -1, 1); if (r.getChildCount() > 0) z.leftMargin = d(8); r.addView(t, z); }
            v.addView(r, q); }
        return v;
    }
    private View episode(Nrk.Program p) {
        Nrk.Program sett = Nrk.sett(this, p.id); boolean ferdig = sett != null && sett.ferdig, startet = sett != null && !ferdig && sett.sett > 30 && sett.sek > 0, naa = p.id.equals(nesteId) && !ferdig;
        LinearLayout v = new LinearLayout(this); android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setColor(ferdig ? 0xFFF6EADF : Color.WHITE); g.setCornerRadius(d(30)); v.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x22FF6B57), g, null)); v.setClipToOutline(true); v.setElevation(ferdig ? 0 : d(4)); v.setOutlineSpotShadowColor(0x66B08060); v.setOutlineAmbientShadowColor(0x44B08060);
        ImageView b = new ImageView(this); b.setScaleType(ImageView.ScaleType.CENTER_CROP); b.setBackgroundColor(0xFFF3E3D6); b.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); if (ferdig) MenyActivity.ferdig(b); Bitmap alt = Nyheter.stortIMinnet(p.bilde); if (alt != null) b.setImageBitmap(alt); else if (!p.bilde.isEmpty()) bak.execute(() -> { Bitmap x = Nyheter.bilde(p.bilde); if (x != null) hoved.post(() -> b.setImageBitmap(x)); }); v.addView(b, new LinearLayout.LayoutParams(d(232), -1));
        LinearLayout h = kol(); h.setGravity(Gravity.CENTER_VERTICAL); h.setPadding(d(22), d(6), d(10), d(6)); TextView t = tekst(p.tittel, 29); t.setMaxLines(1); t.setEllipsize(TextUtils.TruncateAt.END); t.setIncludeFontPadding(false); if (ferdig) t.setTextColor(0xFF7D6972); h.addView(t);
        if (!p.om.isEmpty()) { TextView o = tekst(p.om, 21); o.setTextColor(DUS); o.setMaxLines(2); o.setEllipsize(TextUtils.TruncateAt.END); o.setPadding(0, d(4), 0, 0); o.setLineSpacing(0, .95f); h.addView(o); }
        if (startet) { LinearLayout f = KinoActivity.framdrift(this, sett.sett, sett.sek, 0xFFE6D3C6); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-1, d(10)); q.topMargin = d(8); h.addView(f, q); }
        v.addView(h, new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout r = kol(); r.setGravity(Gravity.CENTER); if (ferdig) { TextView m = MenyActivity.ferdigMerke(this, "Sett"); m.setTextSize(24); r.addView(m, new LinearLayout.LayoutParams(-2, -2)); } else { ImageView i = new ImageView(this); i.setImageResource(R.drawable.spill); i.setPadding(d(16), d(16), d(16), d(16)); i.setBackground(MenyActivity.flate(this, naa ? MenyActivity.KORALL : MenyActivity.PLOMME, 40)); i.setClickable(false); i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); r.addView(i, new LinearLayout.LayoutParams(d(66), d(66))); }
        String tid = startet ? Nrk.minutter(Math.max(0, sett.sek - sett.sett)) + " igjen" : p.sek > 0 ? Nrk.minutter(p.sek) : ""; TextView u = tekst(tid, 23); u.setTextColor(DUS); u.setGravity(Gravity.CENTER); u.setPadding(0, d(4), 0, 0); r.addView(u); v.addView(r, new LinearLayout.LayoutParams(d(170), -1));
        v.setContentDescription(p.tittel + (ferdig ? ". Sett" : "") + ". " + tid); v.setOnClickListener(x -> { if (p.navn.isEmpty()) p.navn = s.tittel; KinoActivity.spill(this, p); });
        if (!naa) return v; g.setStroke(d(6), MenyActivity.KORALL); FrameLayout f = new FrameLayout(this); f.setClipChildren(false); f.addView(v, new FrameLayout.LayoutParams(-1, -1)); View ring = new View(this); android.graphics.drawable.GradientDrawable k = new android.graphics.drawable.GradientDrawable(); k.setCornerRadius(d(30)); k.setStroke(d(6), MenyActivity.KORALL); ring.setBackground(k); ring.setElevation(d(6)); ring.setOutlineProvider(null); f.addView(ring, new FrameLayout.LayoutParams(-1, -1)); return f;
    }
    private LinearLayout kol() { LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setClipChildren(false); return v; }
    private TextView tekst(String x, int st) { TextView t = new TextView(this); t.setText(x); t.setTextSize(st); t.setTextColor(MenyActivity.PLOMME); t.setTypeface(MenyActivity.skrift(this)); return t; }
    private int d(int v) { return MenyActivity.dp(this, v); }
}
