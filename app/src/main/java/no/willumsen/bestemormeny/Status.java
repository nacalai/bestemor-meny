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
 * Viser teknisk drift: batteri, versjon, manglende apper og adb-port. Viser også om nettbrettet er i bruk og hva slags side som er oppe, men aldri kamera, lyd, eller hva hun ser og leser. Det står på nettbrettet at familien kan se dette.
 * Selve skjermen vises bare for den som har logget inn med passord (Inngang). Da står pekeren framme hele tiden, eller det kommer en beskjed når det tas ett enkelt bilde.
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
        String metode = d.length > 0 ? d[0] : "", sti = d.length > 1 ? d[1] : "", type = "application/json", vert = "", fra = "", kaker = "", ekstra = ""; int lengde = 0;
        for (int n = 0; n < 60; n++) {
            String h = linje(inn); if (h.isEmpty()) break; int p = h.indexOf(':'); if (p < 0) continue; String navn = h.substring(0, p).toLowerCase(Locale.ROOT), v = h.substring(p + 1).trim();
            if (navn.equals("host")) vert = v; else if (navn.equals("origin")) fra = v; else if (navn.equals("cookie")) kaker = v; else if (navn.equals("content-length")) try { lengde = Integer.parseInt(v); } catch (NumberFormatException e) { lengde = -1; }
        }
        byte[] b; int kode = 200;
        // Andre nettsider skal ikke kunne lese eller endre noe gjennom nettleseren til den som er logget på Tailscale.
        // Navn uten punktum og *.ts.net deles bare ut av Tailscale, så ingen nettside kan late som den er her.
        boolean egen = (vert.equals(k.getLocalAddress().getHostAddress() + ":" + port) || vert.toLowerCase(Locale.ROOT).matches("[a-z0-9-]{1,63}(\\.[a-z0-9-]{1,63}\\.ts\\.net)?:" + port)) && (fra.isEmpty() || fra.equals("http://" + vert));
        try {
            if (!egen || lengde < 0 || lengde > 4_000_000) { kode = 403; b = tekst("{\"feil\":\"avvist\"}"); }
            else if (metode.equals("GET") && sti.equals("/status")) b = tekst(status().toString(2));
            else if (metode.equals("GET") && sti.equals("/")) { try (InputStream f = c.getAssets().open("panel.html")) { b = Oppsett.les(f, 200_000); } type = "text/html"; }
            else if (metode.equals("GET") && sti.equals("/logg")) b = tekst(Logg.les(c).toString());
            else if (metode.equals("GET") && (sti.equals("/andre/status") || sti.equals("/andre/logg")) || metode.equals("POST") && (sti.equals("/andre/hent") || sti.equals("/andre/rustdesk"))) b = andre(sti.substring(6));
            else if (metode.equals("GET") && sti.equals("/styr")) { try (InputStream f = c.getAssets().open("styr.html")) { b = Oppsett.les(f, 200_000); } type = "text/html"; }
            else if (metode.equals("GET") && sti.equals("/skjerm")) { try (InputStream f = c.getAssets().open("skjerm.html")) { b = Oppsett.les(f, 200_000); } type = "text/html"; }
            else if (metode.equals("GET") && sti.equals("/skjerm/status")) b = tekst(new JSONObject().put("prove", Dev.pa(c)).put("harPassord", Inngang.harPassord(c)).put("inne", Inngang.slipperInn(c, kaker)).put("sperret", Inngang.sperret()).put("kan", SkjermService.kan(c)).put("egenPil", Peker.utenforVideo).put("tilstand", tilstand()).put("gjor", gjor()).toString());
            else if (metode.equals("POST") && sti.equals("/skjerm/inn")) { String n = lengde > 1000 ? null : Inngang.inn(c, new String(kropp(inn, lengde), StandardCharsets.UTF_8)); if (n == null) { kode = 401; b = tekst(new JSONObject().put("sperret", Inngang.sperret()).toString()); } else { ekstra = "Set-Cookie: inne=" + n + "; Path=/skjerm; HttpOnly; SameSite=Strict; Max-Age=31536000\r\n"; b = tekst("{\"ok\":true}"); } }
            else if (metode.equals("POST") && sti.equals("/skjerm/tilbud")) { if (!Inngang.slipperInn(c, kaker) || fra.isEmpty()) { kode = 401; b = tekst("{}"); } else { String a = SkjermService.kobleTil(c.getApplicationContext(), new String(kropp(inn, Math.min(lengde, 60_000)), StandardCharsets.UTF_8)); if (a == null) kode = 503; b = tekst(a == null ? "" : a); type = "text/plain"; } }
            else if (metode.equals("POST") && sti.equals("/skjerm/bilde")) { if (!Inngang.slipperInn(c, kaker) || fra.isEmpty()) { kode = 401; b = tekst(new JSONObject().put("harPassord", Inngang.harPassord(c)).toString()); } else { byte[] x = Skjermbilde.ta(c); if (x == null) { kode = 503; b = tekst("{}"); } else { b = x; type = "image/jpeg"; Logg.skriv(c, "fjern", "Familien tok et bilde av skjermen"); } } }
            else if (metode.equals("GET") && sti.equals("/lokalt")) { JSONObject l = Lokalt.les(c).put("prove", Dev.pa(c)); l.put("ytNokkel", l.optString("ytNokkel").isEmpty() ? "" : "lagt inn"); l.put("kiNokkel", l.optString("kiNokkel").isEmpty() ? "" : Kortversjon.status(c)); b = tekst(l.toString()); } // nøkkelen vises aldri fram igjen
            else if (metode.equals("GET") && sti.equals("/bilder")) { JSONArray a = new JSONArray(); for (File f : Lokalt.bilder(c)) a.put(f.getName()); b = tekst(a.toString()); }
            else if (metode.equals("GET") && sti.matches("/bilde/\\d+\\.jpg")) { File f = new File(Lokalt.bildemappe(c), sti.substring(7)); if (f.isFile()) { b = java.nio.file.Files.readAllBytes(f.toPath()); type = "image/jpeg"; } else { kode = 404; b = new byte[0]; } }
            else if (metode.equals("POST") && sti.equals("/lokalt")) { Lokalt.skriv(c, new JSONObject(new String(kropp(inn, lengde), StandardCharsets.UTF_8))); Logg.skriv(c, "fjern", "Avtaler eller opplysninger endret"); b = tekst("{\"ok\":true}"); }
            else if (metode.equals("POST") && sti.equals("/bilde")) {
                byte[] x = kropp(inn, lengde); android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options(); o.inJustDecodeBounds = true; android.graphics.BitmapFactory.decodeByteArray(x, 0, x.length, o);
                if (!"image/jpeg".equals(o.outMimeType) || o.outWidth > 2000 || o.outHeight > 2000 || Lokalt.bilder(c).size() >= 40) { kode = 400; b = tekst("{\"feil\":\"bilde\"}"); }
                else { java.nio.file.Files.write(new File(Lokalt.bildemappe(c), System.currentTimeMillis() + ".jpg").toPath(), x); Logg.skriv(c, "fjern", "Nytt familiebilde lagt inn"); b = tekst("{\"ok\":true}"); }
            }
            else if (metode.equals("POST") && sti.matches("/slettbilde/\\d+\\.jpg")) { new File(Lokalt.bildemappe(c), sti.substring(12)).delete(); b = tekst("{\"ok\":true}"); }
            else if (metode.equals("POST") && sti.matches("/sted/[a-z]{2,20}")) { if (lengde > 20_000 || !fra.isEmpty() || !Sted.mottatt(c.getApplicationContext(), sti.substring(6), new String(kropp(inn, lengde), StandardCharsets.UTF_8))) { kode = 403; b = tekst("[]"); } else b = tekst("[]"); }
            else if (metode.equals("POST") && sti.equals("/serie")) { String n = null; try { n = Nrk.leggInn(c, new String(kropp(inn, lengde), StandardCharsets.UTF_8)); } catch (IOException e) { android.util.Log.w("Meny", "Serie: " + e.getMessage()); } if (n == null) kode = 400; b = tekst(new JSONObject().put("lagtInn", n == null ? "" : n).toString()); if (n != null) Logg.skriv(c, "fjern", "TV-program lagt inn"); if (n != null) c.sendBroadcast(new android.content.Intent(KnappService.NYTT_OPPSETT).setPackage(c.getPackageName())); }
            else if (metode.equals("POST") && sti.equals("/hent")) { hent.run(); Logg.skriv(c, "fjern", "Oppsettet hentet på nytt"); b = tekst("{\"ok\":true}"); }
            else if (metode.equals("POST") && sti.equals("/oppdater")) { OppdaterJobb.na(c); b = tekst("{\"ok\":true}"); }
            else if (metode.equals("POST") && sti.equals("/adb")) b = tekst(new JSONObject().put("slattPa", sikreAdb(c)).put("porter", new JSONArray(apnePorter())).toString());
            else if (metode.equals("POST") && sti.equals("/rustdesk")) { boolean ja = SkjermService.startReserve(c); if (!ja) kode = 409; b = tekst("{\"ok\":" + ja + "}"); }
            else { kode = 404; b = tekst("{\"feil\":\"ukjent\"}"); }
        } catch (JSONException | java.time.DateTimeException | java.security.GeneralSecurityException e) { kode = 400; b = tekst("{\"feil\":\"ugyldig\"}"); }
        OutputStream s = k.getOutputStream();
        s.write(("HTTP/1.1 " + kode + " OK\r\nContent-Type: " + type + (type.startsWith("image") ? "" : "; charset=utf-8") + "\r\nContent-Length: " + b.length + "\r\n" + ekstra + "Cache-Control: no-store\r\nX-Frame-Options: DENY\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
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
    /** Hva slags ting hun holder på med akkurat nå, så ingen forstyrrer. Aldri hvilket program eller hvilken sak, og det lagres ikke. */
    private String gjor() {
        Object x = KnappService.egenSkjerm; String r = "";
        if (x instanceof SpillerActivity) r = ((SpillerActivity) x).video() ? "Ser på video" : "Ser på TV"; else if (x instanceof KlippActivity) r = "Ser på korte klipp"; else if (x instanceof VideoActivity || x instanceof TvActivity || x instanceof KinoActivity || x instanceof EpisoderActivity || x instanceof OversiktActivity || x instanceof SokActivity) r = "Velger noe å se på eller høre på"; else if (x instanceof NyheterActivity || x instanceof RundeActivity || x instanceof NettActivity) r = "Leser nyheter"; else if (x instanceof NyttActivity) r = "Ser på noe nytt"; else if (x instanceof DagenActivity) r = "Leser om denne dagen"; else if (x instanceof VaerActivity) r = "Ser på været"; else if (x instanceof HjemActivity) r = "På hjemskjermen"; else if (x instanceof KryssordActivity) r = "Løser kryssord"; else if (x instanceof QuizActivity) r = "Tar en quiz"; else if (x instanceof SudokuActivity) r = "Løser sudoku"; else if (x instanceof KabalActivity) r = "Legger kabal"; else if (x instanceof YatzyActivity) r = "Spiller yatzy"; else if (x instanceof PuslespillActivity) r = "Legger puslespill"; else if (x instanceof MinneActivity) r = "Spiller memory"; else if (x instanceof OrdActivity) r = "Spiller ordspill"; else if (x instanceof SpillActivity) r = "Velger et spill"; else if (x instanceof KalenderActivity) r = "Ser i kalenderen"; else if (x instanceof SkjerActivity) r = "Ser hva som skjer på Sortland"; else if (x instanceof HoroskopActivity) r = "Leser horoskopet"; else if (x instanceof SporActivity) r = "Slår opp noe"; else if (x instanceof ApentActivity) r = "Ser på åpningstider"; else if (x instanceof SoppelActivity) r = "Ser når søppelet hentes"; else if (x instanceof StedActivity) r = "Ser hvor familien er"; else if (x instanceof FjernActivity) r = "Styrer TV-en"; else if (x instanceof NaerActivity) r = "Ser på et fly eller skip"; else if (x instanceof LydActivity) r = "Hører på noe"; else if (x instanceof MenyActivity) r = "I menyen «Mer»"; else if (x != null) r = "Bruker en av de andre sidene"; else if (KnappService.hosGrandmaCall) r = "Ser på familiebildene";
        return RadioService.lyder() ? (r.isEmpty() || x == null ? "Hører på radio" : r + ", med radio på") : r;
    }
    private static final java.util.concurrent.ExecutorService SPOR = java.util.concurrent.Executors.newSingleThreadExecutor(r -> { Thread x = new Thread(r, "andre"); x.setDaemon(true); return x; });
    private static final Set<String> SPORRES = java.util.concurrent.ConcurrentHashMap.newKeySet(); private static volatile byte[] andreLogg = "[]".getBytes(StandardCharsets.UTF_8);
    /** Svarer med en gang med det vi vet, og spør i bakgrunnen. Et nettbrett i dyp hvile kan bruke et halvt minutt på å våkne, og ingen skal stå i kø bak det. */
    private byte[] andre(String sti) {
        if ((!sti.equals("/logg") || System.currentTimeMillis() - Oppsett.lager(c).getLong("andreHort", 0) < 60_000) && SPORRES.add(sti)) SPOR.execute(() -> { try {
            for (int i = 0; i < (sti.equals("/logg") ? 1 : 8); i++) try { byte[] b = spor(sti.equals("/hent") || sti.equals("/rustdesk") ? "POST" : "GET", sti); if (sti.equals("/logg")) andreLogg = b; else if (sti.equals("/status")) Oppsett.lager(c).edit().putString("andre", new String(b, StandardCharsets.UTF_8)).putLong("andreHort", System.currentTimeMillis()).apply(); break; } catch (IOException e) { SystemClock.sleep(1000); }
        } catch (RuntimeException e) { android.util.Log.w("Meny", "Det andre nettbrettet: " + e); } finally { SPORRES.remove(sti); } });
        if (sti.equals("/logg")) return andreLogg; SharedPreferences p = Oppsett.lager(c); JSONObject o; try { o = new JSONObject(p.getString("andre", "{}")); } catch (JSONException e) { o = new JSONObject(); }
        try { o.put("hort", p.getLong("andreHort", 0)).put("naa", System.currentTimeMillis()); } catch (JSONException ignorert) { } return tekst(o.toString());
    }
    /** Enheten heter «bestemor» på Tailscale, eller «bestemortablet» til noen gir den nytt navn. */
    private static InetAddress bestemor() throws IOException { try { return InetAddress.getByName("bestemor"); } catch (UnknownHostException e) { return InetAddress.getByName("bestemortablet"); } }
    /** Spør det andre nettbrettet over Tailscale. Bare de faste adressene under kan nås. */
    private byte[] spor(String metode, String sti) throws IOException {
        InetAddress a = Dev.pa(c) ? bestemor() : InetAddress.getByName("8483a"); if (!erTailscale(a)) throw new IOException("ikke på Tailscale");
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(a, PORT), 5000); s.setSoTimeout(15_000); s.getOutputStream().write((metode + " " + sti + " HTTP/1.1\r\nHost: " + a.getHostAddress() + ":" + PORT + "\r\nContent-Length: 0\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII)); s.getOutputStream().flush();
            InputStream i = new BufferedInputStream(s.getInputStream()); if (!linje(i).contains(" 200 ")) throw new IOException("avvist"); while (!linje(i).isEmpty()) { } byte[] b = Oppsett.les(i, 300_000);
            if (!sti.equals("/status")) return b; try { return tekst(new JSONObject(new String(b, StandardCharsets.UTF_8)).put("adresse", a.getHostAddress()).toString()); } catch (JSONException e) { throw new IOException(e); }
        }
    }

    /** Hvem som kan dele hvor de er. Aldri hvor de er. */
    private JSONObject folk() { JSONObject f = Lokalt.les(c).optJSONObject("folk"); return f == null ? new JSONObject() : f; }
    private static String adresse() { try { InetAddress a = tailscale(); return a == null ? "" : a.getHostAddress(); } catch (SocketException e) { return ""; } }
    private JSONObject status() throws JSONException {
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        SharedPreferences p = Oppsett.lager(c);
        return new JSONObject()
            .put("skjerm", SkjermService.kan(c)).put("deler", SkjermService.deler()).put("folk", folk()).put("tilstand", tilstand()).put("gjor", gjor()).put("ferdigOm", SpillerActivity.slutter > System.currentTimeMillis() ? (SpillerActivity.slutter - System.currentTimeMillis()) / 60_000 + 1 : 0).put("adresse", adresse()).put("skjermPa", c.getSystemService(PowerManager.class).isInteractive())
            .put("sistTatt", KnappService.sistTatt == 0 ? "" : new Date(KnappService.sistTatt).toString())
            .put("nett", Drift.nett(c)).put("dataMb", Drift.data(c)).put("kurve", Drift.kurve(c)).put("ki", Kortversjon.status(c)).put("tv", new JSONObject().put("funnet", Fjernsyn.finnes()).put("modus", Fjernsyn.modus).put("versjon", Fjernsyn.versjon).put("iBruk", !Lokalt.les(c).optString("tv").isEmpty()))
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
