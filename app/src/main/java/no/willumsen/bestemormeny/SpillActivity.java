package no.willumsen.bestemormeny;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

public class SpillActivity extends Side {
    @Override void tegn() {
        LinearLayout rot = ramme("Hva vil du spille?", null), r = new LinearLayout(this); r.setOrientation(staende() ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); r.setClipChildren(false);
        Object[][] s = {{"🃏", "Kabal", "Legg bort alle kortene", 0xFF2F6B45, KabalActivity.class}, {"💡", "Quiz", "Ti spørsmål", 0xFF9A5B00, QuizActivity.class}, {"🖼️", "Finn to like", "Snu kortene", 0xFF5D4A8A, MinneActivity.class}};
        for (Object[] x : s) {
            LinearLayout v = kort(); v.setGravity(Gravity.CENTER); TextView i = tekst((String) x[0], 72); i.setGravity(Gravity.CENTER); i.setIncludeFontPadding(false); GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor((int) x[3]); i.setBackground(g);
            v.addView(i, new LinearLayout.LayoutParams(d(150), d(150))); TextView n = tekst((String) x[1], 40); n.setPadding(0, d(16), 0, 0); v.addView(n); v.addView(dus((String) x[2], 24));
            v.setOnClickListener(k -> startActivity(new Intent(this, (Class<?>) x[4]))); r.addView(v, staende() ? lp(-1, 0, 1, 12) : lp(0, -1, 1, 12));
        }
        rot.addView(r, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot);
    }
}
