package no.willumsen.bestemortv;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

/**
 * Slår av skjermen når hun trykker «Slå av TV-en» på nettbrettet, og sørger for at stjerne, tannhjul, mikrofon, app-knappene og Hjem
 * alltid fører til bestemors side. Holdes Tilbake inne i fem sekunder, slippes en voksen hjelper ut til Googles startside.
 */
public class Hjelper extends AccessibilityService {
    private static volatile Hjelper denne;
    @Override protected void onServiceConnected() { denne = this; }
    @Override public void onDestroy() { denne = null; super.onDestroy(); }
    /** Kommer Googles startside, søk eller innstillinger fram likevel, går den rett tilbake. Bare navnet på appen leses. */
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { String p = String.valueOf(e.getPackageName()); if (fri() || !p.matches("com\\.google\\.android\\.(apps\\.tv\\.launcherx|katniss|play\\.games|youtube\\.tv|tungsten\\.setupwraith)|com\\.android\\.(tv\\.settings|vending)|com\\.droidlogic\\.tv\\.settings")) return; hjem(); }
    private void hjem() { try { startActivity(new android.content.Intent(android.content.Intent.ACTION_MAIN).setClass(this, TvActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)); } catch (RuntimeException ignorert) { } }
    @Override public void onInterrupt() { }
    private long tilbakeFra; private static volatile long fri;
    /** Under vedlikehold: adb shell settings put global bestemor_fri 1 */
    static boolean fri() { Hjelper h = denne; return android.os.SystemClock.elapsedRealtime() < fri || h != null && android.provider.Settings.Global.getInt(h.getContentResolver(), "bestemor_fri", 0) == 1; }
    @Override protected boolean onKeyEvent(android.view.KeyEvent e) {
        int k = e.getKeyCode(); boolean ned = e.getAction() == android.view.KeyEvent.ACTION_DOWN; long na = android.os.SystemClock.elapsedRealtime();
        if (k == android.view.KeyEvent.KEYCODE_BACK) { if (ned && e.getRepeatCount() == 0 && tilbakeFra == 0) { tilbakeFra = na; new android.os.Handler(getMainLooper()).postDelayed(() -> { if (tilbakeFra == na) slippUt(); }, 5000); } else if (!ned) tilbakeFra = 0; return false; }
        if (fri()) return false;
        switch (k) { case android.view.KeyEvent.KEYCODE_DPAD_UP: case android.view.KeyEvent.KEYCODE_DPAD_DOWN: case android.view.KeyEvent.KEYCODE_DPAD_LEFT: case android.view.KeyEvent.KEYCODE_DPAD_RIGHT: case android.view.KeyEvent.KEYCODE_DPAD_CENTER: case android.view.KeyEvent.KEYCODE_ENTER: case android.view.KeyEvent.KEYCODE_NUMPAD_ENTER:
            case android.view.KeyEvent.KEYCODE_VOLUME_UP: case android.view.KeyEvent.KEYCODE_VOLUME_DOWN: case android.view.KeyEvent.KEYCODE_VOLUME_MUTE: case android.view.KeyEvent.KEYCODE_POWER: case android.view.KeyEvent.KEYCODE_SLEEP: case android.view.KeyEvent.KEYCODE_WAKEUP: case android.view.KeyEvent.KEYCODE_SOFT_SLEEP:
            case android.view.KeyEvent.KEYCODE_MEDIA_PLAY: case android.view.KeyEvent.KEYCODE_MEDIA_PAUSE: case android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case android.view.KeyEvent.KEYCODE_MEDIA_REWIND: case android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD: case android.view.KeyEvent.KEYCODE_MEDIA_STOP: return false; default: }
        android.util.Log.i("BTV", "Knapp " + android.view.KeyEvent.keyCodeToString(k)); if (ned && e.getRepeatCount() == 0) startActivity(new android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME).setClass(this, TvActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); return true;
    }
    private void slippUt() { fri = android.os.SystemClock.elapsedRealtime() + 15 * 60_000L; tilbakeFra = 0; try { startActivity(new android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME).setPackage("com.google.android.apps.tv.launcherx").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (RuntimeException ignorert) { } }
    static boolean klar() { return denne != null; }
    static boolean sov() { Hjelper h = denne; return h != null && h.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN); }
}
