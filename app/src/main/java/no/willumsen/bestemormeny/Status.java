package no.willumsen.bestemormeny;

import android.content.*;
import android.os.*;
import android.provider.Settings;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/**
 * Liten statusside for familien, bare på Tailscale-adressen (100.64.0.0/10 på et tun-grensesnitt).
 * Viser teknisk drift: batteri, versjon, manglende apper og adb-port. Viser også om nettbrettet er i bruk, men aldri skjerm, kamera, lyd eller hva hun bruker.
 */
final class Status extends Thread {
    static final int PORT = 8765;
    private final Context c; private final Runnable hent;
    private volatile boolean gar = true; private volatile ServerSocket tjener;

    Status(Context c, Runnable hent) { super("status"); this.c = c; this.hent = hent; setDaemon(true); }
    void stopp() { gar = false; try { if (tjener != null) tjener.close(); } catch (IOException ignorert) { } interrupt(); }

    static boolean erTailscale(InetAddress a) {
        byte[] b = a.getAddress();
        return b.length == 4 && (b[0] & 255) == 100 && (b[1] & 192) == 64;
    }
    static InetAddress tailscale() throws SocketException {
        for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces()))
            if (n.isUp() && n.getName().startsWith("tun"))
                for (InetAddress a : Collections.list(n.getInetAddresses())) if (erTailscale(a)) return a;
        return null;
    }

    @Override public void run() {
        while (gar) {
            try {
                InetAddress a = tailscale();
                if (a == null) { Thread.sleep(15_000); continue; }
                try (ServerSocket s = new ServerSocket()) {
                    tjener = s; s.setReuseAddress(true); s.bind(new InetSocketAddress(a, PORT), 8);
                    s.setSoTimeout(20_000);
                    while (gar) {
                        try (Socket k = s.accept()) { svar(k); }
                        catch (SocketTimeoutException e) { if (!a.equals(tailscale())) break; }
                        catch (IOException | RuntimeException e) { if (s.isClosed()) break; }
                    }
                }
            } catch (InterruptedException e) { return; }
            catch (Exception e) { SystemClock.sleep(15_000); }
        }
    }

    private void svar(Socket k) throws IOException {
        if (!erTailscale(k.getInetAddress())) return;
        k.setSoTimeout(5000);
        String linje = new BufferedReader(new InputStreamReader(k.getInputStream(), StandardCharsets.US_ASCII), 1024).readLine();
        String[] d = linje == null ? new String[0] : linje.split(" ");
        String type = "application/json"; String metode = d.length > 0 ? d[0] : "", sti = d.length > 1 ? d[1] : "";
        String ut; int kode = 200;
        try {
            if (metode.equals("GET") && sti.equals("/status")) ut = status().toString(2);
            else if (metode.equals("GET") && sti.equals("/")) { ut = side(); type = "text/html"; }
            else if (metode.equals("POST") && sti.equals("/hent")) { hent.run(); ut = "{\"ok\":true}"; }
            else if (metode.equals("POST") && sti.equals("/oppdater")) { OppdaterJobb.na(c); ut = "{\"ok\":true}"; }
            else if (metode.equals("POST") && sti.equals("/adb")) ut = new JSONObject().put("slattPa", sikreAdb(c)).put("porter", new JSONArray(apnePorter())).toString();
            else { kode = 404; ut = "{\"feil\":\"ukjent\"}"; }
        } catch (JSONException e) { kode = 500; ut = "{}"; }
        byte[] b = ut.getBytes(StandardCharsets.UTF_8);
        OutputStream s = k.getOutputStream();
        s.write(("HTTP/1.1 " + kode + " OK\r\nContent-Type: " + type + "; charset=utf-8\r\nContent-Length: " + b.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        s.write(b); s.flush();
    }

    /** "samtale", "i bruk", "kanskje" eller "ledig". Film uten trykk gir "kanskje", så den som vil koble til kan vente. */
    private String tilstand() {
        if (KnappService.samtale) return "samtale";
        if (!c.getSystemService(PowerManager.class).isInteractive()) return "ledig";
        long t = KnappService.sistTatt;
        if (t > 0 && System.currentTimeMillis() - t < 5 * 60_000L) return "i bruk";
        return c.getSystemService(android.media.AudioManager.class).isMusicActive() ? "kanskje" : "ledig";
    }
    private static String siden(long t) {
        if (t == 0) return "Ingen har tatt på skjermen siden appen startet.";
        long m = (System.currentTimeMillis() - t) / 60_000;
        return "Sist tatt på skjermen: " + (m < 1 ? "nå nettopp" : m < 60 ? "for " + m + " min siden" : "for " + m / 60 + " t " + m % 60 + " min siden");
    }
    private String side() throws JSONException {
        JSONObject j = status(); String t = j.getString("tilstand");
        String tekst = t.equals("samtale") ? "Hun er i en samtale" : t.equals("i bruk") ? "I bruk nå" : t.equals("kanskje") ? "Ser eller hører kanskje på noe" : "Ledig";
        String farge = t.equals("ledig") ? "#2E7D4F" : t.equals("kanskje") ? "#A86400" : "#B3261E";
        return "<!doctype html><html lang=no><meta charset=utf-8><meta name=viewport content='width=device-width'><meta http-equiv=refresh content=10><title>" + (Dev.pa(c) ? "Prøvenettbrettet" : "Bestemors nettbrett") + "</title>"
            + "<body style='margin:0;padding:32px 24px;font:20px/1.5 system-ui;background:#FFF4EA;color:#3C1F2D'><h1 style='font-size:40px;line-height:1.15;color:" + farge + "'>" + tekst + "</h1><p>" + siden(KnappService.sistTatt)
            + "</p><p>Skjermen er " + (j.getBoolean("skjermPa") ? "på" : "av") + ".<br>Batteri: " + j.getInt("batteriProsent") + " %, " + (j.getBoolean("lader") ? "lader" : "lader ikke") + ".</p></body></html>";
    }

    private JSONObject status() throws JSONException {
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        SharedPreferences p = Oppsett.lager(c);
        return new JSONObject()
            .put("tilstand", tilstand()).put("skjermPa", c.getSystemService(PowerManager.class).isInteractive())
            .put("sistTatt", KnappService.sistTatt == 0 ? "" : new Date(KnappService.sistTatt).toString())
            .put("prove", Dev.pa(c))
            .put("versjon", BuildConfig.VERSION_NAME).put("versjonskode", BuildConfig.VERSION_CODE)
            .put("android", Build.VERSION.RELEASE).put("modell", Build.MANUFACTURER + " " + Build.MODEL)
            .put("batteriProsent", b == null ? -1 : 100 * b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) / Math.max(1, b.getIntExtra(BatteryManager.EXTRA_SCALE, 100)))
            .put("lader", b != null && b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
            .put("batteriTemp", b == null ? 0 : b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0)
            .put("oppeMinutter", SystemClock.elapsedRealtime() / 60000)
            .put("oppsettHentet", new Date(p.getLong("hentet", 0)).toString()).put("oppsettFeil", p.getString("hentFeil", ""))
            .put("oppdatering", OppdaterJobb.status(c))
            .put("manglerApper", new JSONArray(Oppsett.manglendeApper(c)))
            .put("knappTillatt", Settings.canDrawOverlays(c)).put("hjemskjerm", KnappService.hjemPakke(c));
    }

    static boolean apen(int port, int ms) {
        try (Socket s = new Socket()) { s.connect(new InetSocketAddress("127.0.0.1", port), ms); return true; }
        catch (IOException e) { return false; }
    }
    /** Slår på trådløs feilsøking hvis appen har fått lov via adb. Porten testes først; innstillingen kan lyve. */
    static boolean sikreAdb(Context c) {
        if (apen(5555, 500)) return true;
        try {
            Settings.Global.putInt(c.getContentResolver(), "adb_wifi_enabled", 1);
            SystemClock.sleep(3000);
            return Settings.Global.getInt(c.getContentResolver(), "adb_wifi_enabled", 0) == 1;
        } catch (RuntimeException e) { return false; }
    }
    static List<Integer> apnePorter() {
        if (apen(5555, 500)) return Collections.singletonList(5555);
        ExecutorService e = Executors.newFixedThreadPool(48);
        List<Future<Integer>> f = new ArrayList<>();
        for (int i = 30000; i <= 50000; i++) { final int p = i; f.add(e.submit(() -> apen(p, 300) ? p : 0)); }
        List<Integer> r = new ArrayList<>();
        try { for (Future<Integer> x : f) { int p = x.get(); if (p > 0) r.add(p); } }
        catch (Exception ignorert) { } finally { e.shutdownNow(); }
        return r;
    }
}
