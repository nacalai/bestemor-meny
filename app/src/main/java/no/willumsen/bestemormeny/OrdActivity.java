package no.willumsen.bestemormeny;

import android.content.Context;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Finn ordene i rutenettet. Dra fra første til siste bokstav, eller trykk på begge. */
public class OrdActivity extends Side {
    private static final String[][] TEMA = {
        {"Mat", "FISK", "POTET", "GULROT", "VAFFEL", "SUPPE", "LEFSE", "GRØT", "KAKE", "SMØR", "BRØD"}, {"Dyr", "ELG", "REV", "HEST", "KATT", "HUND", "SAU", "BJØRN", "ØRN", "OTER", "HVAL"},
        {"Vær", "SNØ", "REGN", "STORM", "TÅKE", "VIND", "SKYER", "TORDEN", "KULING", "RIM", "SLUDD"}, {"Ved sjøen", "BÅT", "FJÆRE", "NAUST", "TORSK", "GARN", "SKREI", "BRYGGE", "MÅKE", "BØLGE", "SEI"},
        {"I huset", "STOL", "BORD", "LAMPE", "KOMFYR", "SENG", "KOPP", "SPEIL", "KLOKKE", "TEPPE", "VINDU"}, {"Blomster", "ROSE", "TULIPAN", "LILJE", "SYRIN", "PEON", "BLÅVEIS", "KROKUS", "NELLIK", "LYNG", "VIOL"},
        {"Håndarbeid", "GARN", "STRIKKE", "SAKS", "NÅL", "TRÅD", "VOTTER", "HEKLE", "LUE", "KNAPP", "SKJERF"}, {"Årstider", "VINTER", "VÅR", "SOMMER", "HØST", "JUL", "PÅSKE", "ADVENT", "MAI", "FERIE", "NYTTÅR"}};
    private static final int N = 9; private final char[][] g = new char[N][N]; private final List<String> ord = new ArrayList<>(); private final Map<String, int[]> plass = new HashMap<>(); private final Set<String> funnet = new HashSet<>(); private String tema = ""; private final Random r = new Random();

    @Override protected void onCreate(Bundle b) { super.onCreate(b); ny(); }
    private void ny() {
        String[] t; do t = TEMA[r.nextInt(TEMA.length)]; while (t[0].equals(tema)); tema = t[0];
        while (true) {
            for (char[] x : g) Arrays.fill(x, ' '); ord.clear(); plass.clear(); funnet.clear(); List<String> l = new ArrayList<>(Arrays.asList(t).subList(1, t.length)); Collections.shuffle(l);
            for (String o : l) { if (ord.size() == 6) break; for (int f = 0; f < 80; f++) { int dx = r.nextInt(3) > 0 ? 1 : 0, dy = dx == 0 || r.nextInt(3) == 0 ? 1 : 0, x = r.nextInt(N - dx * (o.length() - 1)), y = r.nextInt(N - dy * (o.length() - 1)); boolean ok = true; for (int i = 0; i < o.length() && ok; i++) { char c = g[y + dy * i][x + dx * i]; ok = c == ' ' || c == o.charAt(i); } if (!ok) continue; for (int i = 0; i < o.length(); i++) g[y + dy * i][x + dx * i] = o.charAt(i); plass.put(o, new int[]{x, y, x + dx * (o.length() - 1), y + dy * (o.length() - 1)}); ord.add(o); break; } }
            if (ord.size() == 6) break;
        }
        String a = "AEINRSTLDKOGMVBUFHPJYØÅ"; for (char[] x : g) for (int i = 0; i < N; i++) if (x[i] == ' ') x[i] = a.charAt(r.nextInt(a.length())); Collections.sort(ord);
    }
    @Override void tegn() {
        LinearLayout rot = ramme("Ordleting: " + tema, null), to = new LinearLayout(this); to.setOrientation(staende() ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); to.setGravity(Gravity.CENTER);
        Rute b = new Rute(this); to.addView(b, staende() ? new LinearLayout.LayoutParams(-1, 0, 7) : new LinearLayout.LayoutParams(0, -1, 6)); LinearLayout v = kol(); v.setGravity(Gravity.CENTER);
        if (funnet.size() == ord.size()) { TextView t = tekst("🎉\nDu fant alle!", 44); t.setGravity(Gravity.CENTER); t.setPadding(0, 0, 0, d(24)); v.addView(t); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.gravity = Gravity.CENTER; v.addView(lys("Nye ord", 38, x -> { ny(); tegn(); }), p); }
        else { for (String o : ord) { boolean f = funnet.contains(o); TextView t = tekst((f ? "✓ " : "") + o, 34); t.setGravity(Gravity.CENTER); if (f) { t.setTextColor(GRONN); t.setPaintFlags(t.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG); } v.addView(t); } TextView h = dus("Dra fra første til siste bokstav.", 23); h.setGravity(Gravity.CENTER); h.setPadding(0, d(20), 0, 0); v.addView(h); }
        to.addView(v, staende() ? new LinearLayout.LayoutParams(-1, 0, 4) : new LinearLayout.LayoutParams(0, -1, 4)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, 0, 1); p.topMargin = d(8); rot.addView(to, p); vis(rot);
    }
    private final class Rute extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private float s, ox, oy; private int[] fra, na; private boolean trykket; Rute(Context c) { super(c); }
        private void strek(Canvas c, int[] a, int farge) { p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(s * .78f); p.setColor(farge); c.drawLine(ox + (a[0] + .5f) * s, oy + (a[1] + .5f) * s, ox + (a[2] + .5f) * s + .1f, oy + (a[3] + .5f) * s, p); p.setStyle(Paint.Style.FILL); }
        @Override protected void onDraw(Canvas c) {
            s = Math.min(getWidth(), getHeight()) / (float) N; ox = (getWidth() - s * N) / 2; oy = (getHeight() - s * N) / 2; p.setColor(0xFFFFFFFF); c.drawRoundRect(ox, oy, ox + s * N, oy + s * N, d(24), d(24), p);
            for (String o : funnet) strek(c, plass.get(o), 0xFFCBE5CF); if (fra != null) strek(c, na == null ? new int[]{fra[0], fra[1], fra[0], fra[1]} : new int[]{fra[0], fra[1], na[0], na[1]}, 0xFFFFC9BE);
            p.setColor(MenyActivity.PLOMME); p.setTypeface(MenyActivity.skrift(getContext())); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(s * .56f); for (int y = 0; y < N; y++) for (int x = 0; x < N; x++) c.drawText(String.valueOf(g[y][x]), ox + (x + .5f) * s, oy + (y + .7f) * s, p);
        }
        private int[] rute(MotionEvent e) { int x = (int) Math.floor((e.getX() - ox) / s), y = (int) Math.floor((e.getY() - oy) / s); return x < 0 || y < 0 || x >= N || y >= N ? null : new int[]{x, y}; }
        @Override public boolean onTouchEvent(MotionEvent e) {
            int[] q = rute(e);
            if (e.getAction() == MotionEvent.ACTION_DOWN) { if (q == null) return true; if (trykket && fra != null && !Arrays.equals(fra, q)) { na = q; sjekk(); return true; } fra = q; na = null; trykket = false; }
            else if (e.getAction() == MotionEvent.ACTION_MOVE && fra != null && q != null) na = q;
            else if (e.getAction() == MotionEvent.ACTION_UP && fra != null) { if (na == null || Arrays.equals(fra, na)) trykket = true; else { sjekk(); return true; } }
            invalidate(); return true;
        }
        private void sjekk() { String t = null; for (Map.Entry<String, int[]> x : plass.entrySet()) { int[] a = x.getValue(); if (a[0] == fra[0] && a[1] == fra[1] && a[2] == na[0] && a[3] == na[1] || a[2] == fra[0] && a[3] == fra[1] && a[0] == na[0] && a[1] == na[1]) t = x.getKey(); } fra = na = null; trykket = false; if (t != null && funnet.add(t)) tegn(); else invalidate(); }
    }
}
