package no.willumsen.bestemormeny;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import java.util.*;
import java.util.concurrent.*;

/** Et lite kart fra Kartverket med huset og det som er i nærheten. Følger med når det flytter seg. */
final class Kart extends View {
    private static final int TETT = 11, VIDT = 10; private static final double VIDT_FRA_KM = 7; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); private final ExecutorService bak = Executors.newFixedThreadPool(3); private final Map<String, Bitmap> ruter = new HashMap<>(); private final Set<String> spurt = new HashSet<>();
    private final double husLat, husLon; private final Drawable ikon; private final boolean snur; private final float rute; private double lat, lon, kurs; private List<double[]> spor = new ArrayList<>(); private boolean vidt;
    Kart(Context c, double husLat, double husLon, int ikon, boolean snur) { super(c); this.husLat = husLat; this.husLon = husLon; this.ikon = c.getDrawable(ikon); this.snur = snur; rute = d(384); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); setClipToOutline(true); setBackground(MenyActivity.flate(c, 0xFFD3EFFB, 32)); }
    private int d(float v) { return MenyActivity.dp(getContext(), v); }
    void flytt(Naer.Ting t) { lat = t.lat; lon = t.lon; kurs = t.kurs; spor = t.veien(); vidt = t.km > VIDT_FRA_KM; invalidate(); }
    void slipp() { bak.shutdownNow(); }
    private static double x(double lon, int z) { return (lon + 180) / 360 * (1 << z); }
    private static double y(double lat, int z) { double r = Math.toRadians(lat); return (1 - Math.log(Math.tan(r) + 1 / Math.cos(r)) / Math.PI) / 2 * (1 << z); }
    @Override protected void onDraw(Canvas c) {
        int z = vidt ? VIDT : TETT, w = getWidth(), h = getHeight(); double mx = (x(lon, z) + x(husLon, z)) / 2, my = (y(lat, z) + y(husLat, z)) / 2;
        for (int tx = (int) Math.floor(mx - w / 2f / rute); tx <= mx + w / 2f / rute; tx++) for (int ty = (int) Math.floor(my - h / 2f / rute); ty <= my + h / 2f / rute; ty++) { String n = z + "/" + ty + "/" + tx; Bitmap b = ruter.get(n); float l = (float) ((tx - mx) * rute) + w / 2f, o = (float) ((ty - my) * rute) + h / 2f; if (b != null) c.drawBitmap(b, null, new RectF(l, o, l + rute + 1, o + rute + 1), p); else hent(n); }
        p.setColor(MenyActivity.KORALL); p.setStyle(Paint.Style.FILL); float fx = 0, fy = 0; for (int i = 0; i < spor.size(); i++) { float a = px(spor.get(i)[1], mx, z, w), b = py(spor.get(i)[0], my, z, h); if (i > 0) { float len = (float) Math.hypot(a - fx, b - fy), steg = d(13); for (float q = 0; q < len; q += steg) c.drawCircle(fx + (a - fx) * q / len, fy + (b - fy) * q / len, d(3.5f), p); } fx = a; fy = b; }
        p.setTextAlign(Paint.Align.CENTER); p.setTextSize(d(38)); p.setColor(0xFF000000); c.drawText("🏠", px(husLon, mx, z, w), py(husLat, my, z, h) + d(13), p); float a = px(lon, mx, z, w), b = py(lat, my, z, h); p.setColor(0xFFFFFFFF); c.drawCircle(a, b, d(27), p); p.setColor(MenyActivity.KORALL); c.drawCircle(a, b, d(24), p); int s = d(16); c.save(); c.translate(a, b); if (snur && kurs >= 0) c.rotate((float) kurs); ikon.setBounds(-s, -s, s, s); ikon.draw(c); c.restore();
        p.setTextAlign(Paint.Align.LEFT); p.setTextSize(d(14)); p.setColor(0xFF4A4A4A); c.drawText("© Kartverket", d(16), h - d(12), p);
    }
    private float px(double lo, double mx, int z, int w) { return (float) ((x(lo, z) - mx) * rute) + w / 2f; } private float py(double la, double my, int z, int h) { return (float) ((y(la, z) - my) * rute) + h / 2f; }
    private void hent(String n) { if (!spurt.add(n) || bak.isShutdown()) return; bak.execute(() -> { Bitmap b = Nyheter.bilde("https://cache.kartverket.no/v1/wmts/1.0.0/topo/default/webmercator/" + n + ".png", 256); post(() -> { if (b == null) { postDelayed(() -> { spurt.remove(n); invalidate(); }, 5000); return; } ruter.put(n, b); invalidate(); }); }); }
}
