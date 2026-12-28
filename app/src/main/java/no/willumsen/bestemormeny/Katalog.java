package no.willumsen.bestemormeny;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/** Alt på NRK TV og podkastene, lagret på nettbrettet, så forslagene kommer mens hun skriver og tåler skrivefeil. Lista lages på nytt to ganger i uka av bestemor-oppsett. */
final class Katalog {
    private Katalog() { }
    private static final String ADR = "https://raw.githubusercontent.com/nacalai/bestemor-oppsett/katalog/nrk.tsv"; private static final long ALDER = 5 * 86_400_000L;
    private static volatile List<Emner.Emne> alle = Collections.emptyList(); private static volatile long sjekket;
    /** Kalles utenfor hovedtråden. */
    static synchronized void les(Context c) {
        File f = new File(c.getFilesDir(), "nrk.tsv"); if (alle.isEmpty()) { try { if (f.exists()) alle = Emner.lest(new FileInputStream(f)); if (alle.size() < 5000) alle = Emner.lest(c.getAssets().open("nrk.tsv")); } catch (IOException | RuntimeException e) { android.util.Log.w("Meny", "Katalog: " + e); } }
        long na = System.currentTimeMillis(); if (na - f.lastModified() < ALDER || na - sjekket < 3600_000L) return; sjekket = na;
        try { byte[] d = Nyheter.last(ADR, 8_000_000); List<Emner.Emne> l = Emner.lest(new ByteArrayInputStream(d)); if (l.size() < 5000) return; File ny = new File(c.getFilesDir(), "nrk.ny"); Files.write(ny.toPath(), d); if (ny.renameTo(f)) alle = l; } catch (IOException | RuntimeException e) { android.util.Log.w("Meny", "Ny katalog: " + e.getMessage()); }
    }
    /** Det hun har sett før, kommer foran når flere passer like godt. */
    static List<Emner.Treff> finn(Context c, String q, int antall) { Set<String> sett = new HashSet<>(); for (Nrk.Program p : Nrk.sist(c)) sett.add(p.serie.isEmpty() ? p.id : p.serie); return Emner.finn(alle, Emner.norm(q), antall, sett); }
    static Nrk.Program program(Emner.Emne e) { Nrk.Program p = new Nrk.Program(); p.type = e.type; p.id = e.id; p.tittel = e.tittel; if (!e.type.equals("program")) p.serie = e.id; p.bilde = e.bilde.isEmpty() ? "" : "https://gfx.nrk.no/" + e.bilde; return p; }
    static String slag(String type) { return type.equals("serie") ? "Serie på NRK" : type.equals("podkast") ? "Å høre på" : type.equals("yt") ? "Video" : "Program på NRK"; }
}
