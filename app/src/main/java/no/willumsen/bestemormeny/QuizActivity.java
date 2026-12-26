package no.willumsen.bestemormeny;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Ti spørsmål om gangen, uten klokke. De som er brukt sist, kommer sist igjen. */
public class QuizActivity extends Side {
    private static final int RUNDE = 10;
    private final List<String[]> runde = new ArrayList<>(); private int nr, riktige, valgt = -1; private List<String> svar = new ArrayList<>();

    @Override protected void onCreate(Bundle b) { super.onCreate(b); ny(); }
    private void ny() {
        List<String[]> alle = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open("quiz.txt"), StandardCharsets.UTF_8))) { for (String l; (l = r.readLine()) != null; ) { String[] p = l.split("\\|", -1); if (p.length == 6) alle.add(p); } } catch (IOException e) { finish(); return; }
        SharedPreferences s = getSharedPreferences("quiz", MODE_PRIVATE); Collections.shuffle(alle); alle.sort(Comparator.comparingLong(p -> s.getLong(p[1], 0) / 60_000)); // stabil: blandet innenfor samme minutt
        runde.clear(); Map<String, Integer> tema = new HashMap<>();
        for (int grense = 2; runde.size() < RUNDE && grense < 20; grense++) for (String[] p : alle) if (runde.size() < RUNDE && !runde.contains(p) && tema.getOrDefault(p[0], 0) < grense) { runde.add(p); tema.merge(p[0], 1, Integer::sum); }
        Collections.shuffle(runde); nr = riktige = 0; sporsmal();
    }
    private void sporsmal() { valgt = -1; if (nr < runde.size()) { svar = new ArrayList<>(Arrays.asList(runde.get(nr)).subList(2, 5)); Collections.shuffle(svar); } }

    @Override void tegn() {
        if (nr >= runde.size()) { slutt(); return; }
        String[] p = runde.get(nr); LinearLayout rot = ramme("Quiz", null);
        TextView t = dus("Spørsmål " + (nr + 1) + " av " + runde.size() + "  ·  " + p[0], 26); t.setPadding(d(16), d(8), 0, 0); rot.addView(t);
        TextView q = tekst(p[1], 44); q.setGravity(Gravity.CENTER); q.setPadding(d(40), 0, d(40), 0); rot.addView(q, new LinearLayout.LayoutParams(-1, 0, 4));
        LinearLayout r = new LinearLayout(this); r.setOrientation(staende() ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); r.setClipChildren(false);
        for (int i = 0; i < 3; i++) {
            final int n = i; boolean rett = svar.get(i).equals(p[2]); LinearLayout v = kort(); v.setGravity(Gravity.CENTER); v.setPadding(d(16), d(10), d(16), d(10));
            TextView s = tekst((valgt >= 0 && rett ? "✓ " : "") + svar.get(i), 34); s.setGravity(Gravity.CENTER); v.addView(s);
            if (valgt < 0) v.setOnClickListener(x -> svart(n));
            else if (rett) { v.setBackground(MenyActivity.flate(this, GRONN, 40)); s.setTextColor(0xFFFFFFFF); }
            else if (i == valgt) { v.setBackground(MenyActivity.flate(this, 0xFFE6D3C6, 40)); } else v.setAlpha(.45f);
            r.addView(v, staende() ? lp(-1, 0, 1, 12) : lp(0, -1, 1, 12));
        }
        rot.addView(r, new LinearLayout.LayoutParams(-1, 0, staende() ? 5 : 4));
        LinearLayout b = new LinearLayout(this); b.setGravity(Gravity.CENTER_VERTICAL); b.setPadding(d(16), d(10), d(12), 0); b.setMinimumHeight(d(100));
        if (valgt >= 0) {
            boolean rett = svar.get(valgt).equals(p[2]); TextView s = tekst((rett ? "Riktig! " : "Riktig svar er " + p[2] + ". ") + p[5], 28); s.setMaxLines(2); b.addView(s, new LinearLayout.LayoutParams(0, -2, 1));
            b.addView(lys(nr + 1 < runde.size() ? "Neste spørsmål" : "Se resultatet", 34, x -> { nr++; sporsmal(); tegn(); }));
        }
        rot.addView(b); vis(rot);
    }
    private void svart(int i) { valgt = i; if (svar.get(i).equals(runde.get(nr)[2])) riktige++; getSharedPreferences("quiz", MODE_PRIVATE).edit().putLong(runde.get(nr)[1], System.currentTimeMillis()).apply(); tegn(); }
    private void slutt() {
        LinearLayout rot = ramme("Quiz", null), m = kol(); m.setGravity(Gravity.CENTER);
        TextView a = tekst(riktige >= 8 ? "🏆" : riktige >= 5 ? "🌟" : "☕", 110); a.setGravity(Gravity.CENTER); m.addView(a);
        TextView t = tekst(riktige + " av " + runde.size() + " riktige", 60); t.setGravity(Gravity.CENTER); m.addView(t);
        TextView u = dus(riktige >= 8 ? "Imponerende!" : riktige >= 5 ? "Godt jobbet!" : "Takk for spillet!", 34); u.setGravity(Gravity.CENTER); u.setPadding(0, 0, 0, d(30)); m.addView(u);
        TextView n = lys("Ti nye spørsmål", 38, x -> { ny(); tegn(); }); n.setMinHeight(d(96)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.gravity = Gravity.CENTER; m.addView(n, p);
        rot.addView(m, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot);
    }
}
