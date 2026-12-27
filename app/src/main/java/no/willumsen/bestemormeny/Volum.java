package no.willumsen.bestemormeny;

import android.content.Context;
import android.graphics.*;
import android.media.AudioManager;
import android.view.*;
import android.widget.*;

/**
 * Lydstyrke på skjermen: pluss øverst, minus nederst og en søyle som viser hvor høyt det er. Står alltid til høyre.
 * GrandmaCall ringer med samme lydstyrke som TV og radio, så knappene her stopper før det blir stille.
 */
final class Volum extends LinearLayout {
    static final int LAVEST = 3;
    private final AudioManager lyd; private final Soyle soyle; private final boolean mork; private int vist = -1;
    private final Runnable folg = new Runnable() { @Override public void run() { les(); postDelayed(this, 400); } }; // følger også knappene på siden av nettbrettet

    Volum(Context c, boolean paaMorkt) {
        super(c); mork = paaMorkt; lyd = c.getSystemService(AudioManager.class); setOrientation(VERTICAL); setGravity(Gravity.CENTER_HORIZONTAL); setClickable(true);
        setPadding(d(12), d(12), d(12), d(12)); setBackground(MenyActivity.flate(c, paaMorkt ? 0xCC1E1018 : 0xFFFFFFFF, 34)); if (!paaMorkt) { setElevation(d(4)); setOutlineSpotShadowColor(0x66B08060); }
        addView(knapp("+", "Høyere", 1)); soyle = new Soyle(c); LayoutParams p = new LayoutParams(d(46), d(168)); p.setMargins(0, d(12), 0, d(6)); addView(soyle, p);
        TextView t = new TextView(c); t.setText("Lyd"); t.setTextSize(22); t.setTypeface(MenyActivity.skrift(c)); t.setTextColor(mork ? Color.WHITE : MenyActivity.PLOMME); t.setPadding(0, 0, 0, d(6)); t.setGravity(Gravity.CENTER); addView(t);
        addView(knapp("−", "Lavere", -1)); les();
    }
    private int d(int v) { return MenyActivity.dp(getContext(), v); }
    private TextView knapp(String s, String navn, int hva) {
        TextView k = MenyActivity.pille(getContext(), s, 50, 0); k.setPadding(0, 0, 0, d(4)); k.setMinHeight(0); k.setBackground(MenyActivity.flate(getContext(), hva > 0 ? MenyActivity.KORALL : mork ? 0xFF6E5560 : MenyActivity.PLOMME, 30)); k.setContentDescription(navn);
        k.setLayoutParams(new LayoutParams(d(88), d(84)));
        k.setOnClickListener(v -> { int n = lyd.getStreamVolume(AudioManager.STREAM_MUSIC), m = lyd.getStreamMaxVolume(AudioManager.STREAM_MUSIC); lyd.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(Math.min(LAVEST, m), Math.min(m, n + hva)), 0); les(); }); return k;
    }
    private void les() { int n = lyd.getStreamVolume(AudioManager.STREAM_MUSIC); if (n != vist) { vist = n; soyle.invalidate(); } }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); post(folg); }
    @Override protected void onDetachedFromWindow() { removeCallbacks(folg); super.onDetachedFromWindow(); }

    private final class Soyle extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Soyle(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            int m = lyd.getStreamMaxVolume(AudioManager.STREAM_MUSIC), ledd = Math.max(1, m - LAVEST + 1), paa = vist - LAVEST + 1; float h = getHeight() / (float) ledd, mell = h * .3f;
            for (int i = 0; i < ledd; i++) { float bunn = getHeight() - i * h, b = getWidth() * (.45f + .55f * i / Math.max(1, ledd - 1)), x = (getWidth() - b) / 2; p.setColor(i < paa ? MenyActivity.KORALL : mork ? 0x55FFFFFF : 0xFFE6D3C6); c.drawRoundRect(x, bunn - h + mell, x + b, bunn, h / 3, h / 3, p); }
        }
    }
}
