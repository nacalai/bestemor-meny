package no.willumsen.bestemormeny;

import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.concurrent.*;

/** Den ekte logoen til en TV-kanal, i stedet for navnet. Adressene står i oppsettet («logoer»). Mangler den eller nettet, blir navnet stående. */
final class Logo {
    private Logo() { }
    private static final float RUND = .16f;
    static void paa(TextView merke, String adr, int hoyde, ExecutorService bak) {
        if (adr == null || adr.isEmpty()) return; Bitmap alt = Nyheter.radIMinnet(adr); if (alt != null) { sett(merke, alt, hoyde); return; } if (bak.isShutdown()) return;
        try { bak.execute(() -> { Bitmap b = Nyheter.radBilde(adr); if (b != null) merke.post(() -> sett(merke, b, hoyde)); }); } catch (RejectedExecutionException ignorert) { }
    }
    private static void sett(TextView m, Bitmap b, int hoyde) {
        ViewGroup.LayoutParams p = m.getLayoutParams(); int bredde = Math.round(hoyde * b.getWidth() / (float) b.getHeight()); Bitmap ut = Bitmap.createBitmap(bredde, hoyde, Bitmap.Config.ARGB_8888); Paint q = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); BitmapShader s = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); Matrix x = new Matrix(); x.setScale(bredde / (float) b.getWidth(), hoyde / (float) b.getHeight()); s.setLocalMatrix(x); q.setShader(s); new Canvas(ut).drawRoundRect(0, 0, bredde, hoyde, hoyde * RUND, hoyde * RUND, q);
        m.setText(""); m.setPadding(0, 0, 0, 0); m.setBackground(new BitmapDrawable(m.getResources(), ut)); if (p == null) return; p.width = bredde; p.height = hoyde; m.setLayoutParams(p);
    }
}
