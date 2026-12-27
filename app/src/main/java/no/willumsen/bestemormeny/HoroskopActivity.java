package no.willumsen.bestemormeny;

import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

/** Horoskop, dagens kort og månen. Egne, vennlige tekster, bare til underholdning. Samme tekst hele dagen. */
public class HoroskopActivity extends Side {
    private static final String[][] TEGN = {{"♈", "Væren", "21. mars til 20. april"}, {"♉", "Tyren", "21. april til 21. mai"}, {"♊", "Tvillingene", "22. mai til 21. juni"}, {"♋", "Krepsen", "22. juni til 22. juli"}, {"♌", "Løven", "23. juli til 23. august"}, {"♍", "Jomfruen", "24. august til 23. september"}, {"♎", "Vekten", "24. september til 23. oktober"}, {"♏", "Skorpionen", "24. oktober til 22. november"}, {"♐", "Skytten", "23. november til 21. desember"}, {"♑", "Steinbukken", "22. desember til 20. januar"}, {"♒", "Vannmannen", "21. januar til 19. februar"}, {"♓", "Fiskene", "20. februar til 20. mars"}};
    private int valgt = -1; private boolean liste, kortSnudd; private final Map<String, List<String>> t = new HashMap<>();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); valgt = getSharedPreferences("horoskop", MODE_PRIVATE).getInt("tegn", -1); liste = valgt < 0;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open("horoskop.txt"), StandardCharsets.UTF_8))) { for (String l; (l = r.readLine()) != null; ) { int i = l.indexOf('|'); if (i > 0) t.computeIfAbsent(l.substring(0, i), k -> new ArrayList<>()).add(l.substring(i + 1)); } } catch (IOException e) { finish(); }
    }
    @Override public void onBackPressed() { if (liste && valgt >= 0) { liste = false; tegn(); } else super.onBackPressed(); }
    /** Går gjennom alle setningene i blandet rekkefølge før noen kommer igjen. */
    private String trekk(String type, int tegn, LocalDate d) { List<String> l = new ArrayList<>(t.get(type)); long n = d.toEpochDay() + tegn * 7L; Collections.shuffle(l, new Random(type.hashCode() * 31L + n / l.size())); return l.get((int) (n % l.size())); }

    @Override void tegn() {
        if (liste) { velg(); return; } LocalDate i = LocalDate.now(Kalender.NORGE);
        LinearLayout rot = ramme(TEGN[valgt][1], mork("Andre stjernetegn", 28, v -> { liste = true; tegn(); })), to = new LinearLayout(this); to.setOrientation(staende() ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); to.setClipChildren(false);
        LinearLayout v = kort(); v.setPadding(d(36), d(16), d(36), d(16)); v.setGravity(Gravity.CENTER_VERTICAL);
        v.addView(dus(Kalender.stor(Kalender.dag(i)) + " " + Kalender.dato(i), 26)); TextView h = tekst(trekk("a", valgt, i) + " " + trekk("b", valgt, i) + " " + trekk("c", valgt, i), 34); h.setLineSpacing(0, 1.08f); h.setPadding(0, d(8), 0, d(14)); v.addView(h);
        int s = new Random(i.toEpochDay() * 13 + valgt).nextInt(40) + 1; String[] farge = {"rød", "blå", "grønn", "gul", "hvit", "lilla", "rosa", "oransje"}; v.addView(dus("Lykketall: " + s + "   Farge: " + farge[(int) ((i.toEpochDay() + valgt * 3) % 8)], 26)); to.addView(v, staende() ? lp(-1, 0, 6, 12) : lp(0, -1, 6, 12));
        LinearLayout h2 = kol(), k = kort(); k.setGravity(Gravity.CENTER); k.setPadding(d(20), d(12), d(20), d(12));
        if (!kortSnudd) { k.setBackground(MenyActivity.flate(this, 0xFF5D4A8A, 40)); TextView x = tekst("✨", 60); x.setGravity(Gravity.CENTER); k.addView(x); TextView y = tekst("Trekk dagens kort", 32); y.setTextColor(0xFFFFFFFF); y.setGravity(Gravity.CENTER); k.addView(y); k.setOnClickListener(x2 -> { kortSnudd = true; tegn(); }); }
        else { String[] c = trekk("kort", 0, i).split("\\|"); TextView x = tekst(c[0] + " " + c[1], 34); x.setGravity(Gravity.CENTER); k.addView(x); TextView y = tekst(c[2], 26); y.setGravity(Gravity.CENTER); k.addView(y); }
        h2.addView(k, lp(-1, 0, 1, 12)); LinearLayout m = kort(); m.setGravity(Gravity.CENTER); m.setPadding(d(16), d(8), d(16), d(8)); String[] mn = maane(i); TextView e = tekst(mn[0], 60); e.setGravity(Gravity.CENTER); m.addView(e); TextView w = tekst(mn[1], 30); w.setGravity(Gravity.CENTER); m.addView(w); TextView w2 = dus(mn[2], 24); w2.setGravity(Gravity.CENTER); m.addView(w2); h2.addView(m, lp(-1, 0, 1, 12));
        to.addView(h2, staende() ? new LinearLayout.LayoutParams(-1, 0, 6) : new LinearLayout.LayoutParams(0, -1, 4)); rot.addView(to, new LinearLayout.LayoutParams(-1, 0, 1)); TextView f = dus("Skrevet for moro skyld.", 20); f.setGravity(Gravity.CENTER); rot.addView(f); vis(rot);
    }
    private void velg() {
        LinearLayout rot = ramme("Velg stjernetegn", null); int kol = staende() ? 3 : 4;
        for (int r = 0; r < 12 / kol; r++) { LinearLayout rad = new LinearLayout(this); rad.setClipChildren(false); for (int k = 0; k < kol; k++) { final int n = r * kol + k; LinearLayout v = kort(); v.setGravity(Gravity.CENTER); TextView a = tekst(TEGN[n][0], 46); a.setGravity(Gravity.CENTER); a.setIncludeFontPadding(false); v.addView(a); TextView b = tekst(TEGN[n][1], 32); b.setGravity(Gravity.CENTER); v.addView(b); TextView c = dus(TEGN[n][2], 19); c.setGravity(Gravity.CENTER); v.addView(c); v.setOnClickListener(x -> { getSharedPreferences("horoskop", MODE_PRIVATE).edit().putInt("tegn", n).apply(); valgt = n; liste = false; // siste valg huskes
                 tegn(); }); rad.addView(v, lp(0, -1, 1, 10)); } rot.addView(rad, new LinearLayout.LayoutParams(-1, 0, 1)); }
        vis(rot);
    }
    /** Månefase regnet fra nymånen 6. januar 2000 kl. 18.14 UTC. Kan bomme med et halvt døgn. */
    static String[] maane(LocalDate d) {
        double p = 29.530588853, a = (d.toEpochDay() + .5 - (LocalDate.of(2000, 1, 6).toEpochDay() + .76)) % p; if (a < 0) a += p; long full = Math.round((p / 2 - a + p) % p), ny = Math.round((p - a) % p); int f = (int) Math.floor(a / p * 8 + .5) % 8;
        String[] n = {"Nymåne", "Voksende månesigd", "Halvmåne", "Voksende måne", "Fullmåne", "Minkende måne", "Halvmåne", "Minkende månesigd"}; String neste = full <= ny ? (full == 0 ? "Fullmåne i dag" : "Fullmåne om " + full + (full == 1 ? " dag" : " dager")) : ny == 0 ? "Nymåne i dag" : "Nymåne om " + ny + (ny == 1 ? " dag" : " dager");
        return new String[]{new String(Character.toChars(0x1F311 + f)), n[f], neste};
    }
}
