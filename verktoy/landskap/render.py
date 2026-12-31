import numpy as np,math,sys
from numba import njit,prange
from scipy.ndimage import gaussian_filter,map_coordinates,zoom
from PIL import Image
d=np.load("h.npz");H=d["H"].astype(np.float32);H[H<0]=0;M=13.8829
CX,CY,ALT,AZ,FOV,EX=[float(a) for a in (sys.argv[1:7] if len(sys.argv)>6 else (3186,2240,60,97,60,1.45))]
SS=2;W=1920*SS;HOR=620*SS   # rader over horisonten
# finstruktur
rs=np.random.RandomState(3)
def fr(n,o):
    r=np.zeros((n,n),np.float32)
    for k in range(o):
        m=2**(k+3); a=rs.rand(m,m).astype(np.float32); a=np.pad(a,((0,1),(0,1)),mode="wrap"); g=np.linspace(0,m,n,endpoint=False); yy,xx=np.meshgrid(g,g,indexing="ij"); r+=map_coordinates(a,[yy,xx],order=1)*.55**k
    return r-r.mean()
N=fr(1024,7)
@njit
def bil(A,y,x):
    h,w=A.shape
    if x<2 or y<2 or x>=w-3 or y>=h-3: return 0.0
    i=int(y);j=int(x);f=y-i;g=x-j
    a0=(1-f)**3/6;a1=(3*f**3-6*f*f+4)/6;a2=(-3*f**3+3*f*f+3*f+1)/6;a3=f**3/6
    b0=(1-g)**3/6;b1=(3*g**3-6*g*g+4)/6;b2=(-3*g**3+3*g*g+3*g+1)/6;b3=g**3/6
    r=0.0
    for k,p in ((-1,a0),(0,a1),(1,a2),(2,a3)):
        r+=p*(A[i+k,j-1]*b0+A[i+k,j]*b1+A[i+k,j+1]*b2+A[i+k,j+2]*b3)
    return r
@njit
def ns(N,y,x):
    i=int(y);j=int(x);f=y-i;g=x-j;i%=1024;j%=1024;k=(i+1)%1024;l=(j+1)%1024
    return (N[i,j]*(1-g)+N[i,l]*g)*(1-f)+(N[k,j]*(1-g)+N[k,l]*g)*f
@njit
def hoy(H,N,y,x):
    b=bil(H,y,x)
    if b<=1.0: return b
    n=ns(N,y*8,x*8); n2=ns(N,y*2.3+77,x*2.3+31)
    k=min(1.0,b/250.0); return b+(n*17.0+n2*60.0)*k
@njit(parallel=True)
def tegn(H,N,W,HR,CX,CY,ALT,AZ,FOV,EX,M):
    ut=np.zeros((HR,W,6),np.float32); f=(W/2)/math.tan(math.radians(FOV/2))
    for c in prange(W):
        a=math.radians(AZ)+math.atan((c-W/2)/f); co=math.cos(a-math.radians(AZ)); dx=math.sin(a);dy=-math.cos(a); topp=HR; D=900.0
        while D<60000 and topp>0:
            x=CX+dx*D/M;y=CY+dy*D/M; h=hoy(H,N,y,x)
            if h>0.6:
                hh=(h*EX-ALT-D*D/(2*6371000*1.15)); r=HR-int(hh/(D*co)*f+0.5)
                r=max(r,0)
                if r<topp:
                    e=max(7.0,D*0.0009)/M; hx=(hoy(H,N,y,x+e)-hoy(H,N,y,x-e))*EX/(2*e*M); hy=(hoy(H,N,y+e,x)-hoy(H,N,y-e,x))*EX/(2*e*M)
                    n=1/math.sqrt(1+hx*hx+hy*hy); ne=-hx*n; ns=-hy*n # øst, sør
                    A=math.radians(AZ); rx=math.cos(A);ry=math.sin(A)  # høyre = øst*cosA + sør*sinA
                    nx=ne*rx+ns*ry; nz=-(ne*math.sin(A)-ns*math.cos(A))
                    # himmelsyn mot høyre/venstre
                    ao=0.0
                    for q in range(8):
                        b=q*math.pi/4; mx=0.0
                        for s in (60.0,150.0,350.0,800.0,1600.0):
                            v=(bil(H,y+math.sin(b)*s/M,x+math.cos(b)*s/M)-h)*EX/s
                            if v>mx: mx=v
                        ao+=1/math.sqrt(1+mx*mx)
                    # skygge fra lav sol i sør
                    sk=1.0
                    for s in range(1,60):
                        S=s*70.0; v=(bil(H,y+S/M*math.cos(.5),x-S/M*math.sin(.5)*0)-h)*EX/S
                        if v>0.16: sk=max(0.0,1-(v-0.16)*12); break
                    for R in range(r,topp):
                        ut[R,c,0]=nx;ut[R,c,1]=n;ut[R,c,2]=1;ut[R,c,3]=ao/8;ut[R,c,4]=D;ut[R,c,5]=h
                    topp=r
            D+=max(4.0,D*0.0011)
    return ut
u=tegn(H,N,W,HOR,CX,CY,ALT,AZ,FOV,EX,M)
u=u.reshape(HOR//SS,SS,W//SS,SS,6)
m=u[...,2].mean((1,3)); g=np.maximum(m,1e-3)
F=np.stack([u[...,i].mean((1,3))/g for i in (0,1,3,4,5)],-1); np.savez_compressed("g.npz",m=m,F=F.astype(np.float32))
r=np.argmax(m>.5,0); print("topp over horisont px",(HOR//SS-r[m.max(0)>.5]).max())
