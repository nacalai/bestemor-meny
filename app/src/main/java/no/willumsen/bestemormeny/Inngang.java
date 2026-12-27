package no.willumsen.bestemormeny;

import android.content.*;
import android.os.SystemClock;
import java.security.*;
import java.util.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Passordet for å se og styre skjermen. Lagres bare som en saltet, treg sum. Hver nettleser får sin egen nøkkel, så passordet skrives én gang. */
final class Inngang {
    private Inngang() { }
    private static int feil; private static long sperretTil;
    private static SharedPreferences lager(Context c) { return c.getSharedPreferences("inngang", Context.MODE_PRIVATE); }
    static boolean harPassord(Context c) { return lager(c).contains("sum"); }
    static void glem(Context c) { lager(c).edit().clear().commit(); }
    static boolean sperret() { return SystemClock.elapsedRealtime() < sperretTil; }
    private static String b64(byte[] b) { return Base64.getUrlEncoder().withoutPadding().encodeToString(b); }
    private static String nytt() { byte[] b = new byte[32]; new SecureRandom().nextBytes(b); return b64(b); }
    private static byte[] sum(String p, String salt) throws GeneralSecurityException { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(p.toCharArray(), Base64.getUrlDecoder().decode(salt), 150_000, 256)).getEncoded(); }
    private static String avtrykk(String n) throws GeneralSecurityException { return b64(MessageDigest.getInstance("SHA-256").digest(n.getBytes(java.nio.charset.StandardCharsets.UTF_8))); }

    /** Første gang velges passordet. Gir en nøkkel til nettleseren, eller null. */
    static synchronized String inn(Context c, String p) throws GeneralSecurityException {
        if (sperret() || p.length() < 8 || p.length() > 200) return null; SharedPreferences l = lager(c);
        if (!harPassord(c)) { String s = nytt(); l.edit().putString("salt", s).putString("sum", b64(sum(p, s))).commit(); Logg.skriv(c, "fjern", "Passord for fjernstyring er valgt"); }
        else if (!MessageDigest.isEqual(sum(p, l.getString("salt", "")), Base64.getUrlDecoder().decode(l.getString("sum", "")))) { if (++feil >= 5) { feil = 0; sperretTil = SystemClock.elapsedRealtime() + 5 * 60_000L; Logg.skriv(c, "feil", "Feil passord for fjernstyring fem ganger. Sperret i fem minutter"); } return null; }
        feil = 0; String n = nytt(); List<String> a = new ArrayList<>(Arrays.asList(l.getString("nettlesere", "").split(" "))); a.remove(""); a.add(avtrykk(n)); if (a.size() > 12) a = a.subList(a.size() - 12, a.size()); l.edit().putString("nettlesere", String.join(" ", a)).commit(); return n;
    }
    static boolean slipperInn(Context c, String kaker) {
        // Automatisk test på prøvenettbrettet: en engangsnøkkel som bare kan settes over adb, og som slettes etterpå. Finnes aldri hos bestemor.
        String prove = Dev.pa(c) ? android.provider.Settings.Global.getString(c.getContentResolver(), "bestemor_testnokkel") : null; if (prove != null && prove.length() >= 40 && kaker.equals("inne=" + prove)) return true;
        for (String k : kaker.split(";")) if (k.trim().startsWith("inne=")) try { return harPassord(c) && Arrays.asList(lager(c).getString("nettlesere", "").split(" ")).contains(avtrykk(k.trim().substring(5))); } catch (GeneralSecurityException e) { return false; } return false;
    }
}
