package no.willumsen.bestemormeny;

import android.content.Context;
import android.graphics.*;
import android.media.*;
import android.os.SystemClock;
import android.view.View;

/** «Bestemors nyheter»: et garnnøste spinner som en globus, strikkepinnene smeller inn bak det, og tittelen kommer på et strikket bånd. Så kommer hilsenen,
 * og til slutt flyr nøstet mot skjermen og avslører den første saken. Alt er én film. Er saken ikke klar, spinner nøstet videre til den er det. */
final class Vignett extends View {
    private static final float FLY = 4.3f, DEKKER = .36f, BORT = .36f; private final String hei, under; private float fly = -1; private boolean klar; private final long hopp;
    /** Saken ligger klar. Nøstet får fly når hilsenen er lest. */
    void klar() { klar = true; }
    private static final int GULL = 0xFFFFC27A, BRUN = 0xFFA85F1E, KREM = 0xFFFFF6EA, KORALL = 0xFFFF6B57, MORK = 0xFF4B1A33;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), skrift = new Paint(Paint.ANTI_ALIAS_FLAG); private final RectF r = new RectF(); private final Path bane = new Path(), sirkel = new Path(), straale = new Path(), pinnen = new Path();
    private final Shader bakgrunn, lys, metall; private final Bitmap baand; private final Runnable ferdig; private long start; private boolean sagt; private final float w1, w2;

    /** Kort: hun var her nettopp, så filmen begynner rett før tittelen smeller inn. */
    Vignett(Context c, String hei, String under, boolean kort, Runnable ferdig) {
        super(c); this.ferdig = ferdig; this.hei = hei; this.under = under; hopp = kort ? 950 : 0; gjorKlarLyd(); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        bakgrunn = new RadialGradient(640, 240, 860, new int[]{0xFFA23A55, MORK, 0xFF180812}, new float[]{0, .45f, 1}, Shader.TileMode.CLAMP); lys = new RadialGradient(-35, -40, 135, new int[]{0x73FFFFFF, 0x00FFFFFF, 0x9E3C0F19}, new float[]{0, .48f, 1}, Shader.TileMode.CLAMP); metall = new LinearGradient(-9, 0, 9, 0, new int[]{0xFF8C97A8, 0xFFFFFFFF, 0xFF7D8798}, new float[]{0, .4f, 1}, Shader.TileMode.CLAMP);
        sirkel.addCircle(0, 0, 100, Path.Direction.CW); straale.moveTo(0, 0); straale.lineTo(-95, -1200); straale.lineTo(95, -1200); straale.close(); pinnen.moveTo(-9, -236); pinnen.lineTo(9, -236); pinnen.lineTo(9, 250); pinnen.lineTo(0, 290); pinnen.lineTo(-9, 250); pinnen.close();
        skrift.setTypeface(c.getResources().getFont(R.font.nunito)); skrift.setFontVariationSettings("'wght' 1000"); skrift.setTextSize(116); skrift.setStrokeJoin(Paint.Join.ROUND); skrift.setStrokeWidth(22); w1 = skrift.measureText("BESTEMORS"); w2 = skrift.measureText("NYHETER");
        baand = Bitmap.createBitmap(1400, 190, Bitmap.Config.ARGB_8888); Canvas b = new Canvas(baand); b.drawColor(0xFFE4503F); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(9);
        for (int i = 0; i < 9; i++) for (int k = 0; k < 59; k++) { float x = k * 24 + 12, y = i * 22 + 2; p.setColor(i == 0 || i == 8 || (i == 1 || i == 7) && k % 4 < 2 ? 0xFFFFE3C4 : KORALL); b.drawLine(x - 8, y, x, y + 15, p); b.drawLine(x + 8, y, x, y + 15, p); }
    }
    private static float del(float t, float a, float b) { return Math.max(0, Math.min(1, (t - a) / (b - a))); }
    private static float ut(float x) { return 1 - (1 - x) * (1 - x) * (1 - x); }
    private static float sprett(float x) { x -= 1; return x * x * (2.7f * x + 1.7f) + 1; }
    private Paint fyll(int f) { p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(f); return p; }
    private Paint strek(int f, float b) { p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(b); p.setColor(f); return p; }
    private static int gjennom(int f, float a) { return f & 0xFFFFFF | Math.round((f >>> 24) * Math.max(0, Math.min(1, a))) << 24; }

    // --- lyden: laget for dette, se verktoy/vignettlyd.py. Den starter på samme tid som bildet, og er stille om natta, under samtaler og når noe annet spiller.
    private MediaPlayer lyd; private boolean lydKlar, vilHaLyd = true;
    private void gjorKlarLyd() {
        AudioManager a = getContext().getSystemService(AudioManager.class); int time = java.time.LocalTime.now(Kalender.NORGE).getHour(); if (time >= 22 || time < 8 || a.getMode() != AudioManager.MODE_NORMAL || a.isMusicActive() || RadioService.spiller() || KnappService.naaSamtale() || a.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) { vilHaLyd = false; return; }
        try { lyd = new MediaPlayer(); lyd.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()); try (android.content.res.AssetFileDescriptor f = getResources().openRawResourceFd(R.raw.vignett)) { lyd.setDataSource(f.getFileDescriptor(), f.getStartOffset(), f.getLength()); } lyd.setVolume(.7f, .7f); lyd.setOnPreparedListener(m -> { if (hopp > 0) m.seekTo(hopp, MediaPlayer.SEEK_CLOSEST); lydKlar = true; }); lyd.setOnCompletionListener(m -> stopp()); lyd.setOnErrorListener((m, x, y) -> { stopp(); return true; }); lyd.prepareAsync(); } catch (java.io.IOException | RuntimeException e) { stopp(); }
    }
    /** Toner ut når hun går videre før lyden er ferdig. */
    void tonUt() { MediaPlayer m = lyd; if (m == null) return; lyd = null; android.animation.ValueAnimator v = android.animation.ValueAnimator.ofFloat(.7f, 0).setDuration(350); v.addUpdateListener(x -> { try { m.setVolume((float) x.getAnimatedValue(), (float) x.getAnimatedValue()); } catch (IllegalStateException ignorert) { } }); v.addListener(new android.animation.AnimatorListenerAdapter() { @Override public void onAnimationEnd(android.animation.Animator a) { m.release(); } }); v.start(); }
    void stopp() { MediaPlayer m = lyd; lyd = null; vilHaLyd = false; if (m != null) m.release(); }
    private long laget = SystemClock.uptimeMillis();

    @Override protected void onDraw(Canvas c) {
        if (start == 0) { if (vilHaLyd && !lydKlar && SystemClock.uptimeMillis() - laget < 500) { c.drawColor(0xFF180812); postInvalidateOnAnimation(); return; } start = SystemClock.uptimeMillis() - hopp; if (lyd != null && lydKlar) try { lyd.start(); } catch (IllegalStateException e) { stopp(); } else stopp(); }  float t = (SystemClock.uptimeMillis() - start) / 1000f; if (fly < 0 && t >= FLY && klar) fly = t;
        float f = fly < 0 ? 0 : t - fly; if (fly >= 0 && f >= DEKKER && !sagt) { sagt = true; post(ferdig); } if (fly >= 0 && f >= DEKKER + BORT) { post(() -> { if (getParent() != null) ((android.view.ViewGroup) getParent()).removeView(this); }); return; }
        float s = getWidth() / 1280f; c.save(); c.translate(0, (getHeight() - 800 * s) / 2); c.scale(s, s); float over = Math.max(0, (getHeight() / s - 800) / 2) + 60, z = del(f, 0, DEKKER); z = z * z * z;
        if (f < DEKKER) tegn(c, t, over); if (fly >= 0) { int lag = f > DEKKER ? c.saveLayerAlpha(null, Math.round(255 * (1 - del(f, DEKKER, DEKKER + BORT)))) : c.save(); noste(c, 640, 232 + 168 * z, 172 + (900 + over) * z, t * 1.6f + z); c.restoreToCount(lag); } c.restore(); postInvalidateOnAnimation();
    }
    private void tegn(Canvas c, float t, float over) {
        float s = del(t, 1.35f, 1.75f), rist = s > 0 && s < 1 ? (1 - s) * 14 : 0; c.save(); c.translate((float) Math.sin(t * 95) * rist, (float) Math.cos(t * 83) * rist);
        p.setStyle(Paint.Style.FILL); p.setColor(Color.BLACK); p.setShader(bakgrunn); c.drawRect(-40, -over, 1320, 800 + over, p);
        c.save(); c.translate(640, 232); c.rotate(t * 20); float a = del(t, .1f, .8f); for (int i = 0; i < 16; i++) { c.rotate(22.5f); c.drawPath(straale, fyll(gjennom(i % 2 == 1 ? 0x21FFC27A : 0x29FF6B57, a))); } c.restore();
        for (int i = 0; i < 3; i++) { float q = ut(del(t, .35f + i * .12f, 1.15f + i * .12f)); if (q <= 0) continue; c.save(); c.translate(640, 232); c.rotate(-24 + i * 22 + t * 14 * (i == 1 ? -1 : 1)); float x = (250 + i * 55) * q, y = (66 + i * 20) * q; r.set(-x, -y, x, y); c.drawArc(r, (float) Math.toDegrees(t * 2 + i), 279, false, strek(gjennom(new int[]{GULL, KREM, 0xFFFF8A78}[i], .75f * q), 5 - i)); c.restore(); }
        float n = ut(del(t, 1, 1.33f)); if (n > 0) for (int v : new int[]{-41, 41}) { c.save(); c.translate(640, 227); c.rotate(v); c.translate(0, -(1 - n) * 900); p.setStyle(Paint.Style.FILL); p.setColor(Color.BLACK); p.setShader(metall); c.drawPath(pinnen, p); c.drawCircle(0, -242, 24, fyll(KORALL)); c.drawCircle(-8, -250, 7, fyll(0x88FFFFFF)); c.restore(); }
        if (fly < 0) { float k = sprett(del(t, 0, .85f)); if (k > .01f) noste(c, 640, 232, 172 * k, t * 1.6f); }
        if (s > 0 && s < 1) c.drawCircle(640, 232, 170 + 700 * ut(s), strek(gjennom(0xFFFFF6EA, (1 - s) * .8f), 18 * (1 - s) + 1));
        float b = ut(del(t, .95f, 1.35f)); if (b > 0) {
            c.save(); c.translate(-60 - (1 - b) * 1500, 418); c.rotate(-.7f); c.drawRect(0, 10, 1400, 204, fyll(0x40000000)); c.drawRect(0, 6, 1400, 197, fyll(0x40000000)); p.setColor(Color.BLACK); c.drawBitmap(baand, 0, 0, p); c.restore();
            c.save(); c.clipRect(-20, 370, 1300, 660); float tot = w1 + w2 + 34, m = Math.min(1, 1190 / tot), q = ut(del(t, 1.05f, 1.36f)), l = del(t, 1.7f, 2.35f); c.translate(640, 518); c.rotate(-.7f); c.scale(m, m);
            ord(c, "BESTEMORS", -tot / 2 - (1 - q) * 1400); ord(c, "NYHETER", -tot / 2 + w1 + 34 + (1 - q) * 1400);
            if (l > 0 && l < 1) { float x = -tot / 2 - 200 + (tot + 400) * l; p.setStyle(Paint.Style.FILL); p.setColor(Color.BLACK); p.setShader(new LinearGradient(x - 90, 0, x + 90, 0, new int[]{0x00FFFFFF, 0xDDFFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP)); p.setBlendMode(BlendMode.OVERLAY); c.drawRect(-tot / 2 - 50, -86, tot / 2 + 50, 86, p); p.setBlendMode(null); } c.restore();
        }
        float h1 = del(t, 1.75f, 2.15f), h2 = ut(del(t, 2.1f, 2.5f)), d = del(t, 2.2f, 3); if (h1 > 0) { h1 = sprett(h1); c.save(); c.translate(640, 688); c.scale(h1, h1); midt(c, hei, 0, 72, 1000, GULL); c.restore(); }
        if (h2 > 0) midt(c, !klar && t > FLY + 1.2f ? "Henter det nyeste …" : under, 744 + 14 * (1 - h2), 42, 800, gjennom(KREM, h2));
        if (d > 0) { bane.rewind(); for (int i = 0; i <= 120 * d; i++) { double u = i / 120.0; float x = (float) (960 - u * 640 + Math.sin(u * Math.PI * 8) * 28), y = (float) (776 - Math.cos(u * Math.PI * 8) * 8); if (i == 0) bane.moveTo(x, y); else bane.lineTo(x, y); } c.drawPath(bane, strek(BRUN, 8)); c.drawPath(bane, strek(GULL, 5)); }
        c.restore(); if (s > 0) c.drawRect(-40, -over, 1320, 800 + over, fyll(gjennom(0xFFFFFFFF, .5f * (1 - del(t, 1.35f, 1.6f)))));
    }
    private final Paint liten = new Paint(Paint.ANTI_ALIAS_FLAG); private int vekt;
    private void midt(Canvas c, String x, float y, float str, int v, int f) { if (vekt != v) { liten.setTypeface(skrift.getTypeface()); liten.setFontVariationSettings("'wght' " + v); vekt = v; } liten.setTextAlign(Paint.Align.CENTER); liten.setTextSize(str); liten.setColor(f); c.drawText(x, 0 + (y == 0 ? 0 : 640), y, liten); }
    private void ord(Canvas c, String o, float x) { skrift.setStyle(Paint.Style.STROKE); skrift.setColor(MORK); c.drawText(o, x, 41, skrift); skrift.setStyle(Paint.Style.FILL); skrift.setColor(KREM); c.drawText(o, x, 41, skrift); }
    private static final int[] VINKEL = {20, -52, 78, -14}, FARGE = {GULL, 0xFFFFB35C, 0xFFFFD59E, GULL}; private static final float[] BREDDE = {1, .62f, .5f, .3f};
    private void noste(Canvas c, float x, float y, float radius, float rot) {
        c.save(); c.translate(x, y); c.scale(radius / 100, radius / 100); c.clipPath(sirkel); c.drawRect(-100, -100, 100, 100, fyll(0xFFE79A3C));
        for (int i = 0; i < 4; i++) { c.save(); c.rotate(VINKEL[i]); for (int k = -7; k <= 7; k++) { float u = (k / 7f + rot * (i % 2 == 1 ? -.5f : .5f)) % 2; if (u < 0) u += 2; u -= 1; float b = (float) Math.sin(u * Math.PI / 2) * BREDDE[i] * 100, h = Math.max(.6f, Math.abs(b)); r.set(-h, -102, h, 102); float fra = b < 0 ? 90 : -90; c.drawArc(r, fra, 180, false, strek(BRUN, 10)); c.drawArc(r, fra, 180, false, strek(FARGE[i], 7.5f)); } c.restore(); }
        p.setStyle(Paint.Style.FILL); p.setColor(Color.BLACK); p.setShader(lys); c.drawRect(-100, -100, 100, 100, p); c.restore();
    }
}
