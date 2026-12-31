package no.willumsen.bestemortv;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import java.util.Random;

/** Er det snø eller regn ute, snør eller regner det stille på TV-en også. */
final class Vaerlag extends View {
    private static final int N = 70; private final float[] x = new float[N], y = new float[N], f = new float[N], r = new float[N]; private final Paint m = new Paint(Paint.ANTI_ALIAS_FLAG); private int slag; private long sist; private boolean paa;
    Vaerlag(Context c) { super(c); Random t = new Random(4); for (int i = 0; i < N; i++) { x[i] = t.nextFloat(); y[i] = t.nextFloat(); f[i] = .35f + t.nextFloat() * .65f; r[i] = t.nextFloat() * 6.28f; } }
    /** 0 ingenting, 1 snø, 2 regn. */
    void sett(int s) { slag = s; vis(paa); }
    void vis(boolean p) { paa = p; setVisibility(p && slag > 0 ? VISIBLE : GONE); sist = 0; invalidate(); }
    @Override protected void onDraw(Canvas c) {
        long na = SystemClock.uptimeMillis(); float dt = sist == 0 ? 0 : Math.min(.05f, (na - sist) / 1000f); sist = na; float w = getWidth(), h = getHeight(), s = w / 1920;
        for (int i = 0; i < N; i++) {
            y[i] += dt * f[i] * (slag == 2 ? .95f : .075f); if (y[i] > 1.03f) y[i] -= 1.06f; float px = x[i] * w + (slag == 1 ? (float) Math.sin(na / 1900f * f[i] + r[i]) * 34 * s : 0), py = y[i] * h; m.setColor(0xFFFFFF | (int) ((slag == 1 ? 165 : 80) * f[i]) << 24);
            if (slag == 1) c.drawCircle(px, py, (2.2f + 4.4f * f[i]) * s, m); else { m.setStrokeWidth(2.4f * s); c.drawLine(px, py, px - 5 * s, py + 34 * f[i] * s, m); }
        }
        if (paa && slag > 0) postInvalidateOnAnimation();
    }
}
