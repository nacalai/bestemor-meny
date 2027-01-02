package no.willumsen.bestemormeny;

import android.content.Context;
import java.util.*;
import java.util.regex.*;

/**
 * Velger sakene hun får først, fra 3 til 10 etter hvor mye som har skjedd: det nærmeste hjemme, det viktigste ellers, og noe hyggelig til slutt.
 * Hver sak står alltid for seg selv. At to saker ligner, brukes bare til å slippe samme tema to ganger i runden og til å spre lista.
 * Tar likheten feil, blir bare rekkefølgen en annen. Ingenting skjules, og alt finnes under «Flere nyheter».
 */
final class Runde {
    private Runde() { }
    private static final int MINST = 3, MEST = 10, MAKS_PER_KILDE = 3; private static final long TIME = 3600_000L;
    private static final Pattern ORD = Pattern.compile("[\\p{L}\\d]{4,}");
    /** Tungt stoff kan være med når det er viktig, men aldri først eller sist. */
    private static final Pattern TUNGT = Pattern.compile("(?i)\\b(død|døde|dødd|dødsfall|omkom|drep|drap|knivst|skutt|skyting|skadd|skadet|skadegrad|sykehus|voldt|vold|overgrep|misbruk|siktet|tiltalt|dømt|varetekt|fengs|terror|bombe|krig|angrep|angrip|drone|missil|ulykke|kollisjon|savnet|brann|kreft|selvmord|narko|promille|ran\\b|trus|konkurs|gravlagt|begrav|minneord|på taket|utforkjør|i grøft)");
    /** Rikspolitikk og storpolitikk. Hun er lei av det, så bare det aller største blir med i runden. Saker fra Nordland og Vesterålen slipper alltid til. */
    private static final Pattern POLITIKK = Pattern.compile("(?i)\\b(politikk|politisk|politiker|statsminister|regjering|storting|\\p{L}*minister(en)?\\b|statsråd|partileder|høyre-|arbeiderpartiet|ap-|frp\\b|senterpartiet|sosialistisk venstre|støre\\b|listhaug|trump|putin|zelensk|presidentvalg|president(en)?\\b|kongressen|valgkamp|stortingsvalg|velger(e|ne)\\b|nato\\b|eu-|sanksjon|diplomat|utenriks|cuba|iran\\b|israel|gaza|ukrain|russland|kreml|statsbudsjett|lovforslag)");
    private static final int STORT_NOK = 3; // så mange kilder må skrive om det
    static boolean politikk(Nyheter.Sak s) { return !s.gruppe.equals("lokalt") && POLITIKK.matcher(alt(s)).find(); }
    /** Store øyeblikk. De står ofte i bare én avis, og ville ellers druknet i det alle skriver om. */
    private static final Pattern STORT = Pattern.compile("(?i)(\\bverdensmester|\\b(vm|ol|em)-gull|\\b(vant|vinner|tok|tar) (vm|ol|em|gull|verdenscupen)\\b|olympisk mester|verdensrekord|historisk (seier|gull|triumf)|nobelpris|kongebryllup|kongelig baby)");
    static boolean stort(Nyheter.Sak s) { return STORT.matcher(alt(s)).find(); }
    /** Sport. Hun er ikke interessert, så den tas bort overalt. Bare de store øyeblikkene og det som hender de mest kjente i livet, slipper gjennom. */
    private static final Pattern SPORT = Pattern.compile("(?i)(\\b(fotball|håndball|langrenn|skiskyt|skisport|skihopp|hopprenn|hoppuka|hopper(en|ne)\\b|alpin(t|ist)|skirenn|tour de ski|verdenscup|premier league|champions league|europa league|eliteserie|toppserien|obos|la liga|bundesliga|landslag|glimt\\b|målscorer|midtstopper|keeper|hovedtrener|landslagstrener|treneren\\b|tidligere trener|midtbanespiller|overgangsvindu|formel 1|tennis|golf\\b|friidrett|ishockey|sykkelritt|sjakk|pallplass|\\p{L}*-(vm|em|ol)\\b|(vm|em|ol)-|(vm|em|ol)\\b)|bodø/glimt)");
    private static final String KJENTE = "(haaland|carlsen|klæbo|warholm|ødegaard|ingebrigtsen|hegerberg|svindal|ruud|hovland|johaug|bjørgen|kilde|mclaughlin|landslaget|norge\\b)", HENDT = "(\\p{L}*rekord|historisk|verdensmester|olympisk|gull\\b|medalje|(vunnet|vant|vinner|klar(e|t)? for|kvalifisert) \\p{L}*-?(vm|em|ol)\\b|(vm|em|ol)-(gull|finale|klar|tittel)|ballon d|bli(r|tt)? (far|mor|foreldre|pappa|mamma)|gifte|gift\\b|bryllup|forlov|baby|legger opp|gir seg)";
    private static final Pattern STOR_SPORT = Pattern.compile("(?i)(\\b" + KJENTE + ".*\\b" + HENDT + "|\\b" + HENDT + ".*\\b" + KJENTE + ")");
    static boolean sport(Nyheter.Sak s) {
        boolean er = s.kilde.contains("Sport") || s.lenke.contains("/sport/") || SPORT.matcher(lokal(s) ? s.tittel : alt(s)).find(); return er && !STORT.matcher(s.tittel).find() && !STOR_SPORT.matcher(s.tittel).find();
    }
    private static final Pattern LYST = Pattern.compile("(?i)(\\b(19[0-8]\\d)\\b|historie|gamle dager|minne[rs]?\\b|jubile|bursdag|fyller \\d|gull|vant|vinner|seier|fest|konsert|musikk|sang|kor\\b|revy|humor|latter|glede|glad|smil|lykke|drøm|kjærlighet|bryllup|baby|barnehage|skole|hund|katt|valp|hest|sau|lam\\b|kalv|fjøs|bonde|gård|hytte|fiske|ørn|hval|rein|elg|nordlys|vår\\b|sol|snø|tradisjon|oppskrift|baker|kake|strikk|håndarbeid|frivillig|hjelper|dugnad|gave|overrask|opplevelse|eventyr|reise|besøk)");
    /** Ikke egentlige nyheter: konkurranser, direktesendinger, boligsalg, tips og reklame. */
    private static final Pattern VEKK = Pattern.compile("(?i)(^siste\\b|siste nytt|^direkte|quiz|dødsannonse|kjøpt for|solgt for|\\bodds\\b|tippe|rabatt|annonsør|podkast|podcast|^se (video|bilde)|horoskop|kryssord|minutt for minutt)");
    /** Steder og navn som går igjen overalt, og derfor ikke sier at to saker handler om det samme. */
    private static final Set<String> VANLIG = new HashSet<>(Arrays.asList(("norge norges norsk norske nordmenn nordland vesterålen sortland andøya andenes lødingen bognes narvik tjeldsund salten helgeland harstad hadsel lofoten bodø tromsø oslo bergen trondheim finnmark troms russland trump donald europa sverige danmark kina politiet politi regjeringen stortinget "
        + "etter over under mellom siden flere ikke dette denne disse være blitt skal ville kunne måtte hadde mener sier ifølge mandag tirsdag onsdag torsdag fredag lørdag søndag desember januar februar mars april juni juli august september oktober november første andre tredje store stor mange hele helt også eller hvor hvordan derfor slik nytt nye saker året dager timer kveld natt morgen ettermiddag melder opplyser kommer gjør blir igjen ute inne fått tatt personer person folk mann kvinne landet verden").split(" ")));

    static final class Emne { final List<Nyheter.Sak> saker = new ArrayList<>(); Nyheter.Sak valgt; int kilder; double poeng; boolean tungt, stort, politikk; }
    private static String alt(Nyheter.Sak s) { return s.tittel + " " + s.ingress; }
    private static Set<String> ord(String t) { Set<String> r = new HashSet<>(); Matcher m = ORD.matcher(t.toLowerCase(Locale.ROOT)); while (m.find()) if (!VANLIG.contains(m.group())) r.add(stamme(m.group())); return r; }
    private static String stamme(String o) { return o.length() > 6 ? o.substring(0, 6) : o; }
    static boolean lokal(Nyheter.Sak s) { return s.kilde.equals("VOL") || s.kilde.contains("Vesterålen"); }
    static boolean tungt(Nyheter.Sak s) { return TUNGT.matcher(alt(s)).find(); }

    private static final long FORSIDE_MS = 24 * TIME; private static final double PER_HUS = 3, PER_SAK = .5, TOPP = 2.5, PER_PLASS = .25, LOKALT = 1.5, PER_TIME = .12, STORT_PLUSS = 5;
    /** NRK og NRK Nordland er samme hus, og det samme er de tre fra TV 2. */
    private static String hus(Nyheter.Sak s) { return s.kilde.startsWith("NRK") ? "NRK" : s.kilde.startsWith("TV 2") ? "TV 2" : s.kilde; }
    /**
     * De største sakene akkurat nå, størst først, én per tema. Teller hvor mange mediehus som skriver om det, hvor høyt de har det, og hvor nytt det er.
     * Det som skjer i Vesterålen får et påslag, ellers ville riksavisene alltid vunnet. Alvorlige saker er med, for det er de ofte når de er størst.
     */
    static List<Nyheter.Sak> storste(Context c, List<Nyheter.Sak> alle) {
        long na = System.currentTimeMillis(); List<Nyheter.Sak> l = new ArrayList<>(); for (Nyheter.Sak s : alle) if (na - s.tid < FORSIDE_MS && !s.abonnement && !VEKK.matcher(s.tittel).find()) l.add(s); Map<Nyheter.Sak, Double> poeng = new LinkedHashMap<>();
        for (Emne e : emner(l)) {
            Set<String> hus = new HashSet<>(); long nyest = 0; int plass = 99; boolean lokalt = false, sett = false, stort = false; Nyheter.Sak v = e.valgt; for (Nyheter.Sak s : e.saker) { hus.add(hus(s)); nyest = Math.max(nyest, s.tid); plass = Math.min(plass, s.plass); lokalt |= lokal(s); stort |= stort(s); sett |= Nyheter.lest(c, s.lenke); }
            if (sett || v == null) continue; double p = PER_HUS * (hus.size() - 1) + PER_SAK * Math.min(4, e.saker.size() - 1) + Math.max(0, TOPP - PER_PLASS * plass) + (lokalt ? LOKALT : 0) + (stort ? STORT_PLUSS : 0) - PER_TIME * (na - nyest) / TIME; poeng.put(v, p);
            if (android.util.Log.isLoggable("MenyTid", android.util.Log.DEBUG) && p > 2) android.util.Log.d("MenyTid", String.format(Locale.ROOT, "  størst %.1f, %d hus, %d saker, plass %d: %s", p, hus.size(), e.saker.size(), plass, v.tittel));
        }
        List<Nyheter.Sak> r = new ArrayList<>(poeng.keySet()); r.sort((a, b) -> Double.compare(poeng.get(b), poeng.get(a))); return r;
    }

    /** Andre saker om det samme som denne, nyest først. Tom liste når det ikke finnes noen. */
    static List<Nyheter.Sak> omDetSamme(Nyheter.Sak s, List<Nyheter.Sak> alle, int mest) {
        for (Emne e : emner(alle)) { boolean her = false; for (Nyheter.Sak x : e.saker) her |= x.lenke.equals(s.lenke); if (!her) continue; List<Nyheter.Sak> r = new ArrayList<>(); for (Nyheter.Sak x : e.saker) if (!x.lenke.equals(s.lenke) && !x.tittel.equals(s.tittel)) r.add(x); r.sort((a, b) -> Long.compare(b.tid, a.tid)); return r.size() > mest ? new ArrayList<>(r.subList(0, mest)) : r; } return new ArrayList<>();
    }

    /** Samler saker om det samme: samme egennavn som går igjen i flere saker, eller mange like, sjeldne ord. */
    static List<Emne> emner(List<Nyheter.Sak> saker) {
        int n = saker.size(); List<Set<String>> o = new ArrayList<>(); Map<String, Integer> antall = new HashMap<>(), stort = new HashMap<>(), lite = new HashMap<>(); int[] far = new int[n];
        for (int i = 0; i < n; i++) { far[i] = i; Set<String> x = ord(alt(saker.get(i))); o.add(x); for (String w : x) antall.merge(w, 1, Integer::sum);
            Matcher m = Pattern.compile("(?<=[\\p{L}\\d,»] )[\\p{L}\\d]{4,}").matcher(alt(saker.get(i))); while (m.find()) { String w = stamme(m.group().toLowerCase(Locale.ROOT)); (Character.isUpperCase(m.group().charAt(0)) ? stort : lite).merge(w, 1, Integer::sum); } }
        for (int i = 0; i < n; i++) for (int j = i + 1; j < n; j++) {
            double lik = 0; int felles = 0; boolean navn = false;
            for (String w : o.get(i)) if (o.get(j).contains(w)) { int a = antall.get(w); lik += Math.log(n / (double) a); felles++; int st = stort.getOrDefault(w, 0); if (a >= 3 && st >= 2 && st > 3 * lite.getOrDefault(w, 0)) navn = true; }
            if (navn && Math.abs(saker.get(i).tid - saker.get(j).tid) < 36 * TIME || felles >= 3 && lik > 9) { int a = i, b = j; while (far[a] != a) a = far[a]; while (far[b] != b) b = far[b]; far[Math.max(a, b)] = Math.min(a, b); }
        }
        Map<Integer, Emne> r = new LinkedHashMap<>(); for (int i = 0; i < n; i++) { int a = i; while (far[a] != a) a = far[a]; r.computeIfAbsent(a, k -> new Emne()).saker.add(saker.get(i)); }
        for (Emne e : r.values()) vurder(e); return new ArrayList<>(r.values());
    }
    /** Den saken som best dekker emnet står for alle. Er emnet stort nok, kommer det høyere. */
    private static void vurder(Emne e) {
        Set<String> k = new HashSet<>(); Map<String, Integer> felles = new HashMap<>(); long nyest = 0; int plass = 99, tunge = 0; int pol = 0; for (Nyheter.Sak s : e.saker) { if (tungt(s)) tunge++; if (politikk(s)) pol++; if (stort(s)) e.stort = true; } e.politikk = pol * 2 > e.saker.size(); e.tungt = tunge * 2 > e.saker.size() || e.saker.size() == 1 && tunge == 1;
        for (Nyheter.Sak s : e.saker) { k.add(s.kilde); nyest = Math.max(nyest, s.tid); plass = Math.min(plass, s.plass); for (String w : ord(s.tittel)) felles.merge(w, 1, Integer::sum); }
        double best = -1e9; for (Nyheter.Sak s : e.saker) { Set<String> t = ord(s.tittel); double p = 0; for (String w : t) p += felles.get(w) - 1; p = p / Math.max(2, t.size()) + (s.kilde.startsWith("NRK") ? 1.2 : 0) + (s.bilde.isEmpty() ? 0 : 3) - s.plass * .03 - (nyest - s.tid) / (double) TIME * .04 - (s.tittel.startsWith("–") || s.tittel.startsWith("-") ? 1.5 : 0) - (s.tittel.contains("?") ? 1 : 0); if (!e.tungt && tungt(s)) p -= 6; if (t.size() < 3) p -= 1; if (e.stort && stort(s)) p += 3; if (!e.politikk && politikk(s)) p -= 6; if (lokal(s)) p += 6; /* står saken i lokalavisa, er det den hun får */ if (p > best) { best = p; e.valgt = s; } }
        e.kilder = k.size(); e.poeng = 3 * (k.size() - 1) + Math.min(4, e.saker.size() - 1) * .8 - plass * .12 - (System.currentTimeMillis() - nyest) / (double) TIME * .06 + (e.valgt.bilde.isEmpty() ? 0 : .5) + (!e.tungt && e.stort ? 5 : 0) + (e.tungt ? 0 : Math.min(3, lyst(e.valgt)) * .5);
    }
    private static int lyst(Nyheter.Sak s) { Matcher m = LYST.matcher(alt(s)); int n = 0; while (m.find()) n++; return n; }
    /** De første «antall» er runden. Resten er reserver, i tilfelle en sak ikke lar seg lese. */
    static final class Valg { List<Emne> emner; int antall; }
    /** Nye saker siden sist, i den rekkefølgen hun får dem. */
    private static final int VIKTIGE = 3;
    /** «Toppnyheter»: den største saken først, så den viktigste lette, så den hyggeligste. Det hun har lest, er ikke med. */
    static List<Nyheter.Sak> viktigst(Context c, List<Nyheter.Sak> alle) {
        List<Nyheter.Sak> r = new ArrayList<>(), store = storste(c, alle); if (!store.isEmpty()) r.add(store.get(0)); Set<String> vekk = new HashSet<>(); for (Nyheter.Sak s : alle) if (Nyheter.lest(c, s.lenke)) vekk.add(s.lenke); if (!r.isEmpty()) for (Nyheter.Sak s : omDetSamme(r.get(0), alle, Integer.MAX_VALUE)) vekk.add(s.lenke);
        Valg v = velg(alle, System.currentTimeMillis() - FORSIDE_MS, vekk); List<Nyheter.Sak> lette = new ArrayList<>(); for (int i = 0; i < v.antall; i++) { Nyheter.Sak s = v.emner.get(i).valgt; if (!v.emner.get(i).tungt && !s.bilde.isEmpty() && !s.abonnement && !r.contains(s)) lette.add(s); }
        if (!lette.isEmpty()) r.add(lette.remove(0)); if (!lette.isEmpty()) r.add(lette.remove(lette.size() - 1)); for (Nyheter.Sak s : store) if (r.size() < VIKTIGE && !r.contains(s)) r.add(s); return r;
    }
    private static Valg velg(List<Nyheter.Sak> alle, long siden, Set<String> vist) {
        List<Nyheter.Sak> nye = new ArrayList<>(); for (Nyheter.Sak s : alle) if (s.tid > siden && !VEKK.matcher(s.tittel).find()) nye.add(s);
        List<Emne> e = emner(nye); e.removeIf(x -> { for (Nyheter.Sak s : x.saker) if (vist.contains(s.lenke)) return true; return false; }); e.sort((a, b) -> Double.compare(b.poeng, a.poeng)); boolean[] har = {false}; e.removeIf(x -> { if (x.valgt.gruppe.equals("sport") && x.kilder < 2 && !x.stort) return true; /* av sporten får hun bare det store */ if (!x.politikk) return false; if (x.kilder >= STORT_NOK && !har[0]) { har[0] = true; return false; } return true; }); List<Emne> naer = new ArrayList<>(), nord = new ArrayList<>(), land = new ArrayList<>();
        for (Emne x : e) { boolean v = false; for (Nyheter.Sak s : x.saker) if (lokal(s)) v = true; (v ? naer : x.valgt.gruppe.equals("lokalt") ? nord : land).add(x); }
        List<Emne> r = new ArrayList<>(); Emne slutt = null; double best = 0;
        for (Emne x : e) { if (x.tungt) continue; int treff = lyst(x.valgt); if (treff == 0) continue; double p = treff + (naer.contains(x) ? 1.5 : nord.contains(x) ? .7 : 0) + (x.valgt.bilde.isEmpty() ? 0 : 1) - x.kilder * .5; if (p > best) { best = p; slutt = x; } }
        for (List<Emne> l : Arrays.asList(naer, nord, land)) l.remove(slutt);
        // Hjemme, landet, Nordland, landet, hjemme. Høyst to tunge saker.
        int antall = (int) Math.max(MINST, Math.min(MEST, Math.round(Math.sqrt(e.size())))), plass = antall - (slutt == null ? 0 : 1); int nr = 0; for (List<Emne> l : Arrays.asList(naer, land, nord, land, naer)) if (r.size() < plass) ta(r, l, nr++ == 0 ? 0 : 2);
        List<Emne> rest = new ArrayList<>(naer); rest.addAll(nord); rest.addAll(land); rest.sort((a, b) -> Double.compare(b.poeng, a.poeng)); while (r.size() < plass && ta(r, rest, 2)) { }
        if (slutt != null) r.add(slutt); Valg v = new Valg(); v.antall = r.size(); r.addAll(rest.subList(0, Math.min(8, rest.size()))); v.emner = r; return v;
    }
    /** «Flere nyheter»: det nyeste først. Rikspolitikken ligger for seg selv til slutt, også den med det nyeste først. */
    static List<Nyheter.Sak> rekke(List<Nyheter.Sak> alle) { List<Nyheter.Sak> r = new ArrayList<>(alle); r.sort(Comparator.comparing((Nyheter.Sak s) -> politikk(s)).thenComparing(s -> -s.tid)); return r; }
    private static int fra(List<Emne> r, String kilde) { int n = 0; for (Emne x : r) if (x.valgt.kilde.equals(kilde)) n++; return n; }
    /** Tar den første som ikke gir flere enn så mange tunge saker, og ikke for mange fra samme avis. */
    private static boolean ta(List<Emne> r, List<Emne> fra, int tunge) { int har = 0; for (Emne x : r) if (x.tungt) har++; for (Emne x : fra) if ((!x.tungt || har < tunge) && fra(r, x.valgt.kilde) < MAKS_PER_KILDE) { r.add(x); fra.remove(x); return true; } return false; }
}
