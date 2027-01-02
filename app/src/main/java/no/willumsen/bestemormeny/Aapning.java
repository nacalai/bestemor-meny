package no.willumsen.bestemormeny;

import android.app.Activity;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;

/**
 * Starten på nyhetene: skrå striper med bilder fra dagens saker glir inn ovenfra og nedenfra, med hilsenen under. Så retter den første
 * stripen seg ut og blir bildet i den første saken. Ligger over siden, uten lyd. Er saken ikke klar, blir hilsenen stående.
 * Stripene venter ikke på bildene: et bilde som kommer sent, tones inn i stripen sin.
 */
final class Aapning extends FrameLayout {
    static final int STRIPER = 5;
    /** Mål i et bilde på 1280 × 800. Hver stripe er litt bredere enn plassen sin, så skråkantene møtes med en smal glipe. */
    private static final float BREDDE = 318, STEG = 273, SKRAA = 48, HOYDE = 530, KANT = 10, TEKST_Y = 556;
    /** Sekunder. */
    private static final float INN = .9f, MELLOM = .12f, TONE = .35f, HILSEN = 1, SE_BILDET = 1.5f, SLIPP = 1, BORT = .38f; private static final int VENT_PAA_BILDER_MS = 700;
    private final Utsnitt[] stripe = new Utsnitt[STRIPER]; private final float[] fikk = {-1, -1, -1, -1, -1}; private final View strek; private final TextView under, dato; private final LinearLayout hilsen; private final float lese; private final Runnable dekket; private final boolean staende;
    private final Path form = new Path(); private long start, lagt; private float slipp = -1, rett; private boolean klar, sagt;

    /** Lese er hvor mange sekunder det går før første sak kan komme. Dekket kalles når bildet ligger på plass, og siden under kan byttes. */
    Aapning(Activity a, TextView hei, TextView under, TextView dato, boolean staende, float lese, Runnable dekket) {
        super(a); this.under = under; this.dato = dato; this.lese = lese; this.dekket = dekket; this.staende = staende; setBackgroundColor(a.getColor(R.color.bunn));
        hilsen = new LinearLayout(a); hilsen.setOrientation(LinearLayout.VERTICAL); hilsen.setPadding(dp(52), 0, dp(52), 0); hilsen.addView(hei, new LinearLayout.LayoutParams(-1, -2)); LinearLayout rad = new LinearLayout(a); rad.setOrientation(staende ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); rad.addView(under, staende ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1)); rad.addView(dato, new LinearLayout.LayoutParams(-2, -2)); hilsen.addView(rad, new LinearLayout.LayoutParams(-1, -2)); hilsen.setAlpha(0); addView(hilsen, new LayoutParams(-1, -2));
        strek = new View(a); strek.setBackgroundColor(0xFFFF6B57); strek.setPivotX(0); strek.setScaleX(0); addView(strek, new LayoutParams(-1, dp(KANT)));
        for (int i = STRIPER - 1; i >= 0; i--) { Utsnitt u = stripe[i] = new Utsnitt(a); u.setBackgroundColor(0xFFFFE3D6); u.setVisibility(INVISIBLE); addView(u, new LayoutParams(1, 1)); } // den første ligger øverst
    }
    private int dp(float v) { return MenyActivity.dp(getContext(), v); }
    /** Bilde nummer 0 er den første saken. */
    void bilde(int i, Bitmap b) { if (i < STRIPER && b != null && stripe[i].getDrawable() == null) sett(i, b); }
    /** Den skarpe utgaven av det første bildet, eller en annen første sak enn ventet. */
    void midten(Bitmap b) { if (b != null) sett(0, b); }
    private void sett(int i, Bitmap b) { if (fikk[i] < 0) fikk[i] = naa(); stripe[i].setImageBitmap(b); }
    void klar() { klar = true; }
    /** Hun vil videre med en gang. */
    void hopp() { if (klar && slipp < 0) slipp = naa(); }
    private float naa() { return start == 0 ? 0 : (SystemClock.uptimeMillis() - start) / 1000f; }

    private static float del(float t, float a, float b) { return Math.max(0, Math.min(1, (t - a) / (b - a))); }
    private static float mykt(float x) { return x * x * (3 - 2 * x); }
    private static float stans(float x) { return 1 - (float) Math.pow(1 - x, 4); }
    private static float beggeVeier(float x) { return x < .5f ? 4 * x * x * x : 1 - (float) Math.pow(-2 * x + 2, 3) / 2; }
    private static float mellom(float a, float b, float x) { return a + (b - a) * x; }

    /** Stripene flyttes mellom bildene på skjermen, aldri mens siden tegnes. Ellers kan de bli stående usynlige. */
    private final Runnable rute = this::rute;
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); postOnAnimation(rute); }
    private void rute() {
        if (!isAttachedToWindow()) return; if (lagt == 0) lagt = SystemClock.uptimeMillis(); if (getWidth() == 0 || fikk[0] < 0 && SystemClock.uptimeMillis() - lagt < VENT_PAA_BILDER_MS) { postOnAnimation(rute); return; } if (start == 0) start = SystemClock.uptimeMillis(); float t = naa(); if (slipp < 0 && klar && t >= lese && t >= fikk[0] + SE_BILDET) slipp = t; float f = slipp < 0 ? 0 : t - slipp; still(t, f);
        if (slipp >= 0 && f >= SLIPP && !sagt) { sagt = true; post(dekket); } if (sagt) setAlpha(1 - del(f, SLIPP + .06f, SLIPP + BORT));
        if (f >= SLIPP + BORT) { post(this::fjern); return; } postOnAnimation(rute);
    }
    void fjern() { if (getParent() != null) ((ViewGroup) getParent()).removeView(this); }
    private void still(float t, float f) {
        float w = getWidth(), h = getHeight(), sx = w / 1280, sy = h / 800, g = beggeVeier(del(f, .05f, SLIPP - .05f)); rett = g;
        for (int i = 0; i < STRIPER; i++) {
            Utsnitt k = stripe[i]; float b = BREDDE * sx, l = HOYDE * sy, x = (i * STEG - SKRAA) * sx, y = (1 - stans(del(t, MELLOM * i, MELLOM * i + INN))) * l * (i % 2 == 0 ? -1 : 1) * (i % 2 == 0 ? 1.02f : h / l); k.setVisibility(VISIBLE); k.setImageAlpha(fikk[i] < 0 ? 0 : Math.round(255 * mykt(del(t, fikk[i], fikk[i] + TONE))));
            if (i == 0) { x = mellom(x, 0, g); b = mellom(b, staende ? w : w * .46f, g); l = mellom(l, staende ? h * 4 / 11 : h, g); } else x += g * w * 1.05f; // den første skyver de andre ut
            LayoutParams lp = (LayoutParams) k.getLayoutParams(); int bi = Math.round(b), li = Math.round(l); if (lp.width != bi || lp.height != li) { lp.width = bi; lp.height = li; k.measure(MeasureSpec.makeMeasureSpec(bi, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(li, MeasureSpec.EXACTLY)); k.layout(0, 0, bi, li); } k.setTranslationX(x); k.setTranslationY(y);
        }
        float ut = mykt(del(f, 0, .3f)), inn = stans(del(t, HILSEN, HILSEN + .7f)); strek.setTranslationY(HOYDE * sy); strek.setScaleX(stans(del(t, HILSEN - .2f, HILSEN + .6f))); strek.setAlpha(1 - ut);
        hilsen.setTranslationY((TEKST_Y + 26 * (1 - inn)) * sy); hilsen.setAlpha(mykt(del(t, HILSEN, HILSEN + .35f)) * (1 - ut)); under.setAlpha(mykt(del(t, HILSEN + .3f, HILSEN + .65f))); dato.setAlpha(mykt(del(t, HILSEN + .5f, HILSEN + .85f))); invalidate();
    }
    /** Skråkantene klippes når stripen tegnes. Den første retter seg ut mens den vokser. */
    @Override protected boolean drawChild(Canvas c, View v, long tid) {
        if (!(v instanceof Utsnitt)) return super.drawChild(c, v, tid); float x = v.getTranslationX(), y = v.getTranslationY(), b = v.getWidth(), l = v.getHeight(), s = SKRAA * getWidth() / 1280 * (v == stripe[0] ? 1 - rett : 1);
        form.rewind(); form.moveTo(x + s, y); form.lineTo(x + b, y); form.lineTo(x + b - s, y + l); form.lineTo(x, y + l); form.close(); int n = c.save(); c.clipPath(form); boolean mer = super.drawChild(c, v, tid); c.restoreToCount(n); return mer;
    }
}
