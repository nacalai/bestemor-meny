package no.willumsen.bestemormeny;

import android.content.*;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

/** Dagens kryssord, uten tastatur: ett spørsmål om gangen, og åtte store bokstaver å velge i. Feil bokstav blir ikke stående. Nytt hver dag, men har hun begynt på et, får hun noen dager på å bli ferdig. Lages på nettbrettet ({@link Kryssord}) av ordene i kryssord-ord.txt. */
public class KryssordActivity extends Side {
    private static final int RADER = Kryssord.RADER, KOL = Kryssord.KOL, BOKSTAVER = Kryssord.MAKS_ULIKE, BEHOLD_DAGER = 4; private static final long VIDERE = 1100, EKSTRA = 100_003; /* «Ta et til» henter et fra en dag langt fram i tid */
    private static final class Ord { int r, k; boolean bort; String ord, hint; int rute(int i) { return (r + (bort ? 0 : i)) * KOL + k + (bort ? i : 0); } }
    private final List<String[]> alle = new ArrayList<>(); private String linje = ""; private final List<Ord> ord = new ArrayList<>(); private final char[] fylt = new char[RADER * KOL]; private int naa; private LocalDate dag; private TextView ristes; private String bommet = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); try (BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open("kryssord-ord.txt"), StandardCharsets.UTF_8))) { for (String l; (l = r.readLine()) != null; ) { String[] p = l.split("\\|"); if (p.length == 2) alle.add(p); } } catch (IOException e) { finish(); return; } hent();
    }
    private SharedPreferences lager() { return getSharedPreferences("kryssord", MODE_PRIVATE); }
    private void hent() {
        ord.clear(); Arrays.fill(fylt, ' '); SharedPreferences p0 = lager(); LocalDate idag = LocalDate.now(Kalender.NORGE); dag = idag; String f = p0.getString("fylt", ""); long fra = p0.getLong("dag", 0); boolean paabegynt = f.length() == fylt.length && !f.trim().isEmpty(), samme = fra == idag.toEpochDay();
        if (paabegynt && (samme || !p0.getBoolean("ferdig", false) && fra < idag.toEpochDay() && idag.toEpochDay() - fra <= BEHOLD_DAGER)) { dag = LocalDate.ofEpochDay(fra); f.getChars(0, f.length(), fylt, 0); } else p0.edit().remove("linje").apply();
        linje = lager().getString("linje", ""); if (linje.isEmpty()) linje = Kryssord.lag(alle, dag.toEpochDay() + p0.getInt("ekstra", 0) * EKSTRA); // det hun har begynt på, endrer seg ikke om ordlista gjør det
        for (String x : linje.split(";")) { String[] p = x.split(",", 5); Ord o = new Ord(); o.r = Integer.parseInt(p[0]); o.k = Integer.parseInt(p[1]); o.bort = p[2].equals("V"); o.ord = p[3]; o.hint = p[4]; ord.add(o); }
        naa = 0; if (ferdig(ord.get(0))) neste();
    }
    private void lagre() { lager().edit().putString("fylt", new String(fylt)).putLong("dag", dag.toEpochDay()).putString("linje", linje).putBoolean("ferdig", alt()).apply(); }
    private boolean ferdig(Ord o) { return ledig(o) < 0; }
    private int ledig(Ord o) { for (int i = 0; i < o.ord.length(); i++) if (fylt[o.rute(i)] == ' ') return i; return -1; }
    private boolean alt() { for (Ord o : ord) if (!ferdig(o)) return false; return true; }
    private void neste() { bommet = ""; for (int i = 1; i <= ord.size(); i++) { int n = (naa + i) % ord.size(); if (!ferdig(ord.get(n))) { naa = n; return; } } }

    @Override void tegn() {
        LinearLayout rot = ramme("Dagens kryssord", dus(Kalender.stor(Kalender.dag(dag)) + " " + Kalender.dato(dag), 26)), to = new LinearLayout(this), v = kol(); to.setOrientation(staende() ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); to.addView(new Brett(this), staende() ? new LinearLayout.LayoutParams(-1, 0, 6) : new LinearLayout.LayoutParams(0, -1, 63)); v.setPadding(d(staende() ? 0 : 20), 0, 0, 0); Ord o = ord.get(naa); ristes = null;
        if (alt()) { v.setGravity(Gravity.CENTER); TextView t = tekst("🎉\nDu klarte det!", 48); t.setGravity(Gravity.CENTER); t.setPadding(0, 0, 0, d(10)); v.addView(t); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, d(110)); p.gravity = Gravity.CENTER; TextView u = dus("I morgen kommer det et nytt.", 28); u.setGravity(Gravity.CENTER); u.setPadding(0, 0, 0, d(28)); v.addView(u); v.addView(lys("Ta et til nå", 36, x -> { lager().edit().putInt("ekstra", lager().getInt("ekstra", 0) + 1).remove("fylt").remove("linje").remove("ferdig").apply(); hent(); tegn(); }), p); }
        else {
            LinearLayout k = kort(); k.setGravity(Gravity.CENTER_VERTICAL); k.setPadding(d(30), d(12), d(26), d(14)); TextView a = tekst(o.ord.length() + " bokstaver, " + (o.bort ? "bortover" : "nedover"), 25), h = tekst(o.hint, o.hint.length() > 24 ? 32 : 38); a.setTextColor(ROD); h.setMaxLines(4); h.setLineSpacing(0, .95f); k.addView(a); k.addView(h); v.addView(k, lp(-1, 0, 4, 8)); boolean svart = ferdig(o);
            List<Character> b = bokstaver(o); for (int r = 0; r < 2; r++) { LinearLayout l = new LinearLayout(this); for (int i = 0; i < 4; i++) { char c = b.get(r * 4 + i); TextView t = mork(String.valueOf(c), 50, x -> velg(c)); t.setGravity(Gravity.CENTER); t.setPadding(0, 0, 0, 0); if (svart || bommet.indexOf(c) >= 0) t.setAlpha(.35f); if (bommet.endsWith(String.valueOf(c)) && !bommet.isEmpty()) ristes = t; l.addView(t, lp(0, -1, 1, 8)); } v.addView(l, new LinearLayout.LayoutParams(-1, 0, 2.4f)); }
            LinearLayout l = new LinearLayout(this); l.addView(hvit("💡 Hjelp", 29, x -> hint()), lp(0, -1, 1, 8)); l.addView(hvit("Neste ord", 29, x -> { neste(); tegn(); }), lp(0, -1, 1, 8)); v.addView(l, new LinearLayout.LayoutParams(-1, 0, 2));
        }
        to.addView(v, staende() ? new LinearLayout.LayoutParams(-1, 0, 5) : new LinearLayout.LayoutParams(0, -1, 37)); rot.addView(to, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot);
    }
    /** Ordets egne bokstaver og noen til. Alltid i samme rekkefølge for samme ord, så knappene ikke flytter seg. */
    private static List<Character> bokstaver(Ord o) { Random r = new Random(o.ord.hashCode()); LinkedHashSet<Character> s = new LinkedHashSet<>(); for (char c : o.ord.toCharArray()) s.add(c); String a = "AEINRSTLDKOGMVBFPUØÅ"; while (s.size() < BOKSTAVER) s.add(a.charAt(r.nextInt(a.length()))); List<Character> l = new ArrayList<>(s); Collections.shuffle(l, r); return l; }
    private void velg(char c) {
        Ord o = ord.get(naa); int i = ledig(o); if (i < 0) return; if (o.ord.charAt(i) == c) { sett(o, i); return; }
        if (bommet.indexOf(c) >= 0) bommet = bommet.replace(String.valueOf(c), ""); bommet += c; Spillyd.spill(Spillyd.FEIL); tegn(); if (ristes != null) android.animation.ObjectAnimator.ofFloat(ristes, View.TRANSLATION_X, 0, d(-14), d(14), d(-8), d(8), 0).setDuration(420).start();
    }
    private void hint() { Ord o = ord.get(naa); int i = ledig(o); if (i >= 0) sett(o, i); }
    private void sett(Ord o, int i) {
        fylt[o.rute(i)] = o.ord.charAt(i); bommet = ""; lagre(); if (alt()) Spillyd.spill(Spillyd.FERDIG); else if (ferdig(o)) { Spillyd.spill(Spillyd.RIKTIG); hoved.postDelayed(() -> { if (ord.contains(o) && ferdig(ord.get(naa)) && !alt()) { neste(); tegn(); } }, VIDERE); } tegn();
    }
    private final class Brett extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private float s, ox, oy; Brett(Context c) { super(c); setContentDescription("Kryssord"); }
        @Override protected void onDraw(Canvas c) {
            s = Math.min(getWidth() / (float) KOL, getHeight() / (float) RADER); ox = (getWidth() - s * KOL) / 2; oy = (getHeight() - s * RADER) / 2; p.setTypeface(MenyActivity.skrift(getContext())); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(s * .56f); boolean alt = alt(); Ord o = ord.get(naa); Set<Integer> ruter = new HashSet<>(), mine = new HashSet<>(); for (Ord x : ord) for (int i = 0; i < x.ord.length(); i++) { ruter.add(x.rute(i)); if (x == o && !alt) mine.add(x.rute(i)); } int l = ledig(o), her = l < 0 ? -1 : o.rute(l);
            p.setColor(MenyActivity.PLOMME); for (int q = 0; q < RADER * KOL; q++) if (!ruter.contains(q)) { float x = ox + q % KOL * s + d(1.5f), y = oy + q / KOL * s + d(1.5f); c.drawRoundRect(x, y, x + s - d(3), y + s - d(3), d(6), d(6), p); }
            for (int q : ruter) { float x = ox + q % KOL * s + d(1.5f), y = oy + q / KOL * s + d(1.5f), b = s - d(3); p.setColor(q == her ? MenyActivity.KORALL : mine.contains(q) ? 0xFFFFD9CB : 0xFFFFFFFF); c.drawRoundRect(x, y, x + b, y + b, d(6), d(6), p); if (fylt[q] != ' ') { p.setColor(alt ? GRONN : MenyActivity.PLOMME); c.drawText(String.valueOf(fylt[q]), x + b / 2, y + b * .71f, p); } }
        }
        /** Trykk på et ord for å svare på det. */
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() != MotionEvent.ACTION_UP || s == 0) return true; int k = (int) Math.floor((e.getX() - ox) / s), r = (int) Math.floor((e.getY() - oy) / s); if (k < 0 || r < 0 || k >= KOL || r >= RADER) return true; for (int n = 1; n <= ord.size(); n++) { int j = (naa + n) % ord.size(); Ord o = ord.get(j); if (ferdig(o)) continue; for (int i = 0; i < o.ord.length(); i++) if (o.rute(i) == r * KOL + k) { naa = j; bommet = ""; tegn(); return true; } } return true;
        }
    }
}
