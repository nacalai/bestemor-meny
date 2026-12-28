package no.willumsen.bestemormeny;

import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

/** Familiekalenderen, som den på kjøkkenveggen: et bilde til hver måned, dagene som har gått er krysset ut, og hun trykker på en dag for å se hva som skjer. */
public class KalenderActivity extends Side {
    private final ExecutorService bak = Executors.newSingleThreadExecutor(); private JSONObject tomming = new JSONObject(); private YearMonth mnd; private LocalDate valgt; private Bitmap bilde; private String bildeFil = ""; private GestureDetector dra;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); mnd = b != null ? YearMonth.parse(b.getString("mnd")) : YearMonth.now(Kalender.NORGE); if (b != null && b.getString("dato") != null) valgt = LocalDate.parse(b.getString("dato")); String s = getIntent().getStringExtra("dato"); if (b == null && s != null) { valgt = LocalDate.parse(s); mnd = YearMonth.from(valgt); }
        dra = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() { @Override public boolean onFling(MotionEvent a, MotionEvent e, float vx, float vy) { if (a == null || Math.abs(e.getX() - a.getX()) < d(110) || Math.abs(vx) < Math.abs(vy) * 1.5f) return false; bla(vx < 0 ? 1 : -1); return true; } });
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putString("mnd", mnd.toString()); if (valgt != null) b.putString("dato", valgt.toString()); }
    @Override protected void onResume() { super.onResume(); bak.execute(() -> { JSONObject t = Lokalt.tomming(this); hoved.post(() -> { tomming = t; if (!isDestroyed()) tegn(); }); }); }
    @Override protected void onDestroy() { bak.shutdownNow(); super.onDestroy(); }
    /** Drar hun bortover, blar hun. Da skal ikke dagen under fingeren bli valgt. */
    @Override public boolean dispatchTouchEvent(MotionEvent e) { if (dra.onTouchEvent(e)) { MotionEvent c = MotionEvent.obtain(e); c.setAction(MotionEvent.ACTION_CANCEL); super.dispatchTouchEvent(c); c.recycle(); return true; } return super.dispatchTouchEvent(e); }
    private void bla(int n) { YearMonth ny = mnd.plusMonths(n), na = YearMonth.now(Kalender.NORGE); if (ny.isBefore(na.minusMonths(12)) || ny.isAfter(na.plusMonths(24))) return; mnd = ny; valgt = null; hoved.post(this::tegn); }

    @Override void tegn() {
        LocalDate idag = LocalDate.now(Kalender.NORGE); JSONObject lokalt = Lokalt.les(this); Map<LocalDate, List<Dager.Ting>> ting = new HashMap<>(); for (int i = 1; i <= mnd.lengthOfMonth(); i++) ting.put(mnd.atDay(i), Dager.paa(lokalt, tomming, mnd.atDay(i)));
        if (valgt == null || !YearMonth.from(valgt).equals(mnd)) { valgt = YearMonth.from(idag).equals(mnd) ? idag : null; for (int i = 1; valgt == null && i <= mnd.lengthOfMonth(); i++) if (!ting.get(mnd.atDay(i)).isEmpty()) valgt = mnd.atDay(i); if (valgt == null) valgt = mnd.atDay(1); }
        LinearLayout rot = kol(); int l = d(32); rot.setPadding(l, d(28), l, d(26)); LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL);
        topp.addView(pil(-1), new LinearLayout.LayoutParams(d(76), d(76))); String n = Kalender.stor(Kalender.maaned(mnd.getMonthValue())) + (mnd.getYear() == idag.getYear() ? "" : " " + mnd.getYear()); TextView navn = tekst(n, 46); navn.setGravity(Gravity.CENTER); navn.setMaxLines(1); topp.addView(navn, new LinearLayout.LayoutParams(d(390), -2)); topp.addView(pil(1), new LinearLayout.LayoutParams(d(76), d(76)));
        topp.addView(new Space(this), new LinearLayout.LayoutParams(0, 1, 1)); TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(v -> finish()); topp.addView(til); rot.addView(topp);

        LinearLayout to = new LinearLayout(this); to.setOrientation(staende() ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); to.setClipChildren(false); LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, 0, 1); tp.topMargin = d(16); rot.addView(to, tp);
        View b = maanedsbilde(); if (b != null) { LinearLayout.LayoutParams p = staende() ? new LinearLayout.LayoutParams(-1, 0, 4) : new LinearLayout.LayoutParams(d(400), -1); if (staende()) p.bottomMargin = d(20); else p.rightMargin = d(22); to.addView(b, p); } to.addView(ark(ting, idag), staende() ? new LinearLayout.LayoutParams(-1, 0, 6) : new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-1, d(86)); dp.topMargin = d(18); rot.addView(dagen(ting.get(valgt), idag), dp);
        vis(rot);
    }
    private View pil(int vei) { FrameLayout f = new FrameLayout(this); f.setBackground(MenyActivity.kort(this)); f.setElevation(d(4)); ImageView i = new ImageView(this); i.setImageResource(vei < 0 ? R.drawable.tilbake : R.drawable.fram); i.setImageTintList(android.content.res.ColorStateList.valueOf(MenyActivity.PLOMME)); f.addView(i, new FrameLayout.LayoutParams(d(36), d(36), Gravity.CENTER)); f.setContentDescription(vei < 0 ? "Forrige måned" : "Neste måned"); f.setOnClickListener(v -> bla(vei)); return f; }

    /** Et av familiebildene fra kontrollsiden, ett til hver måned. Er det ingen der, får kalenderen hele plassen. */
    private View maanedsbilde() {
        List<File> f = Lokalt.bilder(this);
        if (!f.isEmpty()) {
            File fil = f.get((mnd.getYear() * 12 + mnd.getMonthValue()) % f.size()); ImageView i = new ImageView(this); i.setScaleType(ImageView.ScaleType.CENTER_CROP); i.setBackground(MenyActivity.flate(this, 0xFFF0E1D5, 30)); i.setClipToOutline(true); i.setClickable(false); i.setContentDescription("Familiebilde");
            if (fil.getName().equals(bildeFil) && bilde != null) i.setImageBitmap(bilde); else { String navn = fil.getName(); bildeFil = navn; bilde = null; bak.execute(() -> { BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(fil.getPath(), o); int s = 1; while (Math.min(o.outWidth, o.outHeight) / (s * 2) >= 600) s *= 2; o = new BitmapFactory.Options(); o.inSampleSize = s; Bitmap b = BitmapFactory.decodeFile(fil.getPath(), o); hoved.post(() -> { if (b == null || !navn.equals(bildeFil)) return; bilde = b; i.setImageBitmap(b); }); }); }
            return i;
        }
        return null;
    }
    /** Én linje om dagen hun har trykket på. */
    private View dagen(List<Dager.Ting> l, LocalDate idag) {
        LinearLayout k = kort(); k.setOrientation(LinearLayout.HORIZONTAL); k.setGravity(Gravity.CENTER_VERTICAL); k.setPadding(d(28), 0, d(28), 0); long om = java.time.temporal.ChronoUnit.DAYS.between(idag, valgt); StringBuilder s = new StringBuilder(); for (Dager.Ting t : l.subList(0, Math.min(3, l.size()))) s.append(s.length() > 0 ? "     " : "").append(t.ikon).append("  ").append(t.tekst).append(t.tid.isEmpty() ? "" : " kl. " + t.tid);
        String dag = Kalender.stor(Kalender.dag(valgt)) + " " + Kalender.dato(valgt), naar = om == 0 ? "I dag" : om == 1 ? "I morgen" : om == -1 ? "I går" : om > 1 ? "Om " + om + " dager" : "For " + -om + " dager siden"; TextView a = tekst(l.isEmpty() ? dag : s.toString(), 32), b = tekst(l.isEmpty() ? naar : dag + ", " + naar.toLowerCase(Locale.ROOT), 27);
        a.setMaxLines(1); a.setEllipsize(android.text.TextUtils.TruncateAt.END); b.setMaxLines(1); b.setTextColor(0xFFC2412F); b.setPadding(d(20), 0, 0, 0); k.addView(a, new LinearLayout.LayoutParams(0, -2, 1)); k.addView(b); return k;
    }
    private View ark(Map<LocalDate, List<Dager.Ting>> ting, LocalDate idag) {
        LinearLayout k = kort(); k.setPadding(d(18), d(12), d(18), d(14)); LinearLayout h = new LinearLayout(this); for (String s : new String[]{"man", "tir", "ons", "tor", "fre", "lør", "søn"}) { TextView t = dus(s, 24); t.setGravity(Gravity.CENTER); h.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); } k.addView(h);
        int start = mnd.atDay(1).getDayOfWeek().getValue() - 1, uker = (start + mnd.lengthOfMonth() + 6) / 7;
        for (int u = 0; u < uker; u++) { LinearLayout r = new LinearLayout(this); r.setClipChildren(false); for (int i = 0; i < 7; i++) { int n = u * 7 + i - start + 1; LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1); p.setMargins(d(4), d(4), d(4), d(4)); r.addView(n < 1 || n > mnd.lengthOfMonth() ? new Space(this) : rute(mnd.atDay(n), ting.get(mnd.atDay(n)), idag), p); } k.addView(r, new LinearLayout.LayoutParams(-1, 0, 1)); } return k;
    }
    private View rute(LocalDate d, List<Dager.Ting> l, LocalDate idag) {
        boolean naa = d.equals(idag), paa = d.equals(valgt), gaatt = d.isBefore(idag); LinearLayout v = kol(); v.setGravity(Gravity.CENTER); if (!staende() && Lokalt.bilder(this).isEmpty()) v.setOrientation(LinearLayout.HORIZONTAL); GradientDrawable g = new GradientDrawable(); g.setCornerRadius(d(18)); g.setColor(naa ? MenyActivity.KORALL : l.isEmpty() ? 0x00FFFFFF : 0xFFFFE9DC); if (paa) g.setStroke(d(5), MenyActivity.PLOMME); v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x33B08060), g, new ColorDrawable(Color.WHITE)));
        TextView t = tekst(String.valueOf(d.getDayOfMonth()), l.isEmpty() || v.getOrientation() == LinearLayout.HORIZONTAL ? 34 : 26); t.setIncludeFontPadding(false); t.setGravity(Gravity.CENTER); t.setTextColor(naa ? Color.WHITE : d.getDayOfWeek() == DayOfWeek.SUNDAY || !Kalender.helligdag(d).isEmpty() ? 0xFFA63A2E : MenyActivity.PLOMME); v.addView(t);
        if (!l.isEmpty()) { TextView i = tekst(l.get(0).ikon, 36); i.setIncludeFontPadding(false); i.setGravity(Gravity.CENTER); if (v.getOrientation() == LinearLayout.HORIZONTAL) i.setPadding(d(12), 0, 0, 0); v.addView(i); } if (gaatt) { for (int i = 0; i < v.getChildCount(); i++) v.getChildAt(i).setAlpha(.45f); v.setForeground(new Strek()); }
        StringBuilder s = new StringBuilder(Kalender.dag(d) + " " + Kalender.dato(d)); for (Dager.Ting x : l) s.append(". ").append(x.tekst); v.setContentDescription(s); v.setOnClickListener(x -> { valgt = d; hoved.post(this::tegn); }); return v;
    }
    /** Pennestreken over dagene som har gått. */
    private static final class Strek extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); Strek() { p.setColor(0xCCC2412F); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); }
        @Override public void draw(Canvas c) { Rect b = getBounds(); float r = Math.min(b.width(), b.height()) * .32f; p.setStrokeWidth(r * .13f); c.drawLine(b.centerX() - r, b.centerY() + r * .9f, b.centerX() + r, b.centerY() - r * .9f, p); }
        @Override public void setAlpha(int a) { } @Override public void setColorFilter(ColorFilter f) { } @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
