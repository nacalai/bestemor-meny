package no.willumsen.bestemormeny;

import android.content.Context;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** «Skjer på Sortland»: dato, hva og hvor. Seniorkino og konserter kommer først i utvalget, og hentes én gang i døgnet. */
public class SkjerActivity extends Side {
    private static final long FERSKT = 20 * 3600_000L; private static final int MINST = 4, MEST = 8; private boolean henter;
    private static File fil(Context c) { return new File(c.getCacheDir(), "skjer.html"); }
    /** Det vi har lagret. Leses gjerne fra hovedtråden, for det er en liten fil. */
    static List<Skjer.Ting> lagret(Context c) { LocalDate i = LocalDate.now(Kalender.NORGE); List<Skjer.Ting> h = husket; if (i.equals(husketDag) && h != null) return h; try { h = Skjer.tolk(new String(Files.readAllBytes(fil(c).toPath()), StandardCharsets.UTF_8), i); husket = h; husketDag = i; return h; } catch (IOException e) { return new ArrayList<>(); } }
    private static volatile List<Skjer.Ting> husket; private static volatile LocalDate husketDag;
    /** Kalles utenfor hovedtråden. Får vi ikke svar, eller er sida bygd om, beholdes den gamle lista. */
    static void hent(Context c) {
        if (System.currentTimeMillis() - fil(c).lastModified() < FERSKT) return;
        try { byte[] d = Nyheter.last(Skjer.ROT, 3_000_000); if (Skjer.tolk(new String(d, StandardCharsets.UTF_8), LocalDate.now(Kalender.NORGE)).isEmpty()) throw new IOException("fant ingen arrangementer"); File n = new File(c.getCacheDir(), "skjer.ny"); Files.write(n.toPath(), d); Files.move(n.toPath(), fil(c).toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); husket = null; } catch (IOException e) { android.util.Log.w("Meny", "Skjer på Sortland: " + e.getMessage()); }
    }
    @Override protected void onResume() { henter = true; super.onResume(); new Thread(() -> { hent(getApplicationContext()); hoved.post(() -> { henter = false; if (!isDestroyed()) tegn(); }); }).start(); }

    private static List<Skjer.Ting> utvalg(List<Skjer.Ting> alle) { List<Skjer.Ting> r = new ArrayList<>(); for (Skjer.Ting t : alle) if (Skjer.forHenne(t) && r.size() < MEST) r.add(t); for (Skjer.Ting t : alle) if (r.size() < MINST && !r.contains(t)) r.add(t); r.sort(Comparator.comparing(t -> t.naar)); return r; }
    private static String om(LocalDate d, LocalDate idag) { long n = ChronoUnit.DAYS.between(idag, d); return n <= 0 ? "I dag" : n == 1 ? "I morgen" : n < 14 ? "Om " + n + " dager" : "Om " + Math.round(n / 7.0) + " uker"; }
    static String klokka(LocalDateTime t) { return "klokka " + t.getHour() + (t.getMinute() == 0 ? "" : String.format(Locale.ROOT, ".%02d", t.getMinute())); }
    @Override void tegn() {
        LinearLayout rot = ramme("Skjer på Sortland", null), l = kol(); LocalDate idag = LocalDate.now(Kalender.NORGE); List<Skjer.Ting> v = utvalg(lagret(this));
        if (v.isEmpty()) { TextView t = dus(henter ? "Henter det som skjer …" : "Fikk ikke hentet det som skjer akkurat nå. Prøv igjen litt senere.", 34); t.setGravity(Gravity.CENTER); rot.addView(t, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot); return; }
        for (Skjer.Ting t : v) {
            LinearLayout k = kort(), b = kol(), m = kol(); k.setOrientation(LinearLayout.HORIZONTAL); k.setGravity(Gravity.CENTER_VERTICAL); k.setPadding(d(16), d(12), d(32), d(12)); LocalDate dag = t.naar.toLocalDate(); boolean snart = ChronoUnit.DAYS.between(idag, dag) <= 7; b.setGravity(Gravity.CENTER); b.setBackground(MenyActivity.flate(this, snart ? MenyActivity.KORALL : MenyActivity.PLOMME, 26)); b.setClickable(false); b.setPadding(0, d(10), 0, d(12));
            for (Object[] x : new Object[][]{{Kalender.dag(dag).substring(0, 3).toUpperCase(Locale.ROOT), 20}, {String.valueOf(dag.getDayOfMonth()), 46}, {Kalender.maaned(dag.getMonthValue()), 17}}) { TextView a = tekst((String) x[0], (int) x[1]); a.setTextColor(0xFFFFFFFF); a.setGravity(Gravity.CENTER); a.setIncludeFontPadding(false); b.addView(a); } k.addView(b, new LinearLayout.LayoutParams(d(136), -2));
            TextView a = tekst(t.tittel, 34), u = dus(Skjer.HVOR + ", " + klokka(t.naar), 25), n = tekst(om(dag, idag), 27); a.setMaxLines(2); a.setLineSpacing(0, .95f); n.setTextColor(ROD); m.setPadding(d(28), 0, d(18), 0); m.addView(a); m.addView(u); k.addView(m, new LinearLayout.LayoutParams(0, -2, 1)); k.addView(n); k.setContentDescription(Kalender.dag(dag) + " " + Kalender.dato(dag) + ": " + t.tittel + ", " + u.getText()); l.addView(k, lp(-1, -2, 0, 9));
        }
        ScrollView r = new ScrollView(this); r.setClipToPadding(false); r.setVerticalScrollBarEnabled(false); r.addView(l); rot.addView(new Pil(r, false, getColor(R.color.bunn), d(18), true), new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot);
    }
}
