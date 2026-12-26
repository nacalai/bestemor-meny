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
 * Viser teknisk drift: batteri, versjon, manglende apper og adb-port. Aldri skjerm, kamera, lyd eller hva hun bruker.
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
        String metode = d.length > 0 ? d[0] : "", sti = d.length > 1 ? d[1] : "";
        String ut; int kode = 200;
        try {
            if (metode.equals("GET") && sti.equals("/status")) ut = status().toString(2);
            else if (metode.equals("POST") && sti.equals("/hent")) { hent.run(); ut = "{\"ok\":true}"; }
            else if (metode.equals("POST") && sti.equals("/oppdater")) { OppdaterJobb.na(c); ut = "{\"ok\":true}"; }
            else if (metode.equals("POST") && sti.equals("/adb")) ut = new JSONObject().put("slattPa", sikreAdb(c)).put("porter", new JSONArray(apnePorter())).toString();
            else { kode = 404; ut = "{\"feil\":\"ukjent\"}"; }
        } catch (JSONException e) { kode = 500; ut = "{}"; }
        byte[] b = ut.getBytes(StandardCharsets.UTF_8);
        OutputStream s = k.getOutputStream();
        s.write(("HTTP/1.1 " + kode + " OK\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: " + b.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        s.write(b); s.flush();
    }

    private JSONObject status() throws JSONException {
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        SharedPreferences p = Oppsett.lager(c), u = OppdaterJobb.lager(c);
        return new JSONObject()
            .put("versjon", BuildConfig.VERSION_NAME).put("versjonskode", BuildConfig.VERSION_CODE)
            .put("android", Build.VERSION.RELEASE).put("modell", Build.MANUFACTURER + " " + Build.MODEL)
            .put("batteriProsent", b == null ? -1 : 100 * b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) / Math.max(1, b.getIntExtra(BatteryManager.EXTRA_SCALE, 100)))
            .put("lader", b != null && b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
            .put("batteriTemp", b == null ? 0 : b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0)
            .put("oppeMinutter", SystemClock.elapsedRealtime() / 60000)
            .put("oppsettHentet", new Date(p.getLong("hentet", 0)).toString()).put("oppsettFeil", p.getString("hentFeil", ""))
            .put("oppdatering", u.getString("status", "ikke sjekket ennå"))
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
