package no.willumsen.bestemormeny;

import android.content.*;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Sudoku med store ruter: trykk på en tom rute, og så på et tall. Brettet ligger der når hun kommer tilbake. */
public class SudokuActivity extends Side {
    private static final int N = Sudoku.N, FEIL = 0xFFB3261E; private Sudoku s; private final int[] mine = new int[N * N]; private int valgt = -1; private boolean utenRute;

    @Override protected void onCreate(Bundle b) { super.onCreate(b); if (!hent()) ny(); }
    private SharedPreferences lager() { return getSharedPreferences("sudoku", MODE_PRIVATE); }
    private void ny() { s = Sudoku.ny(new Random()); System.arraycopy(s.start, 0, mine, 0, mine.length); valgt = -1; utenRute = false; lagre(); }
    private static String rad(int[] a) { StringBuilder b = new StringBuilder(); for (int v : a) b.append(v); return b.toString(); }
    private void lagre() { lager().edit().putString("brett", rad(s.start) + rad(s.svar) + rad(mine)).apply(); }
    private boolean hent() {
        String t = lager().getString("brett", ""); int n = N * N; if (!t.matches("[0-6]{" + 3 * n + "}")) return false; s = new Sudoku(); for (int i = 0; i < n; i++) { s.start[i] = t.charAt(i) - '0'; s.svar[i] = t.charAt(n + i) - '0'; mine[i] = t.charAt(2 * n + i) - '0'; } return !ferdig();
    }
    private boolean ferdig() { return Arrays.equals(mine, s.svar); }

    @Override void tegn() {
        LinearLayout rot = ramme("Sudoku", null), to = new LinearLayout(this), v = kol(); to.setOrientation(staende() ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); to.addView(new Brett(this), staende() ? new LinearLayout.LayoutParams(-1, 0, 6) : new LinearLayout.LayoutParams(0, -1, 54)); v.setPadding(d(staende() ? 0 : 24), d(6), 0, 0);
        if (ferdig()) { v.setGravity(Gravity.CENTER); TextView t = tekst("🎉\nDu klarte det!", 48); t.setGravity(Gravity.CENTER); t.setPadding(0, 0, 0, d(28)); v.addView(t); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, d(110)); p.gravity = Gravity.CENTER; v.addView(lys("Nytt brett", 40, x -> { ny(); tegn(); }), p); }
        else {
            v.addView(tekst(utenRute ? "Trykk på en tom rute først." : "Trykk på en tom rute, og så på et tall.", 31)); TextView u = dus("Tallene 1 til 6, én gang i hver rad, hver kolonne og hver boks.", 23); u.setPadding(0, d(6), 0, d(6)); v.addView(u);
            for (int r = 0; r < 2; r++) { LinearLayout l = new LinearLayout(this); for (int k = 1; k <= 3; k++) { int tall = r * 3 + k; TextView t = mork(String.valueOf(tall), 60, x -> sett(tall)); t.setGravity(Gravity.CENTER); t.setPadding(0, 0, 0, 0); l.addView(t, lp(0, -1, 1, 8)); } v.addView(l, new LinearLayout.LayoutParams(-1, 0, 4)); }
            LinearLayout l = new LinearLayout(this); l.addView(hvit("Visk ut", 32, x -> sett(0)), lp(0, -1, 1, 8)); l.addView(hvit("💡 Hjelp meg", 32, x -> hjelp()), lp(0, -1, 1, 8)); v.addView(l, new LinearLayout.LayoutParams(-1, 0, 3));
        }
        to.addView(v, staende() ? new LinearLayout.LayoutParams(-1, 0, 5) : new LinearLayout.LayoutParams(0, -1, 46)); rot.addView(to, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot);
    }
    private void sett(int tall) {
        if (valgt < 0 || s.start[valgt] != 0) { utenRute = true; tegn(); return; } mine[valgt] = tall; boolean feil = tall != 0 && tall != s.svar[valgt]; lagre(); if (ferdig()) Spillyd.spill(Spillyd.FERDIG); else if (feil) Spillyd.spill(Spillyd.FEIL); tegn();
    }
    /** Fyller ut ruta hun står i. Har hun ikke valgt noen, tar vi en tom. */
    private void hjelp() {
        int i = valgt; if (i < 0 || mine[i] == s.svar[i]) { List<Integer> l = new ArrayList<>(); for (int k = 0; k < mine.length; k++) if (mine[k] != s.svar[k]) l.add(k); if (l.isEmpty()) return; i = l.get(new Random().nextInt(l.size())); } valgt = i; utenRute = false; mine[i] = s.svar[i]; lagre(); if (ferdig()) Spillyd.spill(Spillyd.FERDIG); tegn();
    }
    private final class Brett extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private float r, ox, oy; private final float glipe = d(6), boks = d(8); Brett(Context c) { super(c); setContentDescription("Sudokubrett"); }
        private float x(int k) { return ox + k * (r + glipe) + (k / 3) * boks; } private float y(int l) { return oy + l * (r + glipe) + (l / 2) * boks; }
        @Override protected void onDraw(Canvas c) {
            r = (Math.min(getWidth(), getHeight()) - 5 * glipe - 2 * boks) / N; ox = (getWidth() - 6 * r - 5 * glipe - boks) / 2; oy = (getHeight() - 6 * r - 5 * glipe - 2 * boks) / 2; p.setTypeface(MenyActivity.skrift(getContext())); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(r * .6f);
            for (int i = 0; i < N * N; i++) { int l = i / N, k = i % N; boolean her = i == valgt, naer = valgt >= 0 && (valgt / N == l || valgt % N == k), feil = mine[i] != 0 && mine[i] != s.svar[i]; p.setColor(her ? MenyActivity.KORALL : naer ? 0xFFFFE3D6 : 0xFFFFFFFF); c.drawRoundRect(x(k), y(l), x(k) + r, y(l) + r, d(16), d(16), p);
                if (mine[i] != 0) { p.setColor(her ? 0xFFFFFFFF : feil ? FEIL : s.start[i] != 0 ? MenyActivity.PLOMME : 0xFF1F5E8C); c.drawText(String.valueOf(mine[i]), x(k) + r / 2, y(l) + r * .71f, p); if (feil) { p.setStrokeWidth(d(5)); c.drawLine(x(k) + r * .2f, y(l) + r * .8f, x(k) + r * .8f, y(l) + r * .2f, p); } } }
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_UP) for (int i = 0; i < N * N; i++) { float a = x(i % N), b = y(i / N); if (e.getX() >= a && e.getX() < a + r + glipe && e.getY() >= b && e.getY() < b + r + glipe && s.start[i] == 0) { valgt = i; utenRute = false; tegn(); break; } } return true;
        }
    }
}
