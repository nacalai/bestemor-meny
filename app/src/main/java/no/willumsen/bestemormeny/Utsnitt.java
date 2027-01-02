package no.willumsen.bestemormeny;

import android.content.Context;
import android.graphics.*;
import android.media.FaceDetector;
import android.widget.ImageView;
import java.util.*;

/** Bilde som fyller feltet sitt. Er det et ansikt i et høyt bilde, legges utsnittet rundt det. Ellers vises øvre del. */
final class Utsnitt extends ImageView {
    private Bitmap b; float liggende = .4f; /** Legger utsnittet rundt ansiktene også når det kuttes på sidene. */ boolean folgAnsikt; /** Hvor høyt i feltet ansiktene skal ligge. */ float ansiktsplass = .5f;
    Utsnitt(Context c) { super(c); setScaleType(ScaleType.MATRIX); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
    @Override public void setImageBitmap(Bitmap x) { b = x; super.setImageBitmap(x); passe(); }
    @Override protected boolean setFrame(int l, int t, int r, int n) { boolean e = super.setFrame(l, t, r, n); passe(); return e; }
    private static final Map<Bitmap, Float> ansikter = Collections.synchronizedMap(new WeakHashMap<>());
    /** Hvor langt ned ansiktet er, fra 0 til 1. −1 når det ikke er noe ansikt. Regnes ut på nettbrettet, og bare for å legge utsnittet riktig. */
    static float ansikt(Bitmap b) {
        Float f = ansikter.get(b); if (f != null) return f; float r = -1; try { int w = 240, h = Math.max(2, Math.round(w * b.getHeight() / (float) b.getWidth())); Bitmap l = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565); new Canvas(l).drawBitmap(b, null, new Rect(0, 0, w, h), new Paint(Paint.FILTER_BITMAP_FLAG)); FaceDetector.Face[] a = new FaceDetector.Face[4]; int n = new FaceDetector(w, h, 4).findFaces(l, a); float sum = 0, best = 0; PointF p = new PointF();
            for (int i = 0; i < n; i++) if (a[i].confidence() > .4f) { a[i].getMidPoint(p); float v = a[i].eyesDistance(); if (v > best * .6f) { sum = v > best * 1.6f ? 0 : sum; best = Math.max(best, v); r = Math.min(r < 0 || sum == 0 ? 1 : r, (p.y + v * .45f) / h); sum += v; } } } catch (RuntimeException e) { android.util.Log.w("Meny", "Ansikt: " + e.getMessage()); }
        ansikter.put(b, r); return r;
    }
    private static final Map<Bitmap, Float> bortover = Collections.synchronizedMap(new WeakHashMap<>());
    /** Hvor langt bort midten av ansiktene er, fra 0 til 1. Midt på når det ikke er noen. */
    static float ansiktBort(Bitmap b) {
        Float f = bortover.get(b); if (f != null) return f; float r = .5f; try { int w = 320, h = Math.max(2, Math.round(w * b.getHeight() / (float) b.getWidth())); Bitmap l = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565); new Canvas(l).drawBitmap(b, null, new Rect(0, 0, w, h), new Paint(Paint.FILTER_BITMAP_FLAG)); FaceDetector.Face[] a = new FaceDetector.Face[6]; int n = new FaceDetector(w, h, 6).findFaces(l, a); float fra = w, til = 0, storst = 0; PointF p = new PointF();
            for (int i = 0; i < n; i++) if (a[i].confidence() > .4f) storst = Math.max(storst, a[i].eyesDistance()); for (int i = 0; i < n; i++) if (a[i].confidence() > .4f && a[i].eyesDistance() > storst * .5f) { a[i].getMidPoint(p); fra = Math.min(fra, p.x); til = Math.max(til, p.x); } if (til > 0) r = (fra + til) / 2 / w; } catch (RuntimeException e) { android.util.Log.w("Meny", "Ansikt: " + e.getMessage()); }
        bortover.put(b, r); return r;
    }
    private void passe() {
        if (b == null || getDrawable() == null || getWidth() == 0 || getHeight() == 0) return; float w = getDrawable().getIntrinsicWidth(), h = getDrawable().getIntrinsicHeight(), s = Math.max(getWidth() / w, getHeight() / h), ov = h * s - getHeight();
        float andel = h > w * 1.1f ? .16f : liggende; if (h > w * 1.1f && ov > 0) { float a = ansikt(b); if (a >= 0) andel = Math.max(0, Math.min(1, (a * h * s - getHeight() * ansiktsplass) / ov)); } Matrix m = new Matrix(); m.setScale(s, s); float side = w * s - getWidth(), bort = folgAnsikt && side > 1 ? Math.max(0, Math.min(side, ansiktBort(b) * w * s - getWidth() / 2f)) : side / 2; m.postTranslate(-bort, -ov * andel); setImageMatrix(m);
    }
}
