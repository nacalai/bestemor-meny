package no.willumsen.bestemortv;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import java.time.*;

/**
 * Den levende bakgrunnen: hav, fjell og himmel i Vesterålen. Lyset følger sola slik den faktisk står på Sortland nå, også i mørketida,
 * og om natta kommer nordlyset når det ikke er overskyet. Tegnes i halv størrelse og strekkes, så pinnen ikke må slite.
 */
final class Landskap extends View {
    private static final String KODE = """
        uniform float2 r; uniform float t; uniform float sol; uniform float sky; uniform float nord; uniform float4 skip;
        float h1(float n){ n=fract(n*0.1031+0.317); n*=n+33.33; n*=n+n; return fract(n); }
        float h2(float2 p){ float3 a=fract(float3(p.x,p.y,p.x)*0.1031); a+=dot(a,a.yzx+33.33); return fract((a.x+a.y)*a.z); }
        float n1(float x){ float i=floor(x),f=fract(x); f=f*f*(3.0-2.0*f); return mix(h1(i),h1(i+1.0),f); }
        float n2(float2 p){ float2 i=floor(p),f=fract(p); f=f*f*(3.0-2.0*f); return mix(mix(h2(i),h2(i+float2(1.0,0.0)),f.x),mix(h2(i+float2(0.0,1.0)),h2(i+float2(1.0,1.0)),f.x),f.y); }
        float kam(float x,float s){ return n1(x*1.7+s)*0.55+n1(x*4.3+s*2.0)*0.28+n1(x*10.7+s*3.0)*0.12+n1(x*27.0+s)*0.05; }
        float3 himmel(float y,float x){
          float natt=smoothstep(-2.0,-10.0,sol), dag=smoothstep(1.0,12.0,sol), gry=1.0-natt-dag;
          float3 a=mix(mix(float3(0.035,0.04,0.12),float3(0.09,0.11,0.24),y),float3(0.16,0.15,0.30),smoothstep(0.75,1.0,y)*0.7);
          float3 b=mix(mix(float3(0.16,0.20,0.42),float3(0.62,0.42,0.52),smoothstep(0.1,0.7,y)),float3(1.0,0.66,0.45),smoothstep(0.6,1.0,y));
          float3 c=mix(float3(0.23,0.50,0.80),float3(0.80,0.90,0.96),y);
          float3 f=a*natt+b*gry+c*dag;
          return mix(f,float3(dot(f,float3(0.33)))*float3(0.92,0.97,1.08),sky*0.75);
        }
        float3 nordlys(float2 p){
          float3 s=float3(0.0);
          for(int i=0;i<3;i++){ float k=float(i);
            float bolge=n1(p.x*(1.6+k*0.7)+t*(0.05+0.02*k)+k*7.0)*0.26+n1(p.x*5.0-t*0.09+k*3.0)*0.06;
            float bunn=0.62-k*0.13-bolge; float d=bunn-p.y;
            float slor=0.55+0.45*n1(p.x*34.0+t*0.45+k*11.0+n1(p.x*7.0+t*0.12)*4.0);
            float l=smoothstep(-0.012,0.02,d)*exp(-max(d,0.0)*(5.2+k))*slor*(0.55+0.45*n1(p.x*2.3-t*0.11+k*5.0));
            s+=l*mix(float3(0.20,0.95,0.55),float3(0.55,0.30,0.95),clamp(d*3.2,0.0,1.0)); }
          return s;
        }
        half4 main(float2 q){
          float2 p=q/r; float asp=r.x/r.y; float hor=0.485; float2 v=p; bool vann=p.y>hor;
          float rist=0.0; if(vann){ float dy=(p.y-hor)/(1.0-hor); rist=(n2(float2(p.x*asp*14.0/(0.25+dy),dy*46.0-t*0.5))-0.5)*0.035*(0.3+dy); v=float2(p.x+rist,hor-(p.y-hor)*0.92+rist*0.6); }
          float y=clamp(v.y/hor,0.0,1.0); float3 f=himmel(y,v.x); float natt=smoothstep(-3.0,-11.0,sol);
          if(natt>0.0&&!vann){ float2 g=floor(q/r.y*170.0); float s=h2(g); f+=step(0.9945,s)*natt*(1.0-sky)*(0.35+0.65*n1(t*1.3+s*900.0))*(1.0-y)*float3(0.9,0.95,1.0); }
          f+=nordlys(float2(v.x*asp*0.55,v.y))*nord*natt;
          float sx=0.70; if(sol>-6.0){ float2 e=float2((v.x-sx)*asp,v.y-(hor-0.02-clamp(sol,-1.0,30.0)*0.012)); f+=float3(1.0,0.62,0.34)*exp(-dot(e,e)*9.0)*0.5*(1.0-sky*0.8); }
          float sk=n2(float2(v.x*asp*2.2+t*0.012,v.y*7.0))*0.6+n2(float2(v.x*asp*5.5+t*0.02,v.y*15.0))*0.4; f=mix(f,mix(f*1.25+0.05,float3(0.75)*(0.18+0.82*smoothstep(-8.0,6.0,sol)),0.35),smoothstep(0.62-sky*0.32,0.95-sky*0.2,sk)*(0.3+0.5*sky));
          float lys=0.16+0.84*smoothstep(-9.0,8.0,sol);
          for(int i=0;i<3;i++){ float k=float(i); float x=v.x*asp*(1.05+k*0.45)+k*13.7+2.0; float topp=hor-(0.27-k*0.075)*kam(x,k*5.0+1.3)*(0.72+0.5*n1(x*0.8+k))-0.012*(2.0-k);
            float kant=smoothstep(-0.0022,0.0022,v.y-topp); if(kant>0.0&&v.y<=hor+0.001){ float hoy=(v.y-topp)/max(hor-topp,0.001); float hell=kam(x+0.012,k*5.0+1.3)-kam(x-0.012,k*5.0+1.3);
              float sno=smoothstep(0.75-k*0.12,0.1,hoy+(n2(float2(x*13.0,v.y*38.0))-0.5)*0.6); float3 berg=mix(float3(0.10,0.12,0.20),float3(0.30,0.33,0.40),lys); float3 hvit=mix(float3(0.30,0.36,0.55),float3(0.93,0.93,0.97),lys);
              float3 m=mix(berg,hvit,sno*(0.62+clamp(hell*7.0,-0.32,0.38))); m+=nord*natt*float3(0.02,0.10,0.06)*sno; f=mix(f,mix(m,himmel(1.0,v.x),0.42-k*0.17),kant); } }
          if(!vann){ float strand=hor-0.016-0.010*n1(p.x*asp*6.0); f=mix(f,mix(float3(0.05,0.05,0.09),float3(0.32,0.34,0.34),lys*0.8),smoothstep(-0.0018,0.0018,p.y-strand)); }
          float hus=0.0; for(int i=0;i<16;i++){ float k=float(i); float hx=0.05+0.40*h1(k*3.1)+step(9.0,k)*0.46*h1(k+0.5); float2 e=float2((v.x-hx)*asp,(v.y-(hor-0.012-0.016*h1(k*7.7)))); float blaff=0.82+0.18*n1(t*0.7+k*9.0); hus+=exp(-dot(e,e)*(vann?9000.0:52000.0))*blaff*(vann?0.35:1.0); }
          f+=float3(1.0,0.72,0.36)*hus*(1.0-smoothstep(-4.0,6.0,sol));
          float sj=fract(t*0.0046+0.1)*1.3-0.15; float2 e2=float2((v.x-sj)*asp,v.y-(hor-0.004+0.0012*sin(t*1.7)));
          if(!vann){ float sk2=step(abs(e2.x),0.017+e2.y*-0.35)*step(abs(e2.y),0.0055), hytte=step(abs(e2.x+0.006),0.005)*step(abs(e2.y+0.0105),0.0055), mast=step(abs(e2.x-0.004),0.0009)*step(abs(e2.y+0.014),0.010); f=mix(f,mix(float3(0.20,0.28,0.42),float3(0.18,0.38,0.62),lys),sk2); f=mix(f,mix(float3(0.42,0.42,0.48),float3(0.96),lys),max(hytte,mast)); f+=float3(1.0,0.86,0.6)*exp(-dot(e2-float2(0.004,-0.025),e2-float2(0.004,-0.025))*42000.0)*(1.0-lys*0.6); }
          else f+=float3(1.0,0.86,0.6)*exp(-e2.x*e2.x*5200.0)*exp(-(p.y-hor)*22.0)*(0.35+rist*18.0)*(1.0-lys)*0.6;
          float bx=skip.x; float2 b=float2((v.x-bx)*asp*skip.z/1.75,(v.y-(hor-0.016))/1.75); float er=step(0.5,skip.y); float3 farge=skip.y>1.5?float3(0.10,0.24,0.30):float3(0.72,0.11,0.09);
          if(er>0.5&&!vann){ float skrog=step(abs(b.x),0.050-max(0.0,b.y)*0.8)*step(abs(b.y-0.002),0.0085), dekk=step(abs(b.x+0.006),0.036)*step(abs(b.y+0.011),0.006), topp2=step(abs(b.x-0.008),0.012)*step(abs(b.y+0.020),0.004), pipe=step(abs(b.x+0.018),0.005)*step(abs(b.y+0.022),0.006);
            f=mix(f,farge*(0.45+0.55*lys),skrog); f=mix(f,mix(float3(0.45,0.45,0.52),float3(0.95),lys),max(dekk,topp2)); f=mix(f,farge*(0.6+0.4*lys),pipe); f=mix(f,float3(0.05,0.05,0.07)+0.06*lys,skrog*step(0.003,b.y)); float vin=step(0.45,fract(b.x*190.0))*(step(abs(b.y+0.011),0.0022)+step(abs(b.y-0.001),0.0018)); f+=float3(1.0,0.80,0.45)*vin*max(dekk,skrog)*(1.0-lys*0.7); }
          else if(er>0.5){ f+=float3(1.0,0.75,0.4)*exp(-b.x*b.x*900.0)*exp(-(p.y-hor)*13.0)*(0.45+rist*22.0)*(1.0-lys)*0.75; }
          if(vann){ float dy=(p.y-hor)/(1.0-hor); f=f*mix(0.80,0.36,dy)+float3(0.0,0.012,0.03); f+=max(0.0,rist)*3.2*himmel(0.9,p.x)*(1.0-dy*0.6); }
          return half4(half3(clamp(f,0.0,1.0)),1.0);
        }
        """;
    private final RuntimeShader m = new RuntimeShader(KODE); private final Paint p = new Paint(); private boolean paa = true; private float skyer = .2f, sol; private final long fra = SystemClock.uptimeMillis(); private static final int DEL = 3;
    Landskap(Context c) { super(c); p.setShader(m); Paint l = new Paint(Paint.FILTER_BITMAP_FLAG); setLayerType(LAYER_TYPE_HARDWARE, l); setPivotX(0); setPivotY(0); setScaleX(DEL); setScaleY(DEL); klokka(); }
    @Override protected void onMeasure(int b, int h) { setMeasuredDimension(MeasureSpec.getSize(b) / DEL, MeasureSpec.getSize(h) / DEL); }
    void vaer(String e) { skyer = e.contains("☀") || e.contains("🌙") || e.contains("✨") ? .05f : e.contains("🌤") || e.contains("⛅") ? .3f : e.contains("🌦") || e.contains("🌥") ? .55f : .8f; }
    void vis(boolean v) { paa = v; if (v) { klokka(); invalidate(); } }
    /** Solhøyden på Sortland i grader. */
    void klokka() { ZonedDateTime n = ZonedDateTime.now(ZoneOffset.UTC); double d = n.getDayOfYear() + n.getHour() / 24.0, dek = -23.44 * Math.cos(Math.toRadians(360 / 365.0 * (d + 10))), t = (n.getHour() + n.getMinute() / 60.0 + 15.41 / 15 - 12) * 15, b = Math.toRadians(68.7), k = Math.toRadians(dek); sol = (float) Math.toDegrees(Math.asin(Math.sin(b) * Math.sin(k) + Math.cos(b) * Math.cos(k) * Math.cos(Math.toRadians(t)))); }
    void prov(float s, float sk) { sol = s; skyer = sk; }
    private float skipX = -1, skipVei = 1; private int skipSlag;
    /** 0 = ikke noe skip, 1 = Hurtigruten, 2 = Havila. Nord er til høyre. */
    void skip(int slag, float x, boolean nordover) { skipSlag = slag; skipX = x; skipVei = nordover ? 1 : -1; }
    @Override protected void onDraw(Canvas c) {
        if (getWidth() == 0) return; float t = (SystemClock.uptimeMillis() - fra) / 1000f + 40; m.setFloatUniform("r", getWidth(), getHeight()); m.setFloatUniform("t", t); m.setFloatUniform("sol", sol); m.setFloatUniform("sky", skyer); m.setFloatUniform("skip", skipX, skipSlag, skipVei, 0); m.setFloatUniform("nord", Math.max(.28f, 1.15f - skyer)); c.drawPaint(p);
        if (paa) postInvalidateDelayed(42);
    }
}
