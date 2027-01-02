package no.willumsen.bestemormeny;

import android.animation.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;
import java.util.*;

/** «Nicolai er her!» med en rolig dørklokke. Tenner skjermen, viker for anrop og lukker seg selv. Ingen lyd om natta. */
public class AnkomstActivity extends Side {
    private static final long LUKKES_MS = 3 * 60_000L, SJEKK_MS = 500, RING_MS = 2400; private static final int RINGER = 3; private boolean lyd; private final long start = SystemClock.elapsedRealtime(); private AnimatorSet ringer;
    private final Runnable vakt = new Runnable() { @Override public void run() { if (Ankomst.opptatt() || SystemClock.elapsedRealtime() - start > LUKKES_MS) { finish(); return; } hoved.postDelayed(this, SJEKK_MS); } };
    private String navn() { String n = getIntent().getStringExtra("navn"); return n == null && Dev.pa(this) ? "Nicolai" : n; }
    @Override protected void onCreate(Bundle b) { super.onCreate(b); setShowWhenLocked(true); setTurnScreenOn(true); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); lyd = b == null && (!Ankomst.natt() || !getIntent().hasExtra("navn")); /* prøven fra 🛠 høres alltid */ }
    @Override protected void onResume() { super.onResume(); hoved.removeCallbacks(vakt); hoved.post(vakt); if (lyd) { lyd = false; Spillyd.dorklokke(this); } }
    @Override protected void onPause() { hoved.removeCallbacks(vakt); stopp(); super.onPause(); }
    private void stopp() { if (ringer != null) { ringer.cancel(); ringer = null; } }
    private GradientDrawable sirkel(int farge) { GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(farge); return g; }
    @Override void tegn() {
        String navn = navn(); if (navn == null || navn.isEmpty()) { finish(); return; } stopp();
        LinearLayout v = kol(); v.setGravity(Gravity.CENTER); v.setPadding(d(48), d(20), d(48), d(28)); int s = d(250); FrameLayout f = new FrameLayout(this); f.setClipChildren(false); List<Animator> alle = new ArrayList<>();
        for (int i = 0; i < 2; i++) { View r = new View(this); r.setBackground(sirkel(0x44FF6B57)); r.setAlpha(0); f.addView(r, new FrameLayout.LayoutParams(s, s, Gravity.CENTER)); ObjectAnimator a = ObjectAnimator.ofPropertyValuesHolder(r, PropertyValuesHolder.ofFloat(View.SCALE_X, 1, 1.45f), PropertyValuesHolder.ofFloat(View.SCALE_Y, 1, 1.45f), PropertyValuesHolder.ofFloat(View.ALPHA, 1, 0)); a.setDuration(RING_MS); a.setStartDelay(i * RING_MS / 2); a.setRepeatCount(RINGER); a.setInterpolator(new DecelerateInterpolator()); alle.add(a); }
        TextView b = tekst(navn.substring(0, 1), 120), t = tekst(navn + " er her!", 84), k = lys("Lukk", 36, x -> finish()); b.setTextColor(0xFFFFFFFF); b.setGravity(Gravity.CENTER); b.setBackground(sirkel(MenyActivity.KORALL)); f.addView(b, new FrameLayout.LayoutParams(s, s, Gravity.CENTER));
        t.setGravity(Gravity.CENTER); k.setGravity(Gravity.CENTER); v.addView(f, new LinearLayout.LayoutParams(-1, d(370))); v.addView(t, new LinearLayout.LayoutParams(-1, -2)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(d(300), d(96)); p.topMargin = d(34); v.addView(k, p); vis(v);
        ringer = new AnimatorSet(); ringer.playTogether(alle); ringer.start();
    }
}
