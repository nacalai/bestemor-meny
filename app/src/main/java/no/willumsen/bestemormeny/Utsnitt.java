package no.willumsen.bestemormeny;

import android.content.Context;
import android.graphics.*;
import android.widget.ImageView;

/** Bilde som fyller feltet sitt. Høye bilder er oftest av folk, og da vises øvre del, så hodet kommer med. */
final class Utsnitt extends ImageView {
    private Bitmap b;
    Utsnitt(Context c) { super(c); setScaleType(ScaleType.MATRIX); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
    @Override public void setImageBitmap(Bitmap x) { b = x; super.setImageBitmap(x); passe(); }
    @Override protected boolean setFrame(int l, int t, int r, int n) { boolean e = super.setFrame(l, t, r, n); passe(); return e; }
    private void passe() {
        if (b == null || getWidth() == 0 || getHeight() == 0) return; float s = Math.max(getWidth() / (float) b.getWidth(), getHeight() / (float) b.getHeight()), ov = b.getHeight() * s - getHeight();
        float andel = b.getHeight() > b.getWidth() * 1.1f ? .16f : .4f; Matrix m = new Matrix(); m.setScale(s, s); m.postTranslate((getWidth() - b.getWidth() * s) / 2, -ov * andel); setImageMatrix(m);
    }
}
