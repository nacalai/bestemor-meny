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
    final JSONObject o; final ImageView bilde; private final FrameLayout flate; private final View ramme; private final float s;
    Kort(Context c, JSONObject o, float s, Typeface skrift) {
        super(c); this.o = o; this.s = s; setClipChildren(false); setClipToPadding(false);
        flate = new FrameLayout(c); GradientDrawable g = new GradientDrawable(); g.setColor(0xFF3A1F2B); g.setCornerRadius(38 * s); flate.setBackground(g); flate.setClipToOutline(true); flate.setElevation(10 * s); addView(flate, new LayoutParams(-1, -1));
        bilde = new ImageView(c); bilde.setScaleType(ImageView.ScaleType.CENTER_CROP); LayoutParams bp = new LayoutParams(-1, -1); bp.bottomMargin = Math.round(136 * s); flate.addView(bilde, bp);
        LinearLayout t = new LinearLayout(c); t.setOrientation(LinearLayout.VERTICAL); t.setGravity(Gravity.CENTER_VERTICAL); t.setPadding(Math.round(30 * s), 0, Math.round(26 * s), Math.round(4 * s)); t.setBackgroundColor(0xFF3A1F2B);
        String u = o.optString("under"); TextView a = tekst(c, o.optString("over"), 29, 0xFFFFC27A, skrift), b = tekst(c, o.optString("navn"), 43, Color.WHITE, skrift); b.setAutoSizeTextTypeUniformWithConfiguration(Math.round(30 * s), Math.round(43 * s), 1, android.util.TypedValue.COMPLEX_UNIT_PX); t.addView(a); t.addView(b, new LinearLayout.LayoutParams(-1, Math.round(58 * s))); if (!u.isEmpty()) t.addView(tekst(c, u, 26, 0xFFF3E3D6, skrift));
        flate.addView(t, new LayoutParams(-1, Math.round(142 * s), Gravity.BOTTOM));
        double del = o.optDouble("del", 0); if (del > 0) { LinearLayout l = new LinearLayout(c); l.setBackgroundColor(0x66FFFFFF); View f = new View(c); f.setBackgroundColor(0xFFFF6B57); l.addView(f, new LinearLayout.LayoutParams(0, -1, (float) Math.max(.03, del))); l.addView(new Space(c), new LinearLayout.LayoutParams(0, -1, (float) Math.max(0, 1 - del))); LayoutParams p = new LayoutParams(-1, Math.round(10 * s), Gravity.BOTTOM); p.bottomMargin = Math.round(142 * s); flate.addView(l, p); }
        ramme = new View(c); GradientDrawable k = new GradientDrawable(); k.setColor(0); k.setCornerRadius(50 * s); k.setStroke(Math.round(9 * s), 0xFFFF6B57); ramme.setBackground(k); ramme.setAlpha(0); LayoutParams rp = new LayoutParams(-1, -1); int ut = Math.round(-14 * s); rp.setMargins(ut, ut, ut, ut); addView(ramme, rp);
    }
    private TextView tekst(Context c, String x, float st, int farge, Typeface f) { TextView t = new TextView(c); t.setText(x); t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, st * s); t.setTextColor(farge); t.setTypeface(f); t.setMaxLines(1); t.setEllipsize(TextUtils.TruncateAt.END); t.setIncludeFontPadding(false); t.setGravity(Gravity.CENTER_VERTICAL); return t; }
    void valgt(boolean v, boolean straks) {
        animate().cancel(); ramme.animate().cancel(); float z = v ? 1.09f : .97f; if (straks) { setScaleX(z); setScaleY(z); } else animate().scaleX(z).scaleY(z).setDuration(v ? 340 : 220).setInterpolator(v ? new OvershootInterpolator(2.2f) : new DecelerateInterpolator()).start();
        ramme.animate().alpha(v ? 1 : 0).setDuration(200).start(); flate.setForeground(v ? null : new android.graphics.drawable.ColorDrawable(0x4024121C)); setTranslationZ(v ? 20 * s : 0);
    }
    void trykk() { animate().scaleX(1).scaleY(1).setDuration(110).setInterpolator(new AccelerateInterpolator()).withEndAction(() -> animate().scaleX(1.14f).scaleY(1.14f).setDuration(260).setInterpolator(new DecelerateInterpolator()).start()).start(); }
}
