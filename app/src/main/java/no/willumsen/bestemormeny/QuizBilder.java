package no.willumsen.bestemormeny;

import android.animation.*;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.view.animation.LinearInterpolator;
import java.util.*;
import org.json.*;

/** Det som tegnes i quizen: kart å trykke på, land som tegner seg selv, platespilleren og lydbølgen. */
final class QuizBilder {
    private QuizBilder() { }
    static final int LAND = 0xFFE5BFA9, VALGT = MenyActivity.PLOMME, RETT = Side.GRONN, GAL = 0xFFB3261E; private static final int BAK = 0xFFFFF3E8;

    /** Leser de enkle stiene fra verktoy/quiz: M x yL x y…Z. */
    static Path sti(String d) {
        Path p = new Path(); for (String del : d.split("Z")) { if (del.isEmpty()) continue; String[] q = del.substring(1).split("L"); for (int i = 0; i < q.length; i++) { int m = q[i].indexOf(' '); float x = Float.parseFloat(q[i].substring(0, m)), y = Float.parseFloat(q[i].substring(m + 1)); if (i == 0) p.moveTo(x, y); else p.lineTo(x, y); } p.close(); } return p;
    }

    /** Kart i én farge. Norge er uten grenser, så det ikke røper noe. Delene lyser opp etterpå. */
    static final class Kart extends View {
        interface Trykk { void paa(String del, float x, float y); }
        private static final float[] NAER = {0, 10, 20, 32, 46, 62, 80} /* bommer hun litt, gjelder det nærmeste */; private static final int RETNINGER = 24; private final Map<String, Path> deler = new LinkedHashMap<>(); private final Map<String, Region> treff = new HashMap<>(); private final Map<String, Integer> farger = new HashMap<>(); private final float b, h; final float kmPrPunkt;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), strek = new Paint(Paint.ANTI_ALIAS_FLAG), skrift = new Paint(Paint.ANTI_ALIAS_FLAG); private final Paint glatt = new Paint(Paint.FILTER_BITMAP_FLAG); private final Matrix m = new Matrix(), inv = new Matrix(); private float skala = 1; private float[] her, der; private String navn = ""; Trykk trykk; boolean grenser; Bitmap bilde; /* ligger under delene, som da bare synes når de er farget */ private static final int GJENNOM = 0x99000000; private final int plass; private float framdrift = 1;
        Kart(Context c, JSONObject o, int plass) throws JSONException {
            super(c); this.plass = plass; b = (float) o.getDouble("b"); h = (float) o.getDouble("h"); kmPrPunkt = (float) o.optDouble("kmpx", 0); JSONObject d = o.getJSONObject("deler"); for (Iterator<String> i = d.keys(); i.hasNext(); ) { String k = i.next(); Path s = sti(d.getString(k)); deler.put(k, s); Region r = new Region(); r.setPath(s, new Region(-50, -50, (int) b + 50, (int) h + 50)); treff.put(k, r); }
            strek.setStyle(Paint.Style.STROKE); strek.setStrokeCap(Paint.Cap.ROUND); skrift.setTypeface(MenyActivity.skrift(c)); setContentDescription("Kart");
        }
        @Override protected void onSizeChanged(int w, int hh, int a, int c) { skala = Math.min(w / b, hh / h); m.setScale(skala, skala); float fri = w - b * skala; m.postTranslate(plass == Gravity.LEFT ? 0 : plass == Gravity.RIGHT ? fri : fri / 2, (hh - h * skala) / 2); m.invert(inv); }
        void farg(String del, int farge) { farger.put(del, farge); invalidate(); }
        void merk(float x, float y) { her = new float[]{x, y}; invalidate(); }
        void vis(float x, float y, String n) { der = new float[]{x, y}; navn = n; ValueAnimator a = ValueAnimator.ofFloat(0, 1); a.setDuration(900); a.addUpdateListener(v -> { framdrift = (float) v.getAnimatedValue(); invalidate(); }); a.start(); }
        /** Hvor på kartet delen ligger, fra 0 (venstre) til 1. */
        float vannrett(String del) { Path s = deler.get(del); if (s == null) return .5f; RectF r = new RectF(); s.computeBounds(r, true); return r.centerX() / b; }
        private String del(float x, float y) { float pr = getResources().getDisplayMetrics().density / skala; for (float n : NAER) for (int i = 0; i < (n == 0 ? 1 : RETNINGER); i++) { double v = 2 * Math.PI * i / RETNINGER; int px = Math.round(x + (float) Math.cos(v) * n * pr), py = Math.round(y + (float) Math.sin(v) * n * pr); for (Map.Entry<String, Region> e : treff.entrySet()) if (e.getValue().contains(px, py)) return e.getKey(); } return null; }
        @Override public boolean onTouchEvent(MotionEvent e) { if (trykk == null) return false; if (e.getAction() == MotionEvent.ACTION_UP) { float[] q = {e.getX(), e.getY()}; inv.mapPoints(q); performClick(); if (q[0] >= 0 && q[1] >= 0 && q[0] <= b && q[1] <= h) trykk.paa(del(q[0], q[1]), q[0], q[1]); } return true; }
        @Override public boolean performClick() { super.performClick(); return true; }
        @Override protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density / skala; c.save(); c.concat(m); if (bilde != null) c.drawBitmap(bilde, null, new RectF(0, 0, b, h), glatt); strek.setStrokeWidth(1.2f * d); for (Map.Entry<String, Path> e : deler.entrySet()) { if (bilde != null && !farger.containsKey(e.getKey())) continue; int f = farger.getOrDefault(e.getKey(), LAND); if (bilde != null) f = f & 0xFFFFFF | GJENNOM; p.setColor(f); strek.setColor(grenser ? BAK : f); strek.setPathEffect(null); c.drawPath(e.getValue(), p); c.drawPath(e.getValue(), strek); }
            if (her != null && der != null) { strek.setColor(VALGT); strek.setStrokeWidth(4 * d); strek.setPathEffect(new DashPathEffect(new float[]{9 * d, 9 * d}, 0)); c.drawLine(her[0], her[1], her[0] + (der[0] - her[0]) * framdrift, her[1] + (der[1] - her[1]) * framdrift, strek); }
            if (der != null && framdrift > .95f) { punkt(c, der, RETT, 14 * d); skrift.setTextSize(30 * d); float x = der[0] + 22 * d, y = der[1] + 10 * d; if (x + skrift.measureText(navn) > b) x = der[0] - 22 * d - skrift.measureText(navn); skrift.setStyle(Paint.Style.STROKE); skrift.setStrokeWidth(8 * d); skrift.setColor(BAK); c.drawText(navn, x, y, skrift); skrift.setStyle(Paint.Style.FILL); skrift.setColor(RETT); c.drawText(navn, x, y, skrift); }
            if (her != null) punkt(c, her, VALGT, 11 * d); c.restore();
        }
        private void punkt(Canvas c, float[] q, int farge, float r) { p.setColor(0xFFFFFFFF); c.drawCircle(q[0], q[1], r * 1.3f, p); p.setColor(farge); c.drawCircle(q[0], q[1], r, p); }
    }

    /** Landet tegnes strek for strek, og fylles til slutt. */
    static final class Form extends View {
        private static final long TEGN_MS = 3200; private final Path hel; private final float b, h; private final Paint fyll = new Paint(Paint.ANTI_ALIAS_FLAG), strek = new Paint(Paint.ANTI_ALIAS_FLAG); private final ValueAnimator a = ValueAnimator.ofFloat(0, 1); private final List<PathMeasure> biter = new ArrayList<>(); private final Path bit = new Path();
        Form(Context c, JSONObject o) throws JSONException { super(c); b = (float) o.getDouble("b"); h = (float) o.getDouble("h"); hel = sti(o.getString("d")); PathMeasure q = new PathMeasure(hel, false); do { Path enkel = new Path(); q.getSegment(0, q.getLength(), enkel, true); biter.add(new PathMeasure(enkel, false)); } while (q.nextContour()); strek.setStyle(Paint.Style.STROKE); strek.setColor(MenyActivity.KORALL); strek.setStrokeJoin(Paint.Join.ROUND); fyll.setColor(0xFFFFD9CF); a.setDuration(TEGN_MS); a.addUpdateListener(v -> invalidate()); }
        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); a.start(); } @Override protected void onDetachedFromWindow() { a.cancel(); super.onDetachedFromWindow(); }
        @Override protected void onDraw(Canvas c) { float s = Math.min(getWidth() / b, getHeight() / h) * .94f, t = (float) a.getAnimatedValue(); c.translate((getWidth() - b * s) / 2, (getHeight() - h * s) / 2); c.scale(s, s); strek.setStrokeWidth(4 * getResources().getDisplayMetrics().density / s); fyll.setAlpha((int) (255 * Math.max(0, (t - .75f) * 4))); c.drawPath(hel, fyll); for (PathMeasure q : biter) { bit.rewind(); q.getSegment(0, q.getLength() * Math.min(1, t * 1.15f), bit, true); c.drawPath(bit, strek); } }
    }

    /** Plata snurrer så lenge låta går. Poengklokka er bygd rundt den, med tallet på etiketten. Naturlyder får en stor lydbølge uten plate. */
    static final class Lyd extends View implements Teller {
        private static final int SPOR = 9, SOYLER = 13; private final boolean plate; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), k = new Paint(Paint.ANTI_ALIAS_FLAG); private final RectF o = new RectF(); private final ValueAnimator a = ValueAnimator.ofFloat(0, 360); private boolean gar; private final int maks, hast; private int n; private float puls = 1;
        /** maks 0 gir bare plata, uten klokke. */
        Lyd(Context c, boolean plate, int maks, int hast) { super(c); this.plate = plate; this.maks = n = maks; this.hast = hast; p.setTypeface(MenyActivity.skrift(c)); p.setTextAlign(Paint.Align.CENTER); p.setFontFeatureSettings("tnum"); k.setStyle(Paint.Style.STROKE); k.setStrokeCap(Paint.Cap.BUTT); a.setDuration(3000); a.setRepeatCount(ValueAnimator.INFINITE); a.setInterpolator(new LinearInterpolator()); a.addUpdateListener(v -> invalidate()); setContentDescription(maks > 0 ? "Poeng for dette spørsmålet" : "Plate"); }
        void gar(boolean ja) { gar = ja; if (ja) a.start(); else a.cancel(); invalidate(); } @Override protected void onDetachedFromWindow() { a.cancel(); super.onDetachedFromWindow(); }
        @Override public int poeng() { return n; } @Override public void sett(int n) { this.n = n; if (n <= hast && n > 0) { ValueAnimator v = ValueAnimator.ofFloat(1.25f, 1); v.setDuration(300); v.addUpdateListener(x -> { puls = (float) x.getAnimatedValue(); invalidate(); }); v.start(); } invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float x = getWidth() / 2f, y = getHeight() / 2f, full = Math.min(x, y) * .95f, t = full * .065f, r = maks > 0 ? full - t * 2.1f : full * .9f, v = gar ? (float) a.getAnimatedValue() : 0; if (maks > 0) { k.setStrokeWidth(t); o.set(x - full + t / 2, y - full + t / 2, x + full - t / 2, y + full - t / 2); ring(c, k, o, n, maks, hast, 0xFFEADBD0); }
            p.setStyle(Paint.Style.FILL); if (plate) { p.setColor(MenyActivity.PLOMME); c.drawCircle(x, y, r, p); } c.save(); if (plate) { c.rotate(v, x, y); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(r * .012f); p.setColor(0x33FFFFFF); for (int i = 0; i < SPOR; i++) c.drawCircle(x, y, r * (.5f + i * .055f), p); p.setStrokeWidth(r * .05f); p.setColor(0x22FFFFFF); o.set(x - r * .75f, y - r * .75f, x + r * .75f, y + r * .75f); c.drawArc(o, 20, 35, false, p); c.drawArc(o, 200, 35, false, p); }
            else { float b = r * 1.82f / (SOYLER * 1.75f); p.setColor(0xFFFF9C8C); for (int i = 0; i < SOYLER; i++) { float fra = i - (SOYLER - 1) / 2f, topp = (float) Math.sqrt(Math.max(.05, 1 - Math.pow(fra / (SOYLER / 2f + .3f), 2))) * r * .86f, h = topp * (gar ? (float) (.3 + .7 * Math.abs(Math.sin(Math.toRadians(v * (1 + i % 3) + i * 47)))) : .22f), l = x + fra * b * 1.75f; c.drawRoundRect(l - b / 2, y - h, l + b / 2, y + h, b / 2, b / 2, p); } }
            c.restore(); p.setStyle(Paint.Style.FILL); p.setColor(maks > 0 && n == 0 ? 0xFF9B8590 : maks > 0 && n <= hast ? 0xFFB3261E : MenyActivity.KORALL); if (plate || maks > 0) c.drawCircle(x, y, r * .42f, p); p.setColor(0xFFFFFFFF); if (maks == 0) { if (!plate) return; p.setTextSize(r * .42f); c.drawText("♪", x, y + r * .15f, p); return; } p.setTextSize(r * .44f * puls); c.drawText(String.valueOf(n), x, y + r * .1f, p); p.setTextSize(r * .16f); c.drawText("poeng", x, y + r * .28f, p);
        }
    }

    /** Noe som viser hva svaret er verdt akkurat nå. */
    interface Teller { int poeng(); void sett(int n); }
    private static int farge(int n, int maks, int hast) { return n <= hast ? 0xFFB3261E : n < maks / 2f ? 0xFFF2A93B : Side.GRONN; }
    private static void ring(Canvas c, Paint p, RectF o, int n, int maks, int hast, int tom) { float bit = 360f / maks, luft = .3f; for (int i = 0; i < maks; i++) { p.setColor(i < n ? farge(n, maks, hast) : tom); c.drawArc(o, -90 + i * bit + bit * luft / 2, bit * (1 - luft), false, p); } }

    /** Poengklokka: ett poeng er ett sekund og én bit av ringen. Den går ikke av seg selv, men får hvert tall fra siden, samtidig med tikket. */
    static final class Klokke extends View implements Teller {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), skrift = new Paint(Paint.ANTI_ALIAS_FLAG); private final RectF o = new RectF(); private final int maks, hast; private int n;
        Klokke(Context c, int maks, int hast) { super(c); this.maks = n = maks; this.hast = hast; p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.BUTT); skrift.setTypeface(MenyActivity.skrift(c)); skrift.setTextAlign(Paint.Align.CENTER); skrift.setFontFeatureSettings("tnum"); setContentDescription("Poeng for dette spørsmålet"); }
        @Override public int poeng() { return n; } @Override public void sett(int n) { this.n = n; invalidate(); if (n <= hast && n > 0) { animate().cancel(); setScaleX(1.1f); setScaleY(1.1f); animate().scaleX(1).scaleY(1).setDuration(300).start(); } }
        @Override protected void onDraw(Canvas c) {
            float d = Math.min(getWidth(), getHeight()), x = getWidth() / 2f, y = getHeight() / 2f, t = d * .07f, r = d / 2 - t; p.setStrokeWidth(t); o.set(x - r, y - r, x + r, y + r);
            ring(c, p, o, n, maks, hast, 0xFFEFE2D8);
            skrift.setColor(n == 0 ? 0xFF9B8590 : n <= hast ? 0xFFB3261E : MenyActivity.PLOMME); skrift.setTextSize(d * .42f); c.drawText(String.valueOf(n), x, y + d * .1f, skrift); skrift.setTextSize(d * .17f); c.drawText("poeng", x, y + d * .28f, skrift);
        }
    }

    /** Rød glød langs kanten, ett slag for hvert tikk. */
    static final class Kant extends View {
        private static final int BREDDE = 90; private final Paint p = new Paint(); Kant(Context c) { super(c); setAlpha(0); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
        void slag() { animate().cancel(); setAlpha(.85f); animate().alpha(.12f).setDuration(800).start(); } void bort() { animate().cancel(); animate().alpha(0).setDuration(250).start(); }
        @Override public boolean hasOverlappingRendering() { return false; }
        @Override protected void onDraw(Canvas c) { float b = BREDDE * getResources().getDisplayMetrics().density, w = getWidth(), h = getHeight(); int f = 0xAAFF6B57, n = 0x00FF6B57; float[][] k = {{0, 0, 0, b, 0, 0, w, b}, {0, h, 0, h - b, 0, h - b, w, h}, {0, 0, b, 0, 0, 0, b, h}, {w, 0, w - b, 0, w - b, 0, w, h}}; for (float[] q : k) { p.setShader(new LinearGradient(q[0], q[1], q[2], q[3], f, n, Shader.TileMode.CLAMP)); c.drawRect(q[4], q[5], q[6], q[7], p); } }
    }

    /** Runden som én rolig ring i én farge: hvor stor del som var riktig. Åpen nederst, der rekorden står. */
    static final class Runde extends View {
        private static final float APEN = 84; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), skive = new Paint(Paint.ANTI_ALIAS_FLAG); private final RectF o = new RectF(); private final float andel; private float del = 1;
        Runde(Context c, float andel) { super(c); this.andel = andel; p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); skive.setColor(0xFFFFFFFF); float d = c.getResources().getDisplayMetrics().density; skive.setShadowLayer(18 * d, 0, 5 * d, 0x33B08060); setLayerType(LAYER_TYPE_SOFTWARE, null); }
        void tegnInn(long ms) { ValueAnimator a = ValueAnimator.ofFloat(0, 1); a.setDuration(ms); a.setInterpolator(new android.view.animation.DecelerateInterpolator(2)); a.addUpdateListener(v -> { del = (float) v.getAnimatedValue(); invalidate(); }); a.start(); }
        @Override protected void onDraw(Canvas c) { float d = Math.min(getWidth(), getHeight()), x = getWidth() / 2f, y = getHeight() / 2f, t = d * .05f, ytre = d * .46f, r = ytre - t * .9f, fra = 90 + APEN / 2, hel = 360 - APEN; c.drawCircle(x, y, ytre, skive); p.setStrokeWidth(t); o.set(x - r, y - r, x + r, y + r); p.setColor(0xFFF1E4DA); c.drawArc(o, fra, hel, false, p); p.setColor(Side.GRONN); if (andel * del > 0) c.drawArc(o, fra, hel * andel * del, false, p); }
    }

    /** Ringen rundt et merke: hvor langt det er til neste trinn. */
    static final class Ring extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private float del; Ring(Context c, float del) { super(c); this.del = del; p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); }
        void fra(float start, long vent) { float slutt = del; del = start; ValueAnimator a = ValueAnimator.ofFloat(start, slutt); a.setStartDelay(vent); a.setDuration(900); a.addUpdateListener(v -> { del = (float) v.getAnimatedValue(); invalidate(); }); a.start(); }
        @Override protected void onDraw(Canvas c) { float d = Math.min(getWidth(), getHeight()), t = d * .05f, x = getWidth() / 2f, y = getHeight() / 2f, r = d / 2 - t; p.setStrokeWidth(t); p.setColor(0xFFEFE2D8); c.drawCircle(x, y, r, p); p.setColor(MenyActivity.KORALL); if (del > 0) c.drawArc(x - r, y - r, x + r, y + r, -90, 360 * Math.min(1, del), false, p); }
    }
}
