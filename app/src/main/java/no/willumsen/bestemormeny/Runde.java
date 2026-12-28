package no.willumsen.bestemormeny;

import java.util.*;
import java.util.regex.*;

/**
 * Velger de seks sakene hun får først: det nærmeste hjemme, det viktigste ellers, og noe hyggelig til slutt.
 * Hver sak står alltid for seg selv. At to saker ligner, brukes bare til å slippe samme tema to ganger i runden og til å spre lista.
 * Tar likheten feil, blir bare rekkefølgen en annen. Ingenting skjules, og alt finnes under «Flere nyheter».
 */
final class Runde {
    private Runde() { }
    static final int ANTALL = 6; private static final long TIME = 3600_000L;
    private static final Pattern ORD = Pattern.compile("[\\p{L}\\d]{4,}");
    /** Tungt stoff kan være med når det er viktig, men aldri først eller sist. */
    private static final Pattern TUNGT = Pattern.compile("(?i)\\b(død|døde|dødd|dødsfall|omkom|drep|drap|knivst|skutt|skyting|skadd|skadet|skadegrad|sykehus|voldt|vold|overgrep|misbruk|siktet|tiltalt|dømt|varetekt|fengs|terror|bombe|krig|angrep|angrip|drone|missil|ulykke|kollisjon|savnet|brann|kreft|selvmord|narko|promille|ran\\b|trus|konkurs|gravlagt|begrav|minneord|på taket|utforkjør|i grøft)");
    private static final Pattern LYST = Pattern.compile("(?i)(\\b(19[0-8]\\d)\\b|historie|gamle dager|minne[rs]?\\b|jubile|bursdag|fyller \\d|gull|vant|vinner|seier|fest|konsert|musikk|sang|kor\\b|revy|humor|latter|glede|glad|smil|lykke|drøm|kjærlighet|bryllup|baby|barnehage|skole|hund|katt|valp|hest|sau|lam\\b|kalv|fjøs|bonde|gård|hytte|fiske|ørn|hval|rein|elg|nordlys|vår\\b|sol|snø|tradisjon|oppskrift|baker|kake|strikk|håndarbeid|frivillig|hjelper|dugnad|gave|overrask|opplevelse|eventyr|reise|besøk)");
    /** Ikke egentlige nyheter: konkurranser, direktesendinger, boligsalg, tips og reklame. */
    private static final Pattern VEKK = Pattern.compile("(?i)(^siste\\b|siste nytt|^direkte|quiz|dødsannonse|kjøpt for|solgt for|\\bodds\\b|tippe|rabatt|annonsør|podkast|podcast|^se (video|bilde)|horoskop|kryssord|minutt for minutt)");
    /** Steder og navn som går igjen overalt, og derfor ikke sier at to saker handler om det samme. */
    private static final Set<String> VANLIG = new HashSet<>(Arrays.asList(("norge norges norsk norske nordmenn nordland vesterålen sortland andøya andenes lødingen bognes narvik tjeldsund salten helgeland harstad hadsel lofoten bodø tromsø oslo bergen trondheim finnmark troms russland trump donald europa sverige danmark kina politiet politi regjeringen stortinget "
        + "etter over under mellom siden flere ikke dette denne disse være blitt skal ville kunne måtte hadde mener sier ifølge mandag tirsdag onsdag torsdag fredag lørdag søndag desember januar februar mars april juni juli august september oktober november første andre tredje store stor mange hele helt også eller hvor hvordan derfor slik nytt nye saker året dager timer kveld natt morgen ettermiddag melder opplyser kommer gjør blir igjen ute inne fått tatt personer person folk mann kvinne landet verden").split(" ")));

    static final class Emne { final List<Nyheter.Sak> saker = new ArrayList<>(); Nyheter.Sak valgt; int kilder; double poeng; boolean tungt; }
    private static String alt(Nyheter.Sak s) { return s.tittel + " " + s.ingress; }
    private static Set<String> ord(String t) { Set<String> r = new HashSet<>(); Matcher m = ORD.matcher(t.toLowerCase(Locale.ROOT)); while (m.find()) if (!VANLIG.contains(m.group())) r.add(stamme(m.group())); return r; }
    private static String stamme(String o) { return o.length() > 6 ? o.substring(0, 6) : o; }
    static boolean lokal(Nyheter.Sak s) { return s.kilde.equals("VOL") || s.kilde.contains("Vesterålen"); }
    static boolean tungt(Nyheter.Sak s) { return TUNGT.matcher(alt(s)).find(); }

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
        Set<String> k = new HashSet<>(); Map<String, Integer> felles = new HashMap<>(); long nyest = 0; int plass = 99, tunge = 0; for (Nyheter.Sak s : e.saker) if (tungt(s)) tunge++; e.tungt = tunge * 2 > e.saker.size() || e.saker.size() == 1 && tunge == 1;
        for (Nyheter.Sak s : e.saker) { k.add(s.kilde); nyest = Math.max(nyest, s.tid); plass = Math.min(plass, s.plass); for (String w : ord(s.tittel)) felles.merge(w, 1, Integer::sum); }
        double best = -1e9; for (Nyheter.Sak s : e.saker) { Set<String> t = ord(s.tittel); double p = 0; for (String w : t) p += felles.get(w) - 1; p = p / Math.max(2, t.size()) + (s.kilde.startsWith("NRK") ? 1.2 : 0) + (s.bilde.isEmpty() ? 0 : 3) - s.plass * .03 - (nyest - s.tid) / (double) TIME * .04 - (s.tittel.startsWith("–") || s.tittel.startsWith("-") ? 1.5 : 0) - (s.tittel.contains("?") ? 1 : 0); if (!e.tungt && tungt(s)) p -= 6; if (t.size() < 3) p -= 1; if (lokal(s)) p += 6; /* står saken i lokalavisa, er det den hun får */ if (p > best) { best = p; e.valgt = s; } }
        e.kilder = k.size(); e.poeng = 3 * (k.size() - 1) + Math.min(4, e.saker.size() - 1) * .8 - plass * .12 - (System.currentTimeMillis() - nyest) / (double) TIME * .06 + (e.valgt.bilde.isEmpty() ? 0 : .5);
    }
    /** Nye saker siden sist, i den rekkefølgen hun får dem. Reservene kommer etter de seks, i tilfelle en sak ikke lar seg lese. */
    static List<Emne> velg(List<Nyheter.Sak> alle, long siden, Set<String> vist) {
        List<Nyheter.Sak> nye = new ArrayList<>(); for (Nyheter.Sak s : alle) if (s.tid > siden && !VEKK.matcher(s.tittel).find()) nye.add(s);
        List<Emne> e = emner(nye); e.removeIf(x -> { for (Nyheter.Sak s : x.saker) if (vist.contains(s.lenke)) return true; return false; }); e.sort((a, b) -> Double.compare(b.poeng, a.poeng)); List<Emne> naer = new ArrayList<>(), nord = new ArrayList<>(), land = new ArrayList<>();
        for (Emne x : e) { boolean v = false; for (Nyheter.Sak s : x.saker) if (lokal(s)) v = true; (v ? naer : x.valgt.gruppe.equals("lokalt") ? nord : land).add(x); }
        List<Emne> r = new ArrayList<>(); Emne slutt = null; double best = 0;
        for (Emne x : e) { if (x.tungt) continue; Matcher m = LYST.matcher(alt(x.valgt)); int treff = 0; while (m.find()) treff++; if (treff == 0) continue; double p = treff + (naer.contains(x) ? 1.5 : nord.contains(x) ? .7 : 0) + (x.valgt.bilde.isEmpty() ? 0 : 1) - x.kilder * .5; if (p > best) { best = p; slutt = x; } }
        for (List<Emne> l : Arrays.asList(naer, nord, land)) l.remove(slutt);
        // Hjemme, landet, Nordland, landet, hjemme. Høyst to tunge saker.
        ta(r, naer, 0); ta(r, land, 2); ta(r, nord, 2); ta(r, land, 2); ta(r, naer, 2);
        List<Emne> rest = new ArrayList<>(naer); rest.addAll(nord); rest.addAll(land); rest.sort((a, b) -> Double.compare(b.poeng, a.poeng)); int seks = ANTALL - (slutt == null ? 0 : 1); while (r.size() < seks && ta(r, rest, 2)) { } while (r.size() < seks && !rest.isEmpty()) r.add(rest.remove(0));
        if (slutt != null) r.add(slutt); r.addAll(rest.subList(0, Math.min(8, rest.size()))); return r;
    }
    /** Alle sakene i samme rekkefølge, men saker som ligner, får minst seks andre imellom så langt det går. */
    static List<Nyheter.Sak> spredt(List<Nyheter.Sak> alle) {
        Map<Nyheter.Sak, Emne> hos = new HashMap<>(); for (Emne e : emner(alle)) for (Nyheter.Sak s : e.saker) hos.put(s, e); List<Nyheter.Sak> igjen = new LinkedList<>(alle), r = new ArrayList<>(); ArrayDeque<Emne> siste = new ArrayDeque<>();
        while (!igjen.isEmpty()) { Nyheter.Sak v = null; for (Nyheter.Sak s : igjen) if (!siste.contains(hos.get(s))) { v = s; break; } if (v == null) v = igjen.get(0); igjen.remove(v); r.add(v); siste.add(hos.get(v)); if (siste.size() > 6) siste.poll(); } return r;
    }
    /** Tar den første som ikke gir flere enn så mange tunge saker. */
    private static boolean ta(List<Emne> r, List<Emne> fra, int tunge) { int har = 0; for (Emne x : r) if (x.tungt) har++; for (Emne x : fra) if (!x.tungt || har < tunge) { r.add(x); fra.remove(x); return true; } return false; }
}
