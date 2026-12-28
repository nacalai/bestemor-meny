package no.willumsen.bestemormeny;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

/** En boble som peker på én ny ting, der den er. Den kommer én gang, og er borte for godt når hun trykker Greit eller bruker det den peker på. */
final class Tips extends FrameLayout {
    private static SharedPreferences lager(Context c) { return c.getSharedPreferences("nytt", Context.MODE_PRIVATE); }
    static boolean kjent(Context c, String id) { return lager(c).getBoolean("tips_" + id, false) || lager(c).getInt("vist_" + id, 0) >= 3; }
    /** Hun har brukt det, eller lært det i øvingen. Da trengs ingen boble. */
    static void laert(Context c, String id) { if (!lager(c).getBoolean("tips_" + id, false)) lager(c).edit().putBoolean("tips_" + id, true).apply(); }
    static void glem(Context c) { lager(c).edit().clear().apply(); }

    private final Path hull = new Path(); private final RectF maal; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private float puls; private final ValueAnimator slag;
    static void vis(Activity a, View mot, String id, String tekst, Runnable bruk) {
        if (kjent(a, id) || mot == null || !mot.isShown() || KnappService.naaSamtale()) return; FrameLayout rot = a.findViewById(android.R.id.content); if (rot == null || rot.findViewWithTag("tips") != null) return;
        int[] m = new int[2], r = new int[2]; mot.getLocationInWindow(m); rot.getLocationInWindow(r); m[0] -= r[0]; m[1] -= r[1]; if (m[0] < 0 || m[1] < 0 || m[0] + mot.getWidth() > rot.getWidth() || m[1] + mot.getHeight() > rot.getHeight()) return;
        lager(a).edit().putInt("vist_" + id, lager(a).getInt("vist_" + id, 0) + 1).apply(); Tips t = new Tips(a, new RectF(m[0], m[1], m[0] + mot.getWidth(), m[1] + mot.getHeight()), rot, id, tekst, bruk); t.setTag("tips"); rot.addView(t, new LayoutParams(-1, -1)); t.setAlpha(0); t.animate().alpha(1).setDuration(250);
    }
    private Tips(Activity a, RectF m, View rot, String id, String tekst, Runnable bruk) {
        super(a); maal = m; float v = d(10); maal.inset(-v, -v); setWillNotDraw(false); setElevation(d(20)); hull.setFillType(Path.FillType.EVEN_ODD); setClickable(true);
        Runnable bort = () -> { laert(a, id); animate().alpha(0).setDuration(180).withEndAction(() -> { if (getParent() != null) ((ViewGroup) getParent()).removeView(this); }); };
        setOnTouchListener((x, e) -> { if (e.getActionMasked() != MotionEvent.ACTION_UP) return true; bort.run(); if (maal.contains(e.getX(), e.getY())) bruk.run(); return true; });
        LinearLayout b = new LinearLayout(a); b.setOrientation(LinearLayout.VERTICAL); b.setPadding(d(28), d(22), d(28), d(24)); GradientDrawable g = new GradientDrawable(); g.setColor(Color.WHITE); g.setCornerRadius(d(26)); b.setBackground(g); b.setClickable(true);
        TextView n = skriv(a, "✨ Nytt", 24, 0xFFA63A2E), s = skriv(a, tekst, 32, MenyActivity.PLOMME), k = skriv(a, "Greit", 30, Color.WHITE); s.setPadding(0, d(4), 0, d(18)); s.setLineSpacing(0, .96f); b.addView(n); b.addView(s); k.setGravity(Gravity.CENTER); k.setBackground(MenyActivity.flate(a, MenyActivity.PLOMME, 20)); k.setOnClickListener(x -> bort.run()); b.addView(k, new LinearLayout.LayoutParams(d(170), d(74)));
        boolean over = maal.bottom > rot.getHeight() * .55f; int bredde = d(440); LayoutParams q = new LayoutParams(bredde, -2, over ? Gravity.BOTTOM : Gravity.TOP); q.leftMargin = (int) Math.max(d(24), Math.min(maal.centerX() - bredde * .8f, rot.getWidth() - bredde - d(24))); if (over) q.bottomMargin = (int) (rot.getHeight() - maal.top + d(28)); else q.topMargin = (int) maal.bottom + d(28); addView(b, q);
        View spiss = new View(a); spiss.setBackgroundColor(Color.WHITE); spiss.setRotation(45); LayoutParams z = new LayoutParams(d(34), d(34), over ? Gravity.BOTTOM : Gravity.TOP); z.leftMargin = (int) Math.min(maal.centerX() - d(17), q.leftMargin + bredde - d(68)); if (over) z.bottomMargin = q.bottomMargin - d(13); else z.topMargin = q.topMargin - d(13); addView(spiss, 0, z);
        slag = ValueAnimator.ofFloat(0, 1); slag.setDuration(1300); slag.setRepeatCount(ValueAnimator.INFINITE); slag.addUpdateListener(x -> { puls = (float) x.getAnimatedValue(); invalidate(); });
    }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); slag.start(); }
    @Override protected void onDetachedFromWindow() { slag.cancel(); super.onDetachedFromWindow(); }
    @Override protected void onDraw(Canvas c) {
        float r = maal.width() / 2; hull.reset(); hull.setFillType(Path.FillType.EVEN_ODD); hull.addRect(0, 0, getWidth(), getHeight(), Path.Direction.CW); hull.addRoundRect(maal, r, r, Path.Direction.CW); p.setStyle(Paint.Style.FILL); p.setColor(0x99000000); c.drawPath(hull, p);
        p.setStyle(Paint.Style.STROKE); p.setColor(MenyActivity.KORALL); p.setStrokeWidth(d(7)); c.drawRoundRect(maal, r, r, p); RectF y = new RectF(maal); y.inset(-d(24) * puls, -d(24) * puls); p.setAlpha((int) (150 * (1 - puls))); c.drawRoundRect(y, r + d(24) * puls, r + d(24) * puls, p);
    }
    private static TextView skriv(Context c, String s, int st, int f) { TextView t = new TextView(c); t.setText(s); t.setTextSize(st); t.setTextColor(f); t.setTypeface(MenyActivity.skrift(c)); return t; }
    private int d(float v) { return MenyActivity.dp(getContext(), v); }
}
