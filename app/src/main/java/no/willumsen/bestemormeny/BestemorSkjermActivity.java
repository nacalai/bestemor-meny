package no.willumsen.bestemormeny;

import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.File;

/** Bare på prøvenettbrettet: står der GrandmaCall står hos bestemor. Kan ikke ringe noen. */
public class BestemorSkjermActivity extends Skjerm {
    @Override protected void onCreate(Bundle b) { super.onCreate(b); }
    @Override protected void onResume() { super.onResume(); tegn(); KnappService.start(this, KnappService.HENT); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); tegn(); }

    private void tegn() {
        boolean staende = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT;
        // Et ekte skjermbilde kan legges inn med adb push. Det skal aldri ligge i det offentlige repoet.
        File bilde = new File(getExternalFilesDir(null), staende ? "staende.png" : "liggende.png");
        Bitmap b = bilde.isFile() ? BitmapFactory.decodeFile(bilde.getPath()) : null;
        if (b != null) {
            ImageView v = new ImageView(this); v.setImageBitmap(b); v.setScaleType(ImageView.ScaleType.FIT_XY); setContentView(v);
        } else setContentView(plassholder(staende));
        MenyActivity.rent(this);
    }
    private TextView tekst(String s, int str, int farge) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(str); t.setTextColor(farge); t.setTypeface(MenyActivity.skrift(this)); return t;
    }
    private View plassholder(boolean staende) {
        LinearLayout rot = new LinearLayout(this); rot.setOrientation(LinearLayout.VERTICAL);
        int l = MenyActivity.dp(this, 32); rot.setPadding(l, l, l, l);
        LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL); topp.setMinimumHeight(MenyActivity.dp(this, 72));
        topp.addView(tekst("Hei!", 40, MenyActivity.PLOMME), new LinearLayout.LayoutParams(0, -2, 1));
        TextClock k = new TextClock(this); k.setFormat24Hour("HH:mm"); k.setTextSize(56); k.setTextColor(MenyActivity.PLOMME); k.setTypeface(MenyActivity.skrift(this));
        topp.addView(k); rot.addView(topp);
        int[] farger = {0xFF7A9CC6, 0xFF8DB580, 0xFFD9A05B, 0xFFB58DB6};
        GridLayout g = new GridLayout(this); g.setColumnCount(staende ? 2 : 4);
        for (int i = 0; i < 4; i++) {
            LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setGravity(Gravity.CENTER);
            TextView a = tekst(String.valueOf(i + 1), 64, Color.WHITE); a.setGravity(Gravity.CENTER);
            GradientDrawable s = new GradientDrawable(); s.setShape(GradientDrawable.OVAL); s.setColor(farger[i]); a.setBackground(s);
            int d = MenyActivity.dp(this, 200); v.addView(a, new LinearLayout.LayoutParams(d, d));
            TextView n = tekst("Person " + (i + 1), 28, MenyActivity.PLOMME); n.setGravity(Gravity.CENTER); v.addView(n);
            GridLayout.LayoutParams p = new GridLayout.LayoutParams(); int m = MenyActivity.dp(this, 20); p.setMargins(m, m, m, m); g.addView(v, p);
        }
        FrameLayout midt = new FrameLayout(this); midt.addView(g, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        rot.addView(midt, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView info = tekst("Prøvenettbrett, versjon " + BuildConfig.VERSION_CODE + ". Her står GrandmaCall hos bestemor", 20, 0xFF7A5F6B); info.setGravity(Gravity.CENTER); rot.addView(info);
        return rot;
    }
}
