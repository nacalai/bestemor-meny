package no.willumsen.bestemormeny;

import android.content.Intent;
import android.widget.*;
import android.view.*;

public class MoroActivity extends Side {
    @Override void tegn() {
        LinearLayout rot = ramme("Moro", null), r = new LinearLayout(this); r.setOrientation(staende() ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); r.setClipChildren(false);
        r.addView(SpillActivity.stort(this, "🪞", "Morsomt speil", "Se deg selv på nye måter", 0xFF1F5E8C, new Intent(this, KameraActivity.class)), staende() ? lp(-1, 0, 1, 12) : lp(0, -1, 1, 12));
        r.addView(SpillActivity.stort(this, "🎤", "Morsom stemme", "Snakk, og hør en mus eller bjørn", 0xFF99406B, new Intent(this, StemmeActivity.class)), staende() ? lp(-1, 0, 1, 12) : lp(0, -1, 1, 12));
        rot.addView(r, new LinearLayout.LayoutParams(-1, 0, 1)); TextView t = dus("Ingenting blir lagret eller sendt.", 24); t.setGravity(Gravity.CENTER); rot.addView(t); vis(rot);
    }
}
