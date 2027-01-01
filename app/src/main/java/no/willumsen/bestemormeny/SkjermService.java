package no.willumsen.bestemormeny;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.media.projection.MediaProjection;
import android.os.*;
import android.view.WindowManager;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.webrtc.*;

/**
 * Viser skjermen for ett familiemedlem om gangen, rett i nettleseren, og tar imot peker og trykk derfra.
 * Startes bare av en som har logget inn på siden. Går kryptert og direkte over Tailscale. Ingen lyd, og ingenting lagres.
 */
public class SkjermService extends Service {
    private static final Handler hoved = new Handler(Looper.getMainLooper()); private static final Object las = new Object();
    private static volatile CountDownLatch venter; private static volatile Intent data; private static volatile SkjermService denne;

    static boolean deler() { SkjermService s = denne; return s != null && s.pc != null; }
    static boolean kan(Context c) { return TrykkService.paa() && c.getSystemService(AppOpsManager.class).unsafeCheckOpNoThrow("android:project_media", android.os.Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED; }

    /** Tar imot tilbudet fra nettleseren og svarer. Kjøres på nettverkstråden. Null: gikk ikke. */
    static String kobleTil(Context c, String tilbud) {
        synchronized (las) {
            try {
                stopp(); hoved.removeCallbacksAndMessages("rustdesk"); CountDownLatch l = venter = new CountDownLatch(1); data = null;
                c.startActivity(new Intent(c, TillatActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS));
                if (!l.await(12, TimeUnit.SECONDS) || denne == null || data == null) return null;
                return denne.svar(tilbud);
            } catch (InterruptedException e) { return null; }
            catch (Exception | LinkageError e) { android.util.Log.e("Meny", "Skjermdeling", e); Logg.skriv(c, "feil", "Fjernstyring: " + e); stopp(); return null; }
        }
    }
    static void tillatt(Context c, Intent d) {
        data = d; if (d == null) { CountDownLatch l = venter; if (l != null) l.countDown(); return; }
        c.startForegroundService(new Intent(c, SkjermService.class));
    }
    static void stopp() { SkjermService s = denne; if (s == null) return; if (Looper.myLooper() == Looper.getMainLooper()) { s.slutt(); return; } CountDownLatch l = new CountDownLatch(1); hoved.post(() -> { s.slutt(); l.countDown(); }); try { l.await(5, TimeUnit.SECONDS); } catch (InterruptedException ignorert) { } }

    @Override public IBinder onBind(Intent i) { return null; }
    @Override public int onStartCommand(Intent i, int f, int id) {
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("skjerm", "Familien hjelper til", NotificationManager.IMPORTANCE_LOW));
        try { startForeground(3, new Notification.Builder(this, "skjerm").setSmallIcon(R.drawable.ikon).setContentTitle("Familien ser skjermen").build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION); denne = this; }
        catch (RuntimeException e) { android.util.Log.e("Meny", "Skjermdeling", e); data = null; stopSelf(); }
        CountDownLatch l = venter; if (l != null) l.countDown(); return START_NOT_STICKY;
    }
    @Override public void onDestroy() { if (denne == this) { slutt(); denne = null; } super.onDestroy(); }

    private EglBase egl; private PeerConnectionFactory fabrikk; private volatile PeerConnection pc; private ScreenCapturerAndroid opptak; private SurfaceTextureHelper flate; private VideoSource kilde; private DisplayManager.DisplayListener snu; private Rect maal; private boolean koblet;
    private static boolean klar;

    private String svar(String tilbud) throws Exception {
        if (!klar) { PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(getApplicationContext()).createInitializationOptions()); klar = true; }
        koblet = false; egl = EglBase.create(); EglBase.Context x = egl.getEglBaseContext();
        PeerConnectionFactory.Options o = new PeerConnectionFactory.Options(); o.disableNetworkMonitor = true; // ellers hopper den over Tailscale-nettet
        fabrikk = PeerConnectionFactory.builder().setOptions(o).setVideoEncoderFactory(new DefaultVideoEncoderFactory(x, true, true)).setVideoDecoderFactory(new DefaultVideoDecoderFactory(x)).createPeerConnectionFactory();
        CountDownLatch veier = new CountDownLatch(1); PeerConnection.RTCConfiguration k = new PeerConnection.RTCConfiguration(Collections.emptyList()); k.sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN;
        pc = fabrikk.createPeerConnection(k, new Lytter(veier)); if (pc == null) throw new IllegalStateException("ingen forbindelse");
        Vent v = new Vent(); pc.setRemoteDescription(v, new SessionDescription(SessionDescription.Type.OFFER, tilbud)); v.vent();
        maal = maal(); kilde = fabrikk.createVideoSource(true); flate = SurfaceTextureHelper.create("skjerm", x);
        opptak = new ScreenCapturerAndroid(data, new MediaProjection.Callback() { @Override public void onStop() { hoved.postDelayed(SkjermService.this::stoppet, 700); } }); data = null;
        opptak.initialize(flate, getApplicationContext(), kilde.getCapturerObserver()); opptak.startCapture(maal.width(), maal.height(), 60);
        RtpSender s = pc.addTrack(fabrikk.createVideoTrack("skjerm", kilde), Collections.singletonList("skjerm"));
        v = new Vent(); pc.createAnswer(v, new MediaConstraints()); SessionDescription a = v.vent(); v = new Vent(); pc.setLocalDescription(v, a); v.vent();
        RtpParameters p = s.getParameters(); p.degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_RESOLUTION; for (RtpParameters.Encoding e : p.encodings) { e.maxBitrateBps = 5_000_000; e.maxFramerate = 60; } s.setParameters(p);
        pc.setBitrate(400_000, 3_000_000, 6_000_000); veier.await(4, TimeUnit.SECONDS);
        snu = new DisplayManager.DisplayListener() {
            @Override public void onDisplayAdded(int i) { } @Override public void onDisplayRemoved(int i) { }
            @Override public void onDisplayChanged(int i) { Rect n = maal(); if (opptak != null && (n.width() != maal.width() || n.height() != maal.height())) { maal = n; opptak.changeCaptureFormat(n.width(), n.height(), 60); } }
        };
        getSystemService(DisplayManager.class).registerDisplayListener(snu, hoved); TrykkService.peker(true); Logg.skriv(this, "fjern", "Noen i familien begynte å hjelpe til på skjermen");
        PeerConnection q = pc; hoved.postDelayed(() -> { if (pc == q && !koblet) slutt(); }, 20_000);
        String alt = pc.getLocalDescription().description, ut = bareTailscale(alt); if (!ut.contains("a=candidate:")) android.util.Log.w("Meny", "Ingen Tailscale-vei: " + String.join(" / ", Arrays.stream(alt.split("\r\n")).filter(l -> l.startsWith("a=cand")).toList())); return ut;
    }
    /**
     * Android 14 sier fra til alle som deler skjermen når én av dem stoppes. Tar vi over fra RustDesk, får altså vi også beskjed om stopp.
     * Er vår egen virtuelle skjerm der fortsatt, gjaldt beskjeden ikke oss.
     */
    private void stoppet() {
        if (egl == null) return; for (android.view.Display d : getSystemService(DisplayManager.class).getDisplays()) if ("WebRTC_ScreenCapture".equals(d.getName())) { android.util.Log.i("Meny", "Stoppen gjaldt en annen app, skjermdelingen fortsetter"); return; }
        slutt();
    }
    /** Hele skjermen, høyst 1280 på den lengste siden. */
    private Rect maal() { Rect r = getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds(); float f = Math.min(1, 1280f / Math.max(r.width(), r.height())); return new Rect(0, 0, Math.round(r.width() * f) & ~1, Math.round(r.height() * f) & ~1); }
    /** Nettleseren får bare vite om Tailscale-adressen, så bildet aldri går utenom. */
    private static String bareTailscale(String sdp) {
        StringBuilder b = new StringBuilder(); for (String l : sdp.split("\r\n")) { if (l.startsWith("a=candidate:")) { String[] d = l.split(" "); String[] n = d.length > 4 ? d[4].split("\\.") : new String[0]; if (n.length != 4 || !n[0].equals("100") || (Integer.parseInt(n[1]) & 192) != 64) continue; } b.append(l).append("\r\n"); } return b.toString();
    }
    private void slutt() {
        if (egl == null) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return; }
        TrykkService.peker(false); if (snu != null) getSystemService(DisplayManager.class).unregisterDisplayListener(snu); snu = null;
        PeerConnection p = pc; pc = null; try { if (opptak != null) { opptak.stopCapture(); opptak.dispose(); } } catch (RuntimeException e) { android.util.Log.w("Meny", "Skjermdeling: " + e); } opptak = null;
        if (p != null) p.dispose(); if (kilde != null) kilde.dispose(); kilde = null; if (flate != null) flate.dispose(); flate = null; if (fabrikk != null) fabrikk.dispose(); fabrikk = null; egl.release(); egl = null; denne = null;
        if (koblet) Logg.skriv(this, "fjern", "Hjelpen på skjermen er avsluttet"); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf();
    }
    private static final String RUSTDESK = "com.carriez.flutter_hbb"; private static final int RUSTDESK_APNET = 4000, RUSTDESK_DELER = 8000, RUSTDESK_BORT = 12_000;
    /**
     * Starter RustDesk, reserven når skjermhjelpen her svikter. Ellers står den av, for den deler skjermen hele tiden og bruker strøm.
     * En app som er tvunget til å stoppe, hører ikke beskjeden om å dele før den er åpnet. Derfor åpnes den først, og legges så bort igjen.
     * False: den mangler, eller hun er i en samtale.
     */
    static boolean startReserve(Context x) {
        Context c = x.getApplicationContext(); Intent i = c.getPackageManager().getLaunchIntentForPackage(RUSTDESK); if (i == null || KnappService.samtale) return false;
        hoved.removeCallbacksAndMessages("rustdesk"); c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        hoved.postDelayed(() -> { if (!KnappService.samtale) c.sendBroadcast(new Intent(RUSTDESK + ".DEBUG_BOOT_COMPLETED").setClassName(RUSTDESK, RUSTDESK + ".BootReceiver")); }, "rustdesk", RUSTDESK_APNET);
        for (int ms = RUSTDESK_DELER; ms <= RUSTDESK_BORT; ms += 1000) hoved.postDelayed(() -> TrykkService.vekkFra(RUSTDESK), "rustdesk", ms);
        Logg.skriv(c, "fjern", "RustDesk startet som reserve"); return true;
    }

    private final class Lytter implements PeerConnection.Observer {
        private final CountDownLatch veier; private final Runnable borte = SkjermService.this::slutt; Lytter(CountDownLatch v) { veier = v; }
        @Override public void onIceGatheringChange(PeerConnection.IceGatheringState s) { if (s == PeerConnection.IceGatheringState.COMPLETE) veier.countDown(); }
        @Override public void onConnectionChange(PeerConnection.PeerConnectionState s) {
            hoved.post(() -> { if (pc == null) return; hoved.removeCallbacks(borte); switch (s) { case CONNECTED: koblet = true; break; case DISCONNECTED: hoved.postDelayed(borte, 10_000); break; case FAILED: case CLOSED: slutt(); break; default: } });
        }
        @Override public void onDataChannel(DataChannel d) {
            d.registerObserver(new DataChannel.Observer() {
                @Override public void onBufferedAmountChange(long l) { }
                @Override public void onStateChange() { if (d.state() == DataChannel.State.CLOSED) hoved.post(borte); }
                @Override public void onMessage(DataChannel.Buffer b) { ByteBuffer q = b.data; if (q.remaining() > 100) return; byte[] a = new byte[q.remaining()]; q.get(a); String s = new String(a, StandardCharsets.UTF_8); if (s.equals("slutt")) hoved.post(borte); else TrykkService.styr(s); }
            });
        }
        @Override public void onSignalingChange(PeerConnection.SignalingState s) { } @Override public void onIceConnectionChange(PeerConnection.IceConnectionState s) { } @Override public void onIceConnectionReceivingChange(boolean b) { }
        @Override public void onIceCandidate(IceCandidate c) { } @Override public void onIceCandidatesRemoved(IceCandidate[] c) { } @Override public void onAddStream(MediaStream s) { } @Override public void onRemoveStream(MediaStream s) { } @Override public void onRenegotiationNeeded() { }
    }
    private static final class Vent implements SdpObserver {
        private final CountDownLatch l = new CountDownLatch(1); private volatile SessionDescription d; private volatile String feil;
        SessionDescription vent() throws Exception { if (!l.await(8, TimeUnit.SECONDS)) throw new TimeoutException("skjermdeling"); if (feil != null) throw new IllegalStateException(feil); return d; }
        @Override public void onCreateSuccess(SessionDescription s) { d = s; l.countDown(); } @Override public void onSetSuccess() { l.countDown(); }
        @Override public void onCreateFailure(String s) { feil = s; l.countDown(); } @Override public void onSetFailure(String s) { feil = s; l.countDown(); }
    }
}
