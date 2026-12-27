package no.willumsen.bestemormeny;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

/** Levende lydbølge som viser at radioen spiller. Ligger flatt mens radioen kobler til eller tier. Lytter ikke på noe. */
final class Bolge extends Drawable implements Runnable {
    private static final float[] FART = {5.1f, 7.3f, 6.1f, 8.2f, 5.7f};
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final int b, h; private final RectF r = new RectF();
    Bolge(int hoyde, int farge) { h = hoyde; b = hoyde * 6 / 5; p.setColor(farge); }
    @Override public int getIntrinsicWidth() { return b; }
    @Override public int getIntrinsicHeight() { return h; }
    @Override public void draw(Canvas c) {
        Rect o = getBounds(); boolean spiller = RadioService.lyder(); double t = SystemClock.uptimeMillis() / 1000.0; float bredde = o.width() / 9f;
        for (int i = 0; i < 5; i++) {
            float a = spiller ? (float) (.55 + .3 * Math.sin(t * FART[i] + i * 1.7) + .15 * Math.sin(t * FART[4 - i] * 1.6 + i)) : .18f, hh = Math.max(bredde, o.height() * a), x = o.left + i * 2 * bredde;
            r.set(x, o.centerY() - hh / 2, x + bredde, o.centerY() + hh / 2); c.drawRoundRect(r, bredde / 2, bredde / 2, p);
        }
        unscheduleSelf(this); scheduleSelf(this, SystemClock.uptimeMillis() + (spiller ? 66 : 400)); // rolig nok til ikke å tære på batteriet
    }
    @Override public void run() { invalidateSelf(); }
    @Override public void setAlpha(int a) { p.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
