package no.willumsen.bestemormeny;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;

/**
 * En liten ring som viser hvor den som fjernstyrer peker. Slås på fra kontrollsiden.
 * Et usynlig lag tar imot trykkene fra RustDesk, så ingenting på skjermen blir trykket på mens det pekes.
 * Tar hun selv på skjermen, eller ringer det, forsvinner laget straks. Ellers går det bort etter tre minutter uten peking.
 */
final class Peker extends View {
    private static final long TID = 3 * 60_000L;
    private static final int FRA_HJELPER = 0x800; // MotionEvent.FLAG_IS_ACCESSIBILITY_EVENT: trykket kommer fra RustDesk, ikke fra en finger
    private static final Handler hoved = new Handler(Looper.getMainLooper());
    private static volatile Peker denne;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final ValueAnimator puls = ValueAnimator.ofFloat(0, 1);
    private final Context c; private final int r; private float x = -1, y; private long sist = SystemClock.elapsedRealtime(), trykket; private boolean nede;

    private Peker(Context c) {
        super(c); this.c = c; r = MenyActivity.dp(c, 19);
        puls.setDuration(1400); puls.setRepeatCount(ValueAnimator.INFINITE); puls.addUpdateListener(a -> { if (x >= 0) invalidate(); });
        setContentDescription("Familien peker");
    }
    static boolean paa() { return denne != null; }

    /** Svarer nei hvis noen ringer eller skjermen er av. */
    static boolean vis(Context c, boolean ja) {
        if (ja && (KnappService.samtale || RingerService.ringer || !Settings.canDrawOverlays(c) || !c.getSystemService(PowerManager.class).isInteractive())) return false;
        hoved.post(() -> { if (ja) start(c); else stopp(); }); return true;
    }
    private static void start(Context c) {
        if (denne != null) { denne.sist = SystemClock.elapsedRealtime(); return; }
        Peker k = new Peker(c); WindowManager.LayoutParams l = new WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
        l.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS; l.setFitInsetsTypes(0);
        try { c.getSystemService(WindowManager.class).addView(k, l); } catch (RuntimeException e) { android.util.Log.w("Meny", "Fikk ikke vist pekeren", e); return; }
        denne = k; k.puls.start(); hoved.postDelayed(k.vakt, 300); Logg.skriv(c, "fjern", "Peking på skjermen slått på");
    }
    static void stopp() {
        Peker k = denne; if (k == null) return; denne = null; hoved.removeCallbacks(k.vakt); k.puls.cancel();
        try { k.c.getSystemService(WindowManager.class).removeViewImmediate(k); } catch (RuntimeException ignorert) { }
    }
    private final Runnable vakt = new Runnable() {
        @Override public void run() {
            if (denne != Peker.this) return;
            if (SystemClock.elapsedRealtime() - sist > TID || RingerService.ringer || KnappService.naaSamtale() || !c.getSystemService(PowerManager.class).isInteractive()) { stopp(); return; }
            hoved.postDelayed(this, 300);
        }
    };
    @Override public boolean onTouchEvent(MotionEvent e) {
        if ((e.getFlags() & FRA_HJELPER) == 0 && e.getDeviceId() > 0 && !e.isFromSource(InputDevice.SOURCE_MOUSE)) { stopp(); return true; } // hennes egen finger
        int[] s = new int[2]; getLocationOnScreen(s); x = e.getRawX() - s[0]; y = e.getRawY() - s[1]; sist = SystemClock.elapsedRealtime();
        int a = e.getActionMasked(); if (a == MotionEvent.ACTION_DOWN) { nede = true; trykket = sist; } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) nede = false;
        invalidate(); return true;
    }
    @Override protected void onDraw(Canvas k) {
        if (x < 0) return; float f = (float) puls.getAnimatedValue(), t = Math.min(1, (SystemClock.elapsedRealtime() - trykket) / 350f);
        // Bølgen utover fanger blikket også når ringen står stille.
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(r * .12f); p.setColor(MenyActivity.KORALL); p.setAlpha((int) (170 * (1 - f))); k.drawCircle(x, y, r * (1 + f * .9f), p);
        float g = r * (1.35f - .35f * t); // lander der det pekes
        p.setStyle(Paint.Style.FILL); p.setColor(MenyActivity.KORALL); p.setAlpha(nede ? 110 : 60); k.drawCircle(x, y, g, p);
        p.setStyle(Paint.Style.STROKE); p.setColor(Color.WHITE); p.setAlpha(255); p.setStrokeWidth(r * .42f); k.drawCircle(x, y, g, p);
        p.setColor(MenyActivity.KORALL); p.setStrokeWidth(r * .24f); k.drawCircle(x, y, g, p);
    }
}
