package no.willumsen.bestemortv;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import java.time.*;
import java.util.Random;

/**
 * Den levende bakgrunnen: utsikten fra Sortland over sundet, regnet ut av ekte høydedata (se verktoy/landskap). Lyset følger sola slik
 * den faktisk står nå, også i mørketida, og om natta kommer nordlyset. Himmel og hav er myke og tegnes i tredels størrelse, mens fjellene,
 * stjernene, husene og skipene er skarpe. Fjellene lyssettes bare når lyset har endret seg.
 */
final class Landskap extends FrameLayout {
    static final float HOR = 505; private static final int DEL = 3;
    private static final String KODE = """
        uniform float2 r; uniform float t; uniform float sky; uniform float nord; uniform float hor; uniform float solx; uniform float glod; uniform float4 ctopp; uniform float4 cmidt; uniform float4 chor; uniform float4 csol; uniform shader fjell;
        float h1(float n){ n=fract(n*0.1031+0.317); n*=n+33.33; n*=n+n; return fract(n); }
        float h2(float2 p){ float3 a=fract(float3(p.x,p.y,p.x)*0.1031); a+=dot(a,a.yzx+33.33); return fract((a.x+a.y)*a.z); }
        float n1(float x){ float i=floor(x),f=fract(x); f=f*f*(3.0-2.0*f); return mix(h1(i),h1(i+1.0),f); }
        float n2(float2 p){ float2 i=floor(p),f=fract(p); f=f*f*(3.0-2.0*f); return mix(mix(h2(i),h2(i+float2(1.0,0.0)),f.x),mix(h2(i+float2(0.0,1.0)),h2(i+float2(1.0,1.0)),f.x),f.y); }
        float3 nordlys(float2 p){
          float3 s=float3(0.0);
          for(int i=0;i<3;i++){ float k=float(i);
            float b=0.60-k*0.17+sin(p.x*(2.1+k*0.8)+t*(0.035+0.012*k)+k*2.4)*0.10+(n1(p.x*3.1-t*0.05+k*7.0)-0.5)*0.16; float d=b-p.y;
            float st=n1(p.x*42.0+t*0.30+k*11.0+n1(p.x*6.0+t*0.10)*5.0)*0.45+n1(p.x*13.0-t*0.16+k*5.0)*0.55;
            float l=smoothstep(-0.02,0.035,d)*exp(-max(d,0.0)*(4.2+k*1.3))*(0.25+0.95*st)*smoothstep(0.18,0.75,n1(p.x*1.7-t*0.045+k*9.0)+0.12);
            s+=l*(1.0-k*0.22)*mix(float3(0.16,0.92,0.52),float3(0.50,0.28,0.88),clamp(d*2.6,0.0,1.0)); }
          return s;
        }
        float3 himmel(float2 v){
          float y=clamp(v.y,0.0,1.0); float3 f=mix(ctopp.rgb,cmidt.rgb,smoothstep(0.0,0.62,y)); f=mix(f,chor.rgb,smoothstep(0.40,1.0,y));
          float2 e=float2((v.x-solx)*1.9,(v.y-1.0)*0.95); f+=csol.rgb*exp(-dot(e,e)*2.6)*glod;
          if(nord>0.01) f+=nordlys(v)*nord;
          float2 q=float2(v.x*3.0+t*0.006,v.y*3.4+v.y*v.y*3.0); float s=n2(q)*0.52+n2(q*2.1+t*0.010)*0.27+n2(q*4.3)*0.14+n2(q*8.7)*0.07; float dekk=smoothstep(0.70-sky*0.42,0.98-sky*0.30,s);
          float3 sl=mix(cmidt.rgb*0.92,chor.rgb*1.03,smoothstep(0.1,1.0,y)*0.65+(s-0.5)*0.9); return mix(f,sl,dekk*(0.38+0.50*sky));
        }
        half4 main(float2 q){
          float2 p=q/r; float3 f;
          if(p.y<=hor) f=himmel(float2(p.x,p.y/hor));
          else { float dy=(p.y-hor)/(1.0-hor); float z=1.0/(0.045+dy);
            float b=(n2(float2(p.x*z*9.0,z*7.0+t*0.32))-0.5)*0.62+(n2(float2(p.x*z*21.0+t*0.05,z*17.0-t*0.45))-0.5)*0.38;
            float my=hor-dy*(1.0-hor)*0.95-abs(b)*0.05*(0.25+dy)-0.004; float mx=p.x+b*0.018*(0.4+dy*2.0);
            f=himmel(float2(mx,clamp(my/hor,0.0,1.0))); float4 l=float4(fjell.eval(float2(mx,my)*r)); f=f*(1.0-l.a)+l.rgb;
            f=mix(f*mix(float3(0.80,0.84,0.90),float3(0.42,0.50,0.60),smoothstep(0.0,0.9,dy)),ctopp.rgb*0.55+cmidt.rgb*0.10,smoothstep(0.1,1.0,dy)*0.45);
            f+=max(0.0,b)*cmidt.rgb*0.30*(1.0-dy*0.5); f=mix(f,chor.rgb*0.92,exp(-dy*38.0)*0.32); }
          return half4(half3(clamp(f+(h2(q+fract(t)*61.0)-0.5)/160.0,0.0,1.0)),1.0);
        }
        """;
    /** Solhøyde, så himmel øverst, i midten og ved horisonten, sollys og skyggelys. */
    private static final float[][] LYS = {
        {-16, .012f, .022f, .075f, .030f, .055f, .15f, .085f, .135f, .27f, .15f, .19f, .27f, .17f, .225f, .355f},
        {-8, .035f, .07f, .20f, .11f, .18f, .40f, .34f, .38f, .58f, .14f, .16f, .24f, .27f, .33f, .53f},
        {-3, .13f, .23f, .50f, .46f, .49f, .74f, 1, .70f, .62f, .62f, .38f, .40f, .44f, .46f, .68f},
        {2, .16f, .33f, .62f, .52f, .60f, .80f, 1, .80f, .62f, 1.1f, .68f, .46f, .38f, .42f, .60f},
        {14, .14f, .40f, .75f, .40f, .67f, .92f, .80f, .91f, .97f, 1, .94f, .83f, .38f, .48f, .64f}};
    private final RuntimeShader m = new RuntimeShader(KODE); private final View himmel, stjerner, liv; private final ImageView fjell; private boolean paa = true, klar; private float skyer = .2f, sol = -99, asimut = 180; private final long fra = SystemClock.uptimeMillis(); private final float[] c = new float[15];
    private byte[] a, b, dekk; private int fb, fh; private float tegnetSol = -99, tegnetSky = -1; private volatile boolean regner;

    Landskap(Context x) {
        super(x); Paint mp = new Paint(); mp.setShader(m); setClipChildren(true);
        himmel = new View(x) {
            @Override protected void onMeasure(int w, int h) { setMeasuredDimension(MeasureSpec.getSize(w) / DEL, MeasureSpec.getSize(h) / DEL); }
            @Override protected void onDraw(Canvas k) { if (!klar || getWidth() == 0) return; m.setFloatUniform("r", getWidth(), getHeight()); m.setFloatUniform("t", tid()); k.drawPaint(mp); if (paa) postInvalidateDelayed(42); }
        };
        himmel.setLayerType(LAYER_TYPE_HARDWARE, new Paint(Paint.FILTER_BITMAP_FLAG)); himmel.setPivotX(0); himmel.setPivotY(0); himmel.setScaleX(DEL); himmel.setScaleY(DEL); addView(himmel, new LayoutParams(-1, -1));
        stjerner = new View(x) { private final Random r = new Random(7); private final float[] q = new float[190 * 3]; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); { for (int i = 0; i < q.length; i++) q[i] = r.nextFloat(); }
            @Override protected void onDraw(Canvas k) { float n = natt() * (1 - skyer), s = getWidth() / 1920f; if (n < .03f) return; for (int i = 0; i < q.length; i += 3) { float y = (float) Math.pow(q[i + 1], 1.3) * 430, z = q[i + 2]; p.setColor(0xEBF0FF | (int) (255 * n * (.25f + .7f * z) * (1 - y / 520)) << 24); k.drawCircle(q[i] * 1920 * s, y * s, (.9f + 1.5f * z * z) * s, p); } } }; addView(stjerner, new LayoutParams(-1, -1));
        fjell = new ImageView(x); fjell.setScaleType(ImageView.ScaleType.MATRIX); addView(fjell, new LayoutParams(-1, -1)); liv = new Liv(x); addView(liv, new LayoutParams(-1, -1)); klokka();
    }
    private float tid() { return (SystemClock.uptimeMillis() - fra) / 1000f + 40; }
    private static float gli(float a, float b, float x) { float t = Math.max(0, Math.min(1, (x - a) / (b - a))); return t * t * (3 - 2 * t); }
    private float natt() { return Math.max(0, Math.min(1, (-5 - sol) / 6)); }
    private float lamper() { return 1 - Math.max(0, Math.min(1, (sol + 4) / 8)); }
    void vaer(String e) { float g = skyer; skyer = e.contains("☀") || e.contains("🌙") || e.contains("✨") ? .05f : e.contains("🌤") || e.contains("⛅") ? .25f : e.contains("🌦") || e.contains("🌥") ? .45f : .7f; if (g != skyer) lyssett(); }
    void vis(boolean v) { paa = v; setVisibility(v ? VISIBLE : INVISIBLE); if (v) { klokka(); himmel.invalidate(); liv.invalidate(); } }
    /** Hvor sola står over Sortland, i grader. */
    void klokka() {
        ZonedDateTime n = ZonedDateTime.now(ZoneOffset.UTC); double d = n.getDayOfYear() + n.getHour() / 24.0, dek = Math.toRadians(-23.44 * Math.cos(Math.toRadians(360 / 365.0 * (d + 10)))), t = Math.toRadians((n.getHour() + n.getMinute() / 60.0 + 15.41 / 15 - 12) * 15), b = Math.toRadians(68.7);
        double h = Math.asin(Math.sin(b) * Math.sin(dek) + Math.cos(b) * Math.cos(dek) * Math.cos(t)); sol = (float) Math.toDegrees(h); asimut = (float) (180 + Math.toDegrees(Math.atan2(Math.sin(t), Math.cos(t) * Math.sin(b) - Math.tan(dek) * Math.cos(b)))); lyssett();
    }
    void prov(float s, float sk, float az) { sol = s; skyer = sk; asimut = az; tegnetSol = -99; lyssett(); }

    private void lyssett() {
        if (regner || klar && Math.abs(sol - tegnetSol) < .2f && Math.abs(skyer - tegnetSky) < .02f) return; regner = true; final float so = sol, sk = skyer, rel = (float) Math.toRadians(asimut - 96); float[] f = new float[15]; int i = 0; while (i < LYS.length - 2 && so > LYS[i + 1][0]) i++; float g = Math.max(0, Math.min(1, (so - LYS[i][0]) / (LYS[i + 1][0] - LYS[i][0])));
        for (int k = 0; k < 5; k++) { for (int j = 0; j < 3; j++) f[k * 3 + j] = LYS[i][1 + k * 3 + j] + (LYS[i + 1][1 + k * 3 + j] - LYS[i][1 + k * 3 + j]) * g; float l = (f[k * 3] * .3f + f[k * 3 + 1] * .5f + f[k * 3 + 2] * .2f) * (k == 0 ? 1.15f : k == 2 ? .86f : 1); for (int j = 0; j < 3; j++) { int q = k * 3 + j; if (k < 3) f[q] += (l * (j == 0 ? .95f : j == 1 ? 1 : 1.07f) - f[q]) * sk * .62f; else f[q] *= k == 3 ? 1 - sk * .8f : 1 + sk * .12f; } }
        new Thread(() -> { Bitmap x = null; try { x = fjellene(f, so, sk, rel); } catch (RuntimeException | OutOfMemoryError e) { android.util.Log.w("BTV", "Fjellene: " + e); } final Bitmap y = x; post(() -> { regner = false; tegnetSol = so; tegnetSky = sk; if (y != null) vis(y, f, so, sk, rel); if (Math.abs(sol - so) > .2f || Math.abs(skyer - sk) > .02f) lyssett(); }); }, "lys").start();
    }
    private void vis(Bitmap y, float[] f, float so, float sk, float rel) {
        System.arraycopy(f, 0, c, 0, 15); float s = getResources().getDisplayMetrics().widthPixels / 1920f, topp = HOR - fh; Matrix n = new Matrix(); n.setScale(s, s); n.preTranslate(0, topp); fjell.setImageMatrix(n); fjell.setImageBitmap(y); BitmapShader bs = new BitmapShader(y, Shader.TileMode.CLAMP, Shader.TileMode.DECAL); Matrix l = new Matrix(); l.setScale(s / DEL, s / DEL); l.preTranslate(0, topp); bs.setLocalMatrix(l); m.setInputShader("fjell", bs);
        String[] navn = {"ctopp", "cmidt", "chor", "csol"}; for (int k = 0; k < 4; k++) m.setFloatUniform(navn[k], f[k * 3], f[k * 3 + 1], f[k * 3 + 2], 1); m.setFloatUniform("sky", sk); m.setFloatUniform("nord", natt() * Math.max(.12f, 1.05f - sk * .95f)); m.setFloatUniform("hor", HOR / 1080); m.setFloatUniform("solx", .5f + (float) Math.tan(Math.max(-1.2f, Math.min(1.2f, Math.cos(rel) < 0 ? 1.2f : rel))) * .9f); m.setFloatUniform("glod", Math.max(0, 1 - Math.abs(so + 1) / 9) * .55f * (1 - sk * .7f));
        if (!klar) { klar = true; setAlpha(0); animate().alpha(1).setDuration(700).start(); } himmel.invalidate(); stjerner.invalidate(); liv.invalidate();
    }
    private int[] bilde(int id) { BitmapFactory.Options o = new BitmapFactory.Options(); o.inScaled = false; o.inPremultiplied = false; Bitmap x = BitmapFactory.decodeResource(getResources(), id, o); fb = x.getWidth(); fh = x.getHeight(); int[] p = new int[fb * fh]; x.getPixels(p, 0, fb, 0, 0, fb, fh); x.recycle(); return p; }
    private static byte[] pakk(int[] p) { byte[] r = new byte[p.length * 3]; for (int i = 0; i < p.length; i++) { r[i * 3] = (byte) (p[i] >> 16); r[i * 3 + 1] = (byte) (p[i] >> 8); r[i * 3 + 2] = (byte) p[i]; } return r; }
    /** Legger lyset på fjellene: snø, stein og skog hver for seg, og disen mellom oss og dem. */
    private Bitmap fjellene(float[] f, float so, float sk, float rel) {
        if (dekk == null) { a = pakk(bilde(R.drawable.fjell_a)); b = pakk(bilde(R.drawable.fjell_b)); int[] q = bilde(R.drawable.fjell_m); dekk = new byte[q.length]; for (int i = 0; i < q.length; i++) dekk[i] = (byte) q[i]; }
        double el = Math.toRadians(Math.max(so, 4)); float lx = -.45f, ly = .55f, lz = .6f; if (so >= -6) { lx = (float) (Math.sin(rel) * Math.cos(el)); ly = (float) Math.sin(el) + .15f; lz = (float) (-Math.cos(rel) * Math.cos(el)); } float n = (float) Math.sqrt(lx * lx + ly * ly + lz * lz); lx /= n; ly /= n; lz /= n; int dag = LocalDate.now().getDayOfYear(); float sommer = gli(128, 165, dag) * (1 - gli(262, 292, dag)), nt = Math.max(0, Math.min(1, (-5 - so) / 6)) * (1 - sk);
        float[] stein = {.13f + .03f * sommer, .135f + .09f * sommer, .17f - .04f * sommer}, sno = {.90f, .93f, 1}, tre = {.085f + .01f * sommer, .105f + .07f * sommer, .125f - .04f * sommer}, gront = {0, .035f, .018f}, dis = new float[3]; for (int j = 0; j < 3; j++) dis[j] = (f[6 + j] * .45f + f[3 + j] * .55f) * .96f; int[] ut = new int[dekk.length];
        for (int i = 0; i < ut.length; i++) {
            int d = dekk[i] & 255; if (d == 0) continue; int k = i * 3; float nx = (a[k] & 255) / 127.5f - 1, ny = (a[k + 1] & 255) / 255f, ao = (a[k + 2] & 255) / 255f, nz = (float) Math.sqrt(Math.max(0, 1 - nx * nx - ny * ny)), s = Math.max(0, nx * lx + ny * ly + nz * lz), sn = (b[k] & 255) / 255f * (1 - .8f * sommer), tr = (b[k + 1] & 255) / 255f, hz = (b[k + 2] & 255) / 255f; int p = d << 24;
            for (int j = 0; j < 3; j++) { float v = stein[j] + (sno[j] - stein[j]) * sn; v += (tre[j] - v) * tr; v = v * (f[12 + j] * ao * ao + f[9 + j] * s) + nt * sn * gront[j] * ny; v += (dis[j] - v) * hz; p |= Math.max(0, Math.min(255, (int) (v * 255 + .5f))) << 16 - 8 * j; } ut[i] = p;
        }
        return Bitmap.createBitmap(ut, fb, fh, Bitmap.Config.ARGB_8888);
    }

    // --- det som rører seg: lysene på andre siden av sundet, sjarken og skipene
    private float skipX; private boolean skipHoyre; private int skipSlag;
    /** 0 = ikke noe skip, 1 = Hurtigruten, 2 = Havila. Vi ser østover, så nord er til venstre. */
    void skip(int slag, float x, boolean nordover) { skipSlag = slag; skipX = x; skipHoyre = !nordover; }
    private final class Liv extends View {
        private final float[] q = new float[26 * 4]; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), g = new Paint(Paint.ANTI_ALIAS_FLAG), v = new Paint(), skjaer = new Paint(); private final Path bane = new Path();
        Liv(Context x) { super(x); Random r = new Random(12); for (int i = 0; i < 26; i++) { q[i * 4] = i < 17 ? 40 + r.nextFloat() * 1050 : 1150 + r.nextFloat() * 740; q[i * 4 + 1] = HOR - 3 - r.nextFloat() * r.nextFloat() * 26; q[i * 4 + 2] = 1.6f + 1.6f * r.nextFloat(); q[i * 4 + 3] = r.nextFloat(); }
            g.setShader(new RadialGradient(0, 0, 1, 0x8CFFBE69, 0x00FFAA50, Shader.TileMode.CLAMP)); v.setShader(new LinearGradient(0, 0, 0, 1, 0x57FFBE69, 0x00FFBE69, Shader.TileMode.CLAMP)); skjaer.setShader(new LinearGradient(0, 0, 0, 60, 0x8C0A0C16, 0x000A0C16, Shader.TileMode.CLAMP)); }
        @Override protected void onDraw(Canvas k) {
            if (!klar) return; float t = tid(), l = lamper(); k.save(); float s = getWidth() / 1920f; k.scale(s, s);
            if (l > .02f) for (int i = 0; i < q.length; i += 4) { float blaff = .88f + .12f * (float) Math.sin(t * (.6f + q[i + 3]) + i), e = (.55f + .45f * q[i + 3]) * l * blaff, r = q[i + 2]; glod(k, q[i], q[i + 1], r * 7, e); p.setColor(0xFFE2AA | (int) (255 * e) << 24); k.drawCircle(q[i], q[i + 1], r, p); stripe(k, q[i] - r * 1.3f, HOR + 2, r * 2.6f, 75, e * (.8f + .2f * (float) Math.sin(t * 1.7f + i))); }
            float sx = (t * .0038f + .30f) % 1.3f - .15f; sjark(k, sx * 1920, HOR + 17 + (float) Math.sin(t * 1.1f) * .9f, l); if (skipSlag > 0) skip(k, skipX * 1920, HOR + 34 + (float) Math.sin(t * .5f) * .6f, l, t); k.restore(); if (paa) postInvalidateDelayed(42);
        }
        private void glod(Canvas k, float x, float y, float r, float e) { k.save(); k.translate(x, y); k.scale(r, r); g.setAlpha((int) (255 * Math.min(1, e))); k.drawCircle(0, 0, 1, g); k.restore(); }
        private void stripe(Canvas k, float x, float y, float b, float h, float e) { k.save(); k.translate(x, y); k.scale(b, h); v.setAlpha((int) (255 * Math.max(0, Math.min(1, e)))); k.drawRect(0, 0, 1, 1, v); k.restore(); }
        private float dag, blaa; private int f(int r, int gr, int b) { return Color.rgb((int) (r * dag), (int) (gr * dag), (int) Math.min(255, b * blaa)); }
        private void r(Canvas k, int farge, float x, float y, float b, float h, float rund) { p.setColor(farge); k.drawRoundRect(x, y, x + b, y + h, rund, rund, p); }
        private void f(Canvas k, int farge, float... z) { bane.rewind(); bane.moveTo(z[0], z[1]); for (int i = 2; i < z.length; i += 2) bane.lineTo(z[i], z[i + 1]); bane.close(); p.setColor(farge); k.drawPath(bane, p); }
        private void rekke(Canvas k, float fra, float til, float steg, float y, float b, float h) { for (float i = fra; i < til; i += steg) k.drawRect(i, y, i + b, y + h, p); }
        private void sjark(Canvas k, float x, float y, float l) {
            dag = 1 - l * .60f; blaa = dag + .06f * l; k.save(); k.translate(x, y); k.drawRect(-34, 0, 36, 26, skjaer); if (l > .1f) stripe(k, -4, 2, 9, 60, l * .9f); f(k, f(44, 92, 150), -36, -11, -32, 1, 28, 1, 42, -14, 20, -9); f(k, f(240, 240, 244), -36, -11, 20, -9, 42, -14, 41, -11, 20, -6, -35, -8); r(k, f(240, 240, 244), -20, -27, 22, 17, 2); r(k, f(214, 60, 50), -22, -29, 26, 3, 1); r(k, f(150, 155, 165), 14, -44, 2, 34, 0); r(k, f(150, 155, 165), -30, -34, 2, 24, 0); r(k, l > .15f ? Color.argb((int) (255 * (.5f + .5f * l)), 255, 214, 140) : 0xD9283C55, -4, -24, 5, 7, 1); if (l > .1f) { glod(k, 15, -45, 22, l * 1.2f); p.setColor(0xFFF0C8 | (int) (255 * l) << 24); k.drawCircle(15, -45, 2.4f, p); } k.restore();
        }
        private void skip(Canvas k, float x, float y, float l, float t) {
            boolean hav = skipSlag == 2; dag = 1 - l * .55f; blaa = dag + .06f * l; k.save(); k.translate(x, y); if (!skipHoyre) k.scale(-1, 1); k.drawRect(-160, 0, 165, 46, skjaer); if (l > .1f) for (int i = -140; i < 150; i += 17) stripe(k, i, 2, 8, 68, l * (1.05f + .2f * (float) Math.sin(t * 1.3f + i))); int hv = f(240, 242, 246), sk = f(205, 210, 220), mork = hav ? f(44, 62, 78) : f(26, 26, 32), aks = hav ? f(70, 150, 165) : f(214, 40, 36), or = f(255, 140, 50), gl = l > .15f ? Color.argb((int) (255 * (.55f + .45f * l)), 255, 214, 140) : 0xD9283C55;
            if (l > .1f) glod(k, 0, -45, 215, l * .42f); f(k, mork, -168, -32, -162, 0, 140, 0, 178, -36, 120, -30, -60, -30); f(k, aks, -167, -27, -166, -21, 163, -21, 169, -27); r(k, hv, -158, -50, 284, 20, 2); f(k, hv, 120, -50, 148, -32, 120, -31); r(k, hv, -150, -65, 258, 16, 2); r(k, sk, -150, -51, 258, 2, 0); r(k, hv, -128, -79, 216, 15, 2); r(k, sk, -128, -66, 216, 2, 0); f(k, hv, 62, -94, 96, -94, 106, -79, 62, -79); r(k, hv, -60, -91, 92, 13, 2);
            f(k, mork, -104, -79, -98, -108, -62, -108, -60, -79); f(k, aks, -101, -92, -99, -101, -62, -101, -61, -92); r(k, sk, 30, -116, 3, 26, 0); r(k, sk, 22, -108, 19, 2, 0); r(k, sk, -20, -104, 14, 13, 6); for (int i = -74; i <= 6; i += 40) r(k, or, i, -62, 24, 6, 3); p.setColor(gl); rekke(k, -150, 116, 10, -44, 6, 6); rekke(k, -142, 100, 10, -58, 6, 4); rekke(k, -120, 82, 10, -75, 6, 5); rekke(k, -52, 26, 10, -88, 6, 5); k.drawRect(68, -90, 98, -85, p); rekke(k, -150, 150, 14, -14, 4, 4); k.restore();
        }
    }
}
