package no.willumsen.bestemormeny;

import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.util.*;

/** Bytt plass på bitene til bildet stemmer. Bruker familiebildene, ellers et tegnet landskap. */
public class PuslespillActivity extends Side {
    private final List<Integer> rekke = new ArrayList<>(); private Bitmap bilde; private int kol = 3, rad = 3, valgt = -1, nr = -1;
    @Override protected void onCreate(Bundle b) { super.onCreate(b); kol = getSharedPreferences("pusle", MODE_PRIVATE).getInt("kol", 3); ny(); }
    private void ny() {
        rad = 3; List<File> f = Lokalt.bilder(this); bilde = null; nr = f.isEmpty() ? new Random().nextInt(4) : (nr + 1 + (f.size() > 1 && nr < 0 ? new Random().nextInt(f.size()) : 0)) % f.size();
        if (!f.isEmpty()) { Bitmap x = BitmapFactory.decodeFile(f.get(nr).getPath()); if (x != null) { int b = x.getWidth(), h = x.getHeight(); if (b * 3 > h * 4) bilde = Bitmap.createBitmap(x, (b - h * 4 / 3) / 2, 0, h * 4 / 3, h); else bilde = Bitmap.createBitmap(x, 0, (h - b * 3 / 4) / 3, b, b * 3 / 4); } }
        if (bilde == null) bilde = landskap(nr); rekke.clear(); for (int i = 0; i < kol * rad; i++) rekke.add(i); do Collections.shuffle(rekke); while (riktige() > 1); valgt = -1;
    }
    private int riktige() { int n = 0; for (int i = 0; i < rekke.size(); i++) if (rekke.get(i) == i) n++; return n; }
    private static Bitmap landskap(int n) {
        int[][] f = {{0xFFFFB26B, 0xFFFF6B57, 0xFF5D4A8A, 0xFF3A6EA5}, {0xFF9BD1F0, 0xFFE8F6FF, 0xFF4B7F52, 0xFF2E86AB}, {0xFF14213D, 0xFF2F6B6B, 0xFF1B2B34, 0xFF24476B}, {0xFFFFD7E0, 0xFFFFF1D6, 0xFF7C9A6D, 0xFF6CA6C1}}; int[] c = f[n]; Bitmap b = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888); Canvas k = new Canvas(b); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setShader(new LinearGradient(0, 0, 0, 560, c[0], c[1], Shader.TileMode.CLAMP)); k.drawRect(0, 0, 1200, 560, p); p.setShader(null);
        if (n == 2) { p.setStyle(Paint.Style.STROKE); for (int i = 0; i < 7; i++) { p.setStrokeWidth(46); p.setColor(0x4458E6A0); Path q = new Path(); q.moveTo(-50, 90 + i * 34); q.cubicTo(300, -60 + i * 44, 700, 330 + i * 12, 1260, 60 + i * 40); k.drawPath(q, p); } p.setStyle(Paint.Style.FILL); p.setColor(0xCCFFFFFF); Random r = new Random(5); for (int i = 0; i < 60; i++) k.drawCircle(r.nextInt(1200), r.nextInt(420), 2 + r.nextInt(3), p); } else { p.setColor(0xFFFFF3C4); k.drawCircle(860, n == 0 ? 470 : 170, 78, p); }
        p.setColor(c[3]); k.drawRect(0, 560, 1200, 900, p); int[][] fj = {{-80, 560, 200, 190, 460, 560}, {260, 560, 520, 120, 820, 560}, {640, 560, 930, 250, 1280, 560}}; for (int i = 0; i < 3; i++) { int[] t = fj[i]; p.setColor(c[2]); p.setAlpha(255 - i * 28); Path q = new Path(); q.moveTo(t[0], t[1]); q.lineTo(t[2], t[3]); q.lineTo(t[4], t[5]); q.close(); k.drawPath(q, p); p.setColor(0xF2FFFFFF); float h = .3f; Path s = new Path(); s.moveTo(t[2], t[3]); s.lineTo(t[2] + (t[0] - t[2]) * h, t[3] + (t[1] - t[3]) * h); s.lineTo(t[2] - 20, t[3] + 80); s.lineTo(t[2] + 25, t[3] + 120); s.lineTo(t[2] + (t[4] - t[2]) * h, t[3] + (t[5] - t[3]) * h); s.close(); k.drawPath(s, p); }
        p.setColor(0x55FFFFFF); for (int i = 0; i < 9; i++) k.drawRoundRect(80 + i * 131 % 900, 610 + i * 31, 260 + i * 131 % 900, 616 + i * 31, 3, 3, p); p.setColor(0xFFA63A2E); k.drawRect(130, 500, 270, 600, p); k.drawRect(900, 520, 1010, 600, p); p.setColor(0xFF3C1F2D); Path t = new Path(); t.moveTo(112, 502); t.lineTo(200, 440); t.lineTo(288, 502); t.close(); t.moveTo(884, 522); t.lineTo(955, 470); t.lineTo(1026, 522); t.close(); k.drawPath(t, p); p.setColor(0xFFFFE9A8); k.drawRect(160, 530, 190, 562, p); k.drawRect(212, 530, 242, 562, p); k.drawRect(940, 545, 968, 572, p);
        p.setColor(0xFFFFFFFF); Path ba = new Path(); ba.moveTo(520, 735); ba.lineTo(760, 735); ba.lineTo(720, 790); ba.lineTo(555, 790); ba.close(); k.drawPath(ba, p); p.setColor(0xFFFF6B57); Path se = new Path(); se.moveTo(640, 590); se.lineTo(640, 722); se.lineTo(740, 722); se.close(); k.drawPath(se, p); return b;
    }
    @Override void tegn() {
        boolean ferdig = riktige() == rekke.size(); LinearLayout rot = ramme(ferdig ? "Du klarte det! 🎉" : "Puslespill", null);
        FrameLayout f = new FrameLayout(this); LinearLayout g = kol(); int luft = ferdig ? 0 : 3; int maksB = Math.min(getResources().getDisplayMetrics().widthPixels - d(64), (getResources().getDisplayMetrics().heightPixels - d(260)) * 4 / 3), b = maksB, h = b * 3 / 4, bb = bilde.getWidth() / kol, bh = bilde.getHeight() / rad;
        for (int y = 0; y < rad; y++) { LinearLayout l = new LinearLayout(this); for (int x = 0; x < kol; x++) { int i = y * kol + x, n = rekke.get(i); ImageView v = new ImageView(this); v.setScaleType(ImageView.ScaleType.FIT_XY); v.setImageBitmap(Bitmap.createBitmap(bilde, n % kol * bb, n / kol * bh, bb, bh)); v.setContentDescription("Bit " + (i + 1)); if (i == valgt) { v.setPadding(d(7), d(7), d(7), d(7)); v.setBackgroundColor(MenyActivity.KORALL); } if (!ferdig) v.setOnClickListener(k -> trykk(i)); l.addView(v, lp(0, -1, 1, luft)); } g.addView(l, new LinearLayout.LayoutParams(-1, 0, 1)); }
        f.addView(g, new FrameLayout.LayoutParams(b, h, Gravity.CENTER)); rot.addView(f, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER); r.setPadding(0, d(10), 0, 0); if (ferdig) { r.addView(lys("Nytt bilde", 36, v -> { ny(); tegn(); })); } else { TextView t = dus("Trykk på to biter for å bytte dem.", 26); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.rightMargin = d(30); r.addView(t, p); } int annen = kol == 3 ? 4 : 3; TextView m = mork(annen == 4 ? "Flere biter" : "Færre biter", 28, v -> { kol = annen; getSharedPreferences("pusle", MODE_PRIVATE).edit().putInt("kol", kol).apply(); ny(); tegn(); }); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.leftMargin = d(16); r.addView(m, p); rot.addView(r); vis(rot);
    }
    private void trykk(int i) { if (valgt < 0) valgt = i; else { if (valgt != i) Collections.swap(rekke, valgt, i); valgt = -1; } tegn(); }
}
