package no.willumsen.bestemormeny;

import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.util.LruCache;
import android.view.View;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

/**
 * Lite bilde av stedet hun drar til, rett over håndtaket, med tida under. NRK har ett bilde for hvert tiende sekund, samlet på store ark.
 * Alle arkene hentes når hun tar på skjermen (en film er rundt 7 MB), så bildet følger fingeren uten å vente.
 */
final class Forhand extends View {
    private static final class Rute { long fra; String ark; Rect r; }
    private final List<Rute> ruter = new ArrayList<>(); private final Map<String, Bitmap> grove = new ConcurrentHashMap<>(); private final Set<String> bedt = ConcurrentHashMap.newKeySet();
    private final LruCache<String, Bitmap> skarpe = new LruCache<>(4); private final Map<String, byte[]> filer = new ConcurrentHashMap<>();
    private final ExecutorService nett = Executors.newFixedThreadPool(3), tegner = Executors.newSingleThreadExecutor(); private final Handler hoved = new Handler(Looper.getMainLooper());
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); private final Path klipp = new Path(); private final RectF ut = new RectF(); private final Rect kilde = new Rect();
    private long sek; private String tid = ""; private Rute naa; private boolean slutt, hentAlt;

    Forhand(Context c) { super(c); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); p.setTypeface(MenyActivity.skrift(c)); }
    private int d(int v) { return MenyActivity.dp(getContext(), v); }
    int bredde() { return ruter.isEmpty() ? d(180) : d(444); }

    void finn(String id) { nett.execute(() -> { try {
        String u = Nrk.smaabilder(id); if (u.isEmpty()) return; String v = new String(Nyheter.last(u, 2_000_000), StandardCharsets.UTF_8), rot = u.substring(0, u.lastIndexOf('/') + 1); List<Rute> l = new ArrayList<>();
        Matcher m = Pattern.compile("(\\d+):(\\d\\d):(\\d\\d)\\.\\d+ --> [^\\n]*\\n\\s*([^#\\s]+)#xywh=(\\d+),(\\d+),(\\d+),(\\d+)").matcher(v);
        while (m.find()) { Rute r = new Rute(); r.fra = Long.parseLong(m.group(1)) * 3600 + Long.parseLong(m.group(2)) * 60 + Long.parseLong(m.group(3)); r.ark = m.group(4).startsWith("http") ? m.group(4) : rot + m.group(4); int x = Integer.parseInt(m.group(5)), y = Integer.parseInt(m.group(6)); r.r = new Rect(x, y, x + Integer.parseInt(m.group(7)), y + Integer.parseInt(m.group(8))); if (r.ark.startsWith("https://")) l.add(r); }
        hoved.post(() -> { ruter.addAll(l); requestLayout(); if (hentAlt) klargjor(); });
    } catch (Exception e) { android.util.Log.w("Meny", "Småbilder: " + e.getMessage()); } }); }
    /** Henter alle arkene, de nærmeste først. */
    void klargjor() { hentAlt = true; if (slutt || ruter.isEmpty()) return; for (Rute r : ruter) hent(r.ark); }
    private void hent(String u) {
        if (slutt || !bedt.add(u)) return;
        nett.execute(() -> { try { byte[] b = Nyheter.last(u, 6_000_000); filer.put(u, b); BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = 4; o.inPreferredConfig = Bitmap.Config.RGB_565; Bitmap g = BitmapFactory.decodeByteArray(b, 0, b.length, o); if (g != null) grove.put(u, g); hoved.post(() -> { if (naa != null && naa.ark.equals(u)) { skjerp(u); invalidate(); } }); } catch (Exception e) { bedt.remove(u); } });
    }
    private void skjerp(String u) {
        if (slutt || skarpe.get(u) != null || !filer.containsKey(u)) return;
        tegner.execute(() -> { if (skarpe.get(u) != null || naa == null || !naa.ark.equals(u)) return; byte[] b = filer.get(u); BitmapFactory.Options o = new BitmapFactory.Options(); o.inPreferredConfig = Bitmap.Config.RGB_565; try { Bitmap s = BitmapFactory.decodeByteArray(b, 0, b.length, o); if (s != null) hoved.post(() -> { skarpe.put(u, s); invalidate(); }); } catch (OutOfMemoryError ignorert) { } });
    }
    void vis(long t, String tekst) {
        sek = t; tid = tekst; if (!ruter.isEmpty()) { int a = 0, b = ruter.size() - 1; while (a < b) { int m = (a + b + 1) / 2; if (ruter.get(m).fra <= sek) a = m; else b = m - 1; } naa = ruter.get(a); if (filer.containsKey(naa.ark)) skjerp(naa.ark); else hent(naa.ark); if (!hentAlt) klargjor(); }
        invalidate();
    }
    void slipp() { slutt = true; nett.shutdownNow(); tegner.shutdownNow(); }

    @Override protected void onMeasure(int w, int h) { setMeasuredDimension(bredde(), ruter.isEmpty() ? d(76) : d(318)); }
    @Override protected void onDraw(Canvas k) {
        p.setColor(Color.WHITE); ut.set(0, 0, getWidth(), getHeight()); k.drawRoundRect(ut, d(28), d(28), p); float linje = d(66);
        if (!ruter.isEmpty()) {
            ut.set(d(6), d(6), getWidth() - d(6), getHeight() - linje); klipp.reset(); klipp.addRoundRect(ut, d(23), d(23), Path.Direction.CW); k.save(); k.clipPath(klipp); k.drawColor(MenyActivity.PLOMME); Bitmap s = naa == null ? null : skarpe.get(naa.ark), g = naa == null ? null : grove.get(naa.ark);
            if (s != null) k.drawBitmap(s, naa.r, ut, p); else if (g != null) { kilde.set(naa.r.left / 4, naa.r.top / 4, naa.r.right / 4, naa.r.bottom / 4); k.drawBitmap(g, kilde, ut, p); } k.restore();
        }
        p.setColor(MenyActivity.PLOMME); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(d(42)); Paint.FontMetrics f = p.getFontMetrics(); k.drawText(tid, getWidth() / 2f, getHeight() - (ruter.isEmpty() ? getHeight() : linje) / 2f - (f.ascent + f.descent) / 2f, p);
    }
}
