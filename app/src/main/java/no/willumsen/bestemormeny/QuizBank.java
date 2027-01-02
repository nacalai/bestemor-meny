package no.willumsen.bestemormeny;

import android.content.*;
import android.net.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/**
 * Alle spørsmålene i quizen, og valget av dem til en runde. Et spørsmål kommer ikke igjen før resten er brukt.
 * Fila lages av verktoy/quiz på familiens PC. Familiespørsmålene ligger bare på nettbrettet («quiz» i /lokalt), aldri i repoet.
 */
final class QuizBank {
    private QuizBank() { }
    static final String AGENT = "BestemorMeny/1.0"; static final int RUNDE = 8; static final String FAMILIEN = "Familien", NORD = "Nord-Norge", NRK = "NRK", HVILKET_PROGRAM = "Hvilket program er dette?"; private static final double FAMILIE_SJANSE = .35, NORD_SJANSE = .6, NRK_SJANSE = .8, VELG_SJANSE = .8; static final int SMAA = 400, SMAA_HENT = 500; private static final int MAKS_MUSIKK = 2, MAKS_TEKST = 3, LEMPE = 4; private static final Map<String, Double> OFTE = Map.of("Gamle klipp", .5, "Kjenningsmelodier", .5, "Gamle ting", .4, "Lurespørsmål", .6, "Hva skjedde?", .4); /* tema hun skal møte ofte, til alle er brukt */ private static final int VENT_MS = 9000, MAKS_LYD_SVAR = 200_000;
    static final class Sporsmal {
        String type, tema, arg, tekst, fakta; final List<String> svar = new ArrayList<>(); // det første er riktig
        volatile int klar; volatile String adresse; // 0 = ikke hentet, 1 = klar, -1 = virker ikke
        String id() { List<String> a = new ArrayList<>(svar); Collections.sort(a); return type + arg + tekst + a; } /* «Hvilket land er størst?» finnes med mange ulike svar */ String rett() { return svar.get(0); }
        boolean nett() { return type.equals("bilde") || type.equals("nrk") || velg() && !tema.equals("Flagg") || lyd(); } boolean velg() { return type.equals("velg"); }
        /** Bildene i «Trykk på riktig …», som adresse (eller landkode) og navn. Det første er riktig. */
        List<String[]> valg() { List<String[]> r = new ArrayList<>(); for (String d : arg.split(";")) { int i = d.lastIndexOf('>'); String f = d.substring(0, i); r.add(new String[]{tema.equals("Flagg") || f.startsWith("https://") ? f : Oppslag.filsti(f, SMAA_HENT), d.substring(i + 1)}); } return r; } boolean lyd() { return type.equals("lyd") || type.equals("lat") || type.equals("tema") || klipp(); } boolean klipp() { return type.equals("klipp"); } boolean kart() { return type.equals("by") || type.equals("del") || type.equals("trykk"); }
        /** Spørsmål som ligner på hverandre for den som spiller. To slike kommer aldri etter hverandre. */
        String slag() { return kart() ? "kart" : type; }
        boolean musikk() { return type.equals("lat") || type.equals("tema") || type.equals("lyd") && !tema.equals("Fuglelyder"); }
    }
    private static final ExecutorService bak = Executors.newFixedThreadPool(2);

    private static Sporsmal les(String[] p) { Sporsmal s = new Sporsmal(); s.type = p[0]; s.tema = p[1]; s.arg = p[2]; s.tekst = p[3]; for (int i = 4; i < 7; i++) if (!p[i].isEmpty()) s.svar.add(p[i]); s.fakta = p[7]; return s; }
    static List<Sporsmal> alle(Context c) throws IOException {
        List<Sporsmal> r = new ArrayList<>(3000); try (BufferedReader b = new BufferedReader(new InputStreamReader(c.getAssets().open("quiz-alle.tsv"), StandardCharsets.UTF_8))) { for (String l; (l = b.readLine()) != null; ) { String[] p = l.split("\t", -1); if (p.length == 8) r.add(les(p)); } }
        JSONArray a = Lokalt.les(c).optJSONArray("quiz"); for (int i = 0; a != null && i < a.length(); i++) { String[] p = a.optString(i).split("\\|", -1); if (p.length == 7) r.add(les(new String[]{p[6].equals("navn") ? "navn" : "tekst", p[0], "", p[1], p[2], p[3], p[4], p[5]})); } return r;
    }
    private static SharedPreferences brukt(Context c) { return c.getSharedPreferences("quizbrukt", Context.MODE_PRIVATE); }
    static void brukt(Context c, Sporsmal s) { brukt(c).edit().putLong(Integer.toHexString(s.id().hashCode()), System.currentTimeMillis()).apply(); }
    static boolean nett(Context c) { ConnectivityManager m = c.getSystemService(ConnectivityManager.class); NetworkCapabilities n = m.getNetworkCapabilities(m.getActiveNetwork()); return n != null && n.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED); }

    static List<Sporsmal> runde(Context c, Random t) throws IOException {
        QuizKlipp.nyRunde(c); boolean nett = nett(c), lyd = !Fjernsyn.viser(); Map<String, ?> b = brukt(c).getAll(); List<Sporsmal> a = new ArrayList<>(); Map<Sporsmal, Long> sist = new HashMap<>();
        for (Sporsmal s : alle(c)) { Object v = b.get(Integer.toHexString(s.id().hashCode())); long n = v instanceof Long ? (Long) v : 0; if (s.type.equals("navn") && n > 0 || s.nett() && !nett || s.lyd() && !lyd) continue; a.add(s); sist.put(s, n); }
        return velg(a, sist, t);
    }
    /** Blander alt, tar ubrukte først, og passer på at runden blir variert. Ren logikk, så den kan prøves uten nettbrett. */
    static List<Sporsmal> velg(List<Sporsmal> alle, Map<Sporsmal, Long> sist, Random t) {
        List<Sporsmal> k = new ArrayList<>(alle), r = new ArrayList<>(); Collections.shuffle(k, t); k.sort(Comparator.comparingLong(sist::get)); Map<String, Integer> tema = new HashMap<>(), slag = new HashMap<>(); Set<String> nevnt = new HashSet<>();
        if (t.nextDouble() < FAMILIE_SJANSE) ta(k, r, tema, slag, nevnt, s -> s.tema.equals(FAMILIEN), 2); if (t.nextDouble() < NORD_SJANSE) ta(k, r, tema, slag, nevnt, s -> s.tema.equals(NORD), 2); if (t.nextDouble() < NRK_SJANSE) ta(k, r, tema, slag, nevnt, s -> s.tema.equals(NRK), 2);
        if (t.nextDouble() < VELG_SJANSE) ta(k, r, tema, slag, nevnt, Sporsmal::velg, 2);
        for (String o : new TreeSet<>(OFTE.keySet())) if (r.size() < RUNDE - 2 && t.nextDouble() < OFTE.get(o)) ta(k, r, tema, slag, nevnt, s -> s.tema.equals(o) && sist.get(s) == 0, 2);
        // så én av hvert slag som ikke er med ennå, i tilfeldig rekkefølge. Brukte spørsmål venter til det ikke er noe annet igjen
        List<String> slagene = new ArrayList<>(new TreeSet<>(k.stream().map(Sporsmal::slag).collect(java.util.stream.Collectors.toList()))); Collections.shuffle(slagene, t); for (String g : slagene) if (r.size() < RUNDE && !slag.containsKey(g)) ta(k, r, tema, slag, nevnt, s -> s.slag().equals(g) && sist.get(s) == 0, 2);
        for (int grense = 2; r.size() < RUNDE && grense < 9; grense++) while (r.size() < RUNDE && ta(k, r, tema, slag, nevnt, s -> !s.tema.equals(FAMILIEN), grense)) { }
        return stokk(r, t);
    }
    private static boolean ta(List<Sporsmal> k, List<Sporsmal> r, Map<String, Integer> tema, Map<String, Integer> slag, Set<String> nevnt, java.util.function.Predicate<Sporsmal> vil, int grense) {
        for (Sporsmal s : k) { if (r.contains(s) || !vil.test(s) || tema.getOrDefault(s.tema, 0) >= (grense > 2 ? grense - 1 : 1) || slag.getOrDefault(s.slag(), 0) >= (s.type.equals("tekst") ? MAKS_TEKST : 1) + grense - 2 || grense < LEMPE && s.musikk() && r.stream().filter(Sporsmal::musikk).count() >= MAKS_MUSIKK || nevnt.contains(s.rett()) || !s.arg.isEmpty() && nevnt.contains(s.arg)) continue;
            r.add(s); tema.merge(s.tema, 1, Integer::sum); slag.merge(s.slag(), 1, Integer::sum); nevnt.add(s.rett()); if (!s.arg.isEmpty()) nevnt.add(s.arg); return true; } return false;
    }
    /** Tilfeldig rekkefølge, men ikke to like etter hverandre, og først et spørsmål som ikke trenger nett. */
    private static List<Sporsmal> stokk(List<Sporsmal> r, Random t) {
        List<Sporsmal> best = r; int feil = 99; for (int i = 0; i < 200 && feil > 0; i++) { List<Sporsmal> p = new ArrayList<>(r); Collections.shuffle(p, t); int f = !p.isEmpty() && p.get(0).nett() ? 2 : 0; for (int j = 1; j < p.size(); j++) if (p.get(j).slag().equals(p.get(j - 1).slag()) || p.get(j).musikk() && p.get(j - 1).musikk()) f++; if (f < feil) { feil = f; best = p; } } return best;
    }

    /** Henter bildet eller finner lyden mens hun holder på med et annet spørsmål. */
    static void klargjor(Sporsmal s) {
        if (!s.nett() || s.klar != 0 || s.adresse != null) return; s.adresse = ""; bak.execute(() -> { try {
            if (s.type.equals("bilde")) { String u = Oppslag.filsti(s.arg, 960); if (Nyheter.bilde(u, 700) == null) throw new IOException("bilde"); s.adresse = u; }
            else if (s.velg()) { for (String[] v : s.valg()) if (Nyheter.bilde(v[0], SMAA) == null) throw new IOException("bilde"); }
            else if (s.type.equals("nrk")) { if (Nyheter.bilde(s.arg, 700) == null) throw new IOException("bilde"); s.adresse = s.arg; }
            else if (s.klipp() || s.type.equals("tema")) s.adresse = QuizKlipp.hent(s.arg, s.klipp() ? QuizKlipp.HOYDE_SE : QuizKlipp.HOYDE_HOR);
            else if (s.type.equals("lyd")) { finnes(s.arg); s.adresse = s.arg; }
            else s.adresse = lat(s.arg.split(",", -1)); s.klar = 1;
        } catch (IOException | JSONException | RuntimeException e) { s.klar = -1; android.util.Log.i("Meny", "Quiz: fikk ikke hentet " + s.type + " (" + e.getClass().getSimpleName() + ")"); } });
    }
    /** Lydprøven hos iTunes, ellers hos Deezer. Adressene hos Deezer går ut på dato, så de må slås opp hver gang. */
    private static String lat(String[] id) throws IOException, JSONException {
        if (!id[0].isEmpty()) try { JSONArray r = new JSONObject(new String(Nyheter.last("https://itunes.apple.com/lookup?country=NO&id=" + id[0], MAKS_LYD_SVAR), StandardCharsets.UTF_8)).getJSONArray("results"); String u = r.length() == 0 ? "" : r.getJSONObject(0).optString("previewUrl"); if (u.startsWith("https://")) return u; } catch (IOException | JSONException e) { if (id[1].isEmpty()) throw e; }
        if (id[1].isEmpty()) throw new IOException("ingen lyd"); String u = new JSONObject(new String(Nyheter.last("https://api.deezer.com/track/" + id[1], MAKS_LYD_SVAR), StandardCharsets.UTF_8)).optString("preview"); if (!u.startsWith("https://")) throw new IOException("ingen lyd"); return u;
    }
    private static void finnes(String u) throws IOException { HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection(); h.setRequestMethod("HEAD"); h.setConnectTimeout(VENT_MS); h.setReadTimeout(VENT_MS); h.setRequestProperty("User-Agent", AGENT); try { if (h.getResponseCode() != 200) throw new IOException("svar " + h.getResponseCode()); } finally { h.disconnect(); } }
}
