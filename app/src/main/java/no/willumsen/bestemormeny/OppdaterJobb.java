package no.willumsen.bestemormeny;

import android.app.PendingIntent;
import android.app.job.*;
import android.content.*;
import android.content.pm.*;
import android.media.AudioManager;
import android.os.PowerManager;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.json.JSONObject;

/**
 * Selvoppdatering i egen prosess. Leser versjon.json fra siste utgivelse på GitHub, laster ned,
 * kontrollerer SHA-256 og overlater til Android å kreve samme signeringsnøkkel.
 * Prøvenettbrettet henter alltid nyeste testversjon, også når det er slått av i oppsettet: når det slås på, og så hvert kvarter.
 * Alle andre nettbrett får bare den stabile versjonen («latest» på GitHub er aldri en testversjon).
 */
public class OppdaterJobb extends JobService {
    static final int FAST = 10, NA = 11;
    private static final int STORST = 120_000_000; private static final long TIME = 60 * 60_000L, KVARTER = 15 * 60_000L;
    private static final java.util.regex.Pattern UTGAVE = java.util.regex.Pattern.compile("/releases/tag/v(\\d{1,6})\"");
    // Vanlig fil, fordi SharedPreferences ikke deles trygt mellom prosesser.
    private static java.nio.file.Path loggfil(Context c) { return new File(c.getFilesDir(), "oppdatering.txt").toPath(); }
    static String status(Context c) {
        try { return new String(java.nio.file.Files.readAllBytes(loggfil(c)), StandardCharsets.UTF_8); }
        catch (IOException e) { return "ikke sjekket ennå"; }
    }
    static void logg(Context c, String s) {
        try { java.nio.file.Files.write(loggfil(c), (new Date() + ": " + s).getBytes(StandardCharsets.UTF_8)); } catch (IOException ignorert) { }
    }

    static void planlegg(Context c) {
        JobScheduler j = c.getSystemService(JobScheduler.class);
        long hvor = Dev.pa(c) ? KVARTER : TIME; JobInfo har = j.getPendingJob(FAST);
        if (har != null && har.getIntervalMillis() == hvor) return;
        j.schedule(jobb(c, FAST).setPeriodic(hvor).setPersisted(true).build());
    }
    static void na(Context c) { c.getSystemService(JobScheduler.class).schedule(jobb(c, NA).build()); }
    private static JobInfo.Builder jobb(Context c, int id) {
        // Med Tailscale på er nettet et VPN. Standardkravet NOT_VPN må derfor bort.
        return new JobInfo.Builder(id, new ComponentName(c, OppdaterJobb.class)).setRequiredNetwork(
            new android.net.NetworkRequest.Builder().removeCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET).build());
    }

    @Override public boolean onStartJob(JobParameters p) {
        new Thread(() -> {
            // Én om gangen: begge jobbene skriver til samme fil.
            try { synchronized (OppdaterJobb.class) { sjekk(p.getJobId() == NA); } } catch (Exception e) { logg(this, "Feil: " + e.getMessage()); }
            jobFinished(p, false);
        }).start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters p) { return true; }

    private boolean passerNa(String modus) {
        if (getSystemService(AudioManager.class).getMode() != AudioManager.MODE_NORMAL) return false;
        if (modus.equals("straks")) return true;
        int time = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return time >= 2 && time < 6 && !getSystemService(AudioManager.class).isMusicActive();
    }

    private void sjekk(boolean na) throws Exception {
        String eier = Oppsett.eier(this), modus = Dev.pa(this) ? "straks" : Oppsett.les(this).oppdatering;
        if (eier.isEmpty()) return;
        if (modus.equals("av") && !na) { logg(this, "Slått av i oppsettet"); return; }
        String utgivelser = BuildConfig.KODEROT + eier + "/bestemor-meny/releases";
        String rot = utgivelser + (Dev.pa(this) ? "/download/v" + nyesteTest(new String(last(utgivelser + ".atom", 2_000_000), StandardCharsets.UTF_8)) : "/latest/download") + "/";
        JSONObject v = new JSONObject(new String(last(rot + "versjon.json", 20_000), StandardCharsets.UTF_8));
        int ny = v.getInt("versjonskode");
        if (ny <= BuildConfig.VERSION_CODE) { rydd(""); logg(this, "Har nyeste versjon"); return; }
        if (!na && !passerNa(modus)) { logg(this, "Versjon " + ny + " er klar, venter på et rolig tidspunkt"); return; }
        File apk = hent(utgivelser + "/download/v" + ny + "/bestemor-meny.apk", "v" + ny + ".apk", v.getString("sha256"));

        PackageInstaller pi = getPackageManager().getPackageInstaller();
        for (PackageInstaller.SessionInfo s : pi.getMySessions()) pi.abandonSession(s.getSessionId());
        PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        sp.setAppPackageName(getPackageName());
        sp.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int id = pi.createSession(sp);
        logg(this, "Installerer versjon " + ny);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (OutputStream u = s.openWrite("app", 0, apk.length())) { java.nio.file.Files.copy(apk.toPath(), u); s.fsync(u); }
            s.commit(PendingIntent.getBroadcast(this, id, new Intent(this, OppdaterSvar.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE).getIntentSender());
        }
    }

    /** Det høyeste nummeret i GitHubs liste over utgivelser, der testversjonene også står. */
    static int nyesteTest(String liste) throws IOException {
        int n = 0; for (java.util.regex.Matcher m = UTGAVE.matcher(liste); m.find(); ) n = Math.max(n, Integer.parseInt(m.group(1)));
        if (n == 0) throw new IOException("Fant ingen versjoner i lista"); return n;
    }

    private void rydd(String behold) { File[] f = new File(getCacheDir(), "oppdatering").listFiles(); if (f != null) for (File x : f) if (!x.getName().equals(behold)) x.delete(); }

    /** Laster ned til fil og fortsetter der den slapp etter et brudd. Blir ikke installert med en gang, brukes samme fil neste gang. */
    private File hent(String adr, String navn, String sum) throws Exception {
        File mappe = new File(getCacheDir(), "oppdatering"), f = new File(mappe, navn);
        if (!mappe.isDirectory() && !mappe.mkdirs()) throw new IOException("Fikk ikke laget mappe");
        rydd(navn); if (f.length() > 0 && sum(f).equalsIgnoreCase(sum)) return f;
        HttpURLConnection h = (HttpURLConnection) new URL(adr).openConnection(); long har = f.length();
        try {
            h.setConnectTimeout(20_000); h.setReadTimeout(30_000); h.setRequestProperty("Accept-Encoding", "identity"); if (har > 0) h.setRequestProperty("Range", "bytes=" + har + "-");
            int svar = h.getResponseCode(); if (svar == 416) f.delete(); if (svar != 200 && svar != 206) throw new IOException("GitHub svarte " + svar + " på " + navn);
            long n = svar == 206 ? har : 0; logg(this, "Laster ned " + navn + (n > 0 ? ", fortsetter" : ""));
            try (InputStream i = h.getInputStream(); OutputStream u = new FileOutputStream(f, svar == 206)) {
                byte[] b = new byte[65536]; for (int k; (k = i.read(b)) > 0; ) { n += k; if (n > STORST) { f.delete(); throw new IOException("Filen er for stor"); } u.write(b, 0, k); }
            }
            long ventet = h.getContentLengthLong(); if (ventet > 0 && n < ventet + (svar == 206 ? har : 0)) throw new IOException("Nettet falt ut, fortsetter neste gang");
        } finally { h.disconnect(); }
        if (!sum(f).equalsIgnoreCase(sum)) { f.delete(); throw new IOException("Nedlastingen stemmer ikke med kontrollsummen"); }
        return f;
    }

    private static String sum(File f) throws Exception {
        MessageDigest d = MessageDigest.getInstance("SHA-256"); byte[] b = new byte[65536];
        try (InputStream i = new FileInputStream(f)) { for (int k; (k = i.read(b)) > 0; ) d.update(b, 0, k); }
        StringBuilder s = new StringBuilder(); for (byte x : d.digest()) s.append(String.format("%02x", x)); return s.toString();
    }

    private static byte[] last(String adr, int maks) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(adr).openConnection();
        h.setConnectTimeout(20_000); h.setReadTimeout(30_000);
        if (h.getResponseCode() != 200) throw new IOException("GitHub svarte " + h.getResponseCode() + " på " + adr.substring(adr.lastIndexOf('/') + 1));
        try (InputStream i = h.getInputStream()) {
            return Oppsett.les(i, maks);
        }
    }
}
