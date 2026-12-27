package no.willumsen.bestemormeny;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

public class SpillActivity extends Side {
    static View stort(Side s, String ikon, String navn, String under, int farge, Intent til) {
        LinearLayout v = s.kort(); v.setGravity(Gravity.CENTER); v.setPadding(s.d(10), s.d(8), s.d(10), s.d(8)); TextView i = s.tekst(ikon, 54); i.setGravity(Gravity.CENTER); i.setIncludeFontPadding(false); GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(farge); i.setBackground(g);
        v.addView(i, new LinearLayout.LayoutParams(s.d(112), s.d(112))); TextView n = s.tekst(navn, 34); n.setGravity(Gravity.CENTER); n.setPadding(0, s.d(10), 0, 0); v.addView(n); TextView u = s.dus(under, 22); u.setGravity(Gravity.CENTER); v.addView(u);
        v.setOnClickListener(k -> s.startActivity(til)); return v;
    }
    @Override void tegn() {
        LinearLayout rot = ramme("Hva vil du spille?", null); int kol = staende() ? 2 : 3;
        Object[][] s = {{"🃏", "Kabal", "Legg bort alle kortene", 0xFF2F6B45, KabalActivity.class}, {"🎲", "Yatzy", "Fem terninger", 0xFFA63A2E, YatzyActivity.class}, {"💡", "Quiz", "Ti spørsmål", 0xFF9A5B00, QuizActivity.class}, {"🔎", "Ordleting", "Finn ordene i rutene", 0xFF1F5E8C, OrdActivity.class}, {"🖼️", "Finn to like", "Snu kortene", 0xFF5D4A8A, MinneActivity.class}, {"🧩", "Puslespill", "Sett bildet sammen", 0xFF136A6F, PuslespillActivity.class}};
        for (int r = 0; r < s.length / kol; r++) { LinearLayout rad = new LinearLayout(this); rad.setClipChildren(false); for (int k = 0; k < kol; k++) { Object[] x = s[r * kol + k]; rad.addView(stort(this, (String) x[0], (String) x[1], (String) x[2], (int) x[3], new Intent(this, (Class<?>) x[4])), lp(0, -1, 1, 12)); } rot.addView(rad, new LinearLayout.LayoutParams(-1, 0, 1)); }
        vis(rot);
    }
}
