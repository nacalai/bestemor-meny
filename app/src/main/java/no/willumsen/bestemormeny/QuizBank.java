package no.willumsen.bestemormeny;

import android.content.*;
import android.net.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/**
 * Alle spørsmålene i quizen, og valget av dem til en runde. Et spørsmål kommer ikke igjen før resten er brukt.
 * Fila lages av verktoy/quiz på familiens PC. Familiespørsmålene ligger bare på nettbrettet («quiz» i /lokalt), aldri i repoet.
 */
final class QuizBank {
    private QuizBank() { }
    static final String AGENT = "BestemorMeny/1.0"; static final int RUNDE = 8; static final String FAMILIEN = "Familien", NORD = "Nord-Norge", TEKST = "tekst", HVILKET_PROGRAM = "Hvilket program er dette?"; private static final double FAMILIE_SJANSE = .35, NY_FORAN = 60, SPRED = .25, JEVN_SLAG = .3, JEVN_KATEGORI = .12 /* 0 = alle like ofte */, OPPBRUKT = .3 /* alt er brukt: la andre gå foran */; static final int SMAA = 400, SMAA_HENT = 500; private static final int MAKS_MUSIKK = 2, MAKS_TEKST = 2; private static final int VENT_MS = 9000, MAKS_LYD_SVAR = 200_000;
    private static final Set<String> MUSIKK = Set.of("Nasjonalsanger", "Klassisk", "Musikk", "Instrumenter"), MERKER = Set.of("Kommunevåpen", "Logoer"), SITATER = Set.of("Hvem sa det?", "Hvor er dette fra?", "Hvem er jeg?") /* egen plass i runden, ellers drukner de blant tekstspørsmålene */;
    static final class Sporsmal {
        String type, tema, arg, tekst, fakta; final List<String> svar = new ArrayList<>(); // det første er riktig
        volatile int klar; volatile String adresse; // 0 = ikke hentet, 1 = klar, -1 = virker ikke
        String id() { if (!siden().isEmpty()) return type + arg + tekst; /* svaret endrer seg fra år til år */ List<String> a = new ArrayList<>(svar); Collections.sort(a); return type + arg + tekst + a; } /* «Hvilket land er størst?» finnes med mange ulike svar */ String rett() { return svar.get(0); }
        /** Datoen i «Hvor lenge er det siden …?», ellers tom. */
        String siden() { return arg.startsWith("siden:") ? arg.substring(6) : ""; }
        /** Må regne: god tid, og ingen bonus for å skynde seg. */
        boolean rolig() { return tema.equals("Hoderegning"); }
        boolean lokal; // lyden eller bildene følger med appen
        /** Må hentes fra nettet. */
        boolean nett() { return !lokal && seHor(); }
        /** Noe å se på eller høre på, så hun får lengre tid. */
        boolean seHor() { return type.equals("bilde") || type.equals("nrk") || velg() && !tema.equals("Flagg") || lyd(); } boolean velg() { return type.equals("velg"); }
        /** Bildene i «Trykk på riktig …», som adresse (eller landkode) og navn. Det første er riktig. */
        List<String[]> valg() { List<String[]> r = new ArrayList<>(); for (String d : arg.split(";")) { int i = d.lastIndexOf('>'); String f = d.substring(0, i); r.add(new String[]{lokal || tema.equals("Flagg") || f.startsWith("https://") ? f : Oppslag.filsti(f, SMAA_HENT), d.substring(i + 1)}); } return r; } boolean lyd() { return type.equals("lyd") || type.equals("lat") || type.equals("tema") || klipp(); } boolean klipp() { return type.equals("klipp"); } boolean kart() { return type.equals("by") || type.equals("del") || type.equals("trykk") || kropp(); } /** Et skjelett å trykke på. Virker som et kart, med bein i stedet for landsdeler. */ boolean kropp() { return type.equals("kropp"); }
        /** Spørsmål som ligner på hverandre for den som spiller. To slike kommer aldri etter hverandre. */
        String slag() { return kart() ? "kart" : SITATER.contains(tema) ? "sitat" : type.equals("bilde") && MERKER.contains(tema) ? "merke" : tema.equals("Fuglelyder") ? "fuglelyd" : type.equals("lyd") && !musikk() ? "lydeffekt" : type; }
        String kategori() { return type + "/" + tema; }
        boolean musikk() { return type.equals("lat") || type.equals("tema") || type.equals("lyd") && MUSIKK.contains(tema); }
    }
    private static final ExecutorService bak = Executors.newFixedThreadPool(2);

    private static Sporsmal les(String[] p) { Sporsmal s = new Sporsmal(); s.type = p[0]; s.tema = p[1]; s.arg = p[2]; s.tekst = p[3]; for (int i = 4; i < 7; i++) if (!p[i].isEmpty()) s.svar.add(p[i]); s.fakta = p[7]; if (!s.siden().isEmpty()) regnUt(s, LocalDate.now(Kalender.NORGE)); return s; }
    /** I fila står bare hvor mange år hvert svar bommer med. Det riktige er hele år fra datoen til i dag. */
    static void regnUt(Sporsmal s, LocalDate idag) { int n = Period.between(LocalDate.parse(s.siden()), idag).getYears(); s.svar.replaceAll(x -> (n + Integer.parseInt(x)) + " år"); }
    static List<Sporsmal> alle(Context c) throws IOException {
        List<Sporsmal> r = new ArrayList<>(3000); try (BufferedReader b = new BufferedReader(new InputStreamReader(c.getAssets().open("quiz-alle.tsv"), StandardCharsets.UTF_8))) { for (String l; (l = b.readLine()) != null; ) { String[] p = l.split("\t", -1); if (p.length == 8) r.add(les(p)); } }
        for (Sporsmal s : r) { if (s.type.equals("bilde")) s.lokal = QuizMedia.harBilde(c, s.arg); else if (s.velg() && s.seHor()) { s.lokal = true; for (String[] v : s.valg()) s.lokal &= QuizMedia.harBilde(c, v[0]); } else if (s.type.equals("lyd")) { s.adresse = QuizMedia.lyd(c, s.arg); s.lokal = s.adresse != null; } if (s.lokal) s.klar = 1; }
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
    /**
     * Ingenting uteblir: først velges slagene som har ventet lengst (lyd, kart, klipp …), og i hvert slag den kategorien som har ventet lengst.
     * Store slag kommer litt oftere enn små, så de små ikke brukes opp. I kategorien tas det spørsmålet som er brukt for lengst siden.
     * Ren logikk, så den kan prøves uten nettbrett.
     */
    static List<Sporsmal> velg(List<Sporsmal> alle, Map<Sporsmal, Long> sist, Random t) {
        List<Sporsmal> k = new ArrayList<>(alle), r = new ArrayList<>(); Collections.shuffle(k, t); k.sort(Comparator.comparingLong(sist::get)); Map<String, List<Sporsmal>> kat = new TreeMap<>(), slag = new TreeMap<>(); for (Sporsmal s : k) if (!s.tema.equals(FAMILIEN)) { kat.computeIfAbsent(s.kategori(), x -> new ArrayList<>()).add(s); slag.computeIfAbsent(s.slag(), x -> new ArrayList<>()).add(s); }
        if (t.nextDouble() < FAMILIE_SJANSE) for (Sporsmal s : k) if (s.tema.equals(FAMILIEN)) { r.add(s); break; }
        long[] brukt = sist.values().stream().filter(x -> x > 0).mapToLong(Long::longValue).sorted().toArray(); List<String> kategorier = etterTur(kat, sist, brukt, JEVN_KATEGORI, t), slagene = etterTur(slag, sist, brukt, JEVN_SLAG, t); slagene.remove(TEKST); for (int i = 0; i < MAKS_TEKST; i++) slagene.add(0, TEKST);
        for (int lemp = 0; r.size() < RUNDE && lemp < RUNDE; lemp++) for (String g : slagene) { if (r.size() >= RUNDE) break; Sporsmal ny = null; for (String n : kategorier) { if (ny != null) break; List<Sporsmal> l = kat.get(n); if (l.get(0).slag().equals(g)) for (Sporsmal s : l) if (passer(s, r, lemp)) { ny = s; break; } } if (ny != null) r.add(ny); }
        return stokk(r, t);
    }
    /** Navnene på gruppene, den som har ventet lengst, først. Hver gruppe har det sist brukte spørsmålet til slutt. */
    private static List<String> etterTur(Map<String, List<Sporsmal>> grupper, Map<Sporsmal, Long> sist, long[] brukt, double jevn, Random t) {
        Map<String, Double> tur = new HashMap<>(); for (Map.Entry<String, List<Sporsmal>> e : grupper.entrySet()) { List<Sporsmal> l = e.getValue(); long siste = sist.get(l.get(l.size() - 1)); int i = Arrays.binarySearch(brukt, siste + 1); double ventet = siste == 0 ? brukt.length + NY_FORAN : brukt.length - (i < 0 ? -i - 1 : i) + 1; tur.put(e.getKey(), ventet * Math.pow(l.size(), jevn) * (sist.get(l.get(0)) > 0 ? OPPBRUKT : 1) * (1 - SPRED + 2 * SPRED * t.nextDouble())); }
        List<String> r = new ArrayList<>(tur.keySet()); r.sort(Comparator.comparingDouble((String x) -> -tur.get(x))); return r;
    }
    /** Ett av hvert slag, høyst to tekstspørsmål og to med musikk, og aldri to om det samme. Lemp gir etter når det er lite å velge i, som uten nett. */
    private static boolean passer(Sporsmal s, List<Sporsmal> r, int lemp) {
        int slag = 0, musikk = 0, tema = 0; for (Sporsmal x : r) { if (x == s || x.rett().equals(s.rett()) || !s.arg.isEmpty() && s.arg.equals(x.arg)) return false; if (x.slag().equals(s.slag())) slag++; if (x.musikk()) musikk++; if (x.tema.equals(s.tema)) tema++; }
        return slag < (s.slag().equals(TEKST) ? MAKS_TEKST : 1) + lemp && tema < 1 + lemp && !(s.musikk() && musikk >= MAKS_MUSIKK + lemp / 2);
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
