package no.willumsen.bestemormeny;

import java.util.*;

/**
 * Lager et nytt kryssord for hver dag, i det uendelige. Samme dag gir alltid det samme. Ordene er delt i grupper som går på rundgang, så de ikke går igjen dag etter dag.
 * Ingen Android her, så den kan prøves på en PC. Resultatet er en linje: rad,kolonne,V eller L (bortover eller nedover),ORD,hint;…
 */
final class Kryssord {
    private Kryssord() { }
    static final int RADER = 9, KOL = 13; private static final int GRUPPER = 10, FORSOK = 8, LANGT = 6, KORT = 3, KORT_HVER = 4;
    /**
     * Sjekker ordene som er fulle, og bare dem. Riktige bokstaver flyttes fra utkast til fylt, gale fjernes fra utkast.
     * Gir rutene som var gale, eller null når ingen uløste ord er fulle.
     */
    static List<Integer> sjekk(char[] fylt, char[] utkast, List<int[]> ruter, List<String> fasit) {
        List<Integer> fulle = new ArrayList<>(), gale = new ArrayList<>(); for (int n = 0; n < ruter.size(); n++) { boolean full = true, lost = true; for (int q : ruter.get(n)) { if (fylt[q] == ' ') { lost = false; if (utkast[q] == ' ') full = false; } } if (full && !lost) fulle.add(n); }
        for (int n : fulle) for (int i = 0; i < ruter.get(n).length; i++) { int q = ruter.get(n)[i]; if (fylt[q] != ' ' || utkast[q] == ' ') continue; if (utkast[q] == fasit.get(n).charAt(i)) fylt[q] = utkast[q]; else gale.add(q); utkast[q] = ' '; }
        return fulle.isEmpty() ? null : gale;
    }
    /** Dager på rad med løst kryssord, til og med i dag. Er ikke dagens løst ennå, telles det til og med i går. */
    static int paaRad(Set<Long> dager, long idag) { long d = dager.contains(idag) ? idag : idag - 1; int n = 0; while (dager.contains(d - n)) n++; return n; }
    private static final class Brett { final char[][] g = new char[RADER][KOL]; final List<int[]> plass = new ArrayList<>(); final List<String> ord = new ArrayList<>(); int ruter; }

    static String lag(List<String[]> alle, long dag) {
        List<String[]> ord = new ArrayList<>(alle); ord.sort(Comparator.comparing(x -> x[0])); Collections.shuffle(ord, new Random(Math.floorDiv(dag, GRUPPER) * 7919L + 17)); // ny fordeling for hver runde
        int mine = (int) Math.floorMod(dag, (long) GRUPPER); Map<String, String> hint = new HashMap<>(); Map<String, Integer> vent = new HashMap<>(); List<String[]> med = new ArrayList<>(); for (int i = 0; i < ord.size(); i++) { if (ord.get(i)[0].length() > KORT || Math.floorMod(i + dag, (long) KORT_HVER) == 0) med.add(ord.get(i)); /* de korteste passer overalt, og ville ellers gått igjen hele tiden */ hint.put(ord.get(i)[0], ord.get(i)[1]); vent.put(ord.get(i)[0], i % GRUPPER == mine ? 0 : 1); }
        Random r = new Random(dag * 104729L + 31); Brett best = null; for (int f = 0; f < FORSOK; f++) { Brett b = ett(med, vent, r); if (best == null || b.ruter + b.ord.size() > best.ruter + best.ord.size()) best = b; }
        StringBuilder ut = new StringBuilder(); for (int i = 0; i < best.ord.size(); i++) { int[] p = best.plass.get(i); if (i > 0) ut.append(';'); ut.append(p[0]).append(',').append(p[1]).append(',').append(p[2] == 0 ? 'V' : 'L').append(',').append(best.ord.get(i)).append(',').append(hint.get(best.ord.get(i))); } return ut.toString();
    }
    private static Brett ett(List<String[]> ord, Map<String, Integer> vent, Random r) {
        Map<String, Double> vekt = new HashMap<>(); List<String> l = new ArrayList<>(); for (String[] x : ord) { l.add(x[0]); vekt.put(x[0], vent.get(x[0]) * 6 - x[0].length() * .5 + r.nextDouble() * 4); } l.sort(Comparator.comparing(vekt::get)); Brett b = new Brett();
        for (String o : l) if (o.length() >= LANGT) { legg(b, o, 2 + 2 * r.nextInt(3), r.nextInt(KOL - o.length() + 1), 0); break; }
        Set<String> brukt = new HashSet<>(b.ord); for (int runde = 0; runde < 2; runde++) for (String o : l) { if (brukt.contains(o)) continue; int[] p = finn(b, o, r); if (p != null) { legg(b, o, p[0], p[1], p[2]); brukt.add(o); } } return b;
    }
    /** Plassen der ordet krysser flest andre. Null når det ikke passer noe sted. */
    private static int[] finn(Brett b, String o, Random r) {
        int[] best = null; double poeng = 0; for (int y = 0; y < RADER; y++) for (int x = 0; x < KOL; x++) { char c = b.g[y][x]; if (c == 0) continue; for (int i = o.indexOf(c); i >= 0; i = o.indexOf(c, i + 1)) for (int d = 0; d < 2; d++) { int ry = d == 0 ? y : y - i, kx = d == 0 ? x - i : x, t = passer(b, o, ry, kx, d); if (t == 0) continue; double p = t + r.nextDouble() * .9; if (p > poeng) { poeng = p; best = new int[]{ry, kx, d}; } } } return best;
    }
    private static boolean fylt(Brett b, int y, int x) { return y >= 0 && x >= 0 && y < RADER && x < KOL && b.g[y][x] != 0; }
    /** Hvor mange ord det krysser, eller 0 når det ikke passer. Ruter ved siden av må være tomme, ellers blir det ord som ikke finnes. */
    private static int passer(Brett b, String o, int y, int x, int d) {
        int dy = d, dx = 1 - d, n = o.length(); if (y < 0 || x < 0 || y + dy * (n - 1) >= RADER || x + dx * (n - 1) >= KOL || fylt(b, y - dy, x - dx) || fylt(b, y + dy * n, x + dx * n)) return 0; int t = 0;
        for (int i = 0; i < n; i++) { int a = y + dy * i, k = x + dx * i; if (b.g[a][k] != 0) { if (b.g[a][k] != o.charAt(i)) return 0; t++; } else if (fylt(b, a + dx, k + dy) || fylt(b, a - dx, k - dy)) return 0; } return t == n ? 0 : t;
    }
    private static void legg(Brett b, String o, int y, int x, int d) { for (int i = 0; i < o.length(); i++) { int a = y + d * i, k = x + (1 - d) * i; if (b.g[a][k] == 0) b.ruter++; b.g[a][k] = o.charAt(i); } b.plass.add(new int[]{y, x, d}); b.ord.add(o); }
}
