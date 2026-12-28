package no.willumsen.bestemormeny;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Oslo i silhuett: Holmenkollen, slottet, Rådhuset, Barcode og Operaen, med himmel etter tid på døgnet. */
final class Skyline extends Drawable {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final boolean natt; private final float rund;
    Skyline(boolean natt, float rund) { this.natt = natt; this.rund = rund; }
    @Override public void draw(Canvas c) {
        RectF b = new RectF(getBounds()); Path k = new Path(); k.addRoundRect(b, rund, rund, Path.Direction.CW); c.save(); c.clipPath(k); float w = b.width(), h = b.height();
        p.setShader(new LinearGradient(0, b.top, 0, b.bottom, natt ? new int[]{0xFF2A2E5A, 0xFF6B4A78} : new int[]{0xFF9CD3EE, 0xFFFFE2C4}, null, Shader.TileMode.CLAMP)); c.drawRect(b, p); p.setShader(null);
        if (natt) { p.setColor(0xCCFFFFFF); float[] s = {.06f, .2f, .33f, .12f, .47f, .26f, .62f, .1f, .74f, .22f, .95f, .14f}; for (int i = 0; i < s.length; i += 2) c.drawCircle(b.left + s[i] * w, b.top + s[i + 1] * h, h * .014f, p); }
        c.translate(b.left, b.bottom); float e = h / 100f; p.setColor(natt ? 0xFF3B2F5E : 0xFF8FB3BE); Path a = new Path(); a.moveTo(0, 0); a.lineTo(0, -30 * e); a.quadTo(w * .14f, -50 * e, w * .32f, -28 * e); a.quadTo(w * .6f, -16 * e, w, -30 * e); a.lineTo(w, 0); a.close(); c.drawPath(a, p);
        p.setColor(natt ? 0xFF201A3C : 0xFF3F6E80);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3.4f * e); Path hopp = new Path(); hopp.moveTo(w * .05f, -58 * e); hopp.quadTo(w * .09f, -36 * e, w * .17f, -34 * e); c.drawPath(hopp, p); c.drawLine(w * .055f, -56 * e, w * .055f, -24 * e, p); p.setStyle(Paint.Style.FILL);
        float x = w * .30f; hus(c, x, 26, 6, e); hus(c, x + 6 * e, 17, 30, e); hus(c, x + 36 * e, 26, 6, e); c.drawRect(x + 17 * e, -22 * e, x + 25 * e, 0, p); // slottet
        x = w * .50f; hus(c, x, 46, 15, e); hus(c, x + 26 * e, 46, 15, e); hus(c, x + 13 * e, 24, 15, e); // Rådhuset
        x = w * .69f; int[] bar = {30, 40, 34, 48, 36}; for (int i = 0; i < 5; i++) hus(c, x + i * 11 * e, bar[i], 8.5f, e);
        Path op = new Path(); x = w * .87f; op.moveTo(x, 0); op.lineTo(x + 26 * e, -20 * e); op.lineTo(x + 46 * e, -20 * e); op.lineTo(x + 60 * e, 0); op.close(); p.setColor(natt ? 0xFFB9A9CC : 0xFFF7FBFC); c.drawPath(op, p); // Operaen
        if (natt) { p.setColor(0xFFFFD37A); x = w * .50f; for (int i = 0; i < 3; i++) { c.drawRect(x + 5 * e, (-38 + i * 11) * e, x + 9 * e, (-33 + i * 11) * e, p); c.drawRect(x + 31 * e, (-38 + i * 11) * e, x + 35 * e, (-33 + i * 11) * e, p); } x = w * .69f; for (int i = 0; i < 5; i++) c.drawRect(x + (i * 11 + 3) * e, -(20 + i % 2 * 8) * e, x + (i * 11 + 6) * e, -(15 + i % 2 * 8) * e, p); }
        c.restore();
    }
    private void hus(Canvas c, float x, float hoyde, float bredde, float e) { c.drawRect(x, -hoyde * e, x + bredde * e, 0, p); }
    @Override public void setAlpha(int a) { } @Override public void setColorFilter(ColorFilter f) { } @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public void getOutline(Outline o) { o.setRoundRect(getBounds(), rund); }
}
