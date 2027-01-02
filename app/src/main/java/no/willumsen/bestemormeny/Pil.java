package no.willumsen.bestemormeny;

import android.animation.*;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;

/**
 * Viser at det er mer å se: siden tones ut, og en knapp flytter den ett hakk. Nedover er det «Bla ned», i samme stil som de andre knappene,
 * til siden en rund pil. Knappen er der bare når det faktisk er mer.
 * Hun kan fortsatt dra med fingeren, også når hun begynner oppå pilen.
 */
final class Pil extends FrameLayout {
    private static long dyttet; // et lite dytt én gang om dagen, så hun ser at raden kan flyttes
    private final View rull; private final boolean bort, lys; private final int farge, topp; private final Sone fram, tilbake; Runnable fler, brukt; private ObjectAnimator gang; private int maal; private boolean opp;
    private final ViewTreeObserver.OnScrollChangedListener rulles = this::oppdater; private final ViewTreeObserver.OnGlobalLayoutListener lagt = this::oppdater;

    /** Bort: til siden. Ellers nedover. Topp er det som er dekket øverst. Med opp blir pilen snudd på bunnen, og fører til toppen. */
    Pil(View rull, boolean bort, int farge, int topp, boolean opp) {
        super(rull.getContext()); this.rull = rull; this.bort = bort; this.farge = farge; this.topp = topp; this.opp = opp; lys = Color.luminance(farge) > .5f; addView(rull, new LayoutParams(-1, bort ? -2 : -1));
        fram = new Sone(true); tilbake = bort ? new Sone(false) : null; if (bort) { addView(tilbake, new LayoutParams(d(112), -1, Gravity.START)); addView(fram, new LayoutParams(d(112), -1, Gravity.END)); } else addView(fram, new LayoutParams(-1, d(112), Gravity.BOTTOM));
    }
    /** Raden har tekst under bildene. Pilen skal stå midt på bildene. */
    void hoyde(int h) { fram.pil(h); tilbake.pil(h); }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); getViewTreeObserver().addOnScrollChangedListener(rulles); getViewTreeObserver().addOnGlobalLayoutListener(lagt); }
    @Override protected void onDetachedFromWindow() { getViewTreeObserver().removeOnScrollChangedListener(rulles); getViewTreeObserver().removeOnGlobalLayoutListener(lagt); if (gang != null) gang.cancel(); super.onDetachedFromWindow(); }

    private ViewGroup innhold() { return (ViewGroup) ((ViewGroup) rull).getChildAt(0); }
    private int naa() { return bort ? rull.getScrollX() : rull.getScrollY(); }
    private int plass() { return bort ? rull.getWidth() : rull.getHeight(); }
    private int lengde() { View v = innhold(); return v == null ? 0 : bort ? v.getWidth() : v.getHeight(); }
    private void oppdater() {
        if (plass() == 0 || !isShown()) return; boolean mer = lengde() - plass() - naa() > d(24);
        if (bort && brukt != null && naa() > d(90)) { Runnable b = brukt; brukt = () -> { }; b.run(); }
        if (bort) { fram.vis(mer); tilbake.vis(naa() > d(24)); if (brukt == null && mer && naa() == 0 && System.currentTimeMillis() - dyttet > 20 * 3600_000L) { dyttet = System.currentTimeMillis(); postDelayed(this::dytt, 1200); } }
        else { if (plass() < d(300)) mer = false; /* tastaturet er oppe: pilen ville dekket forslagene */ boolean snu = !mer && opp && naa() > plass() / 2; fram.snu(snu); fram.vis(mer || snu); }
    }
    private void dytt() { if (naa() != 0 || !isAttachedToWindow() || gang != null && gang.isRunning()) return; gang = ObjectAnimator.ofInt(rull, "scrollX", 0, d(70), 0); gang.setDuration(1100); gang.start(); }
    private void til(int m) { m = Math.max(0, Math.min(m, lengde() - plass())); maal = m; if (gang != null) gang.cancel(); gang = ObjectAnimator.ofInt(rull, bort ? "scrollX" : "scrollY", naa(), m); gang.setDuration(480); gang.setInterpolator(new DecelerateInterpolator(1.6f)); gang.start(); }
    /** Selve pilen, når den er framme. */
    View sikte() { return fram.paa ? fram.p : null; }
    void trykk() { videre(); }
    private void videre() {
        Tips.laert(getContext(), "pil");
        if (!bort && fram.snudd) { if (lys) glid(0); else til(0); return; } if (fler != null) fler.run();
        rull.post(() -> { int x = gang != null && gang.isRunning() ? maal : naa(), w = plass(); ViewGroup l = innhold(); if (l == null) return;
            if (bort) { for (int i = 0; i < l.getChildCount(); i++) { View v = l.getChildAt(i); if (v.getRight() > x + w - d(70)) { int m = v.getLeft() - d(130); til(m > x + d(50) ? m : x + w * 7 / 10); return; } } til(lengde()); return; }
            if (lys) { bla(l, x, w); return; }
            if (!(l instanceof LinearLayout) && l.getChildAt(l.getChildCount() - 1) instanceof ViewGroup) l = (ViewGroup) l.getChildAt(l.getChildCount() - 1); // radene ligger ett nivå lenger inne
            // nedover: neste rad som ikke syntes helt, helt oppe. Er det én lang tekst, nesten en hel skjerm.
            for (int i = 0; l.getChildCount() > 1 && i < l.getChildCount(); i++) { View v = l.getChildAt(i); if (v.getVisibility() == GONE || v.getBottom() <= x + w - d(70)) continue; int m = v.getTop() - topp; if (m > x + d(120)) { til(m); return; } break; }
            til(x + w - topp - d(110)); });
    }
    /** Hvor mye av skjermen som minst skal flyttes for å begynne på et helt avsnitt, og rommet over det som kommer øverst. */
    private static final float NOK_FLYTT = .25f; private static final int ROM = 20, TONET = 92, HOYT_KORT = 130, KANT = 30; private static final float REST = .12f; // et kort er sett når nesten hele syntes
    private int forste, forsteBunn, avsnitt, overskrift; private CharSequence hva;
    /**
     * Nedover på sider hun leser: det første hun ikke har sett helt, kommer øverst. Aldri midt i en linje, helst fra starten av avsnittet,
     * og hører det en overskrift til, begynner siden med den. Slik hopper knappen aldri over noe.
     */
    private void bla(ViewGroup l, int x, int w) {
        int sett = x + w - d(TONET); forste = Integer.MAX_VALUE; avsnitt = -1; hva = ""; finn(l, 0, sett); if (forste == Integer.MAX_VALUE) { glid(lengde()); return; }
        int m = avsnitt >= 0 && avsnitt - x > w * NOK_FLYTT ? avsnitt : forste; overskrift = -1; tittel(l, 0, m); if (overskrift >= 0 && overskrift > x + d(ROM)) m = overskrift; m -= topp + d(ROM);
        if (m < x + d(HOYT_KORT)) m = Math.max(m, forsteBunn - forste > w ? x + w * 7 / 10 : Math.max(m, x + d(40))); // et kort som er høyere enn skjermen
        if (android.util.Log.isLoggable("MenyTid", android.util.Log.DEBUG)) android.util.Log.d("MenyTid", "blar " + x + " til " + m + ", øverst: " + hva);
        int mest = lengde() - w; if (m <= mest || mest <= x) { glid(m); return; }
        // Siste stykke: siden ville stoppet der innholdet tar slutt, ofte midt i et avsnitt. Litt luft nederst gjør at den kan begynne på et helt.
        start = Integer.MAX_VALUE; begynnelse(l, 0, mest + d(ROM) + topp); int ny = start == Integer.MAX_VALUE ? mest : Math.min(m, start - d(ROM) - topp); if (ny > mest) { ViewGroup inn = innhold(); inn.setPadding(inn.getPaddingLeft(), inn.getPaddingTop(), inn.getPaddingRight(), inn.getPaddingBottom() + ny - mest); } rull.post(() -> glid(ny));
    }
    private int start;
    /** Det første avsnittet, bildet eller kortet som begynner her eller lenger nede. */
    private void begynnelse(ViewGroup g, int y, int fra) {
        for (int i = 0; i < g.getChildCount(); i++) { View v = g.getChildAt(i); if (v.getVisibility() != VISIBLE || v.getHeight() == 0 || v instanceof Space) continue; int t = y + v.getTop() + (v instanceof TextView ? ((TextView) v).getTotalPaddingTop() : 0); if (v instanceof ViewGroup && !v.isClickable() && ((ViewGroup) v).getChildCount() > 0) begynnelse((ViewGroup) v, t, fra); else if (t >= fra && t < start) start = t; }
    }
    /** Leter opp linjer, bilder og kort. Et kort som kan trykkes på, er én ting. */
    private void finn(ViewGroup g, int y, int sett) {
        for (int i = 0; i < g.getChildCount(); i++) {
            View v = g.getChildAt(i); int t = y + v.getTop(); if (v.getVisibility() != VISIBLE || v.getHeight() == 0 || v instanceof Space || y + v.getBottom() <= sett) continue;
            if (v instanceof TextView && ((TextView) v).getLayout() != null && !v.isClickable()) { android.text.Layout a = ((TextView) v).getLayout(); int p = t + ((TextView) v).getTotalPaddingTop(); for (int k = 0; k < a.getLineCount(); k++) if (p + a.getLineBottom(k) > sett) { if (p + a.getLineTop(k) < forste) { forste = p + a.getLineTop(k); forsteBunn = p + a.getLineBottom(k); avsnitt = p; hva = a.getText().subSequence(a.getLineStart(k), a.getLineEnd(k)); } break; } }
            else if (v instanceof ViewGroup && !v.isClickable() && ((ViewGroup) v).getChildCount() > 0) finn((ViewGroup) v, t, sett);
            else if (t < forste && y + v.getBottom() - sett - d(TONET - KANT) > v.getHeight() * REST) { forste = t; forsteBunn = y + v.getBottom(); avsnitt = -1; hva = v.getContentDescription() == null ? v.getClass().getSimpleName() : v.getContentDescription(); }
        }
    }
    /** Overskriften rett over det som skal øverst. */
    private void tittel(ViewGroup g, int y, int m) {
        for (int i = 0; i < g.getChildCount(); i++) { View v = g.getChildAt(i); int b = y + v.getBottom(); if (v.getVisibility() != VISIBLE) continue; if (v instanceof TextView) { if (v.isAccessibilityHeading() && b <= m + d(4) && m - b < d(70)) { overskrift = y + v.getTop() + ((TextView) v).getTotalPaddingTop(); hva = ((TextView) v).getText(); } } else if (v instanceof ViewGroup && !v.isClickable()) tittel((ViewGroup) v, y + v.getTop(), m); }
    }
    private static final int KORTEST_MS = 600, LENGST_MS = 950;
    /** Rolig start og rolig stopp, og litt lenger tid på lange flytt. */
    private void glid(int m) {
        m = Math.max(0, Math.min(m, lengde() - plass())); maal = m; if (gang != null) gang.cancel(); gang = ObjectAnimator.ofInt(rull, "scrollY", naa(), m); gang.setDuration(Math.max(KORTEST_MS, Math.min(LENGST_MS, 450 + Math.abs(m - naa()) * 3L / 4))); gang.setInterpolator(new android.view.animation.PathInterpolator(.4f, 0, .15f, 1)); gang.start();
    }
    private void igjen() {
        int x = gang != null && gang.isRunning() ? maal : naa(), w = plass(); ViewGroup l = innhold(); if (l == null) return;
        for (int i = 0; i < l.getChildCount(); i++) { View v = l.getChildAt(i); if (v.getLeft() < x + d(60)) continue; int m = v.getLeft() - w + d(120); til(m < d(60) ? 0 : m); return; } til(x - w * 7 / 10);
    }
    private int d(float v) { return MenyActivity.dp(getContext(), v); }

    /** Det tonede feltet med pilen. Til siden kan hele feltet trykkes på, nedover bare pilen, så det under fortsatt virker. */
    private final class Sone extends FrameLayout {
        private final View p; private final boolean frem; private boolean paa = true, drar, snudd; private float x0, y0;
        Sone(boolean frem) {
            super(Pil.this.getContext()); this.frem = frem; GradientDrawable g = new GradientDrawable(!bort ? GradientDrawable.Orientation.TOP_BOTTOM : frem ? GradientDrawable.Orientation.LEFT_RIGHT : GradientDrawable.Orientation.RIGHT_LEFT, new int[]{farge & 0xFFFFFF, farge & 0xFFFFFF | 0xE6000000}); setBackground(g);
            int blekk = lys ? Color.WHITE : MenyActivity.PLOMME, bunn = lys ? MenyActivity.PLOMME : Color.WHITE;
            if (bort) { ImageView i = new ImageView(getContext()); i.setImageResource(frem ? R.drawable.fram : R.drawable.tilbake); i.setImageTintList(android.content.res.ColorStateList.valueOf(blekk)); i.setScaleType(ImageView.ScaleType.FIT_CENTER); i.setPadding(d(24), d(24), d(24), d(24)); GradientDrawable s = new GradientDrawable(); s.setShape(GradientDrawable.OVAL); s.setColor(bunn); i.setBackground(s); p = i; }
            else { TextView b = MenyActivity.pille(getContext(), "", 32, 0); b.setTextColor(blekk); b.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(blekk)); b.setBackground(MenyActivity.flate(getContext(), bunn, 20)); b.setPadding(d(32), 0, d(26), 0); p = b; skilt(false); } p.setElevation(d(6));
            LayoutParams q = bort ? new LayoutParams(d(84), d(84), Gravity.CENTER_VERTICAL | (frem ? Gravity.END : Gravity.START)) : new LayoutParams(-2, d(76), Gravity.END | Gravity.BOTTOM); q.setMarginEnd(d(bort ? 18 : 10)); if (bort) q.setMarginStart(d(18)); else q.bottomMargin = d(14); addView(p, q);
            View t = bort ? this : p; t.setContentDescription(bort ? frem ? "Vis flere" : "Tilbake i raden" : "Bla ned"); t.setClickable(true); t.setFocusable(true); t.setOnClickListener(v -> { if (!paa) return; if (frem) videre(); else igjen(); }); t.setOnTouchListener(this::rort); setAlpha(0); paa = false; setVisibility(INVISIBLE);
        }
        void pil(int h) { LayoutParams q = (LayoutParams) p.getLayoutParams(); q.gravity = Gravity.TOP | (frem ? Gravity.END : Gravity.START); q.topMargin = (h - d(84)) / 2; p.setLayoutParams(q); }
        void snu(boolean s) { if (s == snudd) return; snudd = s; skilt(s); getBackground().setAlpha(s ? 0 : 255); }
        private void skilt(boolean opp) { TextView b = (TextView) p; b.setText(opp ? "Til toppen" : "Bla ned"); b.setContentDescription(b.getText()); b.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, opp ? R.drawable.opp : R.drawable.ned, 0); }
        void vis(boolean v) { if (v == paa) return; paa = v; animate().cancel(); if (v) setVisibility(VISIBLE); animate().alpha(v ? 1 : 0).setDuration(180).withEndAction(() -> { if (!paa) setVisibility(INVISIBLE); }); }
        private boolean rort(View v, MotionEvent e) {
            int a = e.getActionMasked(); if (a == MotionEvent.ACTION_DOWN) { drar = false; x0 = e.getRawX(); y0 = e.getRawY(); p.animate().scaleX(.9f).scaleY(.9f).setDuration(80); if (gang != null && !bort) gang.cancel(); }
            float av = bort ? Math.abs(e.getRawX() - x0) : Math.abs(e.getRawY() - y0); if (a == MotionEvent.ACTION_MOVE && !drar && av > ViewConfiguration.get(getContext()).getScaledTouchSlop()) { drar = true; if (gang != null) gang.cancel(); }
            MotionEvent f = MotionEvent.obtain(e); f.setLocation(e.getRawX(), e.getRawY()); if (a == MotionEvent.ACTION_DOWN || drar || a == MotionEvent.ACTION_CANCEL) rull.onTouchEvent(f); f.recycle();
            if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) { p.animate().scaleX(1).scaleY(1).setDuration(120); if (a == MotionEvent.ACTION_UP && !drar) v.performClick(); } return true;
        }
    }
}
