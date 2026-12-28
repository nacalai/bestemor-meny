package no.willumsen.bestemormeny;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Emnene hun kan slå opp, lagret på nettbrettet: de mest leste sidene på norsk Wikipedia, med andre navn på det samme. Forslagene kommer derfor med en gang, også ved skrivefeil.
 * Ingenting gjettes: hun velger selv riktig emne, og hvert emne peker på nøyaktig én side. Ingen Android her, så treffene kan prøves på en vanlig datamaskin.
 */
final class Emner {
    private Emner() { }
    static final class Emne { String tittel = "", om = "", bilde = "", type = "", id = "", o = ""; float les; String n; String[] navn = {}, ekte = {}; }
    static final class Treff { Emne e; float poeng; int trinn; String vis; }
    /** Det hun skrev, delt i hva hun lurer på og hvem eller hva det gjelder. */
    static final class Sporsmal { String om = "", hva = ""; }
    private static volatile List<Emne> alle = Collections.emptyList();
    static boolean klar() { return !alle.isEmpty(); }
    static synchronized void les(InputStream i) throws IOException {
        if (!klar()) alle = lest(i); }
    static List<Emne> lest(InputStream i) throws IOException {
        List<Emne> l = new ArrayList<>(); try (BufferedReader r = new BufferedReader(new InputStreamReader(i, StandardCharsets.UTF_8))) { for (String s; (s = r.readLine()) != null; ) { String[] d = s.split("\t", -1); if (d.length < 5) continue; Emne e = new Emne(); e.tittel = d[0]; e.om = d[1]; e.bilde = d[2]; e.les = Float.parseFloat(d[3]); e.n = norm(d[0]); if (!d[4].isEmpty()) { e.ekte = d[4].split("\\|"); e.navn = new String[e.ekte.length]; for (int k = 0; k < e.navn.length; k++) e.navn[k] = norm(e.ekte[k]); } if (d.length > 6) { e.type = d[5]; e.id = d[6]; e.o = norm(d[1]); } l.add(e); } } return l;
    }
    static String norm(String s) { return s.toLowerCase(Locale.ROOT).replace("aa", "å").replace('é', 'e').replace('è', 'e').replace('ü', 'y').replace('ö', 'ø').replace('ä', 'æ').replaceAll("[^a-zæøå0-9 ]+", " ").replaceAll("\\s+", " ").trim(); }

    private static final String[][] HVA = {{"hvor gam", "alder"}, {"hvor mange år", "alder"}, {"når ble født", "fodt"}, {"når er født", "fodt"}, {"når ble bygd", "startet"}, {"når ble bygget", "startet"}, {"når ble stiftet", "startet"}, {"når ble grunnlagt", "startet"}, {"når startet", "startet"}, {"når begynte", "startet"}, {"når døde", "dod"}, {"hvor høy", "hoyde"}, {"hvor mange bor", "folk"}, {"hvor mange mennesker", "folk"}, {"hvor mange innbyggere", "folk"}, {"hovedstad", "hovedstad"}, {"hvor stor", "storrelse"}};
    private static final Set<String> SMA = new HashSet<>(Arrays.asList("hva hvem hvor når hvorfor hvordan hvilken hvilket hvilke er var blir ble bli ligger bor bodde heter het kommer kom fra i på til av om med og en et ei den det de som for har hadde gammel gammelt gamle gammal høy høyt høye stor stort store mange mennesker innbyggere folk født døde død startet begynte bygd bygget stiftet grunnlagt hovedstaden hovedstad betyr mener vet du fortell meg vis finn søk jeg vil vite år året lang langt lever leve spiser finnes gjør laget skrev malte sang spilte fant oppfant oppdaget laga".split(" ")));
    static Sporsmal tolk(String q) {
        Sporsmal s = new Sporsmal(); String n = norm(q); List<String> o = new ArrayList<>(); boolean sp = n.matches("(hva|hvem|hvor|når|hvorfor|hvordan|hvilke[nt]?|fortell|vis|finn|søk|jeg|er|bor|har)( .*)?") || n.startsWith("hovedstad"); if (!sp) { s.om = n; return s; }
        for (String x : n.split(" ")) if (!SMA.contains(x)) o.add(x); s.om = String.join(" ", o);
        for (String[] h : HVA) { boolean alt = true; if (h[0].startsWith("hvor gam")) alt = n.startsWith("hvor gam"); else for (String x : h[0].split(" ")) if (!(" " + n).contains(" " + x)) alt = false; if (alt) { s.hva = h[1]; break; } } return s;
    }

    static List<Treff> finn(String q, int antall) {
        return finn(alle, tolk(q).om, antall, Collections.emptySet()); }
    /** Søker i en hvilken som helst liste. Det i «kjent» har hun brukt før, og kommer litt foran. */
    static List<Treff> finn(List<Emne> alle, String n, int antall, Set<String> kjent) {
        if (n.length() < 2) return new ArrayList<>(); List<Treff> r = sok(alle, n, false);
        if (beste(r) < 70) for (String e : new String[]{"ene", "ane", "er", "en", "et", "a", "e", "r", "s"}) if (n.endsWith(e) && n.length() - e.length() >= 3) for (Treff t : sok(alle, n.substring(0, n.length() - e.length()), false)) if (t.trinn >= 96) { t.trinn = 90; t.poeng -= 8; r.add(t); }
        if (n.length() >= 5 && beste(r) < 70) r.addAll(sok(alle, n, true)); if (!kjent.isEmpty()) for (Treff t : r) if (kjent.contains(t.e.id)) t.poeng += 15;
        int titler = 0; for (Treff t : r) if (t.trinn > 56) titler++; if (titler > 0 && n.contains(" ") || titler > 5) r.removeIf(t -> t.trinn == 56); // beskrivelsen teller bare når titlene ikke gir nok
        r.sort((a, b) -> Float.compare(b.poeng, a.poeng)); List<Treff> ut = new ArrayList<>(); Set<String> har = new HashSet<>(); for (Treff t : r) if (ut.size() < antall && har.add(t.e.tittel)) ut.add(t); return ut;
    }
    private static int beste(List<Treff> l) { int b = 0; for (Treff t : l) b = Math.max(b, t.trinn); return b; }
    private static List<Treff> sok(List<Emne> alle, String q, boolean slurv) {
        List<Treff> r = new ArrayList<>(); String[] ord = q.split(" ");
        for (Emne e : alle) { int b = slurv ? naer(q, e.n) : trinn(q, ord, e.n); String vis = e.tittel; if (b < 96) for (int k = 0; k < e.navn.length; k++) { String a = e.navn[k]; int x = slurv ? naer(q, a) - 3 : trinn(q, ord, a); if (!slurv && x == 100) x = 98; else if (!slurv && x > 0) x -= 8; if (x > b || x == b && !slurv && x >= 70 && vis != e.tittel && e.ekte[k].length() < vis.length()) { b = x; if (!slurv && x < 70) vis = e.tittel; else vis = e.ekte[k]; } if (b >= 96) break; }
            if (b < 55 && !slurv && !e.o.isEmpty() && q.length() >= 4 && iTeksten(ord, e.o)) b = 56; if (b < 55) continue; Treff t = new Treff(); t.e = e; t.vis = (b < 96 || slurv) && deler(vis, e.tittel) ? e.tittel : Character.toUpperCase(vis.charAt(0)) + vis.substring(1); t.trinn = b; t.poeng = b + e.les * (slurv ? 4 : 9) - Math.min(8, Math.max(0, e.n.length() - q.length()) * .25f); r.add(t); }
        return r;
    }
    /** «Kong Harald» og «Harald V» ligner nok til at sidens eget navn vises. «Nordlys» og «Aurora polaris» gjør det ikke, og da vises det hun kjenner. */
    private static boolean deler(String a, String b) { Set<String> x = new HashSet<>(Arrays.asList(norm(a).split(" "))); for (String o : norm(b).split(" ")) if (o.length() > 3 && x.contains(o)) return true; return a.equals(b); }
    private static boolean iTeksten(String[] ord, String o) { String m = " " + o; for (String x : ord) if (!m.contains(" " + x)) return false; return true; }
    private static int trinn(String q, String[] ord, String n) {
        if (n.equals(q)) return 100; if (n.startsWith(q)) return n.charAt(q.length()) == ' ' ? 84 : 80; String m = " " + n; if (ord.length == 1) return m.contains(" " + q) ? 62 : 0;
        for (String o : ord) if (!m.contains(" " + o)) return 0; return 66;
    }
    /** Nesten riktig skrevet: én feil i korte ord, to i lange. Sammenlikner bare så langt hun har skrevet. */
    private static int naer(String q, String n) {
        int maks = q.length() >= 9 ? 2 : 1, o = ordvis(q, n); if (o > 0) return o; if (n.length() < q.length() - maks) return 0; int d = avstand(q, n, maks); return d > maks ? 0 : (Math.abs(n.length() - q.length()) <= maks ? 72 : 56) - 7 * d;
    }
    /** Ord for ord: minst halvparten må stemme helt, resten kan ha én feil. «Der ingen skulle tro» finner «Der ingen skulle tru …». */
    private static int ordvis(String q, String n) {
        if (q.indexOf(' ') < 0 || n.length() + 4 < q.length()) return 0; String m = " " + n; String[] ord = q.split(" "), mot = null; int feil = 0; for (String o : ord) if (!m.contains(" " + o)) feil++; if (feil * 2 > ord.length) return 0;
        for (String o : ord) if (!m.contains(" " + o)) { if (o.length() < 3) return 0; if (mot == null) mot = n.split(" "); boolean ok = false; for (String x : mot) if (x.length() >= 3 && avstand(o, x, 1) <= 1) ok = true; if (!ok) return 0; } return 64 - 2 * feil;
    }
    private static int avstand(String a, String b, int maks) {
        int m = Math.min(b.length(), a.length() + maks); int[] pp = new int[m + 1], p = new int[m + 1], c = new int[m + 1]; for (int j = 0; j <= m; j++) p[j] = j;
        for (int i = 1; i <= a.length(); i++) { c[0] = i; int lav = c[0]; for (int j = 1; j <= m; j++) { int k = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1; c[j] = Math.min(Math.min(c[j - 1] + 1, p[j] + 1), p[j - 1] + k); if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) c[j] = Math.min(c[j], pp[j - 2] + 1); lav = Math.min(lav, c[j]); } if (lav > maks) return 99; int[] t = pp; pp = p; p = c; c = t; }
        int d = 99; for (int j = Math.max(0, a.length() - maks); j <= m; j++) d = Math.min(d, p[j]); return d;
    }
}
