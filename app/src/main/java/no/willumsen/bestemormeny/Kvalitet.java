package no.willumsen.bestemormeny;

import java.util.*;
import java.util.regex.*;

/** Sparer mobildata: fjerner de høyeste kvalitetene fra lista NRK-spilleren velger fra. 540p bruker rundt 40 % mindre enn 720p. */
final class Kvalitet {
    private Kvalitet() { }
    static final int TAK = 540; private static final Pattern HOYDE = Pattern.compile("RESOLUTION=\\d+x(\\d+)");
    /** Lista over kvaliteter heter alltid dette hos NRK. Bytter de navn, spilles det bare i full kvalitet. */
    static boolean gjelder(String sti) { return sti != null && sti.endsWith("/muxed.m3u8"); }
    /** Null hvis det ikke er noe å fjerne, eller ingenting ville blitt igjen. */
    static String kutt(String liste, int tak) {
        boolean lav = false, hoy = false; Matcher m = HOYDE.matcher(liste); while (m.find()) if (Integer.parseInt(m.group(1)) <= tak) lav = true; else hoy = true; if (!lav || !hoy) return null;
        StringBuilder ut = new StringBuilder(); boolean hopp = false;
        for (String l : liste.split("\\r?\\n")) {
            if (l.startsWith("#EXT-X-STREAM-INF")) { Matcher h = HOYDE.matcher(l); hopp = h.find() && Integer.parseInt(h.group(1)) > tak; }
            if (!hopp) ut.append(l).append('\n'); else if (!l.startsWith("#")) hopp = false; // adressen hører til linja over
        }
        return ut.toString();
    }
}
