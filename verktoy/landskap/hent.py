import math,os,subprocess,numpy as np
from PIL import Image
from concurrent.futures import ThreadPoolExecutor as T
Z=12;n=2**Z
def xy(la,lo): r=math.radians(la); return (lo+180)/360*n,(1-math.log(math.tan(r)+1/math.cos(r))/math.pi)/2*n
x0,y0=map(int,xy(68.95,14.4)); x1,y1=map(int,xy(68.42,16.3)); print(x0,x1,y0,y1)
def g(a):
    f=f"{a[0]}_{a[1]}.png"
    if not os.path.exists(f): subprocess.run(["curl","-s","-m","30","-o",f,f"https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{Z}/{a[0]}/{a[1]}.png"])
    return a,np.asarray(Image.open(f).convert("RGB")).astype(float)
L=[(x,y) for x in range(x0,x1+1) for y in range(y0,y1+1)]
H=np.zeros(((y1-y0+1)*256,(x1-x0+1)*256),np.float32)
for (x,y),a in T(16).map(g,L): H[(y-y0)*256:(y-y0+1)*256,(x-x0)*256:(x-x0+1)*256]=a[...,0]*256+a[...,1]+a[...,2]/256-32768
np.savez("h.npz",H=H,x0=x0,y0=y0); print(H.shape,H.min(),H.max())
px=40075016.7*math.cos(math.radians(68.7))/n/256; print("m/px",px)
def pos(la,lo): x,y=xy(la,lo); return (x-x0)*256,(y-y0)*256
print("Sortland",pos(68.6965,15.4135))
gy,gx=np.gradient(H); s=np.clip(.55+(gx+gy)*.02,0,1)*np.where(H<=0.5,.3,1); im=Image.fromarray((s*255).astype('uint8')); im.resize((im.width//3,im.height//3)).save("kart.png")
