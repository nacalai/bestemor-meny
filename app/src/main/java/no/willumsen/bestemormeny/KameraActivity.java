package no.willumsen.bestemormeny;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.hardware.camera2.*;
import android.hardware.camera2.params.*;
import android.media.AudioManager;
import android.os.*;
import android.util.Size;
import android.view.*;
import android.widget.*;
import java.util.*;

/**
 * Forstørrelsesglass. Kameraet er bare på mens siden vises. Bildet lagres eller sendes aldri.
 * GrandmaCall går alltid foran: kameraet slippes straks det ringer, eller når noe annet vil ha det.
 */
public class KameraActivity extends Side implements TextureView.SurfaceTextureListener {
    /** Sant mens det er vi som bruker kameraet, så resten av appen ikke tror det er en samtale. */
    static volatile boolean egetKamera;
    private boolean frys, lyspaa; private int rammer; private float zoom = 2; private TextureView kilde; private Lerret lerret; private CameraDevice kamera; private CameraCaptureSession okt; private CaptureRequest.Builder krav; private CameraCharacteristics om; private Size str; private Bitmap bilde; private FrameLayout flate;

    @Override protected void onCreate(Bundle b) { super.onCreate(b); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); }
    @Override protected void onResume() {
        super.onResume(); if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) { if (!spurt) { spurt = true; requestPermissions(new String[]{Manifest.permission.CAMERA}, 1); } return; }
        hoved.post(puls);
    }
    private boolean spurt;
    @Override protected void onPause() { hoved.removeCallbacks(puls); slipp(); super.onPause(); }
    @Override public void onRequestPermissionsResult(int k, String[] p, int[] r) { super.onRequestPermissionsResult(k, p, r); if (r.length == 0 || r[0] != PackageManager.PERMISSION_GRANTED) finish(); }
    private final Runnable puls = new Runnable() { @Override public void run() {
        AudioManager a = getSystemService(AudioManager.class); if (a.getMode() != AudioManager.MODE_NORMAL) { slipp(); finish(); return; }
        if (!frys && kamera != null && kilde != null && kilde.isAvailable()) { if (bilde == null) { int b = kilde.getWidth(), h = kilde.getHeight(); bilde = Bitmap.createBitmap(b, h, Bitmap.Config.ARGB_8888); } kilde.getBitmap(bilde); if (++rammer == 40) android.util.Log.i("Meny", "Kamera: 40 bilder"); lerret.invalidate(); }
        hoved.postDelayed(this, 40);
    } };
    private void slipp() {
        try { if (okt != null) okt.close(); if (kamera != null) kamera.close(); } catch (RuntimeException ignorert) { } okt = null; kamera = null; bilde = null; if (flate != null && kilde != null) flate.removeView(kilde); kilde = null;
        if (egetKamera) hoved.postDelayed(() -> egetKamera = false, 1200); // kameralytteren får beskjed litt etter
    }
    @Override protected void onDestroy() { slipp(); egetKamera = false; super.onDestroy(); }

    @Override void tegn() {
        LinearLayout rot = ramme("Forstørrelsesglass", null); flate = new FrameLayout(this); lerret = new Lerret(this); flate.addView(lerret, new FrameLayout.LayoutParams(-1, -1)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, 0, 1); p.topMargin = d(10); rot.addView(flate, p);
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER); r.setPadding(0, d(12), 0, 0);
        legg(r, mork("Mindre", 30, v -> zoom(zoom / 1.5f))); legg(r, lys(frys ? "Se videre" : "Hold bildet", 32, v -> { frys = !frys; ((TextView) v).setText(frys ? "Se videre" : "Hold bildet"); })); legg(r, mork("Større", 30, v -> zoom(zoom * 1.5f))); if (harLys()) legg(r, mork("Lys", 30, v -> { lyspaa = !lyspaa; oppdater(); }));
        rot.addView(r); vis(rot); slipp(); if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) forbered();
    }
    private void legg(LinearLayout r, View v) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.setMargins(d(10), 0, d(10), 0); r.addView(v, p); }
    private String finn() throws CameraAccessException { CameraManager m = getSystemService(CameraManager.class); for (String id : m.getCameraIdList()) { Integer f = m.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING); if (f != null && f == CameraCharacteristics.LENS_FACING_BACK) return id; } return m.getCameraIdList()[0]; }
    private boolean harLys() { try { return Boolean.TRUE.equals(getSystemService(CameraManager.class).getCameraCharacteristics(finn()).get(CameraCharacteristics.FLASH_INFO_AVAILABLE)); } catch (CameraAccessException | RuntimeException e) { return false; } }

    private void forbered() {
        try {
            om = getSystemService(CameraManager.class).getCameraCharacteristics(finn()); int maks = 1920; str = new Size(640, 480);
            for (Size s : om.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP).getOutputSizes(SurfaceTexture.class)) if (s.getWidth() <= maks && s.getHeight() <= 1080 && (long) s.getWidth() * s.getHeight() > (long) str.getWidth() * str.getHeight()) str = s;
            boolean snu = om.get(CameraCharacteristics.SENSOR_ORIENTATION) % 180 != 0; int b = snu ? str.getHeight() : str.getWidth(), h = snu ? str.getWidth() : str.getHeight();
            kilde = new TextureView(this); kilde.setSurfaceTextureListener(this); flate.addView(kilde, 0, new FrameLayout.LayoutParams(b, h)); // ligger bak lerretet, som tegner bildet riktig vei
        } catch (CameraAccessException | RuntimeException e) { feil(); }
    }
    @SuppressLint("MissingPermission") @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int b, int h) {
        s.setDefaultBufferSize(str.getWidth(), str.getHeight()); final TextureView min = kilde; egetKamera = true;
        try {
            getSystemService(CameraManager.class).openCamera(finn(), new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice c) {
                    if (kilde != min || kilde == null) { c.close(); return; } kamera = c; Surface f = new Surface(s);
                    try {
                        krav = c.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW); krav.addTarget(f); krav.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                        c.createCaptureSession(new SessionConfiguration(SessionConfiguration.SESSION_REGULAR, Collections.singletonList(new OutputConfiguration(f)), getMainExecutor(), new CameraCaptureSession.StateCallback() {
                            @Override public void onConfigured(CameraCaptureSession o) { if (kamera != c) return; okt = o; oppdater(); } @Override public void onConfigureFailed(CameraCaptureSession o) { feil(); } }));
                    } catch (CameraAccessException | RuntimeException e) { feil(); }
                }
                @Override public void onDisconnected(CameraDevice c) { c.close(); if (kamera == c) { slipp(); finish(); } }
                @Override public void onError(CameraDevice c, int e) { c.close(); if (kamera == c || kamera == null) feil(); }
            }, hoved);
        } catch (CameraAccessException | RuntimeException e) { feil(); }
    }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int b, int h) { }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture s) { }
    private void zoom(float z) { android.util.Range<Float> r = om == null ? null : om.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE); zoom = Math.max(1, Math.min(r == null ? 4 : Math.min(8, r.getUpper()), z)); oppdater(); }
    private void oppdater() {
        if (okt == null) return; try { android.util.Range<Float> r = om.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE); if (r != null) krav.set(CaptureRequest.CONTROL_ZOOM_RATIO, Math.min(r.getUpper(), zoom)); krav.set(CaptureRequest.FLASH_MODE, lyspaa ? CaptureRequest.FLASH_MODE_TORCH : CaptureRequest.FLASH_MODE_OFF); okt.setRepeatingRequest(krav.build(), null, hoved); } catch (CameraAccessException | RuntimeException ignorert) { }
    }
    private void feil() { if (isDestroyed() || isFinishing()) return; slipp(); Toast.makeText(this, "Kameraet er opptatt akkurat nå", Toast.LENGTH_LONG).show(); finish(); }

    private final class Lerret extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); Lerret(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            int b = getWidth(), h = getHeight(); c.drawColor(0xFF3C1F2D); if (bilde == null) { p.setColor(0xFFFFFFFF); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(d(32)); p.setTypeface(MenyActivity.skrift(getContext())); c.drawText("Starter kameraet …", b / 2f, h / 2f, p); return; }
            int rot = getDisplay() == null ? 0 : getDisplay().getRotation() * 90; float bw = rot % 180 == 0 ? bilde.getWidth() : bilde.getHeight(), bh = rot % 180 == 0 ? bilde.getHeight() : bilde.getWidth(), s = Math.max(b / bw, h / bh);
            Matrix m = new Matrix(); m.postTranslate(-bilde.getWidth() / 2f, -bilde.getHeight() / 2f); m.postRotate(-rot);
            m.postScale(s, s); m.postTranslate(b / 2f, h / 2f); c.drawBitmap(bilde, m, p);
        }
    }
}
