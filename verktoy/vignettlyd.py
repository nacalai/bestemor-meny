import numpy as np, subprocess, wave
R=44100; L=6.6; n=int(R*L); ut=np.zeros((n,2)); rng=np.random.default_rng(4)
def legg(x,t,vol=1,pan=0):
    i=int(t*R); x=x[:max(0,n-i)]; ut[i:i+len(x),0]+=x*vol*np.sqrt((1-pan)/2)*1.41; ut[i:i+len(x),1]+=x*vol*np.sqrt((1+pan)/2)*1.41
T=lambda d:np.arange(int(R*d))/R
f=lambda m:440*2**((m-69)/12)
def lav(x,fc):
    X=np.fft.rfft(x); q=np.fft.rfftfreq(len(x),1/R); return np.fft.irfft(X/np.sqrt(1+(q/fc)**4),len(x))
def hoy(x,fc): return x-lav(x,fc)
def messing(m,d,lys=1):
    t=T(d); e=np.minimum(1,t/.022)*np.exp(-t*.9)*np.minimum(1,np.maximum(0,(d-t)/.09)); x=np.zeros_like(t)
    for de in(-.06,0,.07):
        g=f(m+de); vib=1+.0035*np.sin(2*np.pi*5.4*t)*np.minimum(1,t/.35); ph=2*np.pi*np.cumsum(g*vib)/R
        for k in range(1,15):
            if g*k<9000: x+=np.sin(k*ph)/k**1.05*np.exp(-k*(.10+.22*np.exp(-t*14)+.05*t)/lys)
    return x*e*.2
def stryk(m,d):
    t=T(d); e=np.minimum(1,t/.18)*np.minimum(1,np.maximum(0,(d-t)/.5)); x=0
    for de in(-.09,-.03,.04,.1): x=x+sum(np.sin(2*np.pi*f(m+de)*k*t+de*50)/k**1.6 for k in range(1,8))
    return x*e*.09
def pauke(m,d=1.5,v=1):
    t=T(d); g=f(m)*(1+.25*np.exp(-t*28)); ph=2*np.pi*np.cumsum(g)/R; return (np.sin(ph)*np.exp(-t*3.2)+.4*np.sin(1.5*ph)*np.exp(-t*5)+.25*np.sin(2*ph)*np.exp(-t*7)+lav(rng.normal(size=len(t)),900)*np.exp(-t*45)*2)*v*.75
def symbal(d=2.2): t=T(d); return hoy(rng.normal(size=len(t)),4200)*(np.exp(-t*2.3)*.6+np.exp(-t*16)*.6)*.3
def klikk(p): # strikkepinner
    t=T(.07); return sum(np.sin(2*np.pi*g*t)*np.exp(-t*q)*a for g,q,a in((p,95,1),(p*1.71,130,.6),(p*2.63,170,.35)))*.4
def sus(d,opp=True):
    t=T(d); x=rng.normal(size=len(t)); u=t/d; e=(u**2.6 if opp else np.exp(-u*5))*np.minimum(1,(d-t)/.02+.0); lo=lav(x,900); hi=hoy(lav(x,7000),1200); return (lo*(1-u)+hi*u)*e*.42
def klokke(m,d=1.6): t=T(d); return sum(np.sin(2*np.pi*f(m)*k*t)*np.exp(-t*q)*a for k,q,a in((1,2.4,1),(2.76,4.5,.4),(5.4,8,.2)))*.17
# puls av strikkepinner, tettere og tettere
b=0.17
for i in range(8): legg(klikk(2300 if i%2==0 else 2950),.02+i*b,.5+.07*i,-.45 if i%2==0 else .45)
for i,t0 in enumerate((.34,.68,1.02)): legg(pauke(38,.9,.55+.15*i),t0)
legg(sus(1.33),0,.9); legg(stryk(62,1.4),0,.6); legg(stryk(69,1.4),0,.5)
# smellet (1,35): D-dur
for m in(38,50,57,62,66,69,74): legg(messing(m,1.0,1.25),1.35,.5,(m-60)/60)
legg(pauke(38,2,1.25),1.35); legg(pauke(26,1.4,.7),1.35); legg(symbal(),1.35,1)
# fanfare
s=.17
for t0,d,ms in((1.35+3*s,.16,(69,78)),(1.35+4*s,.16,(69,78)),(1.35+5*s,.3,(71,79)),(1.35+7*s,.42,(74,81)),):
    for m in ms+(ms[0]-12,): legg(messing(m,d+.05,1.3),t0,.62,(m-72)/40)
for t0 in(1.35+3*s,1.35+5*s,1.35+7*s): legg(pauke(43 if t0>1.8 else 45,.7,.6),t0)
for i in range(3,9): legg(klikk(2600+150*(i%2)),1.35+i*s,.38,(-1)**i*.5)
# hilsenen: varm akkord og klokker
for m in(43,50,55,59,62,67): legg(stryk(m,2.0),2.05,.8)
for i,m in enumerate((79,81,83,86)): legg(klokke(m),2.12+i*.17,.7,-.3+i*.2)
for m in(45,52,57,61,64,69): legg(stryk(m,1.0),3.6,.8)
for i in range(6): legg(klikk(2600+150*(i%2)),3.3+i*s,.3,(-1)**i*.5)
# nøstet flyr mot skjermen, og saken er framme
legg(sus(.62),4.05,1.25)
for m in(38,50,57,62,66,69): legg(stryk(m,1.8),4.66,.85)
for m in(62,66,69,74,78): legg(messing(m,.75,.95),4.66,.34,(m-70)/40)
legg(pauke(38,2,.95),4.66); legg(symbal(1.6),4.66,.55); legg(klokke(86,1.6),4.8,.7); legg(klokke(90,1.6),4.97,.5)
# rom
ir=np.exp(-T(1.3)*4.6)[:,None]*rng.normal(size=(int(R*1.3),2)); ir[:int(.012*R)]=0; N=2**int(np.ceil(np.log2(n+len(ir))))
rom=np.stack([np.fft.irfft(np.fft.rfft(ut[:,c],N)*np.fft.rfft(lav(ir[:,c],5000),N),N)[:n] for c in(0,1)],1); ut=ut+rom/np.abs(rom).max()*np.abs(ut).max()*.24
ut=np.stack([(lambda x:x-.7*lav(x,170)+.35*hoy(x,1500))(ut[:,c]) for c in(0,1)],1)
ut[-int(.5*R):]*=np.linspace(1,0,int(.5*R))[:,None]; ut=np.tanh(ut/np.abs(ut).max()*1.35); ut=ut/np.abs(ut).max()*.89
w=wave.open('vignett.wav','wb'); w.setnchannels(2); w.setsampwidth(2); w.setframerate(R); w.writeframes((ut*32767).astype('<i2').tobytes()); w.close()
