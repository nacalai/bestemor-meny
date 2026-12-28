package no.willumsen.bestemormeny;

import android.content.Context;
import android.graphics.*;
import android.widget.ImageView;

/** Bilde som fyller feltet sitt. Høye bilder er oftest av folk, og da vises øvre del, så hodet kommer med. */
final class Utsnitt extends ImageView {
    private Bitmap b; float liggende = .4f;
    Utsnitt(Context c) { super(c); setScaleType(ScaleType.MATRIX); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
    @Override public void setImageBitmap(Bitmap x) { b = x; super.setImageBitmap(x); passe(); }
    @Override protected boolean setFrame(int l, int t, int r, int n) { boolean e = super.setFrame(l, t, r, n); passe(); return e; }
    private void passe() {
        if (b == null || getDrawable() == null || getWidth() == 0 || getHeight() == 0) return; float w = getDrawable().getIntrinsicWidth(), h = getDrawable().getIntrinsicHeight(), s = Math.max(getWidth() / w, getHeight() / h), ov = h * s - getHeight();
        float andel = h > w * 1.1f ? .16f : liggende; Matrix m = new Matrix(); m.setScale(s, s); m.postTranslate((getWidth() - w * s) / 2, -ov * andel); setImageMatrix(m);
    }
}
