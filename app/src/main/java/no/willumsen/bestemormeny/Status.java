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

    private final int port;
    Status(Context c, Runnable hent, int port) { super("status"); this.port = port; this.c = c; this.hent = hent; setDaemon(true); }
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

    /** Lytter hele tida, så siden også svarer etter nettbytte mens nettbrettet sover. svar() slipper bare inn Tailscale. */
    @Override public void run() {
        while (gar) {
            try (ServerSocket s = new ServerSocket()) {
                tjener = s; s.setReuseAddress(true); s.bind(new InetSocketAddress(port), 8);
                while (gar) try (Socket k = s.accept()) { svar(k); } catch (IOException | RuntimeException e) { if (s.isClosed()) break; }
            } catch (IOException e) { SystemClock.sleep(5000); }
        }
    }

    private static String linje(InputStream i) throws IOException { StringBuilder b = new StringBuilder(); for (int c; (c = i.read()) >= 0 && c != '\n'; ) { if (b.length() > 4000) throw new IOException("for lang linje"); if (c != '\r') b.append((char) c); } return b.toString(); }

    private void svar(Socket k) throws IOException {
        // Begge ender må være på Tailscale. Alt annet, som resten av hjemmenettet, blir lagt på uten svar.
        if (!erTailscale(k.getInetAddress()) || !k.getLocalAddress().equals(tailscale())) return;
        k.setSoTimeout(8000);
        InputStream inn = new BufferedInputStream(k.getInputStream()); String[] d = linje(inn).split(" ");
        String metode = d.length > 0 ? d[0] : "", sti = d.length > 1 ? d[1] : "", type = "application/json", vert = "", fra = ""; int lengde = 0;
        for (int n = 0; n < 60; n++) {
            String h = linje(inn); if (h.isEmpty()) break; int p = h.indexOf(':'); if (p < 0) continue; String navn = h.substring(0, p).toLowerCase(Locale.ROOT), v = h.substring(p + 1).trim();
            if (navn.equals("host")) vert = v; else if (navn.equals("origin")) fra = v; else if (navn.equals("content-length")) try { lengde = Integer.parseInt(v); } catch (NumberFormatException e) { lengde = -1; }
        }
        byte[] b; int kode = 200;
        // Andre nettsider skal ikke kunne lese eller endre noe gjennom nettleseren til den som er logget på Tailscale.
        // Navn uten punktum og *.ts.net deles bare ut av Tailscale, så ingen nettside kan late som den er her.
        boolean egen = (vert.equals(k.getLocalAddress().getHostAddress() + ":" + port) || vert.toLowerCase(Locale.ROOT).matches("[a-z0-9-]{1,63}(\\.[a-z0-9-]{1,63}\\.ts\\.net)?:" + port)) && (fra.isEmpty() || fra.equals("http://" + vert));
        try {
            if (!egen || lengde < 0 || lengde > 4_000_000) { kode = 403; b = tekst("{\"feil\":\"avvist\"}"); }
            else if (metode.equals("GET") && sti.equals("/status")) b = tekst(status().toString(2));
            else if (metode.equals("GET") && sti.equals("/")) { b = tekst(side()); type = "text/html"; }
            else if (metode.equals("GET") && sti.equals("/styr")) { try (InputStream f = c.getAssets().open("styr.html")) { b = Oppsett.les(f, 200_000); } type = "text/html"; }
            else if (metode.equals("GET") && sti.equals("/lokalt")) b = tekst(Lokalt.les(c).put("prove", Dev.pa(c)).toString());
            else if (metode.equals("GET") && sti.equals("/bilder")) { JSONArray a = new JSONArray(); for (File f : Lokalt.bilder(c)) a.put(f.getName()); b = tekst(a.toString()); }
            else if (metode.equals("GET") && sti.matches("/bilde/\\d+\\.jpg")) { File f = new File(Lokalt.bildemappe(c), sti.substring(7)); if (f.isFile()) { b = java.nio.file.Files.readAllBytes(f.toPath()); type = "image/jpeg"; } else { kode = 404; b = new byte[0]; } }
            else if (metode.equals("POST") && sti.equals("/lokalt")) { Lokalt.skriv(c, new JSONObject(new String(kropp(inn, lengde), StandardCharsets.UTF_8))); b = tekst("{\"ok\":true}"); }
            else if (metode.equals("POST") && sti.equals("/bilde")) {
                byte[] x = kropp(inn, lengde); android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options(); o.inJustDecodeBounds = true; android.graphics.BitmapFactory.decodeByteArray(x, 0, x.length, o);
                if (!"image/jpeg".equals(o.outMimeType) || o.outWidth > 2000 || o.outHeight > 2000 || Lokalt.bilder(c).size() >= 40) { kode = 400; b = tekst("{\"feil\":\"bilde\"}"); }
                else { java.nio.file.Files.write(new File(Lokalt.bildemappe(c), System.currentTimeMillis() + ".jpg").toPath(), x); b = tekst("{\"ok\":true}"); }
            }
            else if (metode.equals("POST") && sti.matches("/slettbilde/\\d+\\.jpg")) { new File(Lokalt.bildemappe(c), sti.substring(12)).delete(); b = tekst("{\"ok\":true}"); }
            else if (metode.equals("POST") && sti.equals("/serie")) { String n = null; try { n = Nrk.leggInn(c, new String(kropp(inn, lengde), StandardCharsets.UTF_8)); } catch (IOException e) { android.util.Log.w("Meny", "Serie: " + e.getMessage()); } if (n == null) kode = 400; b = tekst(new JSONObject().put("lagtInn", n == null ? "" : n).toString()); if (n != null) c.sendBroadcast(new android.content.Intent(KnappService.NYTT_OPPSETT).setPackage(c.getPackageName())); }
            else if (metode.equals("POST") && sti.equals("/hent")) { hent.run(); b = tekst("{\"ok\":true}"); }
            else if (metode.equals("POST") && sti.equals("/oppdater")) { OppdaterJobb.na(c); b = tekst("{\"ok\":true}"); }
            else if (metode.equals("POST") && sti.equals("/adb")) b = tekst(new JSONObject().put("slattPa", sikreAdb(c)).put("porter", new JSONArray(apnePorter())).toString());
            else { kode = 404; b = tekst("{\"feil\":\"ukjent\"}"); }
        } catch (JSONException | java.time.DateTimeException e) { kode = 400; b = tekst("{\"feil\":\"ugyldig\"}"); }
        OutputStream s = k.getOutputStream();
        s.write(("HTTP/1.1 " + kode + " OK\r\nContent-Type: " + type + (type.startsWith("image") ? "" : "; charset=utf-8") + "\r\nContent-Length: " + b.length + "\r\nCache-Control: no-store\r\nX-Frame-Options: DENY\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        s.write(b); s.flush();
    }
    private static byte[] tekst(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    private static byte[] kropp(InputStream i, int n) throws IOException { byte[] b = new byte[n]; for (int p = 0; p < n; ) { int r = i.read(b, p, n - p); if (r < 0) throw new IOException("avbrutt"); p += r; } return b; }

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
    private static String tailscaleTekst() { try { InetAddress a = tailscale(); return a == null ? "?" : a.getHostAddress(); } catch (SocketException e) { return "?"; } }
    private String side() throws JSONException {
        JSONObject j = status(); String t = j.getString("tilstand");
        String tekst = t.equals("samtale") ? "Hun er i en samtale" : t.equals("i bruk") ? "I bruk nå" : t.equals("kanskje") ? "Ser eller hører kanskje på noe" : "Ledig";
        String farge = t.equals("ledig") ? "#2E7D4F" : t.equals("kanskje") ? "#A86400" : "#B3261E";
        return "<!doctype html><html lang=no><meta charset=utf-8><meta name=viewport content='width=device-width'><meta http-equiv=refresh content=10><title>" + (Dev.pa(c) ? "Prøvenettbrettet" : "Bestemors nettbrett") + "</title>"
            + "<body style='margin:0;padding:32px 24px;font:20px/1.5 system-ui;background:#FFF4EA;color:#3C1F2D'><h1 style='font-size:40px;line-height:1.15;color:" + farge + "'>" + tekst + "</h1><p>" + siden(KnappService.sistTatt)
            + "</p><p>Skjermen er " + (j.getBoolean("skjermPa") ? "på" : "av") + ".<br>Batteri: " + j.getInt("batteriProsent") + " %, " + (j.getBoolean("lader") ? "lader" : "<b>lader ikke</b>") + ".<br>Versjon " + j.getInt("versjonskode") + (j.getString("oppsettFeil").isEmpty() ? "" : ", <b>oppsettet har en feil</b>") + ".</p>"
            + "<p><a style='display:block;max-width:420px;padding:16px 22px;border-radius:32px;background:#A0301F;color:#fff;font-weight:700;text-align:center;text-decoration:none' href=/styr>Styr: avtaler, taxi og bilder</a></p>"
            + "<p>Se og styre skjermen: åpne RustDesk og koble til <b>" + (tailscaleTekst()) + "</b></p></body></html>";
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
            .put("knapp", KnappService.knappStatus).put("trykkhjelp", TrykkService.paa()).put("ringevakt", RingerService.koblet).put("ringer", RingerService.ringer).put("sisteAnrop", RingerService.siste)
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
