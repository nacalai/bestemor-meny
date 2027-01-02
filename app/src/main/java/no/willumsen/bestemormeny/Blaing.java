package no.willumsen.bestemormeny;

import android.animation.*;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import java.util.*;

/**
 * Sider hun blar i som i en avis. Arket brettes over til venstre og følger fingeren, og glir videre eller rolig tilbake når hun slipper.
 * Siden før og siden etter er alltid laget på forhånd. Sidene er vanlige views som klippes når de tegnes, så bilder kan komme underveis.
 */
final class Blaing extends FrameLayout {
    interface Kilde { int antall(); View side(int n); void framme(int n); }
    /** Bretten: hvor skrått den står midtveis, og hvor langt utenfor kanten den begynner og slutter. */
    private static final float SKRAA = .13f, FRA = 1.04f, VEI = 1.12f;
    /** Hvor mye av bredden fingeren må dra for hele bladet, og når et halvt blad regnes som bladd. */
    private static final float DRAG = .8f, NOK = .3f, KAST = .5f; private static final int KORTEST_MS = 260, LENGST_MS = 850, KNAPP_MS = 900;
    private final Kilde kilde; private final TreeMap<Integer, View> sider = new TreeMap<>(); private final int slop; private int naa;
    private int retning, over = -1; private float v, ned, nedY, fra; private boolean drar; private VelocityTracker fart; private ValueAnimator gang;
    private final Path holdt = new Path(), vekk = new Path(), flik = new Path(); private final Paint papir = new Paint(Paint.ANTI_ALIAS_FLAG), buet = new Paint(Paint.ANTI_ALIAS_FLAG), skygge = new Paint(Paint.ANTI_ALIAS_FLAG), kant = new Paint(Paint.ANTI_ALIAS_FLAG); private final Matrix plass = new Matrix();
    private final float[] hjorner = new float[8], sh = new float[4]; private float nx, ny, px, py;

    Blaing(Context c, int start, Kilde k) {
        super(c); kilde = k; naa = Math.max(0, Math.min(start, k.antall() - 1)); slop = ViewConfiguration.get(c).getScaledTouchSlop(); papir.setColor(0xFFF6E7DA); kant.setStyle(Paint.Style.STROKE); kant.setStrokeWidth(d(1.5f)); kant.setColor(0x223B1F2B);
        buet.setShader(new LinearGradient(0, 0, d(260), 0, new int[]{0x403B1F2B, 0xA0FFFFFF, 0x10FFFFFF, 0x0A3B1F2B}, new float[]{0, .18f, .5f, 1}, Shader.TileMode.CLAMP)); skygge.setShader(new LinearGradient(0, 0, d(150), 0, new int[]{0x703B1F2B, 0x263B1F2B, 0}, new float[]{0, .27f, 1}, Shader.TileMode.CLAMP)); klargjor();
    }
    private int d(float x) { return MenyActivity.dp(getContext(), x); }
    int side() { return naa; }
    boolean kan(int r) { int n = naa + r; return n >= 0 && n < kilde.antall(); }

    /** Lager naboene og kaster resten. Den første siden ligger alltid øverst i bunken. */
    private void klargjor() {
        for (Iterator<Map.Entry<Integer, View>> i = sider.entrySet().iterator(); i.hasNext(); ) { Map.Entry<Integer, View> e = i.next(); if (Math.abs(e.getKey() - naa) > 1) { removeView(e.getValue()); i.remove(); } }
        for (int n = naa - 1; n <= naa + 1; n++) if (n >= 0 && n < kilde.antall() && !sider.containsKey(n)) { View s = kilde.side(n); addView(s, sider.tailMap(n).size(), new LayoutParams(-1, -1)); sider.put(n, s); }
        synlig();
    }
    private void synlig() { for (Map.Entry<Integer, View> e : sider.entrySet()) { int n = e.getKey(); e.getValue().setVisibility(over < 0 ? n == naa ? VISIBLE : INVISIBLE : n == over || n == over + 1 ? VISIBLE : INVISIBLE); } }

    // --- bladingen. v er 0 når det øverste arket ligger flatt, og 1 når det er bladd bort.
    private boolean start(int r) { if (!kan(r)) return false; retning = r; over = r > 0 ? naa : naa - 1; sett(r > 0 ? 0 : 1); synlig(); return true; }
    private void sett(float x) { v = Math.max(0, Math.min(1, x)); invalidate(); }
    private void ferdig() { if (over < 0) return; int ny = v > .5f ? over + 1 : over; over = -1; boolean flyttet = ny != naa; naa = ny; if (flyttet) { klargjor(); kilde.framme(naa); } else synlig(); invalidate(); }
    private void glid(float til, int ms, TimeInterpolator gli) {
        gang = ValueAnimator.ofFloat(v, til); gang.setDuration(ms); gang.setInterpolator(gli); gang.addUpdateListener(a -> sett((float) a.getAnimatedValue())); gang.addListener(new AnimatorListenerAdapter() { @Override public void onAnimationEnd(Animator a) { gang = null; ferdig(); } }); gang.start();
    }
    /** Knappene. Trykker hun igjen mens arket er i lufta, legges det på plass først. */
    void bla(int r) { if (drar) return; if (gang != null) gang.end(); if (start(r)) glid(r > 0 ? 1 : 0, KNAPP_MS, new PathInterpolator(.45f, .05f, .2f, 1)); }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        if (gang != null) return true; if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { nytt(e); return false; } if (e.getActionMasked() == MotionEvent.ACTION_MOVE) return begynn(e); return false;
    }
    private void nytt(MotionEvent e) { ned = e.getX(); nedY = e.getY(); drar = false; if (fart != null) fart.recycle(); fart = VelocityTracker.obtain(); fart.addMovement(e); }
    private boolean begynn(MotionEvent e) { if (drar) return true; float dx = ned - e.getX(); if (fart == null || Math.abs(dx) < slop || Math.abs(dx) < Math.abs(nedY - e.getY())) return false; if (!start(dx > 0 ? 1 : -1)) return false; fra = e.getX(); drar = true; return true; }
    @Override public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked(); if (a == MotionEvent.ACTION_DOWN) { if (gang == null) nytt(e); return true; } if (fart == null || gang != null) return true; fart.addMovement(e);
        if (a == MotionEvent.ACTION_MOVE) { if (begynn(e)) sett((retning > 0 ? 0 : 1) + (fra - e.getX()) / (getWidth() * DRAG)); }
        else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            fart.computeCurrentVelocity(1000); float f = -fart.getXVelocity() / (getWidth() * DRAG); fart.recycle(); fart = null; if (!drar) return true; drar = false;
            float til = a == MotionEvent.ACTION_CANCEL ? retning > 0 ? 0 : 1 : f > KAST ? 1 : f < -KAST ? 0 : retning > 0 ? v > NOK ? 1 : 0 : v < 1 - NOK ? 0 : 1; glid(til, (int) Math.max(KORTEST_MS, Math.min(LENGST_MS, Math.abs(til - v) * 950)), new PathInterpolator(.15f, .5f, .25f, 1));
        }
        return true;
    }
    @Override protected void onDetachedFromWindow() { if (gang != null) { gang.removeAllListeners(); gang.cancel(); gang = null; } drar = false; if (fart != null) { fart.recycle(); fart = null; } super.onDetachedFromWindow(); }

    // --- tegningen
    /** Regner ut brettelinja, og deler arket i det som ligger igjen og det som er løftet. Baksiden er den løftede delen speilet over linja. */
    private void brett() {
        float w = getWidth(), h = getHeight(), a = (float) Math.sin(Math.PI * Math.min(1, v * 1.15f)) * SKRAA; nx = (float) Math.cos(a); ny = (float) Math.sin(a); px = w * (FRA - v * VEI); py = h / 2;
        hjorner[0] = 0; hjorner[1] = 0; hjorner[2] = w; hjorner[3] = 0; hjorner[4] = w; hjorner[5] = h; hjorner[6] = 0; hjorner[7] = h; for (int i = 0; i < 4; i++) sh[i] = nx * (hjorner[2 * i] - px) + ny * (hjorner[2 * i + 1] - py);
        del(holdt, -1, false); del(vekk, 1, false); del(flik, 1, true); plass.setRotate((float) Math.toDegrees(a)); plass.postTranslate(px, py); skygge.getShader().setLocalMatrix(plass); plass.setRotate((float) Math.toDegrees(a) + 180); plass.postTranslate(px, py); buet.getShader().setLocalMatrix(plass);
    }
    private void del(Path ut, int tegn, boolean speil) {
        ut.rewind(); boolean forste = true;
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4; float s = sh[i] * tegn, t = sh[j] * tegn; if (s >= 0) { punkt(ut, hjorner[2 * i], hjorner[2 * i + 1], speil ? sh[i] : 0, forste); forste = false; }
            if (s >= 0 != t >= 0) { float k = s / (s - t); punkt(ut, hjorner[2 * i] + (hjorner[2 * j] - hjorner[2 * i]) * k, hjorner[2 * i + 1] + (hjorner[2 * j + 1] - hjorner[2 * i + 1]) * k, 0, forste); forste = false; }
        }
        if (!forste) ut.close();
    }
    private void punkt(Path p, float x, float y, float s, boolean forste) { x -= 2 * s * nx; y -= 2 * s * ny; if (forste) p.moveTo(x, y); else p.lineTo(x, y); }
    @Override protected void dispatchDraw(Canvas c) {
        if (over >= 0) brett(); super.dispatchDraw(c); if (over < 0 || vekk.isEmpty()) return;
        skygge.setAlpha(Math.round(255 * Math.min(1, (1 - v) * 3) * Math.min(1, v * 8))); c.drawPath(vekk, skygge); c.drawPath(flik, papir); c.drawPath(flik, buet); c.drawPath(flik, kant);
    }
    @Override protected boolean drawChild(Canvas c, View s, long tid) { if (over < 0 || s != sider.get(over)) return super.drawChild(c, s, tid); int n = c.save(); c.clipPath(holdt); boolean mer = super.drawChild(c, s, tid); c.restoreToCount(n); return mer; }
}
