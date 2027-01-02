package no.willumsen.bestemormeny;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.view.animation.*;
import android.widget.*;
import java.util.*;

/**
 * Det som skjer før oppsummeringen: svarene telles opp ett og ett på mørk scene, og ryker poengrekorden, får den et eget nummer.
 * Et trykk hopper til oppsummeringen. Alt stopper når visningen tas bort, for eksempel når det ringer.
 */
final class QuizFinale extends FrameLayout {
    static final class Svar { final boolean rett, raskt; final int poeng, bonus; Svar(boolean rett, int poeng, int bonus) { this.rett = rett; this.poeng = poeng; this.bonus = bonus; raskt = bonus > 0; } }
    private static final int START = 700, HVERT = 540, BONUS_ETTER = 400, BONUS_TAR = 420, TELL = 300, PAUSE = 700, VIRVEL = 3080, AKKORD = 1640, REKORD_STAR = 6200, TONER = 8, BRA_DEL = 75, GULL = 0xFFFFD45E, FEIL = 0xFF7A5868;
    private final Side s; private final QuizLyd lyd; private final Handler hoved = new Handler(Looper.getMainLooper()); private final Runnable ferdig; private final List<Svar> svar; private final int for_; private final boolean rekord; private boolean slutt;
    private final TextView sum, under; private final List<TextView> prikker = new ArrayList<>(), tall = new ArrayList<>(), bonuser = new ArrayList<>(); private int naa;

    QuizFinale(Side s, QuizLyd lyd, List<Svar> svar, int forRekord, boolean rekord, Runnable ferdig) {
        super(s); this.s = s; this.lyd = lyd; this.svar = svar; for_ = forRekord; this.rekord = rekord; this.ferdig = ferdig; setBackgroundColor(MenyActivity.PLOMME); LinearLayout v = s.kol(); v.setGravity(Gravity.CENTER);
        sum = hvit("0", 170); sum.setIncludeFontPadding(false); sum.setFontFeatureSettings("tnum"); LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, -2); mp.setMargins(0, s.d(22), 0, s.d(22)); v.addView(sum, mp);
        LinearLayout rad = new LinearLayout(s); rad.setGravity(Gravity.CENTER); rad.setClipChildren(false); for (int i = 0; i < svar.size(); i++) { LinearLayout k = s.kol(); k.setGravity(Gravity.CENTER); k.setClipChildren(false); TextView p = hvit(String.valueOf(i + 1), 40), t = hvit("", 28); p.setBackground(MenyActivity.flate(s, 0x22FFFFFF, 46)); k.addView(p, new LinearLayout.LayoutParams(s.d(92), s.d(92))); k.addView(t, new LinearLayout.LayoutParams(-1, s.d(44))); TextView b = hvit("", 25); b.setTextColor(GULL); b.setSingleLine(); b.setAlpha(0); k.addView(b, new LinearLayout.LayoutParams(-1, s.d(38))); bonuser.add(b); LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(s.d(92), -2); kp.setMargins(s.d(9), 0, s.d(9), 0); rad.addView(k, kp); prikker.add(p); tall.add(t); } v.addView(rad);
        under = hvit("", 40); under.setAlpha(0); LinearLayout.LayoutParams up = new LinearLayout.LayoutParams(-1, s.d(70)); up.topMargin = s.d(10); v.addView(under, up); v.setClipChildren(false); addView(v, new LayoutParams(-1, -1)); setOnClickListener(x -> avslutt()); setContentDescription("Poengene telles opp");
    }
    private TextView hvit(String t, int st) { TextView x = s.tekst(t, st); x.setTextColor(0xFFFFFFFF); x.setGravity(Gravity.CENTER); return x; }
    private void om(long ms, Runnable r) { hoved.postDelayed(() -> { if (!slutt && isAttachedToWindow()) r.run(); }, ms); }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); start(); } @Override protected void onDetachedFromWindow() { slutt = true; hoved.removeCallbacksAndMessages(null); super.onDetachedFromWindow(); }
    private void avslutt() { if (slutt) return; slutt = true; hoved.removeCallbacksAndMessages(null); lyd.stille(); ferdig.run(); }

    private void start() {
        int rette = 0, raske = 0; long t = START; for (int i = 0; i < svar.size(); i++) { Svar a = svar.get(i); int nr = i, tone = a.rett ? Math.min(TONER, ++rette) : 0; om(t, () -> vis(nr, a, tone)); if (a.raskt) { raske++; om(t + BONUS_ETTER, () -> bonus(nr, a)); t += BONUS_TAR; } t += HVERT; }
        int r = rette, k = raske; t += 200; om(t, () -> { under.setText(r + " av " + svar.size() + " riktige" + (k > 0 ? "  ·  ⚡ " + k + (k == 1 ? " raskt svar" : " raske svar") : "")); under.setTranslationY(s.d(30)); under.animate().alpha(1).translationY(0).setDuration(350).start(); }); t += PAUSE;
        if (rekord) { om(t, () -> { lyd.effekt("virvel"); sum.setTextColor(GULL); sum.animate().scaleX(1.35f).scaleY(1.35f).setDuration(VIRVEL).setInterpolator(new AccelerateInterpolator()).start(); skjelv(); }); om(t + VIRVEL, this::jubel); om(t + VIRVEL + REKORD_STAR, this::avslutt); }
        else om(t + PAUSE, () -> { slutt = true; ferdig.run(); });
    }
    private void vis(int i, Svar a, int tone) {
        TextView p = prikker.get(i), t = tall.get(i); p.setText(a.rett ? "✓" : "✗"); p.setTextSize(50); android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setShape(android.graphics.drawable.GradientDrawable.OVAL); g.setColor(a.rett ? Side.GRONN : FEIL); p.setBackground(g); p.setScaleX(.2f); p.setScaleY(.2f); p.animate().scaleX(1).scaleY(1).setDuration(420).setInterpolator(new OvershootInterpolator(3)).start();
        if (a.rett) { lyd.effekt("opp" + tone); t.setText("+" + a.poeng); } else lyd.effekt("feil", .5f); tell(a.poeng);
    }
    /** Bonusen for et raskt svar kommer for seg, med gullkant, egen klang og et nytt hopp i summen. */
    private void bonus(int i, Svar a) { TextView p = prikker.get(i), b = bonuser.get(i); ((android.graphics.drawable.GradientDrawable) p.getBackground()).setStroke(s.d(6), GULL); b.setText("⚡ +" + a.bonus); b.setAlpha(1); hopp(b, .2f); hopp(p, 1.18f); lyd.effekt("bonus"); tell(a.bonus); }
    private void tell(int mer) {
        int fra = naa, til = naa += mer; if (til == fra) return;
        ValueAnimator v = ValueAnimator.ofInt(fra, til); v.setDuration(TELL); v.addUpdateListener(x -> { int n = (int) x.getAnimatedValue(); sum.setText(String.valueOf(n)); }); v.start();
    }
    private void skjelv() { ValueAnimator v = ValueAnimator.ofFloat(0, 1); v.setDuration(VIRVEL); v.addUpdateListener(x -> { float f = (float) x.getAnimatedValue(); sum.setTranslationX((float) Math.sin(f * 190) * s.d(7) * f * f); }); v.start(); }

    /** Gullskjermen vokser fram fra midten på det første messingslaget. */
    private void jubel() {
        lyd.effekt("finale"); lyd.dunk(true); FrameLayout g = new FrameLayout(s); g.setBackgroundColor(GULL); g.addView(new Straler(s), new LayoutParams(-1, -1)); LinearLayout v = s.kol(); v.setGravity(Gravity.CENTER); TextView o = midt("Ny poengrekord!", 84), n = midt(String.valueOf(naa), 230), f = midt("Forrige rekord var " + for_ + " poeng", 40); n.setIncludeFontPadding(false); n.setTextColor(0xFFC8321F); for (TextView x : new TextView[]{o, n, f}) v.addView(x); g.addView(v, new LayoutParams(-1, -1)); addView(g, new LayoutParams(-1, -1));
        int x = getWidth() / 2, y = getHeight() / 2; g.post(() -> { if (g.isAttachedToWindow()) ViewAnimationUtils.createCircularReveal(g, x, y, 0, (float) Math.hypot(x, y)).setDuration(520).start(); }); f.setAlpha(0); hopp(n, .4f); om(AKKORD, () -> { hopp(n, .7f); hopp(o, .85f); g.addView(new KryssordActivity.Konfetti(s), 1, new LayoutParams(-1, -1)); }); om(AKKORD + 900, () -> f.animate().alpha(1).setDuration(400).start()); om(AKKORD + 1500, () -> g.addView(new KryssordActivity.Konfetti(s), 1, new LayoutParams(-1, -1)));
    }
    private TextView midt(String t, int st) { TextView x = s.tekst(t, st); x.setGravity(Gravity.CENTER); return x; }
    static void hopp(View v, float fra) { v.animate().cancel(); v.setScaleX(fra); v.setScaleY(fra); v.animate().scaleX(1).scaleY(1).setDuration(650).setInterpolator(new OvershootInterpolator(3)).start(); }
    static boolean bra(int rette, int av) { return rette * 100 >= av * BRA_DEL; }

    /** Solstråler som går sakte rundt bak rekorden. */
    private static final class Straler extends View {
        private static final int ANTALL = 14; private static final float GRADER_I_SEKUNDET = 9; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final Path sti = new Path(); private final long fra = SystemClock.uptimeMillis(); Straler(Context c) { super(c); p.setColor(0x55FFFFFF); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
        @Override protected void onSizeChanged(int w, int h, int a, int b) { sti.rewind(); float r = (float) Math.hypot(w, h); for (int i = 0; i < ANTALL; i++) { double v = 2 * Math.PI * i / ANTALL, d = Math.PI / ANTALL / 2; sti.moveTo(0, 0); sti.lineTo((float) Math.cos(v - d) * r, (float) Math.sin(v - d) * r); sti.lineTo((float) Math.cos(v + d) * r, (float) Math.sin(v + d) * r); sti.close(); } }
        @Override protected void onDraw(Canvas c) { c.translate(getWidth() / 2f, getHeight() / 2f); c.rotate((SystemClock.uptimeMillis() - fra) / 1000f * GRADER_I_SEKUNDET); c.drawPath(sti, p); postInvalidateOnAnimation(); }
    }
}
