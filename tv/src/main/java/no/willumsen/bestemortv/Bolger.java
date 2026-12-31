package no.willumsen.bestemortv;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;

/** Rolige søyler som beveger seg når det kommer lyd. */
final class Bolger extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private float styrke; boolean paa;
    Bolger(Context c) { super(c); p.setColor(0xFFFF6B57); }
    @Override protected void onDraw(Canvas c) {
        float t = SystemClock.uptimeMillis() / 1000f, h = getHeight(), n = 21, steg = getWidth() / n, b = steg * .5f; styrke += ((paa ? 1 : 0) - styrke) * .06f;
        for (int i = 0; i < n; i++) { float midt = 1 - Math.abs(i - (n - 1) / 2) / n * 1.5f, v = (float) (.5 + .28 * Math.sin(t * 3.1 + i * .9) + .22 * Math.sin(t * 5.3 - i * 1.7)), x = i * steg + steg / 2, l = Math.max(b, h * midt * v * styrke); c.drawRoundRect(x - b / 2, (h - l) / 2, x + b / 2, (h + l) / 2, b / 2, b / 2, p); }
        postInvalidateDelayed(33);
    }
}
