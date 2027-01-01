package no.willumsen.bestemormeny;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.os.*;
import android.view.*;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.util.concurrent.*;

/**
 * Ett bilde av skjermen til statussiden, når noen i familien åpner den eller ber om et nytt. Det lagres aldri, og tas aldri i en samtale.
 * Hun får alltid se at det skjer: en liten beskjed øverst. Kan den ikke vises, blir det heller ikke noe bilde.
 */
final class Skjermbilde {
    private Skjermbilde() { }
    private static final int BREDDE = 1000, KVALITET = 72; private static final long VENT_MS = 4000, MELLOM_MS = 3000, BESKJED_MS = 3000; private static long sist;
    private static final Handler hoved = new Handler(Looper.getMainLooper());

    /** Kjøres på nettverkstråden. Null når det ikke går an akkurat nå. */
    static synchronized byte[] ta(Context c) {
        AccessibilityService t = TrykkService.tjeneste(); if (t == null || opptatt(c) || SystemClock.elapsedRealtime() - sist < MELLOM_MS) return null; sist = SystemClock.elapsedRealtime();
        Bitmap[] ut = {null}; CountDownLatch l = new CountDownLatch(1);
        hoved.post(() -> { try { t.takeScreenshot(Display.DEFAULT_DISPLAY, t.getMainExecutor(), new AccessibilityService.TakeScreenshotCallback() {
            @Override public void onSuccess(AccessibilityService.ScreenshotResult r) { try (HardwareBuffer h = r.getHardwareBuffer()) { Bitmap b = Bitmap.wrapHardwareBuffer(h, r.getColorSpace()); if (b != null && !opptatt(c) && siFra(t)) ut[0] = b.copy(Bitmap.Config.ARGB_8888, false); } catch (RuntimeException e) { android.util.Log.w("Meny", "Skjermbilde", e); } finally { l.countDown(); } }
            @Override public void onFailure(int feil) { android.util.Log.w("Meny", "Skjermbilde: feil " + feil); l.countDown(); }
        }); } catch (RuntimeException e) { android.util.Log.w("Meny", "Skjermbilde", e); l.countDown(); } });
        try { if (!l.await(VENT_MS, TimeUnit.MILLISECONDS)) return null; } catch (InterruptedException e) { return null; }
        Bitmap b = ut[0]; if (b == null) return null; Bitmap liten = Bitmap.createScaledBitmap(b, BREDDE, Math.round(b.getHeight() * (float) BREDDE / b.getWidth()), true); ByteArrayOutputStream o = new ByteArrayOutputStream(); liten.compress(Bitmap.CompressFormat.JPEG, KVALITET, o); return o.toByteArray();
    }
    private static boolean opptatt(Context c) { return KnappService.samtale || RingerService.ringer || !c.getSystemService(PowerManager.class).isInteractive(); }
    private static boolean siFra(AccessibilityService t) {
        WindowManager w = t.getSystemService(WindowManager.class); TextView v = new TextView(t); v.setText("Familien ser på skjermen"); v.setTextSize(24); v.setTypeface(MenyActivity.skrift(t)); v.setTextColor(Color.WHITE); int p = MenyActivity.dp(t, 26); v.setPadding(p, p / 2, p, p / 2); v.setBackground(MenyActivity.flate(t, MenyActivity.PLOMME, 30));
        WindowManager.LayoutParams l = new WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT); l.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL; l.y = MenyActivity.dp(t, 20);
        try { w.addView(v, l); } catch (RuntimeException e) { return false; } hoved.postDelayed(() -> { try { w.removeView(v); } catch (RuntimeException ignorert) { } }, BESKJED_MS); return true;
    }
}
