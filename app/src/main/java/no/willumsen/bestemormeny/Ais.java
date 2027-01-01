package no.willumsen.bestemormeny;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Skipsposisjoner fra Kystverkets åpne AIS-strøm (NLOD). Kobler seg til i korte støt, for å spare mobildata. Ingen Android her, så den kan prøves på en PC. */
final class Ais {
    private Ais() { }
    private static final String VERT = "153.44.253.27"; private static final int PORT = 5631, MAKS_LINJE = 400, MAKS_BITE = 2_000_000;
    static final class Posisjon { int mmsi; double lat, lon, knop, kurs; }

    /** Lytter til et av skipene melder seg nærmere enn km, eller tida er ute. Null når ingen gjorde det. */
    static Posisjon finn(Set<Integer> skip, int ms, double lat, double lon, double km) throws IOException {
        long slutt = System.nanoTime() + ms * 1_000_000L; int lest = 0;
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(VERT, PORT), 8000); s.setSoTimeout(5000); InputStream i = new BufferedInputStream(s.getInputStream()); StringBuilder l = new StringBuilder();
            for (int b; System.nanoTime() < slutt && lest++ < MAKS_BITE && (b = i.read()) >= 0; ) {
                if (b != '\n') { if (l.length() < MAKS_LINJE) l.append((char) b); continue; }
                Posisjon p = tolk(l.toString()); l.setLength(0); if (p != null && skip.contains(p.mmsi) && km(lat, lon, p.lat, p.lon) <= km) return p;
            }
        } catch (SocketTimeoutException e) { return null; }
        return null;
    }
    /** Posisjonsmeldinger fra store skip (type 1, 2 og 3). De er alltid på én linje. */
    static Posisjon tolk(String linje) {
        int a = linje.indexOf("!"); if (a < 0) return null; String[] d = linje.substring(a).split(",", -1); if (d.length < 7 || !d[0].endsWith("VDM") || !d[1].equals("1")) return null;
        String n = d[5]; if (n.length() < 23) return null; StringBuilder b = new StringBuilder(n.length() * 6);
        for (int k = 0; k < n.length(); k++) { int v = n.charAt(k) - 48; if (v > 40) v -= 8; if (v < 0 || v > 63) return null; for (int q = 5; q >= 0; q--) b.append((v >> q & 1) == 1 ? '1' : '0'); }
        int type = tall(b, 0, 6); if (type < 1 || type > 3) return null; Posisjon p = new Posisjon(); p.mmsi = tall(b, 8, 38); p.knop = tall(b, 50, 60) / 10.0; p.lon = medFortegn(b, 61, 89) / 600000.0; p.lat = medFortegn(b, 89, 116) / 600000.0; p.kurs = tall(b, 116, 128) / 10.0;
        return Math.abs(p.lat) > 90 || Math.abs(p.lon) > 180 || p.knop > 102 ? null : p; // 91, 181 og 102,3 betyr «vet ikke»
    }
    static double km(double a1, double o1, double a2, double o2) { double x = Math.toRadians(o2 - o1) * Math.cos(Math.toRadians((a1 + a2) / 2)), y = Math.toRadians(a2 - a1); return Math.sqrt(x * x + y * y) * 6371; }
    private static int tall(CharSequence b, int fra, int til) { return Integer.parseInt(b.subSequence(fra, til).toString(), 2); }
    private static int medFortegn(CharSequence b, int fra, int til) { int v = tall(b, fra, til); return b.charAt(fra) == '1' ? v - (1 << til - fra) : v; }
}
