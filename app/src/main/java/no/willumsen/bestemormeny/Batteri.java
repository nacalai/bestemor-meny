package no.willumsen.bestemormeny;

import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.View;

/**
 * Batteriet øverst på hjemskjermen: et lite batteri og prosenten. Mens det lader, fylles det opp om og om igjen, så hun ser at det virker.
 * Rødt når hun bør lade. Bredden endrer seg bare ved 100 %, så resten av raden står i ro. Følger med på strømmen selv.
 */
final class Batteri extends View {
    private static final int FULLT = 100, GRONN = 0xFF3E8E5A, LYSGRONN = 0xFF9AD6AF, ROD = 0xFFD9363E;
    /** Én runde: fyller opp, står litt, tones ut og hviler. I millisekunder fra starten av runden. */
    private static final int FYLT = 1300, TONER = 1700, BORTE = 2100, RUNDE = 2600;
    private final Paint flate = new Paint(Paint.ANTI_ALIAS_FLAG), strek = new Paint(Paint.ANTI_ALIAS_FLAG), skrift = new Paint(Paint.ANTI_ALIAS_FLAG); private final Path lyn = new Path(), lynet = new Path(), form = new Path(); private final Matrix m = new Matrix(); private final RectF r = new RectF(); private int prosent = -1; private boolean lader;
    private final BroadcastReceiver nytt = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { les(i); } };

    Batteri(Context c) {
        super(c); strek.setStyle(Paint.Style.STROKE); strek.setStrokeJoin(Paint.Join.ROUND); skrift.setTypeface(MenyActivity.skrift(c)); skrift.setTextSize(d(42)); skrift.setTextAlign(Paint.Align.RIGHT);
        lyn.moveTo(2, -17); lyn.lineTo(-8, 2); lyn.lineTo(-1, 2); lyn.lineTo(-3, 17); lyn.lineTo(8, -4); lyn.lineTo(1, -4); lyn.close();
    }
    private float d(float v) { return getResources().getDisplayMetrics().density * v; }
    private void les(Intent i) {
        if (i == null) return; int p = 100 * i.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) / Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)); boolean l = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0; if (p == prosent && l == lader) return;
        if (p >= FULLT != prosent >= FULLT) requestLayout(); prosent = p; lader = l; setContentDescription("Batteriet er på " + p + " prosent" + (l ? p < FULLT ? " og lader" : " og ferdig ladet" : "")); invalidate();
    }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); les(getContext().registerReceiver(nytt, new IntentFilter(Intent.ACTION_BATTERY_CHANGED))); }
    @Override protected void onDetachedFromWindow() { getContext().unregisterReceiver(nytt); super.onDetachedFromWindow(); }
    @Override protected void onMeasure(int b, int h) { setMeasuredDimension(Math.round(d(22 + 76 + 16 + 24) + skrift.measureText(prosent < FULLT ? "88 %" : "100 %")), MeasureSpec.getSize(h)); }

    @Override protected void onDraw(Canvas c) {
        if (prosent < 0) return; float w = getWidth(), h = getHeight(), y = h / 2; boolean lavt = !lader && prosent <= Lading.LAVT; int blekk = lavt ? Color.WHITE : MenyActivity.PLOMME;
        flate.setColor(lavt ? ROD : Color.WHITE); r.set(0, 0, w, h); c.drawRoundRect(r, d(30), d(30), flate); skrift.setColor(blekk); c.drawText(prosent + " %", w - d(24), y - (skrift.ascent() + skrift.descent()) / 2, skrift);
        float x0 = d(22), x1 = x0 + d(68), y0 = y - d(18), y1 = y + d(18); strek.setColor(blekk); strek.setStrokeWidth(d(4)); r.set(x0 + d(2), y0 + d(2), x1 - d(2), y1 - d(2)); c.drawRoundRect(r, d(9), d(9), strek); flate.setColor(blekk); r.set(x1 + d(2), y - d(7), x1 + d(7), y + d(7)); c.drawRoundRect(r, d(3), d(3), flate);
        float a = x0 + d(7), b = x1 - d(7), til = a + (b - a) * Math.max(.06f, prosent / 100f); form.rewind(); r.set(a, y0 + d(7), b, y1 - d(7)); form.addRoundRect(r, d(4), d(4), Path.Direction.CW); int s = c.save(); c.clipPath(form); boolean gaar = lader && prosent < FULLT; long t = SystemClock.uptimeMillis() % RUNDE; // tida styrer, så den ikke hopper når siden tegnes på nytt
        if (gaar && t < BORTE) { float g = Math.min(1, t / (float) FYLT); g = g * g * (3 - 2 * g); flate.setColor(LYSGRONN); flate.setAlpha(t < TONER ? 255 : Math.round(255 * (BORTE - t) / (float) (BORTE - TONER))); c.drawRect(a, y0, til + (b - til) * g, y1, flate); flate.setAlpha(255); }
        flate.setColor(lader ? GRONN : blekk); c.drawRect(a, y0, til, y1, flate); c.restoreToCount(s);
        if (lader) { float k = gaar ? 1 + .12f * (float) Math.sin(Math.PI * Math.min(1, t / (float) TONER)) : 1; m.setScale(d(1) * k, d(1) * k); m.postTranslate((a + b) / 2, y); lyn.transform(m, lynet); strek.setColor(MenyActivity.PLOMME); strek.setStrokeWidth(d(4.5f)); c.drawPath(lynet, strek); flate.setColor(Color.WHITE); c.drawPath(lynet, flate); }
        if (gaar) { if (t < BORTE) postInvalidateOnAnimation(); else postInvalidateDelayed(RUNDE - t); }
    }
}
