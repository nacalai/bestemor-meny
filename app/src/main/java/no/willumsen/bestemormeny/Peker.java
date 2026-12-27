package no.willumsen.bestemormeny;

import android.graphics.*;
import android.os.SystemClock;
import android.view.*;

/** Pekeren til den som hjelper til: en stor pil merket «Familien». Den står framme så lenge noen ser skjermen, så det aldri skjer i det skjulte. */
final class Peker extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final Path pil = new Path(); private float x = .5f, y = .5f; private long trykket; private final long fra = SystemClock.uptimeMillis();
    Peker(android.content.Context c) { super(c); setContentDescription("Familien ser skjermen"); p.setTypeface(Typeface.create(MenyActivity.skrift(c), Typeface.BOLD)); }
    WindowManager.LayoutParams plass() {
        WindowManager.LayoutParams l = new WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
        l.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS; l.setFitInsetsTypes(0); return l;
    }
    void flytt(float nx, float ny, boolean trykk) { x = nx; y = ny; if (trykk) trykket = SystemClock.uptimeMillis(); invalidate(); }
    @Override protected void onDraw(Canvas k) {
        float e = Math.min(getWidth(), getHeight()) / 800f, px = x * getWidth(), py = y * getHeight(); long na = SystemClock.uptimeMillis();
        float t = (na - trykket) / 450f;
        if (trykket > 0 && t < 1) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(5 * e); p.setColor(MenyActivity.KORALL); p.setAlpha((int) (255 * (1 - t))); k.drawCircle(px, py, (10 + 34 * t) * e, p); }
        // Merkelappen snus når pilen er nær kanten, så den alltid kan leses.
        String s = "Familien"; p.setStyle(Paint.Style.FILL); p.setTextSize(19 * e); float b = p.measureText(s) + 22 * e, h = 32 * e, lx = px + 28 * e, ly = py + 40 * e;
        if (lx + b > getWidth()) lx = px - b - 4 * e; if (ly + h > getHeight()) ly = py - h - 8 * e;
        p.setColor(MenyActivity.PLOMME); k.drawRoundRect(lx, ly, lx + b, ly + h, h / 2, h / 2, p); p.setColor(Color.WHITE); k.drawText(s, lx + 11 * e, ly + 22.5f * e, p);
        pil.rewind(); float[] q = {0, 0, 0, 40, 9.5f, 31.5f, 16, 46, 23, 43, 16.8f, 29, 29, 29};
        for (int i = 0; i < q.length; i += 2) if (i == 0) pil.moveTo(px, py); else pil.lineTo(px + q[i] * e, py + q[i + 1] * e); pil.close();
        p.setStrokeJoin(Paint.Join.ROUND); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(7 * e); p.setColor(Color.WHITE); k.drawPath(pil, p); p.setStyle(Paint.Style.FILL); p.setColor(MenyActivity.KORALL); k.drawPath(pil, p);
        // Videoen får bare nye bilder når noe tegnes. Tett i starten, så skjermen kommer fram med en gang, og siden ett i sekundet.
        if (trykket > 0 && t < 1) postInvalidateOnAnimation(); else postInvalidateDelayed(na - fra < 4000 ? 60 : 1000);
    }
}
