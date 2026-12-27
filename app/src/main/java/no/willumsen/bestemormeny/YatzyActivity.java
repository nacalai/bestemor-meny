package no.willumsen.bestemormeny;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Vanlig norsk yatzy for én. Trykk på terningene du vil beholde. */
public class YatzyActivity extends Side {
    private static final String[] RAD = {"Enere", "Toere", "Treere", "Firere", "Femmere", "Seksere", "Ett par", "To par", "Tre like", "Fire like", "Liten straight", "Stor straight", "Hus", "Sjanse", "Yatzy"};
    private final int[] t = new int[5], poeng = new int[15]; private final boolean[] hold = new boolean[5]; private int kast; private final Random r = new Random();

    @Override protected void onCreate(Bundle b) { super.onCreate(b); ny(); String[] s = getSharedPreferences("yatzy", MODE_PRIVATE).getString("spill", "").split(","); if (s.length == 26) try { for (int i = 0; i < 15; i++) poeng[i] = Integer.parseInt(s[i]); for (int i = 0; i < 5; i++) { t[i] = Integer.parseInt(s[15 + i]); hold[i] = s[20 + i].equals("1"); } kast = Integer.parseInt(s[25]); } catch (NumberFormatException e) { ny(); } }
    private void ny() { Arrays.fill(poeng, -1); Arrays.fill(hold, false); Arrays.fill(t, 0); kast = 0; }
    private void lagre() { StringBuilder s = new StringBuilder(); for (int x : poeng) s.append(x).append(','); for (int x : t) s.append(x).append(','); for (boolean x : hold) s.append(x ? 1 : 0).append(','); getSharedPreferences("yatzy", MODE_PRIVATE).edit().putString("spill", s.append(kast).toString()).apply(); }

    static int regn(int rad, int[] t) {
        int[] n = new int[7]; int sum = 0; for (int x : t) { n[x]++; sum += x; } if (rad < 6) return n[rad + 1] * (rad + 1); int par1 = 0, par2 = 0, tre = 0, fire = 0, fem = 0;
        for (int i = 6; i > 0; i--) { if (n[i] >= 2) { if (par1 == 0) par1 = i; else if (par2 == 0) par2 = i; } if (n[i] >= 3) tre = i; if (n[i] >= 4) fire = i; if (n[i] == 5) fem = i; }
        switch (rad) { case 6: return par1 * 2; case 7: return par2 > 0 ? (par1 + par2) * 2 : 0; case 8: return tre * 3; case 9: return fire * 4; case 10: return n[1] == 1 && n[2] == 1 && n[3] == 1 && n[4] == 1 && n[5] == 1 ? 15 : 0; case 11: return n[2] == 1 && n[3] == 1 && n[4] == 1 && n[5] == 1 && n[6] == 1 ? 20 : 0; case 12: return tre > 0 && par2 > 0 ? sum : 0; case 13: return sum; default: return fem > 0 ? 50 : 0; }
    }
    private int ovre() { int s = 0; for (int i = 0; i < 6; i++) s += Math.max(0, poeng[i]); return s; }
    private int sum() { int s = ovre() >= 63 ? 50 : 0; for (int x : poeng) s += Math.max(0, x); return s; }
    private boolean ferdig() { for (int x : poeng) if (x < 0) return false; return true; }

    @Override void tegn() {
        LinearLayout rot = ramme("Yatzy", null);
        if (ferdig()) {
            SharedPreferences p = getSharedPreferences("yatzy", MODE_PRIVATE); int s = sum(), best = p.getInt("best", 0); if (s > best) p.edit().putInt("best", s).apply();
            LinearLayout m = kol(); m.setGravity(Gravity.CENTER); TextView a = tekst(s > best ? "🏆" : "🎲", 100); a.setGravity(Gravity.CENTER); m.addView(a); TextView x = tekst(s + " poeng", 60); x.setGravity(Gravity.CENTER); m.addView(x); TextView u = dus(s > best ? "Ny rekord!" : "Rekorden din er " + best + ".", 32); u.setGravity(Gravity.CENTER); u.setPadding(0, 0, 0, d(28)); m.addView(u);
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2); l.gravity = Gravity.CENTER; m.addView(lys("Spill en gang til", 38, v -> { ny(); lagre(); tegn(); }), l); rot.addView(m, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot); return;
        }
        LinearLayout to = new LinearLayout(this); to.setOrientation(staende() ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); to.setClipChildren(false);
        LinearLayout v = kol(); v.setGravity(Gravity.CENTER); LinearLayout[] rader = {new LinearLayout(this), new LinearLayout(this)};
        for (int i = 0; i < 5; i++) { final int n = i; Terning x = new Terning(this, i); x.setOnClickListener(y -> { if (kast > 0 && kast < 3) { hold[n] = !hold[n]; lagre(); tegn(); } }); x.setContentDescription(t[i] + (hold[i] ? ", beholdes" : "")); rader[i / 3].addView(x, lp(d(124), d(124), 0, 10)); }
        for (LinearLayout l : rader) { l.setGravity(Gravity.CENTER); v.addView(l); }
        TextView h = dus(kast == 0 ? "Trykk på Kast for å begynne." : kast < 3 ? "Trykk på terningene du vil beholde." : "Velg hvor poengene skal stå.", 24); h.setGravity(Gravity.CENTER); h.setPadding(0, d(8), 0, d(12)); v.addView(h);
        TextView k = kast < 3 ? lys(kast == 0 ? "Kast" : "Kast igjen (" + (3 - kast) + ")", 38, x -> kast()) : mork("Velg en rad", 34, null); LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(-2, -2); kp.gravity = Gravity.CENTER; v.addView(k, kp); to.addView(v, staende() ? new LinearLayout.LayoutParams(-1, 0, 4) : new LinearLayout.LayoutParams(0, -1, 5));
        LinearLayout tav = new LinearLayout(this), c1 = kol(), c2 = kol(); for (int i = 0; i < 15; i++) (i < 8 ? c1 : c2).addView(rad(i), new LinearLayout.LayoutParams(-1, 0, 1));
        TextView s = tekst("Sum " + sum(), 30); s.setGravity(Gravity.CENTER); c2.addView(s, new LinearLayout.LayoutParams(-1, 0, 1)); tav.addView(c1, new LinearLayout.LayoutParams(0, -1, 1)); tav.addView(c2, new LinearLayout.LayoutParams(0, -1, 1)); to.addView(tav, staende() ? new LinearLayout.LayoutParams(-1, 0, 6) : new LinearLayout.LayoutParams(0, -1, 6));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, 0, 1); p.topMargin = d(8); rot.addView(to, p); vis(rot);
    }
    private View rad(int i) {
        LinearLayout v = new LinearLayout(this); v.setGravity(Gravity.CENTER_VERTICAL); v.setPadding(d(20), 0, d(20), 0); boolean satt = poeng[i] >= 0, kan = !satt && kast > 0; int mulig = kan ? regn(i, t) : 0;
        v.setBackground(MenyActivity.flate(this, satt ? 0xFFEADCD0 : kan && mulig > 0 ? 0xFFDCEBDD : 0xFFFFFFFF, 18)); TextView n = tekst(RAD[i], 25); n.setMaxLines(1); v.addView(n, new LinearLayout.LayoutParams(0, -2, 1)); TextView p = tekst(satt ? String.valueOf(poeng[i]) : kan ? String.valueOf(mulig) : "", 28); if (!satt) p.setTextColor(mulig > 0 ? GRONN : 0xFFB09C90); v.addView(p);
        if (kan) v.setOnClickListener(x -> { poeng[i] = regn(i, t); kast = 0; Arrays.fill(hold, false); Arrays.fill(t, 0); lagre(); tegn(); });
        FrameLayout f = new FrameLayout(this); f.setPadding(d(6), d(4), d(6), d(4)); f.addView(v, new FrameLayout.LayoutParams(-1, -1)); return f;
    }
    private void kast() { for (int i = 0; i < 5; i++) if (!hold[i]) t[i] = r.nextInt(6) + 1; kast++; lagre(); tegn(); }

    private final class Terning extends View {
        private final int i; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); Terning(Context c, int i) { super(c); this.i = i; }
        @Override protected void onDraw(Canvas c) {
            float b = getWidth(), m = d(5), r = d(22); p.setStyle(Paint.Style.FILL); p.setColor(hold[i] ? 0xFFFFE1DB : 0xFFFFFFFF); c.drawRoundRect(m, m, b - m, b - m, r, r, p); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(d(hold[i] ? 7 : 2)); p.setColor(hold[i] ? MenyActivity.KORALL : 0x55503020); c.drawRoundRect(m, m, b - m, b - m, r, r, p);
            p.setStyle(Paint.Style.FILL); p.setColor(MenyActivity.PLOMME); int n = t[i]; float a = b * .27f, z = b * .5f, o = b * .73f, s = b * .085f; if (n % 2 == 1) c.drawCircle(z, z, s, p); if (n > 1) { c.drawCircle(a, a, s, p); c.drawCircle(o, o, s, p); } if (n > 3) { c.drawCircle(o, a, s, p); c.drawCircle(a, o, s, p); } if (n == 6) { c.drawCircle(a, z, s, p); c.drawCircle(o, z, s, p); }
        }
    }
}
