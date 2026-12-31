package no.willumsen.bestemortv;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

/** Finnes bare for å kunne slå av skjermen når hun trykker «Slå av TV-en» på nettbrettet. */
public class Hjelper extends AccessibilityService {
    private static volatile Hjelper denne;
    @Override protected void onServiceConnected() { denne = this; }
    @Override public void onDestroy() { denne = null; super.onDestroy(); }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { }
    static boolean klar() { return denne != null; }
    static boolean sov() { Hjelper h = denne; return h != null && h.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN); }
}
