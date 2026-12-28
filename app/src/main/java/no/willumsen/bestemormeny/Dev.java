package no.willumsen.bestemormeny;

import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.provider.Settings;

/**
 * Prøvenettbrett. Slås på med: adb shell settings put global bestemor_dev 1
 * Alt er likt bestemors nettbrett, bortsett fra at taxi er sperret, og at GrandmaCall er en plassholder når den ikke er hjemskjerm.
 */
final class Dev {
    private Dev() { }
    static boolean pa(Context c) { return Settings.Global.getInt(c.getContentResolver(), "bestemor_dev", 0) == 1; }

    /** Uten GrandmaCall som hjemskjerm brukes en etterligning av den. Med GrandmaCall er alt som hos bestemor. */
    static boolean plassholder(Context c) { return pa(c) && !KnappService.hjemPakke(c).equals(RingerService.GRANDMACALL); }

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
    /** Bare på testnettbrettet: vis hjemskjermen slik den er i en annen situasjon («kanal», «tips») eller på en annen dato. */
    static String prove(android.content.Context c, String hva) { try { android.content.ContentResolver r = c.getContentResolver(); String s = android.provider.Settings.Global.getInt(r, "bestemor_dev", 0) == 1 ? android.provider.Settings.Global.getString(r, "bestemor_" + hva) : null; return s == null ? "" : s; } catch (RuntimeException e) { return ""; } }
    static java.time.LocalDate dag(android.content.Context c) { String s = prove(c, "dato"); try { if (!s.isEmpty()) return java.time.LocalDate.parse(s); } catch (java.time.DateTimeException ignorert) { } return java.time.LocalDate.now(Kalender.NORGE); }
}
