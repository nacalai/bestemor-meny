package no.willumsen.bestemormeny;

import android.app.Activity;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;

/**
 * Starten på nyhetene: bilder fra dagens saker legger seg utover som fotografier på et bord, med en hilsen under. Så vokser det midterste
 * til bildet i den første saken. Ligger over siden, uten lyd. Er saken ikke klar, blir hilsenen stående.
 */
final class Aapning extends FrameLayout {
    /** x, y, bredde, høyde og helling i et bilde på 1280 × 800, og når kortet kommer. Det første er det midterste. */
    private static final float[][] PLASS = {{420, 72, 440, 362, 0, 0}, {212, 128, 296, 244, -3.5f, .12f}, {772, 128, 296, 244, 3.5f, .18f}, {22, 204, 236, 196, -7, .24f}, {1022, 204, 236, 196, 7, .3f}};
    private static final float SLIPP = 1.05f, BORT = .38f;
    private final Utsnitt[] kort = new Utsnitt[5]; private final float[] kom = {-1, -1, -1, -1, -1}; private final TextView hei, under; private final LinearLayout hilsen; private final float lese; private final Runnable dekket; private final boolean staende;
    private long start, lagt; private float slipp = -1; private boolean klar, sagt; private float rund;

    /** Lese er hvor mange sekunder det går før første sak kan komme. Dekket kalles når bildet ligger på plass, og siden under kan byttes. */
    Aapning(Activity a, TextView hei, TextView under, boolean staende, float lese, Runnable dekket) {
        super(a); this.hei = hei; this.under = under; this.lese = lese; this.dekket = dekket; this.staende = staende; setBackgroundColor(a.getColor(R.color.bunn)); setClipChildren(false);
        for (int i : new int[]{3, 4, 1, 2, 0}) { Utsnitt u = kort[i] = new Utsnitt(a); u.setVisibility(INVISIBLE); u.setClipToOutline(true); u.setElevation(dp(i == 0 ? 12 : i < 3 ? 7 : 5)); u.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), v == kort[0] ? rund : dp(28)); } }); addView(u, new LayoutParams(1, 1)); }
        hilsen = new LinearLayout(a); hilsen.setOrientation(LinearLayout.VERTICAL); for (TextView t : new TextView[]{hei, under}) { t.setGravity(Gravity.CENTER); hilsen.addView(t, new LinearLayout.LayoutParams(-1, -2)); } hilsen.setAlpha(0); hilsen.setElevation(dp(2)); addView(hilsen, new LayoutParams(-1, -2));
        rund = dp(32);
    }
    private int dp(float v) { return MenyActivity.dp(getContext(), v); }
    /** Bilde nummer 0 er den første saken. */
    void bilde(int i, Bitmap b) { if (i < 5 && b != null && kort[i].getDrawable() == null) { kort[i].setImageBitmap(b); } }
    void klar() { klar = true; }
    /** Hun vil videre med en gang. */
    void hopp() { if (klar && slipp < 0) slipp = naa(); }
    boolean harMidt() { return kort[0].getDrawable() != null; }
    private float naa() { return start == 0 ? 0 : (SystemClock.uptimeMillis() - start) / 1000f; }

    private static float del(float t, float a, float b) { return Math.max(0, Math.min(1, (t - a) / (b - a))); }
    private static float mykt(float x) { return x * x * (3 - 2 * x); }
    private static float sprett(float x) { x -= 1; return x * x * (2.35f * x + 1.35f) + 1; }
    private static float beggeVeier(float x) { return x < .5f ? 4 * x * x * x : 1 - (float) Math.pow(-2 * x + 2, 3) / 2; }
    private static float mellom(float a, float b, float x) { return a + (b - a) * x; }

    /** Kortene flyttes mellom bildene på skjermen, aldri mens siden tegnes. Ellers kan de bli stående usynlige. */
    private final Runnable rute = this::rute;
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); postOnAnimation(rute); }
    private void rute() {
        if (!isAttachedToWindow()) return; if (lagt == 0) lagt = SystemClock.uptimeMillis(); if (getWidth() == 0 || !klar && SystemClock.uptimeMillis() - lagt < 1200) { postOnAnimation(rute); return; } /* bildene kommer helst før hilsenen */ if (start == 0) start = SystemClock.uptimeMillis(); float t = naa(); if (slipp < 0 && klar && t >= lese && (kom[0] < 0 || t >= kom[0] + 2.4f)) slipp = t; float f = slipp < 0 ? 0 : t - slipp; still(t, f);
        if (slipp >= 0 && f >= SLIPP && !sagt) { sagt = true; post(dekket); } if (sagt) setAlpha(1 - del(f, SLIPP + .06f, SLIPP + BORT));
        if (f >= SLIPP + BORT) { post(this::fjern); return; } postOnAnimation(rute);
    }
    void fjern() { if (getParent() != null) ((ViewGroup) getParent()).removeView(this); }
    private void still(float t, float f) {
        float w = getWidth(), h = getHeight(), s = Math.min(w / 1280, h / 800), ox = (w - 1280 * s) / 2, oy = (h - 800 * s) / 2, g = beggeVeier(del(f, .1f, SLIPP - .05f));
        for (int i = 0; i < 5; i++) {
            Utsnitt k = kort[i]; if (k.getDrawable() == null) continue; if (kom[i] < 0) { kom[i] = Math.max(t, PLASS[i][5]); k.setVisibility(VISIBLE); } float[] p = PLASS[i]; float n = sprett(del(t, kom[i], kom[i] + .62f)), x = ox + p[0] * s, y = mellom(h * 1.06f, oy + p[1] * s, n) + (float) Math.sin(t * 1.7f + i) * 4 * s * (1 - g), b = p[2] * s, l = p[3] * s;
            if (i == 0) { x = mellom(x, 0, g); y = mellom(y, 0, g); b = mellom(b, staende ? w : w * .46f, g); l = mellom(l, staende ? h * 4 / 11 : h, g); rund = mellom(dp(32), 0, g); k.setElevation(mellom(dp(12), 0, g)); }
            else { float u = del(f, i < 3 ? .07f : 0, .55f); u = u * u * u; int side = i % 2 == 1 ? -1 : 1; x += side * u * w * .55f; k.setRotation(p[4] * (2.2f - 1.2f * n) + side * u * 14); }
            LayoutParams lp = (LayoutParams) k.getLayoutParams(); int bi = Math.round(b), li = Math.round(l); if (lp.width != bi || lp.height != li) { lp.width = bi; lp.height = li; k.measure(MeasureSpec.makeMeasureSpec(bi, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(li, MeasureSpec.EXACTLY)); k.layout(0, 0, bi, li); k.invalidateOutline(); } k.setTranslationX(x); k.setTranslationY(y);
        }
        float ut = mykt(del(f, 0, .3f)), inn = sprett(del(t, .62f, 1.05f)); hilsen.setTranslationY(oy + (506 - 30 * ut) * s); hilsen.setAlpha(mykt(del(t, .62f, .85f)) * (1 - ut)); hilsen.setScaleX(.86f + .14f * inn); hilsen.setScaleY(.86f + .14f * inn); under.setAlpha(mykt(del(t, 1, 1.35f)));
    }
}
