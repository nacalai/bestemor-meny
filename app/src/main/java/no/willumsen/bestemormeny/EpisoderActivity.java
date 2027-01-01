package no.willumsen.bestemormeny;

import android.graphics.*;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Alle episodene i en serie, i samme mørke stil som resten av TV-delen. Sesongene øverst, og episodene i en liste hun drar i. Den hun skal se nå, er rammet inn. */
public class EpisoderActivity extends Skjerm {
    private static final int DUS = 0xFFF3D9CC, KNAPP = 0xFF5C3A4A;
    private final Handler hoved = new Handler(Looper.getMainLooper());
    private final ExecutorService bak = Executors.newFixedThreadPool(4);
    private String id, tittel, nesteId = ""; private Nrk.Serie s; private boolean feilet; private int sesong = -1, hopp = -1; private ScrollView rull;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); id = getIntent().getStringExtra("serie"); tittel = getIntent().getStringExtra("tittel"); if (id == null) { finish(); return; }
        if (b != null) sesong = b.getInt("sesong", -1);
        bak.execute(() -> { Nrk.Serie x = null; try { x = Nrk.serie(this, id); } catch (Exception e) { android.util.Log.w("Meny", "NRK svarte ikke: " + e.getMessage()); } final Nrk.Serie y = x; hoved.post(() -> { if (isDestroyed()) return; s = y; feilet = y == null; finn(sesong < 0); tegn(); }); });
        hoved.postDelayed(() -> { if (s == null) tegn(); }, 300);
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("sesong", sesong); }
    @Override protected void onResume() { super.onResume(); KnappService.fremme(this, this); if (s != null) { String for_ = nesteId; finn(false); if (!for_.equals(nesteId)) finn(true); tegn(); } }
    @Override protected void onPause() { KnappService.borte(this); super.onPause(); }
    @Override protected void onDestroy() { hoved.removeCallbacksAndMessages(null); bak.shutdownNow(); super.onDestroy(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); tegn(); }

    /** Finner episoden hun skal se nå. Med hopp vises sesongen, og lista rulles dit. */
    private void finn(boolean dit) {
        if (s == null || s.episoder.isEmpty()) return; int i = Nrk.nesteAv(this, s); nesteId = i < 0 ? "" : s.episoder.get(i).id; if (!dit) return;
        Nrk.Program p = s.episoder.get(i < 0 ? s.forsteSiste : i); sesong = p.sesong; hopp = i(sesong).indexOf(p);
    }
    private List<Nrk.Program> i(int nr) { List<Nrk.Program> r = new ArrayList<>(); for (Nrk.Program p : s.episoder) if (p.sesong == nr) r.add(p); return r; }

    private void tegn() {
        int for_ = rull == null ? 0 : rull.getScrollY(); LinearLayout rot = kol(); rot.setBackgroundColor(KinoActivity.NATT); LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL); topp.setPadding(d(36), d(22), d(36), 0);
        TextView n = tekst(tittel == null || tittel.isEmpty() ? s == null ? "" : s.tittel : tittel, 46); n.setPadding(0, 0, d(20), 0); n.setMaxLines(2); n.setGravity(Gravity.CENTER_VERTICAL); n.setIncludeFontPadding(false); n.setAutoSizeTextTypeUniformWithConfiguration(20, 46, 1, android.util.TypedValue.COMPLEX_UNIT_SP); topp.addView(n, new LinearLayout.LayoutParams(0, d(80), 1));
        TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(v -> finish()); topp.addView(til); rot.addView(topp);
        if (s == null || s.episoder.isEmpty()) { TextView t = tekst(feilet || s != null ? "Fikk ikke kontakt akkurat nå. Prøv igjen litt senere." : "Henter episoder …", 34); t.setGravity(Gravity.CENTER); rot.addView(t, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot); return; }
        List<Integer> alle = s.sesonger(); if (alle.size() > 1) rot.addView(sesonger(alle));
        rull = new ScrollView(this); rull.setVerticalScrollBarEnabled(false); rull.setOverScrollMode(View.OVER_SCROLL_NEVER); rull.setVerticalFadingEdgeEnabled(true); rull.setFadingEdgeLength(d(26)); LinearLayout l = kol(); l.setPadding(d(36), d(18), d(36), d(110)); List<View> v = new ArrayList<>();
        for (Nrk.Program p : i(sesong)) { View e = episode(p); v.add(e); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-1, d(142)); q.bottomMargin = d(18); l.addView(e, q); }
        rull.addView(l); rot.addView(new Pil(rull, false, KinoActivity.NATT, d(18), true), new LinearLayout.LayoutParams(-1, 0, 1)); int h = hopp; hopp = -1; rull.post(() -> rull.scrollTo(0, h > 0 && h < v.size() ? Math.max(0, v.get(h).getTop() - d(70)) : h == 0 ? 0 : for_)); vis(rot);
    }
    private void vis(View rot) { setContentView(rot); getWindow().setNavigationBarColor(KinoActivity.NATT); MenyActivity.rent(this); }
    private View sesonger(List<Integer> alle) {
        HorizontalScrollView r = new HorizontalScrollView(this); r.setHorizontalScrollBarEnabled(false); r.setOverScrollMode(View.OVER_SCROLL_NEVER); LinearLayout v = new LinearLayout(this); v.setPadding(d(36), d(14), d(20), d(4));
        for (int x : alle) { boolean valgt = x == sesong; TextView t = tekst("Sesong " + x, 30); t.setGravity(Gravity.CENTER); t.setPadding(d(28), 0, d(28), 0); t.setBackground(MenyActivity.flate(this, valgt ? Color.WHITE : KNAPP, Rad.RUND)); if (valgt) t.setTextColor(MenyActivity.PLOMME); t.setSelected(valgt); t.setOnClickListener(w -> { sesong = x; hopp = 0; tegn(); }); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-2, d(72)); q.rightMargin = d(14); v.addView(t, q); if (valgt) r.post(() -> r.scrollTo(Math.max(0, t.getLeft() - d(300)), 0)); }
        r.addView(v); return new Pil(r, true, KinoActivity.NATT, 0, false);
    }
    private View episode(Nrk.Program p) {
        Nrk.Program sett = Nrk.sett(this, p.id); boolean ferdig = sett != null && sett.ferdig, startet = sett != null && !ferdig && sett.sett > 30 && sett.sek > 0, naa = p.id.equals(nesteId) && !ferdig;
        LinearLayout v = new LinearLayout(this); android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setColor(ferdig ? 0xFF2E1A25 : 0xFF3F2734); g.setCornerRadius(d(Rad.RUND)); v.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x22FF6B57), g, null)); v.setClipToOutline(true);
        ImageView b = new ImageView(this); b.setScaleType(ImageView.ScaleType.CENTER_CROP); b.setBackgroundColor(0xFF3A2430); b.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); if (ferdig) MenyActivity.ferdig(b); Bitmap alt = Nyheter.stortIMinnet(p.bilde); if (alt != null) b.setImageBitmap(alt); else if (!p.bilde.isEmpty()) bak.execute(() -> { Bitmap x = Nyheter.bilde(p.bilde); if (x != null) hoved.post(() -> b.setImageBitmap(x)); }); v.addView(b, new LinearLayout.LayoutParams(d(252), -1));
        LinearLayout h = kol(); h.setGravity(Gravity.CENTER_VERTICAL); h.setPadding(d(22), d(6), d(10), d(6)); boolean langt = p.tittel.length() > 38; TextView t = tekst(p.tittel, langt ? 24 : 29); t.setMaxLines(3); t.setEllipsize(TextUtils.TruncateAt.END); t.setIncludeFontPadding(false); if (ferdig) t.setTextColor(0xFFC9B0B6); h.addView(t);
        if (!p.om.isEmpty()) { TextView o = tekst(p.om, 21); o.setTextColor(DUS); o.setMaxLines(langt ? 1 : 2); o.setEllipsize(TextUtils.TruncateAt.END); o.setPadding(0, d(4), 0, 0); o.setLineSpacing(0, .95f); h.addView(o); }
        if (startet) { LinearLayout f = KinoActivity.framdrift(this, sett.sett, sett.sek, 0x55FFFFFF); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-1, d(10)); q.topMargin = d(8); h.addView(f, q); }
        v.addView(h, new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout r = kol(); r.setGravity(Gravity.CENTER); if (ferdig) { TextView m = MenyActivity.ferdigMerke(this, "Sett"); m.setTextSize(24); r.addView(m, new LinearLayout.LayoutParams(-2, -2)); } else { ImageView i = new ImageView(this); i.setImageResource(R.drawable.spill); i.setPadding(d(16), d(16), d(16), d(16)); i.setBackground(MenyActivity.flate(this, naa ? MenyActivity.KORALL : 0xFF6E4A5C, 40)); i.setClickable(false); i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); r.addView(i, new LinearLayout.LayoutParams(d(66), d(66))); }
        String tid = startet ? Nrk.minutter(Math.max(0, sett.sek - sett.sett)) + " igjen" : p.sek > 0 ? Nrk.minutter(p.sek) : ""; TextView u = tekst(tid, 23); u.setTextColor(DUS); u.setGravity(Gravity.CENTER); u.setPadding(0, d(4), 0, 0); r.addView(u); v.addView(r, new LinearLayout.LayoutParams(d(170), -1));
        v.setContentDescription(p.tittel + (ferdig ? ". Sett" : "") + ". " + tid); v.setOnClickListener(x -> { if (p.navn.isEmpty()) p.navn = s.tittel; KinoActivity.spill(this, p); });
        if (!naa) return v; g.setStroke(d(6), MenyActivity.KORALL); FrameLayout f = new FrameLayout(this); f.setClipChildren(false); f.addView(v, new FrameLayout.LayoutParams(-1, -1)); View ring = new View(this); android.graphics.drawable.GradientDrawable k = new android.graphics.drawable.GradientDrawable(); k.setCornerRadius(d(Rad.RUND)); k.setStroke(d(6), MenyActivity.KORALL); ring.setBackground(k); ring.setElevation(d(6)); ring.setOutlineProvider(null); f.addView(ring, new FrameLayout.LayoutParams(-1, -1)); return f;
    }
    private LinearLayout kol() { LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setClipChildren(false); return v; }
    private TextView tekst(String x, int st) { TextView t = new TextView(this); t.setText(x); t.setTextSize(st); t.setTextColor(Color.WHITE); t.setTypeface(MenyActivity.skrift(this)); return t; }
    private int d(int v) { return MenyActivity.dp(this, v); }
}
