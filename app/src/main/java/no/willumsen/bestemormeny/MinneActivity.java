package no.willumsen.bestemormeny;

import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.util.*;

/** Finn to like. Bruker familiebildene som er lagt inn, og dyr når det er for få bilder. */
public class MinneActivity extends Side {
    private static final String[] DYR = {"🐱", "🐶", "🐴", "🐮", "🐑", "🦊", "🐻", "🦉", "🐟", "🦋", "🌻", "🍎"};
    private final List<Integer> kort = new ArrayList<>(); private final Set<Integer> funnet = new HashSet<>(), oppe = new LinkedHashSet<>(); private final Map<Integer, Bitmap> bilder = new HashMap<>(); private final List<Integer> tegn = new ArrayList<>();
    private int par = 6, trekk; private boolean venter;

    @Override protected void onCreate(Bundle b) { super.onCreate(b); par = getSharedPreferences("minne", MODE_PRIVATE).getInt("par", 6); ny(); }
    private void ny() {
        hoved.removeCallbacksAndMessages(null); venter = false; kort.clear(); funnet.clear(); oppe.clear(); bilder.clear(); tegn.clear(); trekk = 0;
        List<File> f = Lokalt.bilder(this); Collections.shuffle(f); List<Integer> dyr = new ArrayList<>(); for (int i = 0; i < DYR.length; i++) dyr.add(i); Collections.shuffle(dyr);
        for (int i = 0; i < par; i++) { tegn.add(dyr.get(i % DYR.length)); if (i < f.size()) { Bitmap x = BitmapFactory.decodeFile(f.get(i).getPath()); if (x != null) bilder.put(i, x); } kort.add(i); kort.add(i); }
        Collections.shuffle(kort);
    }
    @Override void tegn() {
        LinearLayout rot = ramme("Finn to like", null);
        if (funnet.size() == par) {
            LinearLayout m = kol(); m.setGravity(Gravity.CENTER); TextView a = tekst("🎉", 110); a.setGravity(Gravity.CENTER); m.addView(a); TextView t = tekst("Du fant alle!", 60); t.setGravity(Gravity.CENTER); m.addView(t); TextView u = dus("Det tok " + trekk + " forsøk.", 32); u.setGravity(Gravity.CENTER); u.setPadding(0, 0, 0, d(30)); m.addView(u);
            LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER); r.addView(valg(3, "Seks kort"), lp(-2, -2, 0, 12)); r.addView(valg(6, "Tolv kort"), lp(-2, -2, 0, 12)); r.addView(valg(9, "Atten kort"), lp(-2, -2, 0, 12)); m.addView(r); rot.addView(m, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot); return;
        }
        int kol = staende() ? (par == 9 ? 3 : par == 6 ? 3 : 2) : par == 9 ? 6 : par == 6 ? 4 : 3, rader = par * 2 / kol; LinearLayout g = kol();
        for (int r = 0; r < rader; r++) { LinearLayout rad = new LinearLayout(this); rad.setClipChildren(false); for (int k = 0; k < kol; k++) rad.addView(ett(r * kol + k), lp(0, -1, 1, 10)); g.addView(rad, new LinearLayout.LayoutParams(-1, 0, 1)); }
        rot.addView(g, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot);
    }
    private TextView valg(int n, String s) { return n == par ? lys(s, 34, v -> start(n)) : mork(s, 34, v -> start(n)); }
    private void start(int n) { par = n; getSharedPreferences("minne", MODE_PRIVATE).edit().putInt("par", n).apply(); ny(); tegn(); }
    private View ett(int i) {
        int id = kort.get(i); boolean aapen = oppe.contains(i) || funnet.contains(id); FrameLayout v = new FrameLayout(this); v.setElevation(d(5)); v.setClipToOutline(true);
        if (!aapen) { v.setBackground(MenyActivity.flate(this, 0xFF5D4A8A, 32)); TextView q = tekst("?", 60); q.setTextColor(0x88FFFFFF); v.addView(q, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)); v.setContentDescription("Kort " + (i + 1)); v.setOnClickListener(x -> snu(i)); return v; }
        v.setBackground(MenyActivity.kort(this)); Bitmap b = bilder.get(id);
        if (b != null) { ImageView m = new ImageView(this); m.setImageBitmap(b); m.setScaleType(ImageView.ScaleType.CENTER_CROP); v.addView(m, new FrameLayout.LayoutParams(-1, -1)); }
        else { TextView e = tekst(DYR[tegn.get(id)], par == 9 ? 64 : 84); e.setIncludeFontPadding(false); v.addView(e, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)); }
        if (funnet.contains(id)) v.setAlpha(.55f); return v;
    }
    private void snu(int i) {
        if (venter || oppe.contains(i)) return; oppe.add(i); if (oppe.size() < 2) { tegn(); return; }
        trekk++; Iterator<Integer> it = oppe.iterator(); int a = kort.get(it.next()), b = kort.get(it.next()); venter = true; tegn();
        hoved.postDelayed(() -> { if (a == b) funnet.add(a); oppe.clear(); venter = false; if (!isDestroyed()) tegn(); }, a == b ? 900 : 1900);
    }
}
