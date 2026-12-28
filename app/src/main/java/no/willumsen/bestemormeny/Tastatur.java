package no.willumsen.bestemormeny;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.Editable;
import android.view.*;
import android.widget.*;

/** Eget tastatur med bare det hun trenger: store bokstaver, mellomrom og visk ut. Ligger i siden, så det aldri dekker det hun leter etter. */
final class Tastatur extends LinearLayout {
    private static final String[] BOKSTAVER = {"qwertyuiopå", "asdfghjkløæ", "zxcvbnm"}, TALL = {"1234567890", "-.,&/'", ""};
    private final EditText felt; private final Runnable ferdig; private final String ferdigTekst; private final boolean mork; private final int hoyde; private final Handler hoved = new Handler(Looper.getMainLooper()); private boolean tall;

    Tastatur(Context c, EditText felt, String ferdigTekst, int tastHoyde, boolean mork, Runnable ferdig) {
        super(c); this.felt = felt; this.ferdig = ferdig; this.ferdigTekst = ferdigTekst; this.mork = mork; hoyde = tastHoyde; setOrientation(VERTICAL); felt.setShowSoftInputOnFocus(false); bygg();
    }
    private void bygg() {
        removeAllViews(); String[] r = tall ? TALL : BOKSTAVER; for (int i = 0; i < 3; i++) { LinearLayout l = rad(); if (i == 2) l.addView(tast(tall ? "ABC" : "123", 28, 1, false, () -> { tall = !tall; bygg(); }), p(1.6f)); for (char x : r[i].toCharArray()) { String s = String.valueOf(x); l.addView(tast(s.toUpperCase(java.util.Locale.ROOT), 38, 0, true, () -> skriv(s)), p(1)); } if (i == 2) { View v = tast("Slett", 28, 1, true, this::slett); v.setContentDescription("Slett siste bokstav"); hold(v); l.addView(v, p(tall ? 1.6f : 2.4f)); } }
        LinearLayout l = rad(); l.addView(tast("Mellomrom", 28, 0, true, () -> skriv(" ")), p(6)); l.addView(tast(ferdigTekst, 32, 2, false, ferdig), p(3));
    }
    private LinearLayout rad() { LinearLayout l = new LinearLayout(getContext()); l.setGravity(Gravity.CENTER); addView(l, new LayoutParams(-1, d(hoyde))); return l; }
    private LayoutParams p(float vekt) { LayoutParams p = new LayoutParams(0, -1, vekt); p.setMargins(d(4), d(4), d(4), d(4)); return p; }
    private TextView tast(String s, int st, int slag, boolean strak, Runnable r) {
        TextView t = new TextView(getContext()); t.setText(s); t.setTextSize(st); t.setTypeface(MenyActivity.skrift(getContext())); t.setGravity(Gravity.CENTER); t.setIncludeFontPadding(false); t.setMaxLines(1); t.setTextColor(slag == 2 || mork ? Color.WHITE : MenyActivity.PLOMME);
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(d(16)); g.setColor(slag == 2 ? MenyActivity.KORALL : mork ? (slag == 1 ? 0xFF3F2533 : 0xFF5C3A4A) : slag == 1 ? 0xFFFFDCCB : Color.WHITE); t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x66FF6B57), g, null)); if (!mork) t.setElevation(d(2));
        t.setOnClickListener(v -> { v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); r.run(); }); return t;
    }
    private void skriv(String s) { Editable e = felt.getText(); int a = Math.max(0, felt.getSelectionStart()), b = Math.max(a, felt.getSelectionEnd()); if (s.equals(" ") && (a == 0 || e.charAt(a - 1) == ' ')) return; e.replace(a, b, s); }
    private void slett() { Editable e = felt.getText(); int a = Math.max(0, felt.getSelectionStart()), b = Math.max(a, felt.getSelectionEnd()); if (a != b) e.delete(a, b); else if (a > 0) e.delete(a - 1, a); }
    /** Holder hun inne, slettes flere. */
    private void hold(View v) { Runnable mer = new Runnable() { @Override public void run() { slett(); hoved.postDelayed(this, 130); } }; v.setOnLongClickListener(x -> { hoved.post(mer); return true; }); v.setOnTouchListener((x, e) -> { if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) hoved.removeCallbacks(mer); return false; }); }
    @Override protected void onDetachedFromWindow() { hoved.removeCallbacksAndMessages(null); super.onDetachedFromWindow(); }
    private int d(int v) { return MenyActivity.dp(getContext(), v); }
}
