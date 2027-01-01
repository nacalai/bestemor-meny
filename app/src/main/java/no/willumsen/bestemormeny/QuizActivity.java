package no.willumsen.bestemormeny;

import android.content.SharedPreferences;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Ti spørsmål om gangen. Hun får poeng, og litt ekstra hvis hun svarer mens streken øverst varer. Går den tom, skjer det ingenting: hun kan bruke så lang tid hun vil.
 * De spørsmålene som er brukt sist, kommer sist igjen. Små toner når hun svarer, men ikke når TV-en eller radioen står på.
 */
public class QuizActivity extends Side {
    private static final int RUNDE = 10, POENG = 10, BONUS = 5, FEIL = 0xFFB3261E; private static final long BONUSTID = 20_000, SPENNING = 900;
    private final List<String[]> runde = new ArrayList<>(); private int nr, riktige, valgt = -1, poeng, fikk, rekke; private boolean avslort, nettopp, nyRekord, ferdig; private long fra; private List<String> svar = new ArrayList<>();

    @Override protected void onCreate(Bundle b) { super.onCreate(b); ny(); }
    @Override protected void onResume() { if (valgt < 0) fra = SystemClock.elapsedRealtime(); super.onResume(); } // et anrop skal ikke koste henne bonusen
    private void ny() {
        List<String[]> alle = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open("quiz.txt"), StandardCharsets.UTF_8))) { for (String l; (l = r.readLine()) != null; ) { String[] p = l.split("\\|", -1); if (p.length == 6) alle.add(p); } } catch (IOException e) { finish(); return; }
        SharedPreferences s = getSharedPreferences("quiz", MODE_PRIVATE); Collections.shuffle(alle); alle.sort(Comparator.comparingLong(p -> s.getLong(p[1], 0) / 60_000)); // stabil: blandet innenfor samme minutt
        runde.clear(); Map<String, Integer> tema = new HashMap<>();
        for (int grense = 2; runde.size() < RUNDE && grense < 20; grense++) for (String[] p : alle) if (runde.size() < RUNDE && !runde.contains(p) && tema.getOrDefault(p[0], 0) < grense) { runde.add(p); tema.merge(p[0], 1, Integer::sum); }
        Collections.shuffle(runde); nr = riktige = poeng = rekke = 0; nyRekord = ferdig = false; sporsmal();
    }
    private void sporsmal() { valgt = -1; avslort = nettopp = false; fra = SystemClock.elapsedRealtime(); if (nr < runde.size()) { svar = new ArrayList<>(Arrays.asList(runde.get(nr)).subList(2, 5)); Collections.shuffle(svar); } }
    private boolean rett(int i) { return svar.get(i).equals(runde.get(nr)[2]); }

    @Override void tegn() {
        if (nr >= runde.size()) { slutt(); return; }
        String[] p = runde.get(nr); TextView sum = tekst("⭐ " + poeng + " poeng", 32); LinearLayout rot = ramme("Quiz", sum); View vant = null, tapte = null;
        TextView t = dus("Spørsmål " + (nr + 1) + " av " + runde.size() + "  ·  " + p[0] + (rekke > 1 ? "  ·  " + rekke + " riktige på rad!" : ""), 26); t.setPadding(d(16), d(8), 0, d(8)); rot.addView(t); rot.addView(strek(), new LinearLayout.LayoutParams(-1, d(14)));
        TextView q = tekst(p[1], 44); q.setGravity(Gravity.CENTER); q.setPadding(d(40), 0, d(40), 0); rot.addView(q, new LinearLayout.LayoutParams(-1, 0, 4));
        LinearLayout r = new LinearLayout(this); r.setOrientation(staende() ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); r.setClipChildren(false);
        for (int i = 0; i < 3; i++) {
            final int n = i; LinearLayout v = kort(); v.setGravity(Gravity.CENTER); v.setPadding(d(16), d(10), d(16), d(10)); String merke = !avslort ? "" : rett(i) ? "✓ " : i == valgt ? "✗ " : "";
            TextView s = tekst(merke + svar.get(i), 36); s.setGravity(Gravity.CENTER); v.addView(s);
            if (valgt < 0) v.setOnClickListener(x -> svart(n));
            else if (!avslort) { if (i == valgt) { farg(v, s, MenyActivity.PLOMME); puls(v); } else v.setAlpha(.55f); }
            else if (rett(i)) { farg(v, s, GRONN); vant = v; }
            else if (i == valgt) { farg(v, s, FEIL); tapte = v; } else v.setAlpha(.35f);
            r.addView(v, staende() ? lp(-1, 0, 1, 12) : lp(0, -1, 1, 12));
        }
        rot.addView(r, new LinearLayout.LayoutParams(-1, 0, staende() ? 5 : 4)); rot.addView(bunn(p), new LinearLayout.LayoutParams(-1, d(staende() ? 200 : 150))); vis(rot);
        if (nettopp) { nettopp = false; if (tapte == null) { hopp(vant); hopp(sum); } else { rist(tapte); hopp(vant); } }
    }
    private void farg(View v, TextView s, int farge) { v.setBackground(MenyActivity.flate(this, farge, 40)); s.setTextColor(0xFFFFFFFF); }
    /** Streken som krymper mens hun kan få bonus. */
    private View strek() {
        FrameLayout f = new FrameLayout(this); f.setBackground(MenyActivity.flate(this, 0xFFEADBD0, 8)); f.setClipToOutline(true); View v = new View(this); v.setBackgroundColor(MenyActivity.KORALL); v.setPivotX(0); f.addView(v, new FrameLayout.LayoutParams(-1, -1));
        long igjen = Math.max(0, BONUSTID - (SystemClock.elapsedRealtime() - fra)); if (valgt >= 0) { f.setVisibility(View.INVISIBLE); return f; }
        v.setScaleX(igjen / (float) BONUSTID); v.animate().scaleX(0).setDuration(igjen).setInterpolator(new android.view.animation.LinearInterpolator()).start(); return f;
    }
    /** Dommen: ord, farge og tegn, så det aldri er tvil om hun svarte riktig. */
    private View bunn(String[] p) {
        LinearLayout b = new LinearLayout(this); b.setGravity(Gravity.CENTER_VERTICAL); b.setPadding(d(30), d(8), d(16), d(8)); if (valgt < 0) return b;
        if (!avslort) { TextView s = dus("Er det riktig …?", 38); s.setGravity(Gravity.CENTER); b.addView(s, new LinearLayout.LayoutParams(-1, -2)); return b; }
        boolean rett = rett(valgt); b.setBackground(MenyActivity.flate(this, rett ? 0xFFDCEFE0 : 0xFFFADCD5, 32)); LinearLayout k = kol();
        TextView o = tekst(rett ? "✓ Riktig!  +" + fikk + " poeng" : "✗ Feil. Riktig svar: " + p[2], 38); o.setTextColor(rett ? GRONN : FEIL); o.setMaxLines(2); k.addView(o); String mer = rett && fikk > POENG ? "Raskt svart! " + p[5] : p[5]; if (!mer.isEmpty()) { TextView s = tekst(mer, 26); s.setMaxLines(2); k.addView(s); }
        b.addView(k, new LinearLayout.LayoutParams(0, -2, 1)); b.addView(lys(nr + 1 < runde.size() ? "Neste spørsmål" : "Se resultatet", 34, x -> { nr++; sporsmal(); tegn(); })); return b;
    }
    private void svart(int i) {
        if (valgt >= 0) return; boolean raskt = SystemClock.elapsedRealtime() - fra < BONUSTID; valgt = i; getSharedPreferences("quiz", MODE_PRIVATE).edit().putLong(runde.get(nr)[1], System.currentTimeMillis()).apply(); tegn();
        hoved.postDelayed(() -> { if (rett(i)) { riktige++; rekke++; fikk = POENG + (raskt ? BONUS : 0); poeng += fikk; } else rekke = 0; avslort = nettopp = true; Spillyd.spill(rett(i) ? Spillyd.RIKTIG : Spillyd.FEIL); tegn(); }, SPENNING);
    }
    private void puls(View v) { v.animate().scaleX(1.04f).scaleY(1.04f).setDuration(SPENNING / 2).withEndAction(() -> v.animate().scaleX(1).scaleY(1).setDuration(SPENNING / 2)); }
    private void hopp(View v) { if (v == null) return; v.setScaleX(.85f); v.setScaleY(.85f); v.animate().scaleX(1).scaleY(1).setDuration(600).setInterpolator(new android.view.animation.OvershootInterpolator(4)).start(); }
    private void rist(View v) { android.animation.ObjectAnimator.ofFloat(v, View.TRANSLATION_X, 0, d(-18), d(18), d(-12), d(12), d(-5), 0).setDuration(520).start(); }
    private void slutt() {
        boolean forst = !ferdig; if (forst) { ferdig = true; SharedPreferences s = getSharedPreferences("quizpoeng", MODE_PRIVATE); int for0 = s.getInt("rekord", 0); nyRekord = poeng > for0; if (nyRekord) s.edit().putInt("rekord", poeng).apply(); }
        int rekord = getSharedPreferences("quizpoeng", MODE_PRIVATE).getInt("rekord", 0); LinearLayout rot = ramme("Quiz", null), m = kol(); m.setGravity(Gravity.CENTER);
        TextView a = tekst(riktige >= 8 ? "🏆" : riktige >= 5 ? "🌟" : "☕", 110); a.setGravity(Gravity.CENTER); m.addView(a);
        TextView t = tekst(poeng + " poeng", 72); t.setGravity(Gravity.CENTER); m.addView(t); TextView v = tekst(riktige + " av " + runde.size() + " riktige", 40); v.setGravity(Gravity.CENTER); m.addView(v);
        TextView u = dus(nyRekord ? "🎉 Ny rekord!" : (riktige >= 8 ? "Imponerende!" : riktige >= 5 ? "Godt jobbet!" : "Takk for spillet!") + (rekord > 0 ? " Rekorden din er " + rekord + "." : ""), 34); if (nyRekord) u.setTextColor(GRONN); u.setGravity(Gravity.CENTER); u.setPadding(0, d(6), 0, d(26)); m.addView(u);
        TextView n = lys("Ti nye spørsmål", 38, x -> { ny(); tegn(); }); n.setMinHeight(d(96)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.gravity = Gravity.CENTER; m.addView(n, p);
        rot.addView(m, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot); if (forst) { hopp(a); Spillyd.spill(Spillyd.FERDIG); }
    }
}
