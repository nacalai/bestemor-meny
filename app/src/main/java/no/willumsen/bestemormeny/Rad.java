package no.willumsen.bestemormeny;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** En rad med bilder hun drar sidelengs i. Brukes overalt i TV-delen, så alt ser likt ut. Kortene lages etter hvert som hun drar. */
final class Rad extends LinearLayout {
    static final int RUND = 20;
    static final class Kort { String tittel = "", under = "", bilde = "", merke = "", logo = ""; float del = -1; boolean spill; Runnable klikk; Kort(String tittel, String bilde, Runnable klikk) { this.tittel = tittel; this.bilde = bilde; this.klikk = klikk; } }
    private final LinearLayout rekke; private final HorizontalScrollView rull; private final ExecutorService bak; private final int bredde, hoyde, kant; private List<Kort> alle = new ArrayList<>(); private boolean undertekst; private final Pil bla;

    /** Kanten er luft til venstre og høyre, så raden kan gå helt ut til siden av skjermen. */
    Rad(Context c, ExecutorService bak, String tittel, int bredde, int hoyde, int kant) {
        super(c); this.bak = bak; this.bredde = bredde; this.hoyde = hoyde; this.kant = kant; setOrientation(VERTICAL);
        TextView t = tekst(tittel, 34, Color.WHITE); t.setPadding(d(kant + 2), 0, d(kant), d(10)); if (tittel.isEmpty()) t.setVisibility(GONE); addView(t);
        rull = new HorizontalScrollView(c); rull.setHorizontalScrollBarEnabled(false); rull.setOverScrollMode(OVER_SCROLL_NEVER); rekke = new LinearLayout(c); rekke.setPadding(d(kant), 0, d(kant - 20), 0); rull.addView(rekke, new FrameLayout.LayoutParams(-2, -2)); bla = new Pil(rull, true, KinoActivity.NATT, 0, false); bla.hoyde(d(hoyde)); bla.fler = () -> fyll(6); addView(bla, new LayoutParams(-1, -2));
        rull.setOnScrollChangeListener((v, x, y, a, b) -> { if (x + v.getWidth() > rekke.getWidth() - d(bredde * 2)) fyll(6); });
    }
    View pilen() { return bla.sikte(); }
    void pilTrykk() { bla.trykk(); }
    void naarBrukt(Runnable r) { bla.brukt = r; }
    int plass() { return rull.getScrollX(); }
    void tilPlass(int x) { rull.post(() -> rull.post(() -> rull.scrollTo(x, 0))); }
    /** Nytt innhold uten at raden hopper tilbake til start. */
    void sett(List<Kort> l) { int for_ = Math.max(6, rekke.getChildCount()); if (!alle.isEmpty() && !l.isEmpty() && !alle.get(0).tittel.equals(l.get(0).tittel)) rull.scrollTo(0, 0); /* noe nytt først: vis det */ alle = l; undertekst = false; for (Kort k : l) if (!k.under.isEmpty()) undertekst = true; rekke.removeAllViews(); fyll(for_); setVisibility(l.isEmpty() ? GONE : VISIBLE); }
    private void fyll(int antall) { int fra = rekke.getChildCount(); for (int i = fra; i < Math.min(alle.size(), fra + antall); i++) { LayoutParams p = new LayoutParams(d(bredde), -2); p.rightMargin = d(20); rekke.addView(lag(alle.get(i)), p); } }
    private View lag(Kort k) {
        LinearLayout v = new LinearLayout(getContext()); v.setOrientation(VERTICAL); FrameLayout f = new FrameLayout(getContext()); f.setBackground(MenyActivity.flate(getContext(), 0xFF3A2430, RUND)); f.setClipToOutline(true); f.setClickable(false); f.setFocusable(false);
        ImageView b = new ImageView(getContext()); b.setScaleType(ImageView.ScaleType.CENTER_CROP); b.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); f.addView(b, new FrameLayout.LayoutParams(-1, -1)); bilde(b, k.bilde);
        if (!k.merke.isEmpty()) { TextView m = tekst(k.merke, 26, Color.WHITE); m.setPadding(d(14), d(4), d(14), d(5)); m.setBackground(MenyActivity.flate(getContext(), 0xFFC8202F, 12)); m.setClickable(false); FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START); p.setMargins(d(12), d(12), 0, 0); f.addView(m, p); Logo.paa(m, k.logo, d(46), bak); }
        if (k.spill) { ImageView s = new ImageView(getContext()); s.setImageResource(R.drawable.spill); s.setImageTintList(android.content.res.ColorStateList.valueOf(Color.WHITE)); s.setPadding(d(16), d(16), d(16), d(16)); GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(MenyActivity.KORALL); s.setBackground(g); s.setElevation(d(4)); s.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(d(66), d(66), Gravity.BOTTOM | Gravity.END); p.setMargins(0, 0, d(14), d(24)); f.addView(s, p); }
        if (k.del >= 0) { LinearLayout s = new LinearLayout(getContext()); s.setBackgroundColor(0x99FFFFFF); View a = new View(getContext()); a.setBackgroundColor(MenyActivity.KORALL); float del = Math.max(.03f, Math.min(1, k.del)); s.addView(a, new LayoutParams(0, -1, del)); s.addView(new Space(getContext()), new LayoutParams(0, -1, 1 - del)); f.addView(s, new FrameLayout.LayoutParams(-1, d(11), Gravity.BOTTOM)); }
        v.addView(f, new LayoutParams(-1, d(hoyde))); TextView t = tekst(k.tittel, k.tittel.length() > 40 ? 23 : 27, Color.WHITE); t.setMaxLines(4); t.setEllipsize(TextUtils.TruncateAt.END); t.setLineSpacing(0, .95f); t.setPadding(d(4), d(9), 0, 0); /* hun skal kunne lese hele tittelen */ if (hoyde > bredde) t.setTextSize(23); v.addView(t);
        if (undertekst) { TextView u = tekst(k.under, 22, 0xFFF3D9CC); u.setMaxLines(2); u.setPadding(d(4), d(3), 0, 0); v.addView(u); }
        v.setContentDescription((k.merke.isEmpty() ? "" : k.merke + ": ") + k.tittel + (k.under.isEmpty() ? "" : ". " + k.under)); v.setOnClickListener(x -> k.klikk.run()); v.setOnTouchListener(Rad::trykk); return v;
    }
    /** Kortet gir litt etter under fingeren, så hun ser at trykket ble merket. */
    static boolean trykk(View v, MotionEvent e) { int a = e.getActionMasked(); if (a == MotionEvent.ACTION_DOWN) v.animate().alpha(.65f).setDuration(80); else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) v.animate().alpha(1).setDuration(150); return false; }
    private void bilde(ImageView i, String u) {
        Bitmap alt = Nyheter.radIMinnet(u); if (alt != null) { i.setImageBitmap(alt); return; } if (u.isEmpty() || bak.isShutdown()) return;
        try { bak.execute(() -> { Bitmap b = Nyheter.radBilde(u); if (b != null) post(() -> { i.setImageBitmap(b); i.setAlpha(0f); i.animate().alpha(1).setDuration(180); }); }); } catch (RejectedExecutionException ignorert) { }
    }
    private TextView tekst(String s, int st, int farge) { TextView t = new TextView(getContext()); t.setText(s); t.setTextSize(st); t.setTextColor(farge); t.setTypeface(MenyActivity.skrift(getContext())); t.setIncludeFontPadding(false); return t; }
    private int d(int v) { return MenyActivity.dp(getContext(), v); }
}
