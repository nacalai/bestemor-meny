package no.willumsen.bestemormeny;

import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.provider.Settings;

/**
 * Prøvenettbrett. Slås på med: adb shell settings put global bestemor_dev 1
 * Alt er likt bestemors nettbrett, bortsett fra at GrandmaCall er en plassholder og at knappen bare vises mens man prøver.
 */
final class Dev {
    private Dev() { }
    static boolean pa(Context c) { return Settings.Global.getInt(c.getContentResolver(), "bestemor_dev", 0) == 1; }

    /** Samme plass å tegne på som bestemors skjerm (800 dp bred), uten å endre resten av nettbrettet. */
    static Configuration skala(Context c) {
        if (!pa(c)) return null;
        Configuration na = c.getResources().getConfiguration(), ny = new Configuration();
        if (na.smallestScreenWidthDp <= 0 || na.smallestScreenWidthDp == 800) return null;
        ny.densityDpi = Math.max(120, na.densityDpi * na.smallestScreenWidthDp / 800);
        return ny;
    }
    static void ikon(Context c) {
        c.getPackageManager().setComponentEnabledSetting(new ComponentName(c, BestemorSkjermActivity.class),
            pa(c) ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP);
    }
}
