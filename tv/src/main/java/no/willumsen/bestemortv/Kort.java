package no.willumsen.bestemortv;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.*;
import android.view.animation.*;
import android.widget.*;
import org.json.JSONObject;

/** Et av de tre valgene på startsiden. Det valgte løfter seg fram. */
final class Kort extends FrameLayout {
    final JSONObject o; final ImageView bilde; private final FrameLayout flate; private final View ramme; private final ImageView spill; private final float s;
    Kort(Context c, JSONObject o, float s, Typeface skrift) {
        super(c); this.o = o; this.s = s; setClipChildren(false); setClipToPadding(false);
        flate = new FrameLayout(c); GradientDrawable g = new GradientDrawable(); g.setColor(0xFF2B1620); g.setCornerRadius(40 * s); flate.setBackground(g); flate.setClipToOutline(true); flate.setElevation(10 * s); addView(flate, new LayoutParams(-1, -1));
        bilde = new ImageView(c); bilde.setScaleType(ImageView.ScaleType.CENTER_CROP); LayoutParams bp = new LayoutParams(-1, -1); bp.bottomMargin = Math.round(154 * s); flate.addView(bilde, bp);
        LinearLayout t = new LinearLayout(c); t.setOrientation(LinearLayout.VERTICAL); t.setGravity(Gravity.CENTER_VERTICAL); t.setPadding(Math.round(30 * s), 0, Math.round(26 * s), Math.round(4 * s)); t.setBackgroundColor(0xFF2B1620);
        String u = o.optString("under"); TextView a = tekst(c, o.optString("over"), 32, 0xFFFFC27A, skrift), b = tekst(c, kort(o.optString("navn")), 50, Color.WHITE, skrift); b.setAutoSizeTextTypeUniformWithConfiguration(Math.round(30 * s), Math.round(50 * s), 1, android.util.TypedValue.COMPLEX_UNIT_PX); t.addView(a); t.addView(b, new LinearLayout.LayoutParams(-1, Math.round(64 * s))); if (!u.isEmpty()) t.addView(tekst(c, u, 30, 0xFFF3E3D6, skrift));
        flate.addView(t, new LayoutParams(-1, Math.round(156 * s), Gravity.BOTTOM));
        double del = o.optDouble("del", 0); if (del > 0) { LinearLayout l = new LinearLayout(c); l.setBackgroundColor(0x66FFFFFF); View f = new View(c); f.setBackgroundColor(0xFFFF6B57); l.addView(f, new LinearLayout.LayoutParams(0, -1, (float) Math.max(.03, del))); l.addView(new Space(c), new LinearLayout.LayoutParams(0, -1, (float) Math.max(0, 1 - del))); LayoutParams p = new LayoutParams(-1, Math.round(10 * s), Gravity.BOTTOM); p.bottomMargin = Math.round(156 * s); flate.addView(l, p); }
        spill = new ImageView(c); spill.setImageResource(R.drawable.spillstor); int l = Math.round(25 * s); spill.setPadding(l, l, l, l); GradientDrawable r = new GradientDrawable(); r.setShape(GradientDrawable.OVAL); r.setColor(0xFFFF6B57); spill.setBackground(r); spill.setElevation(8 * s); spill.setAlpha(0f); LayoutParams sp = new LayoutParams(Math.round(96 * s), Math.round(96 * s), Gravity.BOTTOM | Gravity.END); sp.setMargins(0, 0, Math.round(26 * s), Math.round(178 * s)); flate.addView(spill, sp);
        ramme = new View(c); GradientDrawable k = new GradientDrawable(); k.setColor(0); k.setCornerRadius(50 * s); k.setStroke(Math.round(9 * s), 0xFFFF6B57); ramme.setBackground(k); ramme.setAlpha(0); LayoutParams rp = new LayoutParams(-1, -1); int ut = Math.round(-14 * s); rp.setMargins(ut, ut, ut, ut); addView(ramme, rp);
    }
    /** «Da vi styrte landet: Presten som ...» får ikke plass. Navnet på programmet holder. */
    private static String kort(String n) { int i = n.indexOf(": "); return n.length() > 22 && i > 3 ? n.substring(0, i) : n; }
    private TextView tekst(Context c, String x, float st, int farge, Typeface f) { TextView t = new TextView(c); t.setText(x); t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, st * s); t.setTextColor(farge); t.setTypeface(f); t.setMaxLines(1); t.setEllipsize(TextUtils.TruncateAt.END); t.setIncludeFontPadding(false); t.setGravity(Gravity.CENTER_VERTICAL); return t; }
    /** Den ekte logoen til kanalen, oppe til venstre på bildet. */
    void logo(Bitmap b) {
        ImageView i = new ImageView(getContext()); i.setScaleType(ImageView.ScaleType.FIT_XY); i.setImageBitmap(b); GradientDrawable g = new GradientDrawable(); g.setColor(Color.WHITE); g.setCornerRadius(12 * s); i.setBackground(g); i.setClipToOutline(true); int h = Math.round(68 * s); LayoutParams p = new LayoutParams(Math.round(h * b.getWidth() / (float) b.getHeight()), h, Gravity.TOP | Gravity.START); p.setMargins(Math.round(26 * s), Math.round(24 * s), 0, 0); flate.addView(i, p);
    }
    void valgt(boolean v, boolean straks) {
        animate().cancel(); ramme.animate().cancel(); spill.animate().alpha(v ? 1 : 0).scaleX(v ? 1 : .5f).scaleY(v ? 1 : .5f).setDuration(v ? 320 : 160).setInterpolator(new DecelerateInterpolator()).start(); float z = v ? 1.06f : .98f; if (straks) { setScaleX(z); setScaleY(z); } else animate().scaleX(z).scaleY(z).setDuration(v ? 340 : 220).setInterpolator(v ? new OvershootInterpolator(2.2f) : new DecelerateInterpolator()).start();
        ramme.animate().alpha(v ? 1 : 0).setDuration(200).start(); flate.setForeground(v ? null : new android.graphics.drawable.ColorDrawable(0x3324121C)); setTranslationZ(v ? 20 * s : 0);
    }
    void trykk() { animate().scaleX(1).scaleY(1).setDuration(110).setInterpolator(new AccelerateInterpolator()).withEndAction(() -> animate().scaleX(1.14f).scaleY(1.14f).setDuration(260).setInterpolator(new DecelerateInterpolator()).start()).start(); }
}
