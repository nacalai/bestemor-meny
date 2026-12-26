package no.willumsen.bestemormeny;

import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Vanlig kabal med store kort. Trykk på et kort, så finner det plassen sin. */
public class KabalActivity extends Side {
    private Spill s; private Brett brett; private final Deque<String> angre = new ArrayDeque<>();

    /** Kort 0–51: farge = k / 13 (♠♥♦♣), verdi = k % 13 (0 = ess). */
    static final class Spill {
        final List<List<Integer>> kol = new ArrayList<>(); final int[] skjult = new int[7], hjem = new int[4]; final List<Integer> bunke = new ArrayList<>(), snudd = new ArrayList<>();
        Spill() { for (int i = 0; i < 7; i++) kol.add(new ArrayList<>()); }
        static boolean rod(int k) { return k / 13 == 1 || k / 13 == 2; }
        static Spill ny(Random r) { Spill s = new Spill(); List<Integer> k = new ArrayList<>(); for (int i = 0; i < 52; i++) k.add(i); Collections.shuffle(k, r); int n = 0; for (int i = 0; i < 7; i++) { for (int j = 0; j <= i; j++) s.kol.get(i).add(k.get(n++)); s.skjult[i] = i; } while (n < 52) s.bunke.add(k.get(n++)); return s; }
        boolean kanHjem(int k) { return hjem[k / 13] == k % 13; }
        boolean kanPaa(int k, int i) { List<Integer> l = kol.get(i); if (l.isEmpty()) return k % 13 == 12; int o = l.get(l.size() - 1); return rod(o) != rod(k) && o % 13 == k % 13 + 1; }
        void etter(int i) { int n = kol.get(i).size(); if (n > 0 && skjult[i] >= n) skjult[i] = n - 1; }
        void trekk() { if (bunke.isEmpty()) { Collections.reverse(snudd); bunke.addAll(snudd); snudd.clear(); } else snudd.add(bunke.remove(bunke.size() - 1)); }
        boolean ferdig() { return hjem[0] + hjem[1] + hjem[2] + hjem[3] == 52; }
        boolean aapent() { for (int x : skjult) if (x > 0) return false; return bunke.isEmpty() && snudd.isEmpty(); }
        boolean fraSnudd() { if (snudd.isEmpty()) return false; int k = snudd.get(snudd.size() - 1); if (kanHjem(k)) { hjem[k / 13]++; snudd.remove(snudd.size() - 1); return true; } for (int i = 0; i < 7; i++) if (kanPaa(k, i)) { kol.get(i).add(k); snudd.remove(snudd.size() - 1); return true; } return false; }
        boolean fraKol(int fra, int plass) {
            List<Integer> l = kol.get(fra); if (plass < skjult[fra] || plass >= l.size()) return false; int k = l.get(plass);
            if (plass == l.size() - 1 && kanHjem(k)) { hjem[k / 13]++; l.remove(plass); etter(fra); return true; }
            for (int runde = 0; runde < 2; runde++) for (int i = 0; i < 7; i++) if (i != fra && kol.get(i).isEmpty() == (runde == 1) && kanPaa(k, i) && !(plass == 0 && kol.get(i).isEmpty())) { List<Integer> d = l.subList(plass, l.size()); kol.get(i).addAll(d); d.clear(); etter(fra); return true; }
            return false;
        }
        /** Et nyttig trekk, eller null: {-1} = bunken, {-2} = det snudde kortet, {kolonne, plass}. */
        int[] tips() {
            for (int i = 0; i < 7; i++) { List<Integer> l = kol.get(i); if (!l.isEmpty() && kanHjem(l.get(l.size() - 1))) return new int[]{i, l.size() - 1}; }
            for (int i = 0; i < 7; i++) { List<Integer> l = kol.get(i); int p = skjult[i]; if (l.isEmpty() || p == 0 && l.get(0) % 13 == 12) continue; for (int j = 0; j < 7; j++) if (j != i && kanPaa(l.get(p), j) && !(p == 0 && kol.get(j).isEmpty())) return new int[]{i, p}; }
            if (!snudd.isEmpty()) { int k = snudd.get(snudd.size() - 1); if (kanHjem(k)) return new int[]{-2}; for (int j = 0; j < 7; j++) if (kanPaa(k, j)) return new int[]{-2}; }
            return bunke.isEmpty() && snudd.isEmpty() ? null : new int[]{-1};
        }
        /** Går kabalen opp med enkle trekk? Da vet vi at den kan løses. */
        boolean lett() { Spill s = av(tekst()); int uten = 0; for (int n = 0; n < 900 && uten < 60; n++) { if (s.ferdig()) return true; int[] t = s.tips(); if (t == null) return false; if (t[0] == -1) { s.trekk(); uten++; } else { if (t[0] == -2) s.fraSnudd(); else s.fraKol(t[0], t[1]); uten = 0; } } return s.ferdig(); }
        String tekst() { StringBuilder b = new StringBuilder(); for (int i = 0; i < 7; i++) b.append(skjult[i]).append(':').append(rad(kol.get(i))).append('/'); return b.append(rad(bunke)).append('/').append(rad(snudd)).append('/').append(hjem[0]).append(',').append(hjem[1]).append(',').append(hjem[2]).append(',').append(hjem[3]).toString(); }
        private static String rad(List<Integer> l) { StringBuilder b = new StringBuilder(); for (int k : l) b.append(b.length() == 0 ? "" : ",").append(k); return b.toString(); }
        private static List<Integer> tall(String t) { List<Integer> r = new ArrayList<>(); for (String x : t.split(",")) if (!x.isEmpty()) r.add(Integer.parseInt(x)); return r; }
        static Spill av(String t) { Spill s = new Spill(); String[] p = t.split("/", -1); for (int i = 0; i < 7; i++) { String[] q = p[i].split(":", -1); s.skjult[i] = Integer.parseInt(q[0]); s.kol.get(i).addAll(tall(q[1])); } s.bunke.addAll(tall(p[7])); s.snudd.addAll(tall(p[8])); List<Integer> h = tall(p[9]); for (int i = 0; i < 4; i++) s.hjem[i] = h.get(i); return s; }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); String t = getSharedPreferences("kabal", MODE_PRIVATE).getString("spill", "");
        try { s = t.isEmpty() ? null : Spill.av(t); } catch (RuntimeException e) { s = null; } if (s == null || s.ferdig()) del();
    }
    private void del() { Random r = new Random(); s = Spill.ny(r); for (int i = 0; i < 400 && !s.lett(); i++) s = Spill.ny(r); angre.clear(); lagre(); }
    private void lagre() { getSharedPreferences("kabal", MODE_PRIVATE).edit().putString("spill", s.tekst()).apply(); }

    @Override void tegn() {
        LinearLayout rot = kol(); int l = d(20); rot.setPadding(l, d(16), l, d(10)); LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL);
        TextView n = tekst("Kabal", 40); n.setPadding(d(14), 0, 0, 0); topp.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
        View[] k = {mork("Angre", 28, v -> { if (!angre.isEmpty()) { s = Spill.av(angre.pop()); lagre(); brett.invalidate(); } }), mork("Tips", 28, v -> brett.vis(s.tips())), mork("Ny kabal", 28, v -> spor())};
        for (View x : k) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.rightMargin = d(14); topp.addView(x, p); }
        TextView til = MenyActivity.pille(this, "Tilbake", 28, R.drawable.tilbake); til.setOnClickListener(v -> finish()); topp.addView(til); rot.addView(topp);
        if (s.ferdig()) {
            LinearLayout m = kol(); m.setGravity(Gravity.CENTER); TextView a = tekst("🎉", 110); a.setGravity(Gravity.CENTER); m.addView(a); TextView t = tekst("Kabalen gikk opp!", 60); t.setGravity(Gravity.CENTER); t.setPadding(0, 0, 0, d(30)); m.addView(t);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.gravity = Gravity.CENTER; m.addView(lys("Legg en ny", 38, v -> { del(); tegn(); }), p); rot.addView(m, new LinearLayout.LayoutParams(-1, 0, 1));
        } else { brett = new Brett(this); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, 0, 1); p.topMargin = d(10); rot.addView(brett, p); }
        vis(rot);
    }
    private void spor() {
        LinearLayout rot = ramme("Kabal", null), m = kol(); m.setGravity(Gravity.CENTER); TextView t = tekst("Vil du legge en ny kabal?", 48); t.setGravity(Gravity.CENTER); t.setPadding(0, 0, 0, d(40)); m.addView(t);
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER); r.addView(mork("Nei, fortsett", 36, v -> tegn()), lp(-2, -2, 0, 16)); r.addView(lys("Ja, ny kabal", 36, v -> { del(); tegn(); }), lp(-2, -2, 0, 16)); m.addView(r); rot.addView(m, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot);
    }
    private void flyttet() { lagre(); if (s.ferdig()) { hoved.postDelayed(this::tegn, 500); return; } if (s.aapent()) hoved.postDelayed(this::alene, 260); }
    /** Når alt ligger åpent, går resten av seg selv. */
    private void alene() { if (isDestroyed() || s.ferdig()) return; for (int i = 0; i < 7; i++) { List<Integer> l = s.kol.get(i); if (!l.isEmpty() && s.kanHjem(l.get(l.size() - 1))) { s.fraKol(i, l.size() - 1); brett.invalidate(); flyttet(); return; } } }

    private final class Brett extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final Map<String, RectF> felt = new LinkedHashMap<>(); private float kb, kh; private String lys = ""; private long ristTil; private String rist = "";
        Brett(Context c) { super(c); }
        void vis(int[] t) { lys = t == null ? "" : t[0] == -1 ? "b" : t[0] == -2 ? "s" : "k" + t[0] + "," + t[1]; invalidate(); hoved.postDelayed(() -> { lys = ""; invalidate(); }, 2500); }
        @Override protected void onDraw(Canvas c) {
            felt.clear(); float b = getWidth(), h = getHeight(), g = d(10); boolean st = b < h;
            kb = st ? (b - 6 * g) / 7 : Math.min((b - 9 * g) / 9.1f, h * .36f); kh = kb * 1.38f; float topp = st ? kh + 2.5f * g : 0;
            // Bunken, det snudde kortet og de fire plassene.
            if (st) { sted(c, "b", 0, 0); sted(c, "s", kb + g, 0); for (int i = 0; i < 4; i++) sted(c, "h" + i, (3 + i) * (kb + g), 0); }
            else { float x = b - 2 * kb - g; sted(c, "b", x, 0); sted(c, "s", x + kb + g, 0); float y0 = Math.max(kh + 2.2f * g, h - 2 * kh - g); for (int i = 0; i < 4; i++) sted(c, "h" + i, x + (i % 2) * (kb + g), y0 + (i / 2) * (kh + g)); }
            for (int i = 0; i < 7; i++) {
                List<Integer> l = s.kol.get(i); float x = i * (kb + g), y = topp; if (l.isEmpty()) { tom(c, new RectF(x, y, x + kb, y + kh), ""); continue; }
                int sk = s.skjult[i], ap = l.size() - sk; float ds = kh * .13f, da = Math.min(kh * .33f, ap > 1 ? (h - topp - kh - sk * ds) / (ap - 1) : kh);
                for (int j = 0; j < l.size(); j++) { RectF r = new RectF(x, y, x + kb, y + kh); String n = "k" + i + "," + j; if (j >= sk) { boolean sist = j == l.size() - 1; felt.put(n, sist ? r : new RectF(x, y, x + kb, y + da)); kort(c, l.get(j), r, n.equals(lys), rister(n)); y += da; } else { bak(c, r, false); y += ds; } }
            }
            if (SystemClock.uptimeMillis() < ristTil) postInvalidateDelayed(16);
        }
        private float rister(String n) { long t = ristTil - SystemClock.uptimeMillis(); return n.equals(rist) && t > 0 ? (float) Math.sin(t / 22.0) * d(6) : 0; }
        private void sted(Canvas c, String n, float x, float y) {
            RectF r = new RectF(x, y, x + kb, y + kh); felt.put(n, r);
            if (n.equals("b")) { if (s.bunke.isEmpty()) tom(c, r, s.snudd.isEmpty() ? "" : "↻"); else bak(c, r, n.equals(lys)); if (n.equals(lys) && s.bunke.isEmpty()) ramme(c, r); }
            else if (n.equals("s")) { if (s.snudd.isEmpty()) tom(c, r, ""); else kort(c, s.snudd.get(s.snudd.size() - 1), r, n.equals(lys), rister(n)); }
            else { int f = n.charAt(1) - '0'; if (s.hjem[f] == 0) tom(c, r, "♠♥♦♣".substring(f, f + 1)); else kort(c, f * 13 + s.hjem[f] - 1, r, false, 0); }
        }
        private void tom(Canvas c, RectF r, String t) { p.setStyle(Paint.Style.FILL); p.setColor(0x14503020); float a = d(12); c.drawRoundRect(r, a, a, p); if (!t.isEmpty()) { p.setColor(0x55503020); p.setTextAlign(Paint.Align.CENTER); p.setTypeface(Typeface.DEFAULT); p.setTextSize(kh * .4f); c.drawText(t + "\uFE0E", r.centerX(), r.centerY() + kh * .14f, p); } }
        private void ramme(Canvas c, RectF r) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(d(7)); p.setColor(MenyActivity.KORALL); c.drawRoundRect(r, d(12), d(12), p); p.setStyle(Paint.Style.FILL); }
        private void flate(Canvas c, RectF r, int farge) { float a = d(12); p.setStyle(Paint.Style.FILL); p.setColor(0x33503020); c.drawRoundRect(r.left, r.top + d(2), r.right, r.bottom + d(3), a, a, p); p.setColor(farge); c.drawRoundRect(r, a, a, p); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(d(1.5f)); p.setColor(0x44503020); c.drawRoundRect(r, a, a, p); p.setStyle(Paint.Style.FILL); }
        private void bak(Canvas c, RectF r, boolean l) { flate(c, r, 0xFF2F6B45); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(d(2)); p.setColor(0x66FFFFFF); RectF i = new RectF(r); i.inset(d(8), d(8)); c.drawRoundRect(i, d(8), d(8), p); p.setStyle(Paint.Style.FILL); if (l) ramme(c, r); }
        private void kort(Canvas c, int k, RectF r0, boolean l, float dx) {
            RectF r = new RectF(r0); r.offset(dx, 0); flate(c, r, 0xFFFFFFFF); int f = k / 13, v = k % 13; p.setColor(Spill.rod(k) ? 0xFFC62828 : 0xFF1E1018); String t = v == 0 ? "A" : v == 10 ? "J" : v == 11 ? "Q" : v == 12 ? "K" : String.valueOf(v + 1), farge = "♠♥♦♣".substring(f, f + 1) + "\uFE0E";
            p.setTypeface(MenyActivity.skrift(getContext())); p.setTextSize(kh * .27f); p.setTextAlign(Paint.Align.LEFT); c.drawText(t, r.left + kb * .08f, r.top + kh * .245f, p);
            p.setTypeface(Typeface.DEFAULT); p.setTextSize(kh * .25f); p.setTextAlign(Paint.Align.RIGHT); c.drawText(farge, r.right - kb * .07f, r.top + kh * .235f, p);
            p.setTextAlign(Paint.Align.CENTER); p.setTextSize(kh * .5f); c.drawText(farge, r.centerX(), r.top + kh * .82f, p); if (l) ramme(c, r);
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() != MotionEvent.ACTION_DOWN) return true; String n = null; for (Map.Entry<String, RectF> x : felt.entrySet()) if (x.getValue().contains(e.getX(), e.getY())) n = x.getKey(); if (n == null) return true;
            lys = ""; String for_ = s.tekst(); boolean ok;
            if (n.equals("b")) { ok = !s.bunke.isEmpty() || !s.snudd.isEmpty(); if (ok) s.trekk(); } else if (n.equals("s")) ok = s.fraSnudd(); else if (n.startsWith("k")) { String[] q = n.substring(1).split(","); ok = s.fraKol(Integer.parseInt(q[0]), Integer.parseInt(q[1])); } else ok = true;
            if (!ok && !n.equals("b")) { rist = n; ristTil = SystemClock.uptimeMillis() + 350; } else if (!s.tekst().equals(for_)) { angre.push(for_); while (angre.size() > 200) angre.removeLast(); flyttet(); }
            invalidate(); return true;
        }
    }
}
