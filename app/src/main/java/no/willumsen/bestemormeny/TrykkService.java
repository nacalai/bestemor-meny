package no.willumsen.bestemormeny;

import android.accessibilityservice.*;
import android.graphics.Path;
import android.view.accessibility.AccessibilityEvent;

/**
 * Gjør én ting: når hun velger "Ring familien", trykkes det på hilsenen øverst til venstre i GrandmaCall, slik at bildene viker for ansiktene.
 * Trykker aldri på et ansikt eller en ringeknapp, og har ikke tilgang til å lese det som står på skjermen.
 */
public class TrykkService extends AccessibilityService {
    private static volatile TrykkService denne;
    @Override protected void onServiceConnected() { denne = this; }
    @Override public boolean onUnbind(android.content.Intent i) { denne = null; return false; }
    @Override public void onDestroy() { denne = null; super.onDestroy(); }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { }
    static boolean paa() { return denne != null; }
    static boolean hentAnsiktene() {
        TrykkService t = denne; if (t == null) return false;
        android.graphics.Rect r = t.getSystemService(android.view.WindowManager.class).getMaximumWindowMetrics().getBounds();
        Path p = new Path(); p.moveTo(r.width() * .22f, r.height() * .075f);
        return t.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null);
    }
}
