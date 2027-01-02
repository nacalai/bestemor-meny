package no.willumsen.bestemormeny;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.ExecutorService;

/**
 * Ett bilde, én GIF eller én video i en artikkel, med bildeteksten og fotografen under. Bildet vises helt, i sin egen form.
 * Lar det seg ikke hente, blir også teksten borte, så hun aldri leser om et bilde hun ikke ser.
 */
final class Artikkelbilde extends LinearLayout {
    private static final int HOYEST = 530, FOR_BREDDE = 16, FOR_HOYDE = 9, GIF_MAKS = 12_000_000, MINST = 640; private static final String VIDEO = "¤video|";
    private final FrameLayout felt; private final ImageView bilde; private final Artikkelvideo video; private float form = FOR_BREDDE / (float) FOR_HOYDE;

    Artikkelbilde(Context c, String adr, String alt, ExecutorService bak) {
        super(c); setOrientation(VERTICAL); setGravity(Gravity.START);
        felt = new FrameLayout(c) { @Override protected void onMeasure(int b, int h) { int w = MeasureSpec.getSize(b), hoyde = Math.min(Math.round(w / form), d(HOYEST)); super.onMeasure(MeasureSpec.makeMeasureSpec(Math.min(w, Math.round(hoyde * form)), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(hoyde, MeasureSpec.EXACTLY)); } };
        felt.setBackground(MenyActivity.flate(c, 0xFFFFE3D6, 24)); felt.setClipToOutline(true); addView(felt, new LayoutParams(-1, -2)); bilde = new ImageView(c); bilde.setScaleType(ImageView.ScaleType.CENTER_CROP); felt.addView(bilde, new FrameLayout.LayoutParams(-1, -1)); String[] v = alt.startsWith(VIDEO) ? alt.split("[|]", 4) : null;
        if (v != null && v.length == 4 && v[2].matches("https://.*|vgtv:\\d+")) { video = new Artikkelvideo(c, v[2], v[1].equals("løkke"), this::form); felt.addView(video, new FrameLayout.LayoutParams(-1, -1)); if (!v[3].trim().isEmpty()) tekst(v[3].trim(), false); } else video = null; hent(adr, bak);
    }
    private int d(float v) { return MenyActivity.dp(getContext(), v); }
    private void form(float f) { if (f > 0 && Math.abs(f - form) > .01f) { form = f; felt.requestLayout(); } }
    private void hent(String adr, ExecutorService bak) {
        if (bak.isShutdown()) return; boolean gif = adr.matches("(?i).*[.]gif([?#].*)?");
        bak.execute(() -> {
            Drawable g = null; Bitmap b = null; if (gif) try { g = ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(Nyheter.last(adr, GIF_MAKS)))); } catch (IOException e) { android.util.Log.i("Meny", "GIF-en lot seg ikke hente: " + e.getMessage()); } else b = Nyheter.bilde(adr, MINST);
            Drawable x = g != null ? g : b == null ? null : new BitmapDrawable(getResources(), b); post(() -> { if (x == null) { if (video == null) setVisibility(GONE); return; } form(x.getIntrinsicWidth() / (float) Math.max(1, x.getIntrinsicHeight())); bilde.setImageDrawable(x); if (x instanceof AnimatedImageDrawable a) { a.setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE); a.start(); } });
        });
    }
    /** Bildeteksten skal leses. Fotografen skal nevnes, men ikke forstyrre. */
    void tekst(String s, boolean fotograf) {
        TextView t = new TextView(getContext()); t.setText(s); t.setTypeface(MenyActivity.skrift(getContext())); t.setTextSize(fotograf ? 17 : 24); t.setTextColor(fotograf ? 0xFF9A8790 : 0xFF6E5560); t.setLineSpacing(0, fotograf ? 1 : 1.1f); t.setPadding(d(6), d(fotograf ? 4 : 12), d(6), 0); addView(t, new LayoutParams(-1, -2));
    }
}
