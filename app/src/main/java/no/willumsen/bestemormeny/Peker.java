package no.willumsen.bestemormeny;

import android.accessibilityservice.AccessibilityService;
import android.graphics.*;
import android.os.*;
import android.view.*;
import org.lsposed.hiddenapibypass.HiddenApiBypass;

/**
 * Pekeren til den som hjelper til: en stor pil. Den står framme så lenge noen ser skjermen, så det aldri skjer i det skjulte.
 * Pilen ligger i et eget lag som ikke kommer med i skjermdelingen. Den som hjelper, ser sin egen pil uten forsinkelse, og bare én.
 */
final class Peker {
    static volatile boolean utenforVideo; // sant når Android godtok at pilen holdes utenfor skjermdelingen
    private final AccessibilityService a; private final Handler hoved = new Handler(Looper.getMainLooper()); private final WindowManager w; private final Puls puls;
    private SurfaceControl lag; private Surface flate; private final int maal; private final float e; private float x, y;

    Peker(AccessibilityService a) {
        this.a = a; w = a.getSystemService(WindowManager.class); Rect r = skjerm(); e = Math.min(r.width(), r.height()) / 800f; maal = Math.round(110 * e); x = r.width() / 2f; y = r.height() / 2f;
        puls = new Puls(a); WindowManager.LayoutParams l = new WindowManager.LayoutParams(2, 2, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON, PixelFormat.TRANSLUCENT);
        l.gravity = Gravity.BOTTOM | Gravity.LEFT; w.addView(puls, l);
        lag = new SurfaceControl.Builder().setName("Familiens peker").setBufferSize(maal, maal).setFormat(PixelFormat.RGBA_8888).build(); flate = new Surface(lag);
        SurfaceControl.Transaction t = new SurfaceControl.Transaction();
        try { HiddenApiBypass.invoke(SurfaceControl.Transaction.class, t, "setSkipScreenshot", lag, true); utenforVideo = true; } catch (Throwable f) { utenforVideo = false; android.util.Log.w("Meny", "Pilen kommer med i videoen: " + f); }
        t.setLayer(lag, Integer.MAX_VALUE - 1).setVisibility(lag, true).setPosition(lag, x - maal / 2f, y - maal / 2f).apply();
        tegn(false); a.attachAccessibilityOverlayToDisplay(Display.DEFAULT_DISPLAY, lag);
    }
    private Rect skjerm() { return w.getMaximumWindowMetrics().getBounds(); }
    void flytt(float nx, float ny, boolean trykk) {
        if (lag == null) return; Rect r = skjerm(); x = nx * r.width(); y = ny * r.height(); new SurfaceControl.Transaction().setPosition(lag, x - maal / 2f, y - maal / 2f).apply();
        if (trykk) { tegn(true); hoved.removeCallbacksAndMessages(null); hoved.postDelayed(() -> tegn(false), 260); }
    }
    private void tegn(boolean trykk) {
        if (flate == null || !flate.isValid()) return; Canvas k = flate.lockHardwareCanvas();
        try {
            k.drawColor(0, PorterDuff.Mode.CLEAR); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); float m = maal / 2f;
            if (trykk) { p.setStyle(Paint.Style.FILL); p.setColor(MenyActivity.KORALL); p.setAlpha(90); k.drawCircle(m, m, 30 * e, p); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(5 * e); p.setAlpha(255); k.drawCircle(m, m, 30 * e, p); }
            Path pil = new Path(); float[] q = {0, 0, 0, 40, 9.5f, 31.5f, 16, 46, 23, 43, 16.8f, 29, 29, 29}; pil.moveTo(m, m); for (int i = 2; i < q.length; i += 2) pil.lineTo(m + q[i] * e, m + q[i + 1] * e); pil.close();
            p.setStrokeJoin(Paint.Join.ROUND); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(7 * e); p.setColor(Color.WHITE); k.drawPath(pil, p); p.setStyle(Paint.Style.FILL); p.setColor(MenyActivity.KORALL); k.drawPath(pil, p);
        } finally { flate.unlockCanvasAndPost(k); }
    }
    void bort() {
        hoved.removeCallbacksAndMessages(null); try { w.removeViewImmediate(puls); } catch (RuntimeException ignorert) { }
        if (lag != null) { new SurfaceControl.Transaction().reparent(lag, null).apply(); flate.release(); lag.release(); } lag = null; flate = null;
    }
    /** Videoen får bare nye bilder når noe tegnes. Et nesten usynlig punkt sørger for det: tett i starten, så skjermen kommer fram med en gang, og siden ett i sekundet. */
    private static final class Puls extends View {
        private final long fra = SystemClock.uptimeMillis(); private boolean annen;
        Puls(android.content.Context c) { super(c); }
        @Override protected void onDraw(Canvas k) { annen = !annen; k.drawColor(annen ? 0x05000000 : 0x05FFFFFF); postInvalidateDelayed(SystemClock.uptimeMillis() - fra < 4000 ? 60 : 1000); }
    }
}
