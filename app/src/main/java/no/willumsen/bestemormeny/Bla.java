package no.willumsen.bestemormeny;

import android.animation.*;
import android.content.Context;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.ScrollView;
import java.util.function.IntConsumer;

/** Blar én side om gangen, som i en bunke kort. Et lite drag er nok, og den stopper alltid midt på en video. */
final class Bla extends ScrollView {
    int hoyde = 1, antall; private int fra; private boolean flakset; private ObjectAnimator a; private final IntConsumer framme;
    Bla(Context c, IntConsumer framme) { super(c); this.framme = framme; setVerticalScrollBarEnabled(false); setOverScrollMode(OVER_SCROLL_NEVER); }
    int naa() { return Math.max(0, Math.min(antall - 1, Math.round(getScrollY() / (float) hoyde))); }
    void til(int n, boolean mykt) { n = Math.max(0, Math.min(antall - 1, n)); if (a != null) a.cancel(); final int m = n; if (!mykt) { scrollTo(0, m * hoyde); framme.accept(m); return; } a = ObjectAnimator.ofInt(this, "scrollY", m * hoyde).setDuration(320); a.setInterpolator(new DecelerateInterpolator(1.6f)); a.addListener(new AnimatorListenerAdapter() { private boolean av; @Override public void onAnimationCancel(Animator x) { av = true; } @Override public void onAnimationEnd(Animator x) { if (!av) framme.accept(m); } }); a.start(); }
    @Override public void requestDisallowInterceptTouchEvent(boolean nei) { } // spilleren skal ikke kunne stoppe bladingen
    @Override public boolean onInterceptTouchEvent(MotionEvent e) { if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { if (a != null) a.cancel(); fra = naa(); } return super.onInterceptTouchEvent(e); }
    @Override public void fling(int v) { flakset = true; til(fra + (v > 0 ? 1 : -1), true); }
    @Override public boolean onTouchEvent(MotionEvent e) {
        int x = e.getActionMasked(); if (x == MotionEvent.ACTION_DOWN) { if (a != null) a.cancel(); fra = naa(); } flakset = false; boolean r = super.onTouchEvent(e);
        if ((x == MotionEvent.ACTION_UP || x == MotionEvent.ACTION_CANCEL) && !flakset) { float d = getScrollY() / (float) hoyde - fra; til(d > .18f ? fra + 1 : d < -.18f ? fra - 1 : fra, true); } return r;
    }
}
