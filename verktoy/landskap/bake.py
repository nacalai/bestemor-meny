import numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter as G
g=np.load("g.npz");m=g["m"];nx,ny,ao,D,h=[g["F"][...,i] for i in range(5)]
sm=lambda a,b,x:(lambda t:t*t*(3-2*t))(np.clip((x-a)/(b-a),0,1))
R=np.random.RandomState(5).rand(*h.shape)
def f(a,b): x=G(R,(a,b)); return (x-x.mean())/x.std()
f1,f2,f3=f(1.6,.8),f(10,16),f(.8,.7)
sno=sm(.44,.66,ny+(h/1000-.40)*.12+f1*.020+f2*.018); tre=(1-sm(90,300,h+f2*22+f1*10))*np.clip(.80+f3*.09+f1*.06,0,1)
from scipy.ndimage import distance_transform_edt as E
ix=E(m<.6,return_distances=False,return_indices=True); nx,ny,ao,sno,tre,D=[v[ix[0],ix[1]] for v in (nx,ny,ao,sno,tre,D)]
t=int(np.argmax(m.max(1)>0)); t=max(0,t-2); n=m.shape[0]
y=(n-1-np.arange(n))[:,None]; haze=1-(1-(1-np.exp(-D/34000)))*(1-.42*np.exp(-y/26.))
q=lambda *c:Image.fromarray((np.clip(np.stack(c,-1),0,1)*255+.5).astype("uint8")[t:])
q(nx*.5+.5,ny,ao).save("fjell_a.webp",quality=93,method=6); q(sno,tre,haze).save("fjell_b.webp",quality=93,method=6); Image.fromarray((m*255+.5).astype("uint8")[t:]).save("fjell_m.png",optimize=True)
print(n-t); 
