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
 * Prøvenettbrettet følger alltid bestemors versjon, også når det er slått av i oppsettet: når det slås på, og så hver time.
 */
public class OppdaterJobb extends JobService {
    static final int FAST = 10, NA = 11;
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
        if (j.getPendingJob(FAST) != null) return;
        j.schedule(jobb(c, FAST).setPeriodic(60 * 60_000L).setPersisted(true).build());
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
            try { sjekk(p.getJobId() == NA); } catch (Exception e) { logg(this, "Feil: " + e.getMessage()); }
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
        String rot = BuildConfig.KODEROT + eier + "/bestemor-meny/releases/latest/download/";
        JSONObject v = new JSONObject(new String(last(rot + "versjon.json", 20_000), StandardCharsets.UTF_8));
        int ny = v.getInt("versjonskode");
        if (ny <= BuildConfig.VERSION_CODE) { logg(this, "Har nyeste versjon"); return; }
        if (!na && !passerNa(modus)) { logg(this, "Versjon " + ny + " er klar, venter på et rolig tidspunkt"); return; }
        byte[] apk = last(BuildConfig.KODEROT + eier + "/bestemor-meny/releases/download/v" + ny + "/bestemor-meny.apk", 60_000_000);
        StringBuilder h = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(apk)) h.append(String.format("%02x", b));
        if (!h.toString().equalsIgnoreCase(v.getString("sha256"))) throw new IOException("Nedlastingen stemmer ikke med kontrollsummen");

        PackageInstaller pi = getPackageManager().getPackageInstaller();
        for (PackageInstaller.SessionInfo s : pi.getMySessions()) pi.abandonSession(s.getSessionId());
        PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        sp.setAppPackageName(getPackageName());
        sp.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int id = pi.createSession(sp);
        logg(this, "Installerer versjon " + ny);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (OutputStream u = s.openWrite("app", 0, apk.length)) { u.write(apk); s.fsync(u); }
            s.commit(PendingIntent.getBroadcast(this, id, new Intent(this, OppdaterSvar.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE).getIntentSender());
        }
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
