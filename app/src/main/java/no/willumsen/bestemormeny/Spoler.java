package no.willumsen.bestemormeny;

import android.content.Context;
import android.graphics.*;
import android.view.*;

/** Stor strek med håndtak som er lett å treffe. Bildet flytter seg først når hun slipper. */
final class Spoler extends View {
    interface Lytter { void drar(long sek, float x); void slapp(long fra, long til); }
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final Lytter l; private long pos, lengde, mens, fra; private boolean drar;
    Spoler(Context c, Lytter l) { super(c); this.l = l; setContentDescription("Dra for å spole"); }
    boolean drar() { return drar; }
    void sett(long pos, long lengde) { this.pos = pos; this.lengde = lengde; if (!drar) invalidate(); }
    private float r() { return MenyActivity.dp(getContext(), drar ? 27 : 21); }
    private float kant() { return MenyActivity.dp(getContext(), 30); }
    private long ved(float x) { float del = Math.max(0, Math.min(1, (x - kant()) / Math.max(1, getWidth() - 2 * kant()))); return Math.min((long) (del * lengde), Math.max(0, lengde - 15)); }

    @Override protected void onDraw(Canvas k) {
        float y = getHeight() / 2f, h = MenyActivity.dp(getContext(), 9), a = kant(), b = getWidth() - a, x = a + (b - a) * (lengde > 0 ? Math.min(1, (drar ? mens : pos) / (float) lengde) : 0);
        p.setColor(0x66FFFFFF); k.drawRoundRect(a, y - h, b, y + h, h, h, p); p.setColor(MenyActivity.KORALL); k.drawRoundRect(a, y - h, Math.max(x, a + h), y + h, h, h, p); p.setColor(Color.WHITE); k.drawCircle(x, y, r(), p);
    }
    @android.annotation.SuppressLint("ClickableViewAccessibility") @Override public boolean onTouchEvent(MotionEvent e) {
        if (lengde <= 0) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: drar = true; fra = pos; getParent().requestDisallowInterceptTouchEvent(true); // videre som flytting
            case MotionEvent.ACTION_MOVE: mens = ved(e.getX()); l.drar(mens, kant() + (getWidth() - 2 * kant()) * mens / lengde); break;
            case MotionEvent.ACTION_UP: drar = false; pos = mens; l.slapp(fra, mens); break;
            default: drar = false; l.slapp(fra, fra);
        }
        invalidate(); return true;
    }
}
