import numpy as np, sys
from PIL import Image
src=sys.argv[1]; out=sys.argv[2]
N=36; S=160; COLS=6
day=np.asarray(Image.open(src+'/earth-blue-marble.jpg').convert('RGB').resize((1024,512)),dtype=np.float32)/255
night=np.asarray(Image.open(src+'/earth-night.jpg').convert('RGB').resize((1024,512)),dtype=np.float32)/255
ss=2; R=S*ss
yy,xx=np.mgrid[0:R,0:R].astype(np.float32)
x=(xx+0.5)/R*2-1; y=1-(yy+0.5)/R*2
r2=x*x+y*y; inside=r2<=0.92**2
rad=0.92
xs=x/rad; ys=y/rad; zs=np.sqrt(np.clip(1-xs*xs-ys*ys,0,1))
tilt=np.radians(18)
# rotate around x axis (tilt)
y2=ys*np.cos(tilt)-zs*np.sin(tilt); z2=ys*np.sin(tilt)+zs*np.cos(tilt); x2=xs
lat=np.arcsin(np.clip(y2,-1,1))
def frame(i,kind):
    ph=2*np.pi*i/N+(np.pi if kind=='green' else 0)
    lon=np.arctan2(x2,z2)+ph
    u=((lon/(2*np.pi)+0.5)%1)*1023; v=(0.5-lat/np.pi)*511
    ui=u.astype(int); vi=np.clip(v.astype(int),0,511)
    d=day[vi,ui]; n=night[vi,ui]
    if kind=='merged':
        LL=np.array([-0.75,0.35,0.55]);LL/=np.linalg.norm(LL);LR=np.array([0.75,0.30,0.55]);LR/=np.linalg.norm(LR)
        lamL=np.clip(xs*LL[0]+ys*LL[1]+zs*LL[2],0,1)[...,None];lamR=np.clip(xs*LR[0]+ys*LR[1]+zs*LR[2],0,1)[...,None]
        lit=np.clip(lamL+lamR,0,1)
        col=d*(0.12+0.95*lamL*np.array([1.06,1.0,0.88])+0.95*lamR*np.array([0.85,1.0,0.92]))+n*(1-np.clip(lit*3,0,1))*np.array([0.8,0.9,0.5])
        side=np.clip((xs+1)/2,0,1)[...,None]
        atm=np.array([1.0,0.78,0.32])*(1-side)+np.array([0.23,0.88,0.54])*side
        rim=(1-zs)**3
        col=np.clip(col+atm*rim[...,None]*0.9,0,1)
        a=np.clip((rad-np.sqrt(r2))*R/2+0.5,0,1)
        g=np.clip(1-(np.sqrt(r2)-rad)/0.08,0,1)**2*(np.sqrt(r2)>rad)*0.55
        sideo=np.clip((x+1)/2,0,1)[...,None]
        atmo=np.array([1.0,0.78,0.32])*(1-sideo)+np.array([0.23,0.88,0.54])*sideo
        rgb=np.where(inside[...,None],col,atmo)
        img=np.dstack([rgb,np.maximum(a,g)])
        return Image.fromarray((img*255).astype(np.uint8),'RGBA').resize((S,S),Image.LANCZOS)
    if kind=='gold': L=np.array([-0.75,0.35,0.55])
    else: L=np.array([0.75,0.30,0.55])
    L/=np.linalg.norm(L)
    lam=np.clip(xs*L[0]+ys*L[1]+zs*L[2],0,1)[...,None]
    tw=np.clip((xs*L[0]+ys*L[1]+zs*L[2]+0.15)/0.3,0,1)[...,None]
    if kind=='gold':
        col=d*(0.12+1.05*lam)*np.array([1.06,1.0,0.9])+n*(1-tw)*np.array([1.0,0.8,0.4])*0.9
        atm=np.array([1.0,0.78,0.32])
    else:
        col=d*(0.10+1.0*lam)*np.array([0.85,1.0,0.92])+n*(1-tw)*np.array([0.4,1.0,0.6])*1.0
        atm=np.array([0.23,0.88,0.54])
    rim=(1-zs)**3
    col=col+atm*rim[...,None]*0.9*(0.3+0.7*tw)
    col=np.clip(col,0,1)
    a=np.clip((rad-np.sqrt(r2))*R/2+0.5,0,1)  # AA edge
    # outer glow
    g=np.clip(1-(np.sqrt(r2)-rad)/0.08,0,1)**2*(np.sqrt(r2)>rad)*0.55
    rgb=np.where(inside[...,None],col,atm)
    alpha=np.maximum(a,g)
    img=np.dstack([rgb,alpha])
    im=Image.fromarray((img*255).astype(np.uint8),'RGBA').resize((S,S),Image.LANCZOS)
    return im
for kind in ['gold','green','merged']:
    sheet=Image.new('RGBA',(S*N,S))
    for i in range(N):
        sheet.paste(frame(i,kind),(i*S,0))
    sheet.save(f'{out}/earth_{kind}.webp','WEBP',quality=80,method=4)
    sheet.crop((0,0,S,S)).save(f'{out}/earth_{kind}_f0.png')
