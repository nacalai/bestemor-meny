package no.willumsen.bestemormeny;

import android.app.*;
import android.content.Intent;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.List;

/** Teknisk side for familien: konto, tillatelser og status. */
public class OppsettActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        // Oppsettskriptet kan fylle inn kontoen, men bare første gang.
        String e = getIntent().getStringExtra("eier");
        if (Oppsett.eier(this).isEmpty() && Oppsett.gyldigEier(e)) Oppsett.lager(this).edit().putString("eier", e).commit();
    }
    @Override protected void onResume() {
        super.onResume();
        OppdaterJobb.planlegg(this);
        KnappService.fremme(this, this);
        tegn();
    }
    @Override protected void onPause() { KnappService.borte(this); super.onPause(); }
    private LinearLayout l;
    private void tegn() {
        l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        int m = MenyActivity.dp(this, 28); l.setPadding(m, m, m, m);
        tekst("Menyoppsett", 30); tekst("Versjon " + BuildConfig.VERSION_NAME + ". Denne siden er for familien.", 17);
        EditText f = new EditText(this); f.setText(Oppsett.eier(this)); f.setHint("GitHub-brukernavn"); f.setSingleLine(true); f.setTextSize(20);
        l.addView(f, new LinearLayout.LayoutParams(MenyActivity.dp(this, 420), -2));
        rad("Lagre bruker og hent oppsett", v -> {
            String s = f.getText().toString().trim();
            if (!Oppsett.gyldigEier(s)) { f.setError("Skriv bare brukernavnet"); return; }
            Oppsett.lager(this).edit().putString("eier", s).commit();
            startForegroundService(new Intent(this, KnappService.class).setAction(KnappService.OPPSTART));
            new Handler(Looper.getMainLooper()).postDelayed(this::tegn, 4000);
        });
        Uri pk = Uri.parse("package:" + getPackageName());
        krav(Settings.canDrawOverlays(this), "Vise knapp over andre apper", new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pk));
        krav(KnappService.harBruk(this), "Se hvilken app som er åpen (for «Hjem»)", new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        krav(getPackageManager().canRequestPackageInstalls(), "Oppdatere seg selv", new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pk));
        krav(getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()), "Kjøre uten batterisparing", new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pk));
        List<String> mangler = Oppsett.manglendeApper(this);
        tekst(mangler.isEmpty() ? "Alle appene i menyen er installert." : "Skjult til de er installert: " + String.join(", ", mangler), 17);
        String feil = Oppsett.lager(this).getString("hentFeil", "");
        long t = Oppsett.lager(this).getLong("hentet", 0);
        tekst("Oppsett: " + (!feil.isEmpty() ? "feil, " + feil : t == 0 ? "ikke hentet ennå" : "hentet " + new java.util.Date(t)), 17);
        tekst("Oppdatering: " + OppdaterJobb.status(this), 17);
        rad("Se etter ny versjon nå", v -> { OppdaterJobb.na(this); Toast.makeText(this, "Sjekker …", Toast.LENGTH_SHORT).show(); });
        if (Inngang.harPassord(this)) rad("Velg nytt passord for fjernstyring", v -> { SkjermService.stopp(); Inngang.glem(this); Toast.makeText(this, "Nytt passord velges på siden neste gang", Toast.LENGTH_LONG).show(); tegn(); });
        if (Dev.pa(this)) rad("Start nyhetsrunden på nytt", v -> { getSharedPreferences("runde", MODE_PRIVATE).edit().clear().putLong("siden", System.currentTimeMillis() - 20 * 3600_000L).apply(); getSharedPreferences("lest", MODE_PRIVATE).edit().clear().apply(); Toast.makeText(this, "Åpne Nyheter", Toast.LENGTH_LONG).show(); });
        rad("Vis nyheten på nytt", v -> { NyttActivity.paaNytt(this); Toast.makeText(this, "Kommer neste gang hjemskjermen vises", Toast.LENGTH_LONG).show(); });
        rad("Åpne menyen", v -> startActivity(new Intent(this, MenyActivity.class)));
        ScrollView s = new ScrollView(this); s.addView(l); setContentView(s);
    }
    private void tekst(String s, int st) { TextView t = new TextView(this); t.setText(s); t.setTextSize(st); t.setTextColor(0xFF10222E); t.setPadding(0, 10, 0, 10); l.addView(t); }
    private void rad(String s, View.OnClickListener k) {
        TextView t = MenyActivity.knapp(this, s, 0xFF1F5E8C, 19); t.setOnClickListener(k);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.setMargins(0, 10, 0, 10); l.addView(t, p);
    }
    private void krav(boolean ok, String s, Intent i) {
        if (ok) tekst("✓  " + s, 19); else rad("Gi tilgang: " + s, v -> startActivity(i));
    }
}
