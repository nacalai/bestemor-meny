package no.willumsen.bestemormeny;

import android.content.Intent;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Videotemaer fra oppsettet. Bare kanaler og spillelister vi har valgt, og aldri YouTubes egen meny. */
public class VideoActivity extends Side {
    @Override void tegn() {
        LinearLayout rot = ramme("Hva vil du se?", null); List<Oppsett.Video> t = Oppsett.les(this).video; int kol = staende() ? 2 : 4, rader = staende() ? 4 : 2;
        for (int r = 0; r < rader; r++) { LinearLayout rad = new LinearLayout(this); rad.setClipChildren(false);
            for (int k = 0; k < kol; k++) { int i = r * kol + k; if (i >= t.size()) { rad.addView(new Space(this), lp(0, -1, 1, 12)); continue; } Oppsett.Video x = t.get(i); LinearLayout v = kort(); v.setGravity(Gravity.CENTER); TextView e = tekst(x.ikon, 72); e.setGravity(Gravity.CENTER); e.setIncludeFontPadding(false); v.addView(e); TextView n = tekst(x.navn, 32); n.setGravity(Gravity.CENTER); n.setPadding(d(8), d(12), d(8), 0); v.addView(n);
                v.setOnClickListener(y -> startActivity(new Intent(this, TvActivity.class).putExtra("visning", "videotema:" + i).putExtra("tittel", x.navn))); rad.addView(v, lp(0, -1, 1, 12)); }
            rot.addView(rad, new LinearLayout.LayoutParams(-1, 0, 1)); }
        vis(rot);
    }
}
