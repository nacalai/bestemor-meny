package no.willumsen.bestemormeny;

import android.accessibilityservice.*;
import android.graphics.*;
import android.os.*;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

/**
 * Gjør to ting:
 * 1. Når hun velger "Ring familien", trykkes det på hilsenen øverst til venstre i GrandmaCall, slik at bildene viker for ansiktene. Aldri på et ansikt eller en ringeknapp.
 * 2. Når noen i familien hjelper til fra nettsiden, vises pekeren deres, og trykkene deres gjennomføres.
 * 3. Når noen i familien er logget inn på statussiden og ber om det, tas ett bilde av skjermen, og hun får beskjed ({@link Skjermbilde}).
 * Leser aldri teksten på skjermen.
 */
public class TrykkService extends AccessibilityService {
    private static volatile TrykkService denne; private static final Handler hoved = new Handler(Looper.getMainLooper());
    @Override protected void onServiceConnected() { denne = this; }
    @Override public boolean onUnbind(android.content.Intent i) { visPeker(false); denne = null; return false; }
    @Override public void onDestroy() { visPeker(false); denne = null; super.onDestroy(); }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { }
    static AccessibilityService tjeneste() { return denne; }
    static boolean paa() { return denne != null; }
    static boolean hentAnsiktene() {
        TrykkService t = denne; if (t == null) return false; Rect r = t.skjerm();
        Path p = new Path(); p.moveTo(r.width() * .22f, r.height() * .075f);
        return t.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null);
    }
    private Rect skjerm() { return getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds(); }

    private Peker peker;
    static void vekkFra(String pakke) { TrykkService t = denne; if (t != null && KnappService.erForrest(pakke)) t.performGlobalAction(GLOBAL_ACTION_BACK); }
    static void peker(boolean ja) { hoved.post(() -> { TrykkService t = denne; if (t != null) t.visPeker(ja); }); }
    private void visPeker(boolean ja) {
        if (ja == (peker != null)) return; 
        if (!ja) { peker.bort(); peker = null; slipp(); return; }
        try { peker = new Peker(this); } catch (RuntimeException e) { android.util.Log.w("Meny", "Fikk ikke vist pekeren", e); }
    }

    /** Beskjeder fra den som hjelper til. Plass er andel av skjermen, 0 til 1. m flytter, d trykker ned, u slipper, w ruller. */
    static void styr(String s) { hoved.post(() -> { TrykkService t = denne; if (t != null && t.peker != null) try { t.utfor(s.split(",")); } catch (RuntimeException e) { android.util.Log.w("Meny", "Styring: " + e.getMessage()); } }); }
    private void utfor(String[] a) {
        switch (a[0]) {
            case "b": performGlobalAction(GLOBAL_ACTION_BACK); return;
            case "h": MenyActivity.hjem(this); return;
            case "s": performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN); return;
        }
        float x = del(a[1]), y = del(a[2]); Rect r = skjerm(); float px = Math.min(x * r.width(), r.width() - 1), py = Math.min(y * r.height(), r.height() - 1);
        peker.flytt(x, y, a[0].equals("d"));
        switch (a[0]) {
            case "d": slipp(); nede = true; mx = lx = px; my = ly = py; Path p = new Path(); p.moveTo(px, py); send(new GestureDescription.StrokeDescription(p, 0, 20, true)); break;
            case "m": if (nede) { mx = px; my = py; videre(); } break;
            case "u": if (nede) { mx = px; my = py; nede = false; videre(); } break;
            case "w": if (strek == null && !gaar) { float d = Math.max(-.35f, Math.min(.35f, Float.parseFloat(a[3]))) * r.height(); if (Math.abs(d) < r.height() * .04f) return; /* så kort at Android ville tatt det for et trykk */ Path v = new Path(); v.moveTo(px, py); v.lineTo(px, Math.max(1, Math.min(r.height() - 1, py - d))); gaar = true;
                if (!dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(v, 0, 130)).build(), svar, hoved)) gaar = false; } break;
        }
    }
    private static float del(String s) { float f = Float.parseFloat(s); if (Float.isNaN(f)) throw new NumberFormatException(s); return Math.max(0, Math.min(1, f)); }

    /** Ett sammenhengende trykk, bygd av korte biter så det følger hånden til den som drar. */
    private GestureDescription.StrokeDescription strek; private boolean nede, gaar; private float mx, my, lx, ly;
    private void slipp() { strek = null; nede = gaar = false; }
    private void send(GestureDescription.StrokeDescription s) { strek = s; gaar = true; if (!dispatchGesture(new GestureDescription.Builder().addStroke(s).build(), svar, hoved)) slipp(); }
    private void videre() {
        if (gaar || strek == null || nede && mx == lx && my == ly) return;
        Path p = new Path(); p.moveTo(lx, ly); if (mx != lx || my != ly) p.lineTo(mx, my); lx = mx; ly = my; boolean slutt = !nede;
        send(strek.continueStroke(p, 0, slutt ? 10 : 16, !slutt)); if (slutt && gaar) strek = null;
    }
    private final GestureResultCallback svar = new GestureResultCallback() {
        @Override public void onCompleted(GestureDescription g) { gaar = false; videre(); }
        @Override public void onCancelled(GestureDescription g) { slipp(); } // hun tok selv på skjermen: hennes finger går foran
    };
}
