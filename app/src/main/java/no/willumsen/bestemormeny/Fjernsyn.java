package no.willumsen.bestemormeny;

import android.content.*;
import android.media.AudioManager;
import android.net.nsd.*;
import android.os.*;
import android.util.Log;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/**
 * Forbindelsen til TV-en hennes. Står «tv» i de lokale opplysningene til «auto», finner nettbrettet den selv på hjemmenettet. Ellers gjør denne ingenting.
 * Historikken eies fortsatt av nettbrettet: det TV-en har vist, skrives hit før TV-en får kvittering.
 */
final class Fjernsyn {
    private Fjernsyn() { }
    static final int PORT = 8791;
    private static final Handler hoved = new Handler(Looper.getMainLooper()); private static final Set<Runnable> lyttere = new CopyOnWriteArraySet<>(); private static final ExecutorService ut = Executors.newSingleThreadExecutor(), arbeid = Executors.newSingleThreadExecutor();
    private static Context app; private static Thread traad; private static volatile Socket sokkel; private static volatile boolean koblet; private static volatile long hjemSendt, bedt; private static volatile JSONObject ubesvart;
    static volatile String modus = "av"; static volatile int versjon; static volatile Nrk.Program program; static volatile long pos, lengde; static volatile int lyd = 50; static volatile boolean gar;

    static synchronized void start(Context c) { if (app == null) app = c.getApplicationContext(); if (traad == null) { traad = new Thread(Fjernsyn::kjor, "fjernsyn"); traad.setDaemon(true); traad.start(); } else traad.interrupt(); }
    static boolean finnes() { return koblet; }
    /** Noe er på TV-en nå, også når det står på pause. */
    static boolean viser() { return koblet && program != null && (modus.equals("spiller") || modus.equals("starter")) || venter(); }
    /** Hun har nettopp bedt om noe, og TV-en er på vei. */
    static boolean venter() { return program != null && bedt > 0 && SystemClock.elapsedRealtime() - bedt < 60_000; }
    static void lytt(Runnable r, boolean paa) { if (paa) lyttere.add(r); else lyttere.remove(r); }
    private static void meld() { hoved.post(() -> { for (Runnable r : lyttere) r.run(); }); }

    // --- det hun kan be om
    private static void send(JSONObject o) { ut.execute(() -> { Socket s = sokkel; if (s == null) return; try { s.getOutputStream().write((o + "\n").getBytes(StandardCharsets.UTF_8)); } catch (IOException e) { try { s.close(); } catch (IOException ignorert) { } } }); }
    static void si(String hva) { try { send(new JSONObject().put("k", hva)); } catch (JSONException ignorert) { } }
    static void lyd(int retning) { try { send(new JSONObject().put("k", "lyd").put("v", retning)); } catch (JSONException ignorert) { } }
    static void hopp(int sek) { try { send(new JSONObject().put("k", "hopp").put("s", sek)); } catch (JSONException ignorert) { } }
    static void spill(Context c, Nrk.Program p, long fra) {
        program = p; pos = fra; lengde = p.sek; gar = false; bedt = SystemClock.elapsedRealtime(); meld();
        arbeid.execute(() -> { long r = p.type.equals("program") ? Nrk.rulletekst(c.getApplicationContext(), p.id) : 0; try { JSONObject q = p.json(); if (lyd(p)) q.put("url", Nrk.lydadresse(p)); JSONObject b = new JSONObject().put("k", "spill").put("p", q).put("pos", fra).put("rull", r); if (p == program) ubesvart = b; send(b); } catch (JSONException | IOException e) { bedt = 0; program = null; meld(); } });
    }
    static boolean lyd(Nrk.Program p) { return p.type.equals("radio") || p.type.equals("episode"); }
    /** Sendes direkte, så det er ingenting å spole i. */
    static boolean direkte(Nrk.Program p) { return p.type.equals("radio") || p.type.equals("kanal"); }
    static void stopp() { bedt = 0; ubesvart = null; program = null; gar = false; si("stopp"); meld(); }
    static void slaaAv() { bedt = 0; ubesvart = null; program = null; gar = false; si("av"); meld(); }
    private static boolean opptatt; private static int toner; private static final int TONER_FOR_PAUSE = 2; // sekunder på rad, så en kort lyd ikke stopper TV-en
    /** Ringer det, eller snakker hun med noen, venter TV-en. Kalles hvert sekund så lenge det er noe på den. */
    private static void sjekkSamtale() { // hvert sekund
        // Lydmodus alene er ikke nok: GrandmaCall lar den stå på etter en samtale, og setter den ikke før noen svarer.
        boolean ringer = RingerService.ringer || app.getSystemService(AudioManager.class).getMode() == AudioManager.MODE_RINGTONE, samtale = KnappService.naaSamtale(); toner = KnappService.ringetone() ? toner + 1 : 0;
        boolean prat = ringer || samtale || toner >= TONER_FOR_PAUSE; String hva = ringer || !samtale && !KnappService.ringteSelv() ? "ringer" : "samtale";
        if (prat != opptatt || prat && !hva.equals(sistHva)) { opptatt = prat; sistHva = hva; try { send(new JSONObject().put("k", "ringer").put("paa", prat).put("hva", hva)); } catch (JSONException ignorert) { } }
        sjekkFerdig(samtale, prat);
    }
    private static String sistHva = ""; private static boolean snakket; private static int ro; private static final int RO_ETTER = 3, RO_SENEST = 10; // sekunder
    /** Etter en ekte samtale skal hun tilbake til fjernkontrollen. Bare ringing teller ikke: fikk hun ikke svar, vil hun kanskje prøve en annen. */
    private static void sjekkFerdig(boolean samtale, boolean prat) {
        if (samtale && !RingerService.ringer) snakket = true; if (prat) { ro = 0; return; } if (!snakket) return;
        if (++ro < RO_ETTER || ro < RO_SENEST && app.getSystemService(AudioManager.class).getMode() != AudioManager.MODE_NORMAL) return; snakket = false; ro = 0; if (viser()) KnappService.etterSamtale();
    }
    static void ringer() { if (koblet && !modus.equals("av")) hoved.post(Fjernsyn::sjekkSamtale); }
    private static final Runnable vakt = new Runnable() { @Override public void run() { hoved.removeCallbacks(this); if (!koblet || modus.equals("av")) { opptatt = snakket = false; ro = 0; return; } sjekkSamtale(); hoved.postDelayed(this, 1000); } };

    // --- forbindelsen
    private static SharedPreferences lager() { return app.getSharedPreferences("fjernsyn", Context.MODE_PRIVATE); }
    private static void sov(long ms) { try { Thread.sleep(ms); } catch (InterruptedException ignorert) { } }
    private static void kjor() {
        int feil = 0; while (true) {
            String v = Lokalt.les(app).optString("tv"); if (v.isEmpty()) { sov(10 * 60_000L); continue; } String adr = v.equals("auto") ? lager().getString("adresse", "") : v;
            if (!adr.isEmpty() && prov(adr)) { feil = 0; sov(1500); continue; } if (v.equals("auto") && feil++ % 4 == 0) { String ny = finn(); if (!ny.isEmpty() && !ny.equals(adr)) { lager().edit().putString("adresse", ny).apply(); continue; } }
            boolean brukes = app.getSystemService(PowerManager.class).isInteractive(); sov(brukes ? Math.min(30_000, 4000L + 4000L * feil) : 120_000);
        }
    }
    private static boolean prov(String adr) {
        boolean kom = false; try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(adr, PORT), 3500); s.setSoTimeout(26_000); s.setTcpNoDelay(true); sokkel = s; InputStream i = new BufferedInputStream(s.getInputStream()); ByteArrayOutputStream l = new ByteArrayOutputStream(); int b;
            while ((b = i.read()) >= 0) { if (b != '\n') { l.write(b); if (l.size() > 400_000) break; continue; } JSONObject o = new JSONObject(l.toString("UTF-8")); l.reset(); if (!o.has("s")) break; ta(o); if (!kom) { kom = koblet = true; hjemSendt = 0; JSONObject u = ubesvart; if (u != null && venter()) send(u); // falt nettet ut akkurat da hun trykket, prøver vi igjen
                meld(); hoved.post(vakt); } if (SystemClock.elapsedRealtime() - hjemSendt > 15 * 60_000L) hjem(); }
        } catch (IOException | JSONException | RuntimeException e) { if (kom) Log.i("Meny", "TV-en: " + e.getMessage()); } finally { sokkel = null; if (koblet) { koblet = false; if (!venter()) { gar = false; modus = "av"; } meld(); } }
        return kom;
    }
    private static long mb = -1, mbDag = -1;
    /** Databruken til pinnen, også når den er slått av. Gjelder bare måneden og dagen den ble meldt. */
    private static void husk(long m, long d) { if (m < 0 || m == mb && d == mbDag) return; mb = m; mbDag = d; lager().edit().putLong("mb", m).putLong("mbDag", d).putString("mbDato", java.time.LocalDate.now(Kalender.NORGE).toString()).apply(); }
    static long[] data(Context c) { SharedPreferences p = c.getSharedPreferences("fjernsyn", Context.MODE_PRIVATE); String i = java.time.LocalDate.now(Kalender.NORGE).toString(), d = p.getString("mbDato", ""); if (d.isEmpty()) return new long[]{-1, -1}; boolean maaned = d.startsWith(i.substring(0, 7)); return new long[]{maaned ? p.getLong("mb", -1) : 0, d.equals(i) ? p.getLong("mbDag", -1) : 0}; }
    private static void ta(JSONObject o) throws JSONException {
        versjon = o.optInt("v", versjon); husk(o.optLong("mb", -1), o.optLong("mbDag", -1));
        String m = o.optString("s"); JSONObject q = o.optJSONObject("p"); if (q != null && program != null && program.id.equals(q.optString("id")) && (m.equals("starter") || m.equals("spiller"))) ubesvart = null; boolean nytt = !m.equals(modus) || gar != o.optBoolean("gar") || lyd != o.optInt("lyd"), slutt = modus.equals("spiller") && !m.equals("spiller") && !m.equals("starter"), vekket = modus.equals("av") && !m.equals("av"); modus = m; lyd = o.optInt("lyd"); if (m.equals("spiller")) bedt = 0;
        if (q != null) { if (program == null || !program.id.equals(q.optString("id"))) { if (!venter()) { program = Nrk.Program.av(q); nytt = true; } } if (program != null && program.id.equals(q.optString("id"))) { pos = o.optLong("pos"); lengde = o.optLong("len"); gar = o.optBoolean("gar"); } } else if (!venter() && program != null) { program = null; gar = false; nytt = true; }
        JSONArray s = o.optJSONArray("sett"); for (int i = 0; s != null && i < s.length(); i++) { JSONObject x = s.getJSONObject(i); Nrk.Program p = Nrk.Program.av(x.getJSONObject("p")); if (!p.id.matches("[A-Za-z0-9_-]{3,40}") || !p.type.matches("program|yt|episode")) continue; Nrk.fraTv(app, p, x.optLong("pos"), x.optLong("len"), x.optBoolean("ferdig"), x.optLong("tid")); send(new JSONObject().put("k", "kvittert").put("id", p.id).put("tid", x.optLong("tid"))); }
        if (vekket) hoved.post(vakt); if (nytt) meld(); if (slutt || vekket) hjem();
    }
    /** Det TV-en viser på startsiden sin: det samme store kortet som på nettbrettet, det som går nå, og et forslag. */
    static void hjem() {
        if (!koblet) return; hjemSendt = SystemClock.elapsedRealtime(); arbeid.execute(() -> { try {
            Nrk.finnNeste(app); JSONArray k = new JSONArray(), b = new JSONArray(); Set<String> brukt = new HashSet<>(); Nrk.Videre v = Nrk.videre(app); Oppsett o = Oppsett.les(app);
            if (v != null) { Nrk.Program p = v.p; if (p.navn.isEmpty() && !p.serie.isEmpty()) Nrk.finnNavn(app, p, false); long igjen = p.sek - p.sett; boolean mer = v.over.startsWith("Mer fra"); JSONObject x = new JSONObject().put("over", v.over).put("navn", mer || p.navn.isEmpty() ? p.tittel : p.navn).put("under", p.neste || mer ? mer ? "" : p.tittel : p.sek > 0 && igjen > 0 ? Nrk.minutter(igjen).replace("min", igjen < 90 ? "minutt" : "minutter").replace(" t", igjen < 7200 ? " time" : " timer") + " igjen" : p.tittel).put("bilde", p.bilde).put("p", p.json()).put("rull", Nrk.rulletekst(app, p.id)); if (!p.neste && p.sek > 0) x.put("del", p.sett / (double) p.sek); k.put(x); brukt.add(p.id); }
            for (String id : o.kanaler) if (k.length() < 2) { Nrk.Program p = Nrk.kanal(app, id); if (p.under.isEmpty()) continue; long t = System.currentTimeMillis(); boolean naa = p.start <= t && p.slutt > t; String linje = p.under.split("\n")[0], begynner = linje.matches("Klokka \\d\\d\\.\\d\\d: .+") ? linje.substring(7, 12).replaceFirst("^0", "") : ""; JSONObject x = new JSONObject().put("over", "Direkte på " + p.tittel).put("logo", o.logoer.getOrDefault(p.tittel, "")).put("navn", begynner.isEmpty() ? linje : linje.substring(14)).put("under", begynner.isEmpty() ? "" : "Begynner klokka " + begynner).put("bilde", p.bilde).put("p", p.json()).put("slutt", p.slutt); if (naa) x.put("under", "Til klokka " + java.time.Instant.ofEpochMilli(p.slutt).atZone(Kalender.NORGE).format(java.time.format.DateTimeFormatter.ofPattern("H.mm")).replace(".00", "")).put("del", (t - p.start) / (double) Math.max(1, p.slutt - p.start)); k.put(x); }
            List<Nrk.Program> f = new ArrayList<>(); for (Nrk.Program p : Nrk.side(app, "frontpage")) if (!p.bilde.isEmpty() && brukt.add(p.id)) f.add(p); int fra = f.isEmpty() ? 0 : (int) Math.floorMod(System.currentTimeMillis() / (6 * 3600_000L), (long) Math.min(12, f.size())); for (int i = 0; i < f.size() && i < 14; i++) b.put(f.get(i).bilde);
            for (int i = 0; i < Math.min(12, f.size()) && k.length() < 3; i++) { Nrk.Program p = f.get((fra + i) % Math.min(12, f.size())); if (p.type.equals("serie")) { Nrk.Serie s = Nrk.serie(app, p.id); if (s.episoder.isEmpty()) continue; Nrk.Program e = s.episoder.get(Math.min(s.episoder.size() - 1, s.forsteSiste)); e.navn = s.tittel.isEmpty() ? p.tittel : s.tittel; if (e.bilde.isEmpty()) e.bilde = p.bilde; k.put(new JSONObject().put("over", "Kanskje noe for deg").put("navn", e.navn).put("under", e.tittel).put("bilde", p.bilde).put("p", e.json())); } else if (p.type.equals("program")) k.put(new JSONObject().put("over", "Kanskje noe for deg").put("navn", p.tittel).put("under", p.sek > 0 ? Nrk.minutter(p.sek).replace("min", "minutter") : "").put("bilde", p.bilde).put("p", p.json())); }
            JSONObject h = new JSONObject().put("k", "hjem").put("navn", Lokalt.les(app).optString("fornavn")).put("kort", k).put("bilder", b); String[] w = VaerActivity.naa(app); if (w != null) h.put("vaer", new JSONArray().put(w[0]).put(w[1])).put("sted", o.steder.isEmpty() ? "" : o.steder.get(0).navn); send(h);
        } catch (IOException | JSONException | RuntimeException e) { Log.w("Meny", "TV-siden: " + e.getMessage()); hjemSendt = SystemClock.elapsedRealtime() - 13 * 60_000L; } });
    }

    /** Leter i noen sekunder på hjemmenettet. */
    @SuppressWarnings("deprecation") private static String finn() {
        NsdManager n = app.getSystemService(NsdManager.class); if (n == null) return ""; BlockingQueue<String> svar = new ArrayBlockingQueue<>(4); NsdManager.DiscoveryListener l = new NsdManager.DiscoveryListener() {
            @Override public void onServiceFound(NsdServiceInfo i) { try { n.resolveService(i, new NsdManager.ResolveListener() { @Override public void onResolveFailed(NsdServiceInfo x, int k) { } @Override public void onServiceResolved(NsdServiceInfo x) { for (InetAddress a : x.getHostAddresses()) if (a instanceof Inet4Address) svar.offer(a.getHostAddress()); } }); } catch (RuntimeException ignorert) { } }
            @Override public void onServiceLost(NsdServiceInfo i) { } @Override public void onDiscoveryStarted(String t) { } @Override public void onDiscoveryStopped(String t) { } @Override public void onStartDiscoveryFailed(String t, int k) { } @Override public void onStopDiscoveryFailed(String t, int k) { } };
        try { n.discoverServices("_bestemortv._tcp", NsdManager.PROTOCOL_DNS_SD, l); String a = svar.poll(8, TimeUnit.SECONDS); return a == null ? "" : a; } catch (InterruptedException | RuntimeException e) { return ""; } finally { try { n.stopServiceDiscovery(l); } catch (RuntimeException ignorert) { } }
    }
}
